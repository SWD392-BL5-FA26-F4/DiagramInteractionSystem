# Diagram Interaction & Collaboration System (DICS)

**Software Design & Architecture Project — SWD392**

## Documents

| # | Document | Content |
|---|---|---|
| 00 | [Brief & Traceability](docs/00-brief-traceability.md) | Brief item → section map, use case traceability across documents, ownership |
| 01 | [Business Requirements](docs/01-business-requirements.md) | Stakeholders, objectives, scope, business process (BP-1 to BP-5) |
| 02 | [Software Requirements Specification](docs/02-software-requirements.md) | Actors, use cases (UC-01 to UC-25), business rules (BR-01 to BR-37), interfaces (UI/SW/HW/COM), NFRs (NFR-01 to NFR-10) |
| 03 | [Analysis Model](docs/03-analysis-model.md) | Static model (D2a-01 to D2a-05), dynamic interactions (CD-01 to CD-21 v2), statecharts (STD-01 to STD-05), activity diagrams (ACT-01 to ACT-03) |
| 04 | [Architecture & Detailed Design](docs/04-architecture-design.md) | Architecture viewpoints, design decisions (ADR-01 to ADR-10), evaluation, class specifications, database schema (ERD-01), PIM/PSM classification |
| 05 | [Deployment Guide](docs/05-deployment-guide.md) | Free-tier production deployment on a VM: Docker Compose, Caddy TLS, backups, monitoring, troubleshooting |

The original project context is in [DIS_Master_Project_Context.md](DIS_Master_Project_Context.md).

The detailed implementation plan is in [plan.md](plan.md).

## Project Layout

```
DiagramInteractionSystem/
├── docs/                           # Documents 00–04
│   ├── 00-brief-traceability.md
│   ├── 01-business-requirements.md
│   ├── 02-software-requirements.md
│   ├── 03-analysis-model.md
│   └── 04-architecture-design.md
│
├── diagrams/                       # UML & design diagrams
│   ├── 00_SystemWide_CrossCutting/ # Context, entity model, architecture
│   ├── requirements/               # Use case, business process (BPMN)
│   ├── analysis/                   # Analysis-level diagrams
│   │   ├── classes/                # D2a-01 (context), D2a-02 (boundary), D2a-03 (entity), D2a-04 (control tree)
│   │   ├── communication/          # CD-01 to CD-21 (v1 and v2)
│   │   ├── sequence/               # SEQ-01 to SEQ-20 (companions to CDs)
│   │   ├── state/                  # STD-01 to STD-05
│   │   └── activity/               # ACT-01 to ACT-03
│   └── design/                     # Design-level artifacts
│       ├── architecture/           # ARCH-01 (preliminary), VP1-VP4 (viewpoints)
│       ├── classes/                # DCD-01 (design class diagram)
│       ├── database/               # ERD-01 (physical schema with v1.2 columns)
│       ├── deployment/             # VP3-DEP (deployment viewpoint)
│       └── evaluation/             # EVAL-01 (design evaluation matrix)
│
├── backend/                        # Spring Boot application
│   ├── src/main/java/com/dics/
│   │   ├── entity/                 # Six core entities: User, Diagram, DiagramVersion, DiagramSession, SessionParticipant, DiagramAccess
│   │   ├── repository/
│   │   ├── service/                # Business logic layer
│   │   ├── controller/             # REST endpoints
│   │   ├── websocket/              # STOMP controllers
│   │   ├── config/                 # Security, WebSocket config
│   │   └── dto/
│   └── src/main/resources/
│       ├── application.yml
│       └── db/migration/           # Flyway migrations
│
├── collab-sidecar/                 # Node.js Yjs collaboration sidecar
│   ├── server.js                   # Hocuspocus/y-websocket server
│   └── package.json
│
├── frontend/                       # React application
│   ├── src/
│   │   ├── components/
│   │   ├── pages/
│   │   ├── services/
│   │   └── store/
│   └── package.json
│
├── templates/                      # Project report templates
├── .github/workflows/              # CI: runs unit and consistency tests
├── docker-compose.yml              # Orchestrates Spring Boot, MySQL, Node.js sidecar, React
├── DIS_Master_Project_Context.md  # v1.2 System context (source of truth)
├── plan.md                         # COMET/UML implementation plan (Items 1–13)
└── README.md                       # This file
```

