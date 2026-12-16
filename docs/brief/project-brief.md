# Project Brief: Diagram Interaction System (DIS)

**Document type:** Project brief / COMET input  
**System:** Diagram Interaction & Collaboration System (DICS/DIS)  
**Source version:** DIS Master Project Context v1.2  
**Language:** English; class, entity and API names remain in English.

## 1. Background

DIS is a web-based platform for real-time diagram editing and collaboration, with **Diagram** as its central entity. Users can create, open, edit, save, share and co-edit a diagram. The system is not a classroom, project or organization management platform; every module must serve the Diagram lifecycle and the interactions around a Diagram.

The product targets a draw.io-like experience while emphasizing real-time collaboration, per-Diagram authorization and version management. The architecture must support an extensible set of diagram types rather than hard-coding a fixed list.

## 2. Objectives

| ID | Objective | Acceptance criterion |
|---|---|---|
| PB-01 | Manage the Diagram lifecycle | Create, open, edit, save, delete and search Diagrams according to permission |
| PB-02 | Support real-time collaboration | Multiple participants edit one Diagram; broadcast below 500 ms on a stable network |
| PB-03 | Enforce consistent authorization | Owner → Editor → Viewer → User hierarchy; authorization is checked on the server |
| PB-04 | Preserve version integrity | Auto Save is distinct from Version Snapshot; restore never deletes history |
| PB-05 | Extend diagram types | Diagram Type Registry allows new types without changing the editor core |
| PB-06 | Prevent data loss | LiveDocument in RAM, versioned flush, bounded retry and DB-backed temp snapshots |
| PB-07 | Recover connections | `serverSeq`, ordered buffer, `JOIN{lastSeq}`, REPLAY or RESYNC_FULL_STATE |

## 3. Scope

**In scope**

- Diagram Editing: canvas, shapes, connectors, text/style, zoom, undo/redo, import/export.
- Diagram Storage: list, search, structured content, LiveDocument, flush and snapshots.
- Diagram Sharing & Access Control: sharing, granting/revoking permissions and access links.
- Real-time Collaboration: join/leave, presence, cursor, ephemeral drag, reconnect and Yjs synchronization.
- Version Management: history, snapshot creation, details, comparison and restore.
- Six domain entities: `User`, `Diagram`, `DiagramVersion`, `DiagramSession`, `SessionParticipant`, `DiagramAccess`.

**Out of scope**

- Classroom, course, assignment, attendance or grading management.
- Teacher/Student actors or organization-management modules.
- Payments, calendars, enterprise administration or management notifications.
- Durable op-log or per-object tables in v1.2; adding them requires a seventh-entity proposal and approval.

## 4. Actors and role inheritance

Hierarchy: **Owner → Editor → Viewer → User** (the generalization arrow points toward the more general role). `User` is the system-level base role; `Viewer`, `Editor` and `Owner` are per-Diagram contextual roles.

| Actor | Main permissions |
|---|---|
| User | Access the application, view/search permitted Diagrams, create a Diagram |
| Viewer | Inherits User; view a Diagram, follow updates and presence |
| Editor | Inherits Viewer; edit content, collaborate, undo/redo |
| Owner | Inherits Editor; share, grant access, delete, manage versions and sessions |

Each Diagram has exactly one Owner. One User may be the Owner of one Diagram, an Editor of another and a Viewer of a third.

## 5. Architectural constraints

- v1 Modular Monolith: Spring Boot + React + MySQL, plus a Node.js collaboration sidecar running Yjs.
- Client ↔ sidecar: WebSocket binary (Yjs sync + Awareness).
- Client ↔ Spring: REST and STOMP for presence/flush notifications.
- A single `FlushScheduler` is the only writer of `Diagram.content` and `DiagramSession.tempSnapshot`.
- A per-diagram lock protects the order authz → apply Y.Doc → assign `serverSeq` → ring buffer → broadcast before release.
- `Diagram.objectVersion` (`@Version`) protects database writes; `Diagram.serverSeq` is the only sequence authority.
- A two-minute grace period precedes final flush and session end; at most one `DiagramVersion(source=FINAL_FLUSH)` is created.
- One ACTIVE session per Diagram is enforced by a generated column plus a UNIQUE index.

## 6. Deliverables

1. Business Requirements Document.
2. Software Requirements Specification with 16 use cases.
3. COMET Analysis Model: context, boundary/entity/control classes, sequence and communication diagrams per UC, statecharts and activity diagrams.
4. Architecture and Detailed Design: integrated communication, preliminary/improved architecture, task architecture, component/package/class design, design sequences, deployment and ERD.
5. Mermaid sources (`.mmd`), editable Draw.io files (`.drawio`) and exported images (`.png`).

## 7. Success criteria

- Every use case is traceable from brief → business requirement → SRS → analysis → design.
- No contradiction exists around the six domain entities, actor hierarchy or write permissions.
- The realtime path never writes directly to the database; reconnect never skips a gap; restore always creates a new version.
- Documents and diagrams use one vocabulary: `LiveDocument`, `serverSeq`, `temp snapshot`, `dirty flush`, `final flush`, `ephemeral channel`.