# Document 01: Business Requirements

**Project:** Diagram Interaction & Collaboration System (DICS)  
**Version:** 1.2  
**Last Updated:** 2024-12-16

## 1. Introduction

### 1.1 Purpose

This Business Requirements Document (BRD) defines the business objectives, scope, stakeholders, and functional requirements for the Diagram Interaction & Collaboration System (DICS). It serves as the foundation for system analysis, design, and implementation.

### 1.2 Scope

DICS is a **diagram-centric** web-based collaborative platform that enables users to create, edit, store, share, and collaborate on diagrams in real time. The system is NOT a classroom management, project management, or enterprise management platform.

**Central Entity:** `Diagram`

**In Scope:**
- Diagram editing (create, edit, style, undo/redo)
- Diagram storage (save, load, search, delete)
- Sharing & access control (Owner → Editor → Viewer → User hierarchy)
- Real-time collaboration (join/leave, presence, cursor, synchronization)
- Version management (manual/policy snapshots, history, compare, restore)

**Out of Scope (Forbidden §14.13-14.15):**
- Classroom/Course/Teacher/Student modules
- Assignment/Submission/Grading features
- Attendance tracking
- Enterprise notification systems
- Project/organizational workflow management

### 1.3 Document Conventions

- **Technical identifiers:** English (`Diagram`, `UC-12`, `AccessService`)
- **Explanations:** Vietnamese (unless requested otherwise)
- **Labels:** `CONFIRMED` = verified in Master Context; `PROPOSAL` = not finalized; `DECISION` = frozen in plan

### 1.4 References

- [DIS_Master_Project_Context.md](../DIS_Master_Project_Context.md) v1.2 — Source of Truth
- [plan.md](../plan.md) — Implementation Plan
- [topic.md](../topic.md) — SWD392 COMET Assignment

## 2. Business Context

### 2.1 Vision

Provide a lightweight, extensible, and reliable collaborative diagram editor inspired by draw.io, with emphasis on:
- Real-time interaction
- Diagram sharing
- Version management
- Extensible diagram type support

### 2.2 Product Direction

DICS combines five capabilities in one unified application:
1. Diagram editor (similar to draw.io)
2. Online diagram storage platform
3. Diagram-sharing platform
4. Real-time collaborative editing environment
5. Diagram version-control system

### 2.3 Business Objectives

| ID | Objective | Success Criteria |
|---|---|---|
| BO-01 | Enable collaborative diagram creation | ≥2 users editing same diagram simultaneously |
| BO-02 | Preserve diagram history | Version snapshots with restore capability |
| BO-03 | Support multiple diagram types | Extensible registry (initial: 8 types) |
| BO-04 | Ensure real-time responsiveness | <500ms update latency (p95) |
| BO-05 | Provide secure sharing | Role-based access control enforced server-side |

## 3. Stakeholders

### 3.1 Primary Stakeholders

| Stakeholder | Role | Interests | Influence |
|---|---|---|---|
| **End Users** | Diagram creators/collaborators | Easy-to-use editor, reliable sync, version safety | High |
| **Diagram Owners** | Content owners | Access control, sharing, version management | High |
| **System Administrators** | Platform operators | Stability, performance, monitoring | Medium |
| **Development Team** | Builders | Clear requirements, maintainable architecture | High |
| **Academic Reviewers** | SWD392 evaluators | COMET methodology compliance, traceability | High |

### 3.2 User Roles (Business View)

**Base Role:** User (authenticated account holder)

**Diagram-Level Roles (cumulative inheritance):**
- **Owner** (owns diagram) → can delete, share, manage versions/sessions
- **Editor** (can edit) → can modify content, save, undo/redo, create snapshots (if policy allows)
- **Viewer** (read-only) → can view, follow real-time updates, see participants

**Role Hierarchy:** Owner —|> Editor —|> Viewer —|> User

## 4. Business Processes (BP-1 to BP-5)

### 4.1 BP-1: Create–Edit–AutoSave (Individual Editing)

**Diagram:** `diagrams/requirements/DICS-A-BP-01.drawio`

**Trigger:** User wants to create/edit a diagram individually

**Actors:** User (creates) → Owner (becomes owner per BR-01)