## Diagrams

Each draw.io file has a PNG preview beside it; multi-page files get one PNG per page, named `-p1`, `-p2`, and so on.

Diagram naming convention: `DICS-{Phase}-{Type}-{Number}.drawio`

- **Phase:** A (Requirements), B (Analysis), C (Design)
- **Type:** UC (Use Case), BP (Business Process), CD (Communication), SEQ (Sequence), STD (State), ACT (Activity), DCD (Design Class), ERD (Entity-Relationship), ARCH (Architecture), VP (Viewpoint)
- **Number:** Sequential identifier

### Key Diagrams

**Phase A — Requirements Modeling:**
- `DICS-A-UC-01`: Use Case Diagram (4 actors with generalization, 25 use cases)
- `DICS-A-BP-01` to `DICS-A-BP-05`: Business Process models (BPMN)

**Phase B — Analysis Modeling:**
- `DICS-B-D2a-01`: Context Diagram (5 subsystems, external systems)
- `DICS-B-D2a-02`: Boundary Class Diagram (13 boundary classes)
- `DICS-B-D2a-03`: Entity Class Diagram (6 core entities, Diagram-centric)
- `DICS-B-D2a-04`: Control Classes Hierarchy Tree (~14 control classes)
- `DICS-B-CD-01` to `DICS-B-CD-21`: Communication Diagrams v2 (with state guards)
- `DICS-B-SEQ-01` to `DICS-B-SEQ-20`: Sequence Diagrams (time-ordered companions)
- `DICS-B-STD-01` to `DICS-B-STD-05`: State Diagrams (session lifecycle, synchronization, autosave, version)
- `DICS-B-ACT-01` to `DICS-B-ACT-03`: Activity Diagrams (creation, joining, collaborative editing)

**Phase C — Design Modeling:**
- `DICS-C-ARCH-01`: Preliminary Architecture (Spring Boot + Node.js Yjs sidecar + React)
- `DICS-C-DCD-01`: Design Class Diagram (6 entities + runtime classes from §13.4)
- `DICS-C-ERD-01`: Physical ERD (v1.2 columns: serverSeq, tempSnapshot, activeDiagramId UNIQUE, etc.)
- `DICS-C-VP1-LOG`: Logical Viewpoint (class structure, service boundaries)
- `DICS-C-VP2-PROC`: Process/Concurrency Viewpoint (per-diagram lock, serverSeq, ring-buffer, broadcast)
- `DICS-C-VP3-DEP`: Deployment Viewpoint (client ↔ sidecar WebSocket, client ↔ Spring STOMP/REST, sidecar ↔ Spring callback)
- `DICS-C-VP4-DATA`: Data/Persistence Viewpoint (ERD + flush mechanisms)
- `DICS-C-EVAL-01`: Design Evaluation Matrix (Q1–Q6 quality attributes, walkthrough findings)
- `DICS-C-V2-01`: Improved Design v2 (post-evaluation)
- `DICS-C-PIMPSM-01`: PIM/PSM Classification Register

## Tools & Build

All development tools require **Node.js 18+** and **Java 17+**.

### Prerequisites

**For diagrams:**
- draw.io Desktop is required for PNG export automation
- Set `DRAWIO_EXE` environment variable if draw.io is not at the default location:
  - Windows: `%LOCALAPPDATA%\Programs\draw.io\draw.io.exe`
  - macOS: `/Applications/draw.io.app/Contents/MacOS/draw.io`
  - Linux: `/opt/drawio/drawio` or `/usr/bin/drawio`

**For backend:**
- Java 17+ (OpenJDK or Oracle JDK)
- Maven 3.8+
- MySQL 8.0+ (or use Docker Compose)

**For frontend & sidecar:**
- Node.js 18+ and npm 9+

### Quick Start

**1. Start all services with Docker Compose:**

```bash
docker-compose up -d
```

This starts:
- MySQL database (port 3306)
- Spring Boot backend (port 8080)
- Node.js Yjs collaboration sidecar (port 1234)
- React frontend (port 3000)

**2. Access the application:**

- Frontend: http://localhost:3000
- Backend API: http://localhost:8080/api
- Yjs WebSocket: ws://localhost:1234

