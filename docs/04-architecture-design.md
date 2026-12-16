# Architecture and Detailed Design

This document transforms the COMET analysis model into an architecture and detailed design following ISO/IEC/IEEE 42010. It preserves the mandatory DIS decisions: six domain entities, Yjs sidecar, per-diagram lock, `serverSeq`, one flush writer, two-minute grace, immutable versions and cumulative authorization.

## 1. From Communication Diagrams to Architecture

Communication diagrams show analysis objects interacting. Grouping them by responsibility yields four subsystems:

| Subsystem | Representative objects | Responsibility |
|---|---|---|
| Client Subsystem | `WorkspaceUI`, `EditorUI`, `CanvasUI`, `PresenceUI`, `ShareUI`, `VersionUI`, `SessionUI` | User interaction, canvas, presence, ordered buffer, client undo |
| Spring Application Subsystem | `AccessController`, `DiagramEditorController`, `CollaborationController`, `VersionController`, `SessionController`, `FlushScheduler`, `SessionGraceSweeper`, `MembershipCache` | Authz, REST/STOMP, session/version/flush coordination |
| Collaboration Sidecar Subsystem | `YjsSidecar`, `SynchronizationController`, `SequenceService`, `LiveDocument`, `ReplayBuffer` | Yjs session, per-diagram lock, sequence, broadcast, replay |
| Persistence Subsystem | MySQL | Six entities, generated columns, unique/indexes, version history |

![Integrated communication across DIS subsystems](../diagrams/design/integrated-communication.png)

Figure 1. Subsystem links and their use cases. [Open image](../diagrams/design/integrated-communication.png).

From those links, the preliminary architecture organizes the system into layers and separates realtime from persistence:

![Preliminary DIS architecture](../diagrams/design/preliminary-architecture.png)

Figure 2. Preliminary architecture derived from shared participants. [Open image](../diagrams/design/preliminary-architecture.png).

## 2. Design Decisions and Transformations

| ID | Decision | Rationale | Impact |
|---|---|---|---|
| DD-01 | Split Presentation / Application / Realtime / Domain / Infrastructure | Separate UI, coordination, synchronization, domain model and storage | Packages, components |
| DD-02 | Run Yjs in a Node sidecar, not the JVM | The JVM lacks a mature Yjs port; the sidecar keeps the Y.Doc in RAM | Deployment, task architecture |
| DD-03 | Per-diagram lock + `serverSeq` | Guarantee total operation order and broadcast order per Diagram | `SynchronizationController`, `SequenceService` |
| DD-04 | Broadcast inside the lock before release; DB `afterCommit` only notifies flush | Clients never see an op whose DB transaction was rolled back | Realtime sequence |
| DD-05 | One `FlushScheduler` with three timers | Prevent multiple writers competing for `Diagram.content`/`tempSnapshot` | Flush statechart, final flush sequence |
| DD-06 | LiveDocument RAM is live truth; DB is flushed truth | Realtime does not wait for DB; data-loss window is explicit | `LiveDocumentStore` |
| DD-07 | `@Version objectVersion` + bounded retry | Never overwrite broadcast state; keep dirty on exhaustion | Diagram repository |
| DD-08 | Ordered buffer, dedupe, `JOIN{lastSeq}` | Never apply out-of-order ops; recover after disconnect | Client sync, reconnect |
| DD-09 | Session membership cache + eviction on permission change | Cursor handlers make no DB query; revocation takes effect immediately | `AccessController` |
| DD-10 | One ACTIVE session via generated UNIQUE column | Prevent a race that creates two ACTIVE sessions | DiagramSession schema |
| DD-11 | Immutable versions; restore creates RESTORE; FINAL_FLUSH unique guard | Preserve history and remain idempotent after a crash | Version service, schema |
| DD-12 | Keep Awareness/ephemeral outside React state and SVG | Cursor movement must not rerender the whole canvas | Presence overlay |
| DD-13 | Modular monolith + scale-out gate | Keep v1 simple without pretending multi-instance is safe | Deployment, ADR |

The main design classes comprise domain entities, application controllers, runtime controls and infrastructure contracts:

![Design class diagram](../diagrams/design/design-classes.png)