**Main Flow:**
1. User selects "Create New Diagram"
2. System presents diagram type selector (8 types from registry, extensible per NFR-08)
3. User chooses type → System creates Diagram with ownerId=creator (BR-01)
4. User edits: add/move/resize/rotate/delete shapes, edit text/properties, connect objects, customize styles, zoom/navigate
5. Changes flow through same Yjs/serverSeq/flush path as collaborative mode (one participant session)
6. **AutoSave (server-side):** Changes apply to LiveDocument on RAM → assigned `serverSeq` → dirty flush debounce 250-1000ms writes to `Diagram.content` with `@Version` check → temp snapshot every 5s writes to `DiagramSession.tempSnapshot` (DB column, NOT `DiagramVersion`)
7. User can undo/redo (inverse transactions, client-owned stack)
8. User saves manually or leaves → grace period → final flush

**Business Rules:** BR-01, BR-02, BR-17, BR-20, BR-23-24, BR-32, BR-37, NFR-08

**Alternative Flows:**
- 2a. Invalid diagram type → System rejects, user re-selects
- 6a. Flush fails → System retries with backoff, keeps dirty on RAM, shows indicator

### 4.2 BP-2: Share & Access Control

**Diagram:** `diagrams/requirements/DICS-A-BP-02.drawio`

**Trigger:** Owner wants to share diagram with others

**Actors:** Owner

**Main Flow:**
1. Owner opens diagram sharing settings
2. Owner chooses: (a) direct invite by email/username, or (b) generate shareable link
3. Owner selects permission level: Viewer or Editor
4. System creates/updates `DiagramAccess` record
5. If link: System generates token with expiry and permission
6. Invited user (must be authenticated) redeems link → System creates `DiagramAccess`
7. User with access can now open diagram (checked server-side, BR-04, BR-19)
8. Owner can change permission level or revoke access
9. If user is currently in session and permission downgraded/revoked → System evicts from RAM membership cache and forces disconnect (BR-33)

**Business Rules:** BR-01, BR-03-04, BR-08-09, BR-15, BR-19, BR-33

**Alternative Flows:**
- 3a. Non-Owner attempts to share → System rejects (BR-19)
- 6a. Link expired/revoked → Redemption fails
- 6b. Anonymous access → System rejects, requires login
- 8a. Revoke while user online → System forces disconnect, preserves `SessionParticipant` history

### 4.3 BP-3: Join–Collaborate–Leave/Reconnect

**Diagram:** `diagrams/requirements/DICS-A-BP-03.drawio`

**Trigger:** User wants to collaborate on a shared diagram

**Actors:** Viewer (minimum), Editor, Owner

**Main Flow:**
1. User with valid access opens diagram
2. System checks permission (once at subscribe, cached in RAM, BR-33)
3. User joins collaboration session:
   - System reuses **exactly one ACTIVE session** per diagram (including 2-minute grace period, BR-20, DEC-06)
   - If no ACTIVE session, creates new DiagramSession
   - Creates `SessionParticipant` record (joinedAt, role snapshot, connectionStatus)
   - Loads LiveDocument from RAM (if exists) or cold-loads from DB (Diagram.content + overlay tempSnapshot if newer)
4. **Handshake:** Client sends `JOIN {clientId, lastSeq}` → Server replies:
   - `REPLAY {transactions with serverSeq > lastSeq}` if still in ring-buffer, OR
   - `RESYNC_FULL_STATE {snapshot, serverSeq}` otherwise
5. User sees presence/cursors of other participants (via Yjs Awareness, ephemeral channel, BR-31, BR-34)
6. Editors make changes → synchronized in real-time (BR-16, BR-21-22)
   - Per-diagram lock: authz → apply Y.Doc → assign serverSeq → ring-buffer → broadcast BEFORE lock release
   - Viewers receive updates but cannot modify (BR-08-09)
7. **Cursor/drag ephemeral:** Stream 30-60/s via Awareness, coalesced by rAF, no DB/seq/flush (BR-31, BR-35-36)
8. User leaves → System records `leftAt`, updates `connectionStatus`
9. **Last participant leaves:** Session stays ACTIVE for 2-minute grace; LiveDocument stays on RAM; rejoin within grace reuses same session (no new row, no version)
10. **Grace expires:** System runs final flush → creates at most one `DiagramVersion(source=FINAL_FLUSH)` if content changed → marks session ENDED → evicts LiveDocument

**Business Rules:** BR-04, BR-12-16, BR-20-22, BR-28-31, BR-33-37