**3. Run backend tests:**

```bash
cd backend
mvn test
```

**4. Run frontend development server:**

```bash
cd frontend
npm install
npm start
```

### Database Migrations

The project uses **Flyway** for database schema versioning.

Migrations are in `backend/src/main/resources/db/migration/`.

Key migrations include:
- `V1__Initial_schema.sql`: Six core entities
- `V2__Add_v12_columns.sql`: v1.2 columns (serverSeq, tempSnapshot, activeDiagramId UNIQUE, etc.)
- `V3__Dedupe_active_sessions.sql`: Deduplicate existing ACTIVE sessions before adding UNIQUE constraint

Run migrations automatically on application startup, or manually:

```bash
cd backend
mvn flyway:migrate
```

## Architecture Overview

**DICS** is a **diagram-centric** modular monolith with five functional modules:

1. **Diagram Editing (M1):** Create, edit canvas, shapes, connectors, properties, zoom, undo/redo
2. **Diagram Storage (M2):** Save, load, search, delete; LiveDocument on RAM + dirty flush (250–1000ms) + temp snapshot (5s) + final flush (after 2-minute grace)
3. **Sharing & Access Control (M3):** Share, invite, grant/revoke permissions (Owner → Editor → Viewer → User hierarchy)
4. **Real-time Collaboration (M4):** Join/leave session, presence, cursor, synchronization (Yjs merge per field + serverSeq for total order), reconnect handshake (REPLAY/RESYNC)
5. **Version Management (M5):** Manual/policy/restore snapshots (source ∈ {MANUAL, FINAL_FLUSH, RESTORE}); temp snapshot ≠ version; restore creates new version

### Technology Stack (v1.2)

- **Backend:** Spring Boot 3.2, Spring Data JPA, Spring Security, STOMP WebSocket, MySQL 8, Flyway
- **Collaboration Sidecar:** Node.js, Hocuspocus (Yjs), y-websocket, Yjs Awareness
- **Frontend:** React 18, TypeScript, Yjs client, STOMP client, draw.io-inspired canvas
- **Database:** MySQL 8.0 with generated columns (`activeDiagramId` UNIQUE for single-ACTIVE enforcement)
- **Deployment:** Docker Compose (v1 single-instance), ready for scale-out after §12.6 gate

### Key Design Decisions (v1.2)

**LiveDocument on RAM (§9.1, §12.1):** Yjs runs in a **Node.js collaboration sidecar** co-deployed with Spring Boot. The sidecar holds `Y.Doc` (one per active diagram) on RAM, applies/merges concurrent updates, and broadcasts. Spring Boot handles authentication, authorization (Owner → Editor → Viewer → User), REST, the six domain entities, and orchestrates flush/snapshot/final-flush via internal persist callbacks with `serverSeq` + serialized state. The sidecar does not decide permissions: every transaction must pass an authz callback to Spring (membership cache §9.6) before acceptance.

**Per-diagram lock + serverSeq (§9.2, §12.2):** Each `diagramId` has a per-diagram lock (on the instance owning the LiveDocument). Inside the lock, one Yjs transaction from a client goes in strict order: (1) authz via Spring callback, (2) apply to `Y.Doc`, (3) assign `serverSeq` — **one accepted transaction = one `serverSeq`** (not assigned for awareness/ephemeral), (4) write transaction to RAM replay ring-buffer, (5) **broadcast with `{serverSeq, clientId}` before releasing lock**. The next op only gets seq/broadcast after step 5, so broadcast order always equals `serverSeq` order.

**Three-layer flush, one writer (§8.2, §12.3):** `FlushScheduler` is the **single writer** for persisted state. Three timers, one executor:
- **Layer A — Dirty flush debounce 250–1000ms:** Serialize entire RAM state and write `Diagram.content` with `@Version objectVersion` + bounded retry; on success, advance `Diagram.lastFlushedSeq/flushedAt` and `DiagramSession.flushedSeq`. Does not create `DiagramVersion` (BR-17).
- **Layer B — Temp snapshot 5 seconds (DB column):** Write serialized RAM state to `DiagramSession.tempSnapshot` + `lastSnapshotSeq/lastSnapshotAt`. Not a `DiagramVersion` (no `versionNumber`, not in history, not restorable, overwritten).
- **Layer C — Final flush (after 2-minute grace):** When last participant leaves, session remains `ACTIVE` for 2 minutes; rejoin cancels shutdown. After grace expires with 0 participants: run dirty flush, create at most one `DiagramVersion(source=FINAL_FLUSH)` if content changed (§7.8), delete temp snapshot, set `ENDED`, then evict LiveDocument.