Figure 3. Design classes: domain, application, runtime, infrastructure and client. [Open image](../diagrams/design/design-classes.png).
## 3. Design Evaluation and Improved Architecture

The preliminary architecture has the right responsibilities but lacks guards for concurrency, recovery and operations. The table records findings, evidence and design changes.

| ID | Finding | Evidence | Improvement |
|---|---|---|---|
| EV-01 | Race creates two ACTIVE sessions | Two Editors join when no session exists | Generated `activeDiagramId` + UNIQUE; on duplicate key read the existing session |
| EV-02 | Lost update during flush | Old writer holds a stale `objectVersion` | `@Version` + bounded retry; keep dirty after exhaustion |
| EV-03 | Broadcast order diverges from sequence | Lock released before broadcast | Broadcast before release is mandatory |
| EV-04 | Gap after reconnect | Client applies a late op | Ordered buffer, dedupe, REQUEST_REPLAY, JOIN handshake |
| EV-05 | Revoked permission remains effective | Membership cache TTL | Evict immediately on downgrade/revoke/leave/close |
| EV-06 | Temp snapshot mistaken for a version | Both written to history | Temp snapshot is a `DiagramSession` column; never a `DiagramVersion` |
| EV-07 | Cursor rerenders the canvas | Cursor inside React/SVG state | External store + DOM/rAF overlay |
| EV-08 | Multi-instance inconsistency | Lock/sequence/cache are local RAM | Scale-out gate: broker, shared sequence, ownership, shared membership |

![Improved DIS architecture](../diagrams/design/improved-architecture.png)

Figure 4. Improved architecture with concurrency, flush and authorization guards. [Open image](../diagrams/design/improved-architecture.png).

### Concurrent tasks

The task architecture shows concurrent tasks on the browser, Spring Boot, sidecar and MySQL, plus shared data. The UI Event Task is not blocked by the Awareness Task; the Flush Writer Task is separate from the broadcast path; the WebSocket Session Task owns per-diagram serialization.

![Concurrent task architecture](../diagrams/design/task-architecture.png)

Figure 5. Concurrent tasks, messages and shared data. [Open image](../diagrams/design/task-architecture.png).

## 4. Architecture Views

### 4.1 Logical and Structural View

The component view describes functional components and their dependencies across client, backend, sidecar and infrastructure:

![Logical component dependencies](../diagrams/design/components.png)

Figure 6. Logical component dependencies. [Open image](../diagrams/design/components.png).

The package view groups code by boundary and deployment responsibility. Frontend depends on API; API depends on domain/runtime; runtime depends on infrastructure; sidecar depends on runtime and API contracts.

![DIS package diagram](../diagrams/design/packages.png)

Figure 7. DIS package diagram. [Open image](../diagrams/design/packages.png).

### 4.2 Dynamic View

The four design sequences cover the highest-risk scenarios. They use design class names and do not replace the per-use-case analysis sequences.

![Design sequence: realtime transaction](../diagrams/design/design-sequence-UC-07-realtime.png)

Figure 8. Realtime transaction: authz → lock → apply → sequence → broadcast → release → flush. [Open image](../diagrams/design/design-sequence-UC-07-realtime.png).

![Design sequence: reconnect](../diagrams/design/design-sequence-UC-10-reconnect.png)

Figure 9. Reconnect: JOIN, REPLAY/RESYNC, ordered buffer and queue drain. [Open image](../diagrams/design/design-sequence-UC-10-reconnect.png).

![Design sequence: restore version](../diagrams/design/design-sequence-UC-15-restore.png)

Figure 10. Restore: lock, persist RESTORE version, replace LiveDocument, broadcast. [Open image](../diagrams/design/design-sequence-UC-15-restore.png).

![Design sequence: final flush](../diagrams/design/design-sequence-final-flush.png)

Figure 11. Final flush after grace: persist remaining data, at most one FINAL_FLUSH, ENDED and eviction. [Open image](../diagrams/design/design-sequence-final-flush.png).

### 4.3 Deployment View

V1 runs on one application host: Spring Boot JVM and Node sidecar co-deployed, MySQL on a database host, browser on the user device and Prometheus collecting metrics. Clients use HTTPS/STOMP to Spring and binary WebSocket to the sidecar.

![DIS deployment](../diagrams/design/deployment.png)