**Alternative Flows:**
- 2a. No access to private diagram → System rejects (BR-04)
- 4a. Race creating second ACTIVE session → Duplicate key error, reuse existing
- 4b. Network disconnect → Client reconnects with backoff, sends JOIN{lastSeq}
- 4c. Gap detected (seq ≠ lastApplied+1) → Client requests REPLAY
- 7a. Viewer attempts to edit → Server rejects op (BR-08-09, BR-19)
- 10a. Owner forces end-session → Immediate force-flush, skip grace

### 4.4 BP-4: Version Snapshot & Restore

**Diagram:** `diagrams/requirements/DICS-A-BP-04.drawio`

**Trigger:** User wants to save/restore diagram version

**Actors:** Editor (snapshot if policy allows), Owner (restore)

**Main Flow:**

**Branch A — Manual Snapshot:**
1. Editor/Owner clicks "Create Snapshot"
2. System checks policy (Editor snapshot allowed by default, Owner can disable)
3. System creates `DiagramVersion(source=MANUAL, versionNumber=N+1, createdBy=user, snapshot=currentContent)`
4. System updates `Diagram.currentVersionId`

**Branch B — Policy Snapshot (System-Triggered):**
1. Timer/milestone condition met
2. System calls `VersionService.createPolicySnapshot()`
3. System creates `DiagramVersion(source=MANUAL, createdBy=lastEditor or Owner)`

**Branch C — Final Flush Snapshot (System-Triggered):**
1. Grace period expires with 0 participants
2. System checks if content changed (serverSeq ≠ start-of-session seq)
3. If changed: System creates **at most one** `DiagramVersion(source=FINAL_FLUSH, sessionId, serverSeq, createdBy=lastEditor)`
4. If unchanged: Skip, no empty version
5. Idempotent via `UNIQUE(finalFlushSessionId)` (sweeper can retry safely)

**Branch D — View History:**
1. Editor/Owner opens version history UI
2. System lists all DiagramVersions (versionNumber, createdBy, createdAt, description, source)
3. User selects two versions → System shows comparison

**Branch E — Restore:**
1. Owner selects version N to restore
2. System verifies restore permission (Editor restore requires Owner to enable flag)
3. System performs 6-step restoration (§8.4):
   a. Retrieve snapshot of version N
   b. Verify permission
   c. **Create NEW version M** with content of N (`source=RESTORE`)
   d. Apply content to current LiveDocument via lock/flush with serverSeq
   e. Update `Diagram.content` and `currentVersionId=M`
   f. Broadcast restored state to active participants
4. Version N, and all versions between N and M, **remain accessible** (BR-11, BR-18)

**Business Rules:** BR-10-11, BR-17-18, BR-32, DEC-07

**Alternative Flows:**
- A2a. Editor snapshot when policy disabled → System rejects
- E2a. Editor restore when Owner hasn't enabled flag → System rejects
- E4a. Restore fails to preserve history → Violation of BR-11, test must catch

### 4.5 BP-5: Discover/Open/Delete (Supporting)

**Diagram:** `diagrams/requirements/DICS-A-BP-05.drawio`

**Trigger:** User wants to find or manage diagrams

**Actors:** User (search/open), Owner (delete)

**Main Flow:**

**Search/List:**
1. User accesses workspace/list
2. System returns diagrams: (a) owned by user, OR (b) granted access via DiagramAccess
3. Each diagram shows role badge (Owner/Editor/Viewer)
4. User can search by name/type within authorized scope (DEC-05: no public-discoverable in v1)

**Open:**
1. User with valid access clicks diagram
2. System checks permission (BR-04, BR-19)
3. System loads diagram (see BP-3 for collaboration flow)

**Delete:**
1. Owner selects diagram to delete
2. System confirms ownership
3. If session ACTIVE: System force-flushes, creates FINAL_FLUSH version if changed, marks ENDED, evicts LiveDocument
4. System deletes Diagram and handles cascade (versions/sessions/access per UC-20 decision)

**Business Rules:** BR-01-04, BR-19, DEC-05

**Alternative Flows:**
- 2a. No diagrams found → Empty list
- 3a. No permission → System rejects
- 3b. Non-Owner attempts delete → System rejects

## 5. Functional Requirements by Module

### 5.1 Module 1: Diagram Editing