**Grace period (§7.9, §12.4):** Participant count → 0 does not immediately end session. Session remains `ACTIVE` for 2 minutes from `lastActiveAt`; LiveDocument stays on RAM. Rejoin within grace reuses the same session and LiveDocument (no new row, no version, no final flush). `ENDED` only after grace expires, or Owner forces end-session, or Diagram is deleted.

**Reconnect handshake (§9.4):** Client sends `JOIN {clientId, lastSeq}`. Server replies `REPLAY {transactions with serverSeq > lastSeq, ascending}` if still in ring-buffer and LiveDocument not evicted; otherwise `RESYNC_FULL_STATE {snapshot, serverSeq}`. Client maintains ordered buffer: only apply when `seq == lastAppliedSeq + 1`; gap → `REQUEST_REPLAY {lastSeq}` after timeout.

**Ephemeral channel (§9.6):** Cursor/drag/presence use **Yjs Awareness** (lossy, latest-wins, 30–60 messages/s/user coalesced). No `serverSeq`, no DB, no ring-buffer/replay, no flush/snapshot/version. Server drops/coalesces ephemeral first under load. Only the mouse-up transaction (set `{x, y}`) is durable and gets `serverSeq`. Remote cursor renders outside React state/SVG in a DOM overlay via `requestAnimationFrame` to avoid canvas re-render on every cursor move (NFR-01, BR-36).

**Undo/redo (§9.7):** Client-owned inverse transaction. Each local transaction stores an inverse field-set (MOVE → set old `{x, y}`; PATCH → set old fields; CREATE → delete key; DELETE → restore `Y.Map`). Undo sends the inverse as a new transaction via §9.2 (authz, new seq, broadcast). No snapshot array, no reverting others' ops, stack cleared on leave.

**Scale-out gate (§12.6):** v1 is **single-instance**. Running multiple instances is **forbidden** until all four conditions are met: (1) broker relay (Redis/RabbitMQ) for STOMP + transaction relay/ordering, (2) shared/leased `serverSeq`, (3) LiveDocument ownership (sticky routing or lease registry), (4) membership/evict shared via broker. Metrics §11.2 provide evidence to open gate.

## Testing & Verification

### Unit Tests

```bash
# Backend
cd backend
mvn test

# Frontend
cd frontend
npm test

# Sidecar
cd collab-sidecar
npm test
```

### Load Test (§11.3)

**100 WebSocket clients concurrently:** Mix of multiple diagrams with few participants + at least one diagram with many editors editing the same objects; traffic mix of real transactions (create/move/patch/delete via Yjs), continuous cursor, drag streaming, and at least one reconnect; clients use real ordered-buffer/gap logic.

Environment (instance, network, object count) recorded with report.

| Metric | Verification | Pass Criteria |
|---|---|---|
| <500ms (NFR-02) | E2E send → apply to other clients | p95 < 500ms, publish p50/p95/p99 |
| Debounce 250–1000ms | Metric flush lag §11.2 | p95 lag ≤ ~1s when flush healthy |
| 5s temp snapshot | Fault test crash-before-flush §11.4.2 | Measured loss ≤ limit §7.7 (≤ ~1s normally, ≤ 5s if debounce errors) |
| 2-minute grace | Fault test §11.4.4 | Rejoin @ 1 min reuses session, no version; after 2 min at most one FINAL_FLUSH + ENDED, sweeper re-run no duplicate |
| 100 WS clients | This load test | 0 unrecovered gaps, 0 lost transactions (checksum/object-set convergence), cursor DB-query = 0, ephemeral drop counted separately |

Run load test:

```bash
cd backend
mvn test -Dtest=LoadTest
```

### Fault & Correctness Tests (§11.4)