Figure 12. Deployment: browser, application host, database host and observability. [Open image](../diagrams/design/deployment.png).

Deployment constraints:

- The sidecar keeps LiveDocument/lock/sequence locally; only one instance owns each Diagram.
- Spring and the sidecar communicate through internal authz/persist callbacks.
- MySQL is durable truth; Flyway migrations run before application startup.
- Prometheus scrapes metrics from both Spring and the sidecar.
- Scale-out is forbidden until the four conditions in DD-13 and context §12.6 are satisfied.
## 5. Detailed Class Specifications

### 5.1 Use-Case Coordinators

| Class | Main operations | Collaborators | Invariants |
|---|---|---|---|
| `AccessController` | `resolveEffectiveRole`, `authorize`, `grantAccess`, `revokeAccess`, `evictMembership` | `MembershipCache`, `DiagramAccess`, `Diagram` | Server-side authorization; Owner cannot be revoked through a grant; authority is cumulative |
| `DiagramEditorController` | `createDiagram`, `loadDiagram`, `deleteDiagram` | `AccessController`, `Diagram`, `LiveDocumentStore` | Every Diagram has exactly one Owner; no editor opens after failed persistence |
| `CollaborationController` | `join`, `leave`, `reuseOrCreateSession`, `createParticipant` | `AccessController`, `DiagramSession`, `SessionParticipant`, `SynchronizationController` | At most one ACTIVE session/Diagram; rejoin during grace creates no version |
| `VersionController` | `createManual`, `listVersions`, `getVersion`, `restore` | `AccessController`, `DiagramVersion`, `LiveDocumentStore`, `SequenceService` | Versions are immutable; restore creates RESTORE; Owner-only |
| `SessionController` | `getActiveSession`, `forceEnd` | `AccessController`, `FlushScheduler`, `DiagramSession` | Force end uses idempotent final flush; flush failure prevents ENDED |

### 5.2 Lifecycle Controls

| Class | Main operations | Collaborators | Invariants |
|---|---|---|---|
| `SynchronizationController` | `authorize`, `acquire`, `apply`, `assignSeq`, `broadcast`, `release` | `AccessController`, `LiveDocumentStore`, `SequenceService`, `YjsGateway` | Authz → lock → apply → sequence → broadcast → release; no sequence on reject |
| `SequenceService` | `next`, `append`, `covers`, `since` | `ReplayBuffer`, `Diagram.serverSeq` | One accepted transaction = one sequence; monotonic across sessions |
| `FlushScheduler` | `markDirty`, `flushDue`, `finalFlush`, `retryLater` | `LiveDocumentStore`, `DiagramRepository`, `DiagramSession`, `MetricRegistry` | Sole writer; single-flight; never evict dirty; temp snapshot is not a version |
| `SnapshotScheduler` | `markSnapshotDue` | `FlushScheduler` | Marks due work only; never writes DB directly |
| `SessionGraceSweeper` | `sweep`, `closeExpired` | `DiagramSession`, `FlushScheduler`, `LiveDocumentStore` | Idempotent; index `(status,lastActiveAt)`; rejoin during grace cancels closure |

### 5.3 Domain Classes

| Entity | Responsibility | Main invariant |
|---|---|---|
| `User` | Account and participant | Unique email; only password hash stored |
| `Diagram` | Central entity | Required `ownerId`; `serverSeq` authority; `objectVersion` for optimistic locking |
| `DiagramVersion` | Historical snapshot | Immutable; `UNIQUE(diagramId,versionNumber)`; `source` belongs to the defined set |
| `DiagramSession` | Collaboration session | `status ∈ {ACTIVE,ENDED}`; at most one ACTIVE; temp snapshot is a DB column |
| `SessionParticipant` | Participation history | Belongs to one session and one User; `joinedAt` required, `leftAt` nullable |
| `DiagramAccess` | Permission grant | `UNIQUE(diagramId,userId)`; permission from the allowed set |

### 5.4 Runtime Classes