**FR-M1-01:** System shall allow authenticated users to create new diagrams  
**FR-M1-02:** System shall support ≥8 diagram types via DiagramTypeRegistry (extensible)  
**FR-M1-03:** System shall allow Editors to add/move/resize/rotate/delete shapes  
**FR-M1-04:** System shall allow Editors to edit text and object properties  
**FR-M1-05:** System shall allow Editors to connect objects with connectors  
**FR-M1-06:** System shall allow Editors to customize colors, borders, fonts, styles  
**FR-M1-07:** System shall provide zoom and canvas navigation  
**FR-M1-08:** System shall support undo/redo via inverse transactions (client-owned stack)  
**FR-M1-09:** System shall minimize changes by field in Yjs transactions (BR-25)  
**FR-M1-10:** System shall support import/export (JSON + image format PROPOSAL)

**Traces to:** UC-04, UC-12, UC-15, UC-16, BR-01, BR-08, BR-25, BR-27, BR-35

### 5.2 Module 2: Diagram Storage

**FR-M2-01:** System shall hold actively edited diagrams as LiveDocument on server RAM (BR-20)  
**FR-M2-02:** System shall flush changes to DB asynchronously via single writer FlushScheduler  
**FR-M2-03:** System shall perform dirty flush debounce 250-1000ms to `Diagram.content` with `@Version` check  
**FR-M2-04:** System shall create temp snapshot every 5s to `DiagramSession.tempSnapshot` (DB column, not DiagramVersion)  
**FR-M2-05:** System shall perform final flush after 2-minute grace, creating at most one FINAL_FLUSH version if content changed  
**FR-M2-06:** System shall allow Users to view diagrams they own or have access to  
**FR-M2-07:** System shall allow Users to search diagrams within authorized scope  
**FR-M2-08:** System shall allow Owners to delete diagrams (with cascade handling)  
**FR-M2-09:** System shall preserve diagram data in structured JSON format

**Traces to:** UC-02, UC-03, UC-05, UC-14, UC-20, BR-02, BR-17, BR-20, BR-23-24, BR-32, BR-37

### 5.3 Module 3: Sharing & Access Control

**FR-M3-01:** System shall support four-level role hierarchy: Owner → Editor → Viewer → User (cumulative inheritance)  
**FR-M3-02:** System shall allow Owners to share diagrams with other users  
**FR-M3-03:** System shall allow Owners to generate shareable links with permission level and expiry  
**FR-M3-04:** System shall allow Owners to invite users directly  
**FR-M3-05:** System shall require authentication for link redemption (no anonymous access)  
**FR-M3-06:** System shall allow Owners to change or revoke access permissions  
**FR-M3-07:** System shall evict membership cache and force disconnect when permission downgraded/revoked  
**FR-M3-08:** System shall enforce all permissions server-side at every operation (BR-19)

**Traces to:** UC-18, UC-19, UC-21, BR-03-09, BR-19, BR-33, DEC-04

### 5.4 Module 4: Real-time Collaboration

**FR-M4-01:** System shall allow authorized users to join collaboration sessions  
**FR-M4-02:** System shall maintain exactly one ACTIVE session per diagram (including 2-minute grace)  
**FR-M4-03:** System shall create SessionParticipant records with joinedAt, role snapshot, connectionStatus  
**FR-M4-04:** System shall perform handshake: JOIN{lastSeq} → REPLAY or RESYNC_FULL_STATE  
**FR-M4-05:** System shall display currently connected participants via Yjs Awareness  
**FR-M4-06:** System shall show remote participant cursors on ephemeral channel (no DB, no seq)  
**FR-M4-07:** System shall synchronize editing operations via per-diagram lock → authz → apply → assign serverSeq → broadcast in lock  
**FR-M4-08:** System shall merge concurrent changes by field via Yjs CRDT  
**FR-M4-09:** System shall rebase drag operations on remote updates; cancel drag if object deleted remotely  
**FR-M4-10:** System shall allow users to leave sessions without revoking access (BR-15)  
**FR-M4-11:** System shall keep session ACTIVE for 2 minutes after last participant leaves (grace period)  
**FR-M4-12:** System shall allow rejoin during grace without creating new session/version  
**FR-M4-13:** System shall end session and evict LiveDocument only after grace expires with 0 participants

**Traces to:** UC-07, UC-08, UC-09, UC-10, UC-11, UC-13, BR-12-16, BR-20-22, BR-26, BR-28-31, BR-33-36

### 5.5 Module 5: Version Management