1. **Kill/reconnect:** Replay in correct order or resync, no silent gap skip
2. **Crash-before-flush:** Kill server immediately after broadcast before flush/snapshot → restart from DB, assert measured loss within limit §7.7, do not assume zero
3. **Concurrent same-object:** Field merge converges, drag rebase/cancel clean, undo inverse does not revert others' ops
4. **Grace 2 minutes:** As table §11.3
5. **Whole-document writer with old `@Version`:** Rejected/retry, does not overwrite already-broadcast state
6. **Cursor/ephemeral:** No DB query, no React rerender/SVG render (profiler), overlay smooth via rAF; after permission revoked, ephemeral blocked by evict not TTL

## Documentation Consistency

**Traceability (Document 00):**
- BR-01 to BR-37 → FR (by module) → BP-1 to BP-5 → UC-01 to UC-25 → UI-01 to UI-08, SW-01 to SW-04, COM-01 to COM-04 → CD-01 to CD-21 → STD-01 to STD-05 → DCD-01 → ERD-01
- Every BR must trace to ≥1 UC; every UC must trace to ≥1 CD; every CD must reference state impact (STD) or explicitly state "no state change"
- No orphan requirements

**Naming Consistency:**
- Technical identifiers: English (`Diagram`, `UC-12`, `AccessService`)
- Explanations, annotations, reports: Vietnamese (unless otherwise requested)
- Canonical control names from D2a-04 (§6.3 of plan.md): `AccessService`, `CollaborationService`, `SynchronizationService`, `VersionService`, `AutoSaveService` (Phase B canonical; design runtime mapping in §8.2 of plan.md)

**Forbidden Terms:**
- `Classroom`, `Course`, `Teacher`, `Student`, `Assignment`, `Submission`, `Grading`, `Attendance`
- Any module or entity not justified under §14.20 of Master Context

**Version Terminology (Mandatory Phrasing):**
- "Dirty flush and temp snapshot do not create `DiagramVersion`"
- "FINAL_FLUSH creates at most one version per session when grace expires and content changed"
- "Restore always creates a new version" (BR-18)
- "AutoSave ≠ Snapshot" (BR-17)
- "LiveDocument (RAM) ≠ `Diagram.content` (persisted, may lag by flush window)"
- "Temp snapshot ≠ `DiagramVersion`" (§7.7)

## Contributing

**Workflow:**
1. Read [DIS_Master_Project_Context.md](DIS_Master_Project_Context.md) v1.2 (source of truth)
2. Follow [plan.md](plan.md) phase gates (GATE-A, GATE-B1, GATE-B2, GATE-C)
3. Create diagrams in `diagrams/` with naming convention `DICS-{Phase}-{Type}-{Number}`
4. Update corresponding document in `docs/` with traceability
5. Run consistency checks before committing
6. No implementation deviates from the six core entities (§14.19)

**Before Committing:**
- [ ] All BR/UC/CD trace correctly
- [ ] No forbidden terms appear
- [ ] Version terminology follows mandatory phrasing
- [ ] ERD matches v1.2 column set (§5.x, §12.5)
- [ ] Tests pass (unit + load + fault)
- [ ] Flyway migrations are idempotent and include dedupe-before-UNIQUE

## References

- **Master Context:** [DIS_Master_Project_Context.md](DIS_Master_Project_Context.md) v1.2
- **Implementation Plan:** [plan.md](plan.md) — COMET/UML 13 items, 3 phases
- **Project Brief:** [topic.md](topic.md) — SWD392 COMET assignment
- **Deployment Guide:** [DEPLOY.md](DEPLOY.md)

## License

Academic project for SWD392 course — FPT University.

---

**Core Principle:** DICS is a **diagram-centric** collaboration platform. The system manages diagrams and interactions around diagrams, not classrooms, projects, or organizational workflows.

**Central Entity:** `Diagram`

**Six Core Entities (Mandatory, §14.16/19):** `User`, `Diagram`, `DiagramVersion`, `DiagramSession`, `SessionParticipant`, `DiagramAccess`

**Role Hierarchy (Cumulative Inheritance):** Owner → Editor → Viewer → User

**Version Rule (BR-17, BR-18):** AutoSave ≠ Snapshot; Restore creates new version

**v1.2 Milestone:** LiveDocument on RAM (Yjs sidecar) + per-diagram lock + `serverSeq` + three-layer flush (one writer) + 2-minute grace + handshake replay/resync + ephemeral channel + load/fault tests