| Class | Responsibility | Invariant |
|---|---|---|
| `LiveDocumentStore` | Per-`diagramId` registry, load/evict, lock ownership | One owner instance per Diagram; never evict dirty |
| `LiveDocument` | Wraps `Y.Doc`, `serverSeq`, dirty flag, participants | Not a JPA entity; every mutation under the lock |
| `ReplayBuffer` | Recent-transaction ring buffer | `covers(lastSeq)` only when contiguous from lastSeq |
| `MembershipCache` | RAM authz cache | Evict by generation; cursor handler makes no DB query |
| `PerDiagramLock` | Per-Diagram serialization | Other Diagrams run in parallel; release in `finally` |

### 5.5 Infrastructure Contracts

| Contract | Responsibility |
|---|---|
| `DiagramRepository` | Load/save Diagram, `@Version`, `serverSeq`, `lastFlushedSeq` |
| `VersionRepository` | Insert/list/load immutable snapshots |
| `AccessRepository` | Grant, revoke, query effective access |
| `SessionRepository` | ACTIVE session, grace sweep, generated unique columns |
| `ParticipantRepository` | Join/leave audit, participant list |
| `YjsGateway` | Binary WebSocket, broadcast, awareness |
| `MetricRegistry` | Broadcast/flush/lock/gap/reconnect/membership metrics |

## 6. Database Design

The ERD below keeps exactly six domain entities and adds the v1.2 LiveDocument/flush/sequence columns. LiveDocument, locks, ring buffer, membership cache, schedulers and undo stack are not tables.

![DIS database schema](../diagrams/design/database-schema.png)

Figure 13. Six tables, keys and main constraints. [Open image](../diagrams/design/database-schema.png).

**Mandatory constraints and indexes**

| Table | Constraint |
|---|---|
| `Diagram` | `INDEX(ownerId,updatedAt)`; `serverSeq`, `lastFlushedSeq`, `flushedAt`, `objectVersion` |
| `DiagramVersion` | `UNIQUE(diagramId,versionNumber)`; `source ∈ {MANUAL,FINAL_FLUSH,RESTORE}`; nullable `sessionId`; `serverSeq` |
| `DiagramSession` | `INDEX(diagramId,status)`, `INDEX(status,lastActiveAt)`; generated `activeDiagramId = CASE WHEN status='ACTIVE' THEN diagramId ELSE NULL END` + `UNIQUE`; generated `finalFlushSessionId` + `UNIQUE` |
| `SessionParticipant` | `INDEX(sessionId,userId)`, `INDEX(sessionId,leftAt)`, `INDEX(userId,joinedAt)` |
| `DiagramAccess` | `UNIQUE(diagramId,userId)`, `INDEX(userId,diagramId)` |
| `User` | `UNIQUE(email)`; preserve `UNIQUE(shareToken)` if that column exists in the current schema (context §13.7) |

Migrations use Flyway/explicit DDL. Before creating the unique `activeDiagramId` index, the migration must deduplicate existing ACTIVE sessions. Do not rely on `ddl-auto=update` for generated columns or unique indexes. `DiagramVersion.snapshot` keeps its existing format.

## 7. PIM and PSM Grouping

| PIM (analysis, platform-independent) | PSM (design, platform-specific) | Transformation |
|---|---|---|
| Context diagram, boundary classes | Components, packages, deployment | Actor/module → component; external interface → protocol |
| Entity class diagram | Domain classes, MySQL ERD | Entity → table/column/FK/index |
| Control hierarchy | Application/runtime class specifications | Control → service/controller/scheduler |
| Communication diagrams | Integrated communication, components | Object link → dependency/interface |
| Statecharts | Task architecture, scheduler states | Lifecycle → task/queue/guard |
| Activity diagrams | Design sequences | Activity → transaction/handshake/flush |
| Use case model | API components, UI boundaries | UC → coordinator + boundary |

**PIM:** analysis artifacts independent of Spring, Node, MySQL or draw.io: context, entity, control, communication, state and activity.

**PSM:** platform-specific artifacts: React SPA, Spring Boot, Node/Yjs sidecar, MySQL, Flyway, Prometheus, Draw.io/Mermaid. PSM decisions must not contradict the PIM; if they do, the DIS context takes precedence.

## References

- [DIS Master Project Context](../DIS_Master_Project_Context.md)
- [Software Requirements Specification](02-software-requirements.md)
- [Analysis Model](03-analysis-model.md)
- [Project brief](brief/project-brief.md)
- ISO/IEC/IEEE 42010, Software, systems and enterprise — Architecture description.