**FR-M5-01:** System shall create version snapshots via manual action, policy trigger, or final flush  
**FR-M5-02:** System shall distinguish temp snapshot (5s DB column) from DiagramVersion (immutable history)  
**FR-M5-03:** System shall never create DiagramVersion from dirty flush or temp snapshot (except FINAL_FLUSH)  
**FR-M5-04:** System shall assign source ∈ {MANUAL, FINAL_FLUSH, RESTORE} to every DiagramVersion  
**FR-M5-05:** System shall allow Editors to view version history and details  
**FR-M5-06:** System shall allow Editors to compare two versions  
**FR-M5-07:** System shall allow Owners to restore previous versions  
**FR-M5-08:** System shall create NEW version when restoring (never overwrite, BR-11, BR-18)  
**FR-M5-09:** System shall preserve all historical versions after restoration

**Traces to:** UC-17, UC-23, UC-24, UC-25, BR-10-11, BR-17-18, BR-32, DEC-07

## 6. Business Rules Summary

See [00-brief-traceability.md](00-brief-traceability.md) for complete BR-01 to BR-37 list with traces.

**Key Business Rules:**
- **BR-01:** Every Diagram must have exactly one Owner
- **BR-17:** Auto Save ≠ Version Snapshot (separate mechanisms)
- **BR-18:** Restoration creates a new historical version
- **BR-20:** LiveDocument on RAM; DB via FlushScheduler only
- **BR-32:** Dirty flush/temp snapshot never creates DiagramVersion except FINAL_FLUSH

## 7. Assumptions & Decisions

### 7.1 Frozen Decisions (DEC-01 to DEC-10)

| ID | Issue | Decision |
|---|---|---|
| DEC-01 | Who can open diagrams? | UC-05 actor = User (lowest); UC-06 Viewer specializes read-only semantics |
| DEC-02 | Can Editor view version history? | UC-23/24 actor = Editor (read-only view); restore = Owner only (DEC-03) |
| DEC-03 | Editor snapshot/restore permissions | Snapshot: Editor allowed by default (Owner can disable); Restore: Owner only by default (Owner can enable for Editors) |
| DEC-04 | Shareable link semantics | Link encodes diagramId + token with permission level; redemption requires login, creates DiagramAccess |
| DEC-05 | Public/discoverable access | Phase B (policy-only): No public access in v1; search/list = owned + granted only |
| DEC-06 | Concurrent sessions | Exactly one ACTIVE session per diagram (including 2-minute grace); rejoin during grace reuses same session |
| DEC-07 | Snapshot triggers | 4 paths: (i) manual UC-17, (ii) policy timer/milestone, (iii) restore UC-25, (iv) FINAL_FLUSH after grace if content changed |
| DEC-08 | Auth & import/export | v1 minimal: email+password login (PROPOSAL); Import = JSON; Export = JSON + PNG (PROPOSAL) |
| DEC-09 | Revoke during session | Owner revoke/downgrade → evict membership cache + force disconnect participant |
| DEC-10 | Entity diagram FK display | Conceptual diagram: no FK in boxes except ownerId/currentVersionId (italic/dashed with footnote); full FK list in inventory/ERD |

### 7.2 Open Issues (Phase A)

| Issue | Status | Owner | Decision Target |
|---|---|---|---|
| Browser compatibility matrix | PROPOSAL | QA Lead | Phase C (ADR) |
| Load test numeric thresholds beyond NFR-02 <500ms | PROPOSAL | Architect | Phase C (measured in Item 10) |
| Timer/milestone policy specifics for snapshot | PROPOSAL | Product Owner | Phase C (configuration) |

### 7.3 Terminology Clarification

**Mandatory phrasing (must appear verbatim in all documents):**
- "Dirty flush and temp snapshot do not create `DiagramVersion`"
- "FINAL_FLUSH creates at most one version per session when grace expires and content changed"
- "Restore always creates a new version" (BR-18)
- "AutoSave ≠ Snapshot" (BR-17)
- "LiveDocument (RAM) ≠ `Diagram.content` (persisted, may lag by flush window)"
- "Temp snapshot ≠ `DiagramVersion`"

## 8. Success Criteria

| Criterion | Measure | Target |
|---|---|---|
| Collaboration support | Concurrent editors per diagram | ≥2 (verified in load test) |
| Real-time latency | p95 end-to-end update time | <500ms (NFR-02) |
| Load capacity | Concurrent WebSocket clients | 100 clients (§11.3) |
| Version safety | Historical versions after restore | 100% preserved (BR-11, BR-18) |
| Permission enforcement | Server-side checks | 100% coverage (BR-19) |
| Data loss on crash | Measured loss window | ≤ flush window (§7.7: typically ≤1s, ≤5s if flush errors) |

## 9. Glossary

| Term | Definition |
|---|---|
| **LiveDocument** | Diagram content actively edited on server RAM (Y.Doc in Yjs sidecar); NOT a database entity |
| **Dirty flush** | Debounce 250-1000ms write of serialized RAM state to `Diagram.content` with `@Version` check |
| **Temp snapshot** | 5-second DB write to `DiagramSession.tempSnapshot`; NOT a DiagramVersion; overwritten; crash recovery only |
| **Final flush** | Flush after 2-minute grace; creates at most one FINAL_FLUSH version if content changed |
| **serverSeq** | Monotonic sequence number per diagram; one per accepted Yjs transaction; persisted in `Diagram.serverSeq` |
| **Ephemeral channel** | Cursor/drag/presence via Yjs Awareness; no seq, no DB, no flush, lossy latest-wins |
| **Grace period** | 2 minutes after last participant leaves; session stays ACTIVE, LiveDocument stays on RAM, rejoin reuses session |
| **FlushScheduler** | Single writer for all persisted state; coordinates dirty flush, temp snapshot, final flush |
| **Ring buffer** | RAM buffer of recent transactions for REPLAY; sized by op count or time (e.g., 1000 ops or 10 min) |

## 10. Appendices

### 10.1 Role-Permission Matrix

| Use Case | User | Viewer | Editor | Owner |
|---|---|---|---|---|
| UC-01: Manage Account | ✓ | ✓ | ✓ | ✓ |
| UC-02: View Accessible List | ✓ | ✓ | ✓ | ✓ |
| UC-03: Search Diagrams | ✓ | ✓ | ✓ | ✓ |
| UC-04: Create Diagram | ✓ | ✓ | ✓ | ✓ |
| UC-05: Open Diagram | ✓ | ✓ | ✓ | ✓ |
| UC-06: View Read-Only | — | ✓ | ✓ | ✓ |
| UC-07: Follow Real-Time Updates | — | ✓ | ✓ | ✓ |
| UC-08: View Participants/Cursors | — | ✓ | ✓ | ✓ |
| UC-09: Join Session | — | ✓ | ✓ | ✓ |
| UC-10: Leave Session | — | ✓ | ✓ | ✓ |
| UC-11: Reconnect & Resync | — | ✓ | ✓ | ✓ |
| UC-12: Edit Content | — | — | ✓ | ✓ |
| UC-13: Collaborative Editing | — | — | ✓ | ✓ |
| UC-14: Save Changes | — | — | ✓ | ✓ |
| UC-15: Import | — | — | ✓ | ✓ |
| UC-16: Export | — | — | ✓ | ✓ |
| UC-17: Create Snapshot | — | — | ✓* | ✓ |
| UC-18: Share/Invite/Grant | — | — | — | ✓ |
| UC-19: Change/Revoke Access | — | — | — | ✓ |
| UC-20: Delete Diagram | — | — | — | ✓ |
| UC-21: Manage Settings | — | — | — | ✓ |
| UC-22: Manage Sessions | — | — | — | ✓ |
| UC-23: View Version History | — | — | ✓ | ✓ |
| UC-24: Compare Versions | — | — | ✓ | ✓ |
| UC-25: Restore Version | — | — | ✓** | ✓ |

\* Editor snapshot: if policy allows (default: allowed, Owner can disable)  
\*\* Editor restore: if Owner enables flag (default: Owner only)

### 10.2 Diagram Types (Initial Registry)

1. UML Use Case Diagram
2. UML Class Diagram
3. UML Activity Diagram
4. UML Sequence Diagram
5. Entity Relationship Diagram (ERD)
6. Flowchart
7. Mind Map
8. Network Diagram

**Extensibility:** New types added via DiagramTypeRegistry configuration without editor redesign (NFR-08)

## 11. Approval

| Role | Name | Signature | Date |
|---|---|---|---|
| Business Analyst | TBD | | |
| Project Manager | TBD | | |
| Stakeholder Representative | TBD | | |

---

**Next Document:** [02-software-requirements.md](02-software-requirements.md) — Use Cases UC-01 to UC-25
