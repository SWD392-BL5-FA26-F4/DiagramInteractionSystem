# Diagram Interaction System: Software Requirements Specification

## 1. Introduction

### 1.1 Purpose and scope

This document specifies the software requirements for the Diagram Interaction System (DIS), a web application that lets multiple users create, edit, share and collaborate on diagrams in real time. The SRS transforms the business objectives in [Business Requirements](01-business-requirements.md) into 16 use cases, business rules, external interfaces and verifiable non-functional requirements.

The scope covers five modules: Diagram Editing, Diagram Storage, Diagram Sharing & Access Control, Real-time Collaboration and Version Management. The system is designed around six domain entities: `User`, `Diagram`, `DiagramVersion`, `DiagramSession`, `SessionParticipant` and `DiagramAccess`.

### 1.2 Definitions and acronyms

| Term | Definition |
|---|---|
| Active session | A `DiagramSession` in ACTIVE status; at most one ACTIVE session exists per Diagram |
| Awareness / ephemeral channel | Temporary presence, cursor, ghost and drag traffic; no database, `serverSeq` or replay |
| Boundary class | Interface class between an actor and the system, e.g. `WorkspaceUI`, `CanvasUI` |
| Control class | Class that coordinates behavior, e.g. `SynchronizationController`, `FlushScheduler` |
| Entity class | Durable domain class, e.g. `Diagram`, `DiagramVersion` |
| LiveDocument | RAM wrapper around `Y.Doc`, holding `serverSeq`, dirty flag and participant set; not a JPA entity |
| `serverSeq` | Monotonic per-Diagram sequence assigned to each accepted Yjs transaction |
| Dirty flush | Serialized whole-content write of LiveDocument to `Diagram.content`, debounced 250–1000 ms |
| Temp snapshot | Five-second recovery snapshot stored in `DiagramSession.tempSnapshot`; not a `DiagramVersion` |
| Final flush | Final flush after the two-minute grace period; may create at most one `DiagramVersion(source=FINAL_FLUSH)` |
| Grace period | Two-minute interval after the last participant leaves, before the session is closed |
| CRDT | Conflict-free Replicated Data Type; DIS uses Yjs |
| STOMP | Messaging protocol for presence/flush notifications between client and Spring |
| `@Version` | JPA optimistic lock on `Diagram.objectVersion`, distinct from `DiagramVersion.versionNumber` |
| PIM / PSM | Platform-Independent Model / Platform-Specific Model |

## 2. Overall description

### 2.1 Product perspective

DIS is a standalone web system consisting of a React SPA, a Spring Boot API, a Node.js collaboration sidecar and MySQL. The client opens a Diagram through REST, receives real-time updates over a binary WebSocket to the sidecar, and receives presence/flush notifications over STOMP from Spring. The sidecar keeps the Y.Doc/LiveDocument in RAM and calls the Spring authz callback before applying a transaction.

The v1 architecture is a modular monolith plus sidecar running on one instance. Scale-out is gated on shared sequencing, broker relay, LiveDocument ownership and shared membership/eviction. A durable op-log and per-object table are outside v1.2.

### 2.2 User classes and permissions

Actor hierarchy: **Owner → Editor → Viewer → User**. The generalization arrow points from the specialized actor to the more general actor; permissions are cumulative.

| Actor | Scope | Required authority |
|---|---|---|
| User | System | Sign in, view workspace, search permitted Diagrams, create a Diagram |
| Viewer | Per Diagram | Inherits User; open/view a shared Diagram, follow updates and presence |
| Editor | Per Diagram | Inherits Viewer; edit content, collaborate in real time, undo/redo, join/leave |
| Owner | Per Diagram | Inherits Editor; share, grant/revoke access, delete, manage versions and sessions |

#### Role inheritance and actors

A person's effective role on a Diagram is the highest of: Owner (`Diagram.ownerId`), the role in `DiagramAccess`, or public access when policy allows it. One person may hold different roles on different Diagrams. The server checks authorization for every write, even when the frontend hides the control.

### 2.3 Operating environment and constraints

- A modern browser supporting WebSocket, Canvas/SVG and a React SPA.
- Spring Boot on the JVM for REST, STOMP, authentication, authorization, six domain entities and flush/snapshot/final-flush coordination.
- A Node.js sidecar for Yjs/Hocuspocus or y-websocket; Yjs does not run on the JVM.
- MySQL for durable data; Flyway manages DDL, not `ddl-auto=update` for generated columns and unique indexes.
- One `FlushScheduler` is the only writer of `Diagram.content` and `DiagramSession.tempSnapshot`.
- Broadcast occurs inside the per-diagram lock before release; never inside a database transaction.
- `Diagram.objectVersion` prevents overwrites; `Diagram.serverSeq` is the only sequence authority.

### 2.4 Assumptions and limitations

- Network connections may drop; the client buffers local transactions and completes a handshake before sending new operations.
- Yjs updates are opaque binary; the server does not validate individual fields. The editor is responsible for minimal field-set updates.
- A crash before flush/snapshot can lose at most the flush window. The system does not claim zero loss.
- Presence display comes from Yjs Awareness; Spring's RAM cache is only the authorization truth.
- Undo/redo only affects the author's own operations in the client-owned stack.
- Multi-instance deployment is unsupported until the scale-out gate is satisfied.

## 3. Specific requirements

### 3.1 Use case diagram and owners

![Four actors and sixteen DIS use cases](../diagrams/requirements/use-case.png)

Figure 1. Actor participation in DIS. [Open image](../diagrams/requirements/use-case.png).

Each use case is associated with the lowest role authorized to perform it; higher roles inherit it through generalization. The Owner column is document responsibility, not software permission.

| ID | Use case | Primary actor | Owner |
|---|---|---|---|
| UC-01 | Access Workspace and Search Diagrams | User | M1 |
| UC-02 | Create Diagram | User | M1 |
| UC-03 | Open and View Diagram | Viewer | M1 |
| UC-04 | Follow Live Updates and Presence | Viewer | M2 |
| UC-05 | Edit Diagram Content | Editor | M2 |
| UC-06 | Join Collaboration Session | Editor | M2 |
| UC-07 | Collaborate in Real Time | Editor | M3 |
| UC-08 | Undo and Redo Edit | Editor | M3 |
| UC-09 | Leave Collaboration Session | Editor | M3 |
| UC-10 | Reconnect and Resynchronize | Editor | M4 |
| UC-11 | Share Diagram and Manage Access | Owner | M4 |
| UC-12 | Delete Diagram | Owner | M4 |
| UC-13 | Create Version Snapshot | Owner | M5 |
| UC-14 | View Version History | Owner | M5 |
| UC-15 | Restore Diagram Version | Owner | M5 |
| UC-16 | Manage Collaboration Session | Owner | M5 |

### 3.2 Use case specifications

Only signed-in actors perform a UC; authorization is checked on the server. `Pre` means precondition and `Post` means postcondition. A rejected command leaves official data unchanged.

#### UC-01 Access Workspace and Search Diagrams

| Field | Specification |
|---|---|
| **Owner** | M1 |
| **Primary actor** | User |
| **Secondary actors** | None |
| **Description** | The User opens the workspace, loads accessible Diagrams and searches by name or description. |
| **Trigger** | The User signs in or opens the workspace. |
| **Preconditions** | A valid signed-in session exists. |
| **Postconditions** | The list/results contain only Diagrams the user owns or may access; private Diagrams are never exposed. |
| **Normal flow** | 1. The User opens the workspace.<br>2. The server resolves owned and granted Diagrams.<br>3. The client renders the list.<br>4. The User enters a keyword.<br>5. The server filters within the same permitted set.<br>6. The client renders the results. |
| **Alternative flows** | No matches: show an empty state and preserve the keyword. |
| **Exceptions** | Session expired: return to sign-in. Query failure: show an error and never show another user's stale list. |
| **Priority** | High |
| **Business rules** | BR-04, BR-07, NFR-04. |

#### UC-02 Create Diagram

| Field | Specification |
|---|---|
| **Owner** | M1 |
| **Primary actor** | User |
| **Secondary actors** | Diagram Type Registry |
| **Description** | The User creates a Diagram with a name and diagram type, then opens the editor. |
| **Trigger** | The User selects New Diagram. |
| **Preconditions** | The User is signed in. |
| **Postconditions** | A `Diagram` is stored with `ownerId` equal to the creator; an empty LiveDocument exists; the actor is Owner. |
| **Normal flow** | 1. The User enters a name and selects a type.<br>2. `DiagramEditorController.createDiagram` is invoked.<br>3. The server validates the session.<br>4. A Diagram is created with its Owner and type.<br>5. The Diagram is persisted.<br>6. An empty LiveDocument is created.<br>7. The editor opens with a blank canvas. |
| **Alternative flows** | Invalid diagram type: report the error at step 1 and preserve entered data. |
| **Exceptions** | Database write failure: roll back, do not open the editor and do not leave an orphan session. |
| **Priority** | High |
| **Business rules** | BR-01, BR-02, BR-19. |

#### UC-03 Open and View Diagram

| Field | Specification |
|---|---|
| **Owner** | M1 |
| **Primary actor** | Viewer |
| **Secondary actors** | None |
| **Description** | A Viewer opens a shared Diagram and views its content; Editor/Owner also receive edit capability. |
| **Trigger** | The person selects a Diagram in the workspace. |
| **Preconditions** | The person has at least Viewer access, or the Diagram is public under policy. |
| **Postconditions** | Content is rendered read-only or editable according to the effective role. |
| **Normal flow** | 1. The client requests the Diagram.<br>2. `AccessController` resolves the effective role.<br>3. If permitted, content and metadata are loaded.<br>4. The canvas is rendered.<br>5. The Viewer follows updates; Editor/Owner may edit. |
| **Alternative flows** | No permission: show Access Denied and do not load content. |
| **Exceptions** | Diagram deleted: report not found and remove it from the workspace. |
| **Priority** | High |
| **Business rules** | BR-04, BR-05, BR-09, BR-19. |

#### UC-04 Follow Live Updates and Presence

| Field | Specification |
|---|---|
| **Owner** | M2 |
| **Primary actor** | Viewer |
| **Secondary actors** | Yjs Sidecar, Awareness Channel |
| **Description** | A Viewer with the Diagram open receives ordered updates and the permitted participant/cursor view. |
| **Trigger** | The Viewer opens a shared Diagram. |
| **Preconditions** | Access has been checked; a WebSocket connection is available. |
| **Postconditions** | The client is ready after replay/resync; presence comes from Awareness. |
| **Normal flow** | 1. The client subscribes with `lastSeq`.<br>2. The sidecar receives JOIN.<br>3. If the ring buffer covers the sequence, REPLAY is sent.<br>4. Otherwise RESYNC_FULL_STATE is sent.<br>5. The client applies the state.<br>6. Awareness updates participants/cursors.<br>7. Presence is rendered. |
| **Alternative flows** | No other participants: show an empty participant list while retaining the Diagram. |
| **Exceptions** | Connection lost: go to UC-10; never apply new updates before the handshake completes. |
| **Priority** | High |
| **Business rules** | BR-16, BR-29, BR-30, BR-34. |

#### UC-05 Edit Diagram Content

| Field | Specification |
|---|---|
| **Owner** | M2 |
| **Primary actor** | Editor |
| **Secondary actors** | None |
| **Description** | The Editor changes canvas objects; changes are sent as field-set Yjs transactions. |
| **Trigger** | The Editor adds, moves, resizes, edits text/style or connects objects. |
| **Preconditions** | The effective role is Editor or Owner. |
| **Postconditions** | A valid transaction is accepted; no client path writes `Diagram.content` directly while a session is ACTIVE. |
| **Normal flow** | 1. The Editor modifies an object.<br>2. The client builds a field-set.<br>3. The server verifies edit permission.<br>4. The object/fields are validated.<br>5. A Yjs transaction is sent.<br>6. The client receives an acknowledgment and updates the canvas. |
| **Alternative flows** | Style-only edit: the transaction carries only style fields, not the whole object. |
| **Exceptions** | No permission or missing object: reject without applying, assigning a sequence or broadcasting. |
| **Priority** | High |
| **Business rules** | BR-08, BR-19, BR-25, BR-26. |
#### UC-06 Join Collaboration Session

| Field | Specification |
|---|---|
| **Owner** | M2 |
| **Primary actor** | Editor |
| **Secondary actors** | Collaboration Sidecar |
| **Description** | The Editor joins the Diagram's collaboration session, reusing an ACTIVE session when possible or creating one. |
| **Trigger** | The Editor selects Join Collaboration. |
| **Preconditions** | The Diagram is open and the effective role is at least Editor. |
| **Postconditions** | A `SessionParticipant` exists with `joinedAt`, role snapshot and connection status; the client completes the handshake. |
| **Normal flow** | 1. The client sends join.<br>2. The server checks membership in the RAM cache.<br>3. It gets or creates an ACTIVE DiagramSession.<br>4. It creates SessionParticipant.<br>5. The participant attaches to synchronization.<br>6. JOIN `lastSeq`.<br>7. Replay or resync.<br>8. The participant list is shown. |
| **Alternative flows** | ACTIVE session in grace: reuse it and cancel closure. No session: create a new ACTIVE session. |
| **Exceptions** | No permission: Access Denied. Create race: the unique index rejects the second ACTIVE row and the existing session is read back. Sidecar failure: report and allow retry. |
| **Priority** | High |
| **Business rules** | BR-12, BR-13, BR-14, BR-19, BR-33. |

#### UC-07 Collaborate in Real Time

| Field | Specification |
|---|---|
| **Owner** | M3 |
| **Primary actor** | Editor |
| **Secondary actors** | Yjs Sidecar, Viewer clients |
| **Description** | The Editor sends a transaction; the sidecar serializes it per Diagram, applies it to the Y.Doc, assigns `serverSeq`, broadcasts it and marks the diagram dirty for asynchronous flush. |
| **Trigger** | The Editor changes the canvas in an ACTIVE session. |
| **Preconditions** | The participant has joined and completed the handshake; a LiveDocument exists. |
| **Postconditions** | An accepted transaction has exactly one `serverSeq` and is broadcast to participants; a rejected transaction has no sequence and is not broadcast. |
| **Normal flow** | 1. The client sends a binary Yjs update.<br>2. The sidecar calls the authz callback.<br>3. Edit permission is checked.<br>4. The per-diagram lock is acquired.<br>5. The update is applied to the Y.Doc.<br>6. `serverSeq` is assigned.<br>7. The update is appended to the ring buffer.<br>8. `serverSeq, clientId, update` is broadcast.<br>9. The lock is released.<br>10. The Diagram is marked dirty; FlushScheduler debounces the DB write.<br>11. The client receives the update and renders it. |
| **Alternative flows** | Same object, different fields: Yjs keeps both. Same field: Yjs chooses the value while `serverSeq` only defines ordering. A received sequence above `lastApplied+1` is buffered and triggers REQUEST_REPLAY. |
| **Exceptions** | No permission: reject with no sequence. Optimistic-lock during flush: bounded retry; on exhaustion keep dirty and never roll back an already broadcast op. Sidecar disconnect: the client buffers local operations. |
| **Priority** | High |
| **Business rules** | BR-16, BR-21, BR-22, BR-26, BR-28, BR-29. |

#### UC-08 Undo and Redo Edit

| Field | Specification |
|---|---|
| **Owner** | M3 |
| **Primary actor** | Editor |
| **Secondary actors** | None |
| **Description** | The Editor undoes or redoes their own operation by sending an inverse transaction as a new operation. |
| **Trigger** | The Editor selects Undo/Redo. |
| **Preconditions** | The client's undo/redo stack contains the corresponding operation. |
| **Postconditions** | The inverse transaction follows the durable operation path and receives a new `serverSeq`. |
| **Normal flow** | 1. Select the latest inverse transaction.<br>2. Send the Yjs transaction.<br>3. Authorize, assign sequence and broadcast.<br>4. Apply the inverse and render the previous state. |
| **Alternative flows** | Empty stack: disable the control. A new operation after undo: redo entries are discarded according to client policy. |
| **Exceptions** | Never undo another person's operation; if the object was deleted remotely, build a safe inverse against current state or cancel. |
| **Priority** | Medium |
| **Business rules** | BR-27, BR-28. |

#### UC-09 Leave Collaboration Session

| Field | Specification |
|---|---|
| **Owner** | M3 |
| **Primary actor** | Editor |
| **Secondary actors** | SessionGraceSweeper |
| **Description** | A participant leaves; the system records `leftAt`, detaches awareness and starts grace when nobody remains. |
| **Trigger** | The Editor selects Leave or closes the editor. |
| **Preconditions** | The participant belongs to a session. |
| **Postconditions** | The participant has `leftAt`; DiagramAccess is not revoked. With other participants, the session remains ACTIVE. Otherwise it waits through grace, final flush and ENDED. |
| **Normal flow** | 1. Send leave.<br>2. Record `leftAt`.<br>3. Detach awareness.<br>4. If others remain, keep ACTIVE.<br>5. If last, update `lastActiveAt` and schedule 120-second grace.<br>6. Grace expires: final flush.<br>7. Create at most one FINAL_FLUSH if changed.<br>8. Clear tempSnapshot and set ENDED.<br>9. Evict the clean LiveDocument. |
| **Alternative flows** | Rejoin during grace: cancel closure and reuse the session without a version. Owner force end: final flush immediately. |
| **Exceptions** | Final flush failure: retry, keep ACTIVE and never evict a dirty LiveDocument. |
| **Priority** | High |
| **Business rules** | BR-14, BR-15, BR-20, BR-32. |

#### UC-10 Reconnect and Resynchronize

| Field | Specification |
|---|---|
| **Owner** | M4 |
| **Primary actor** | Editor |
| **Secondary actors** | Yjs Sidecar |
| **Description** | A disconnected client handshakes with `lastSeq`, receives replay or full state, and only then sends queued transactions. |
| **Trigger** | WebSocket close or timeout. |
| **Preconditions** | The client previously joined a session and has a local `lastSeq`. |
| **Postconditions** | The ordered buffer is reset to the correct point; queued operations are sent after handshake; no gap is skipped. |
| **Normal flow** | 1. Detect disconnect.<br>2. Apply exponential backoff.<br>3. Send JOIN `clientId,lastSeq`.<br>4. If the ring buffer covers the sequence: REPLAY.<br>5. Otherwise: RESYNC_FULL_STATE.<br>6. Apply the state.<br>7. Send queued transactions.<br>8. Report connected. |
| **Alternative flows** | Mid-session gap: send REQUEST_REPLAY with `lastSeq`. |
| **Exceptions** | Repeated connection failures: keep backing off and showing the banner; do not require a manual page reload. |
| **Priority** | High |
| **Business rules** | BR-29, BR-30, NFR-06. |

#### UC-11 Share Diagram and Manage Access

| Field | Specification |
|---|---|
| **Owner** | M4 |
| **Primary actor** | Owner |
| **Secondary actors** | None |
| **Description** | The Owner invites users and grants, changes or revokes Diagram access. |
| **Trigger** | The Owner opens Share. |
| **Preconditions** | The actor is the Diagram Owner. |
| **Postconditions** | `DiagramAccess` is created, updated or removed; the membership cache is refreshed or evicted. |
| **Normal flow** | 1. The Owner enters a user and permission.<br>2. The server verifies ownership.<br>3. The grant is created/updated.<br>4. It is persisted.<br>5. Membership cache is refreshed.<br>6. The updated access list is returned. |
| **Alternative flows** | Downgrade from Editor to Viewer or revoke: evict membership and block ephemeral traffic at the eviction generation. |
| **Exceptions** | Unknown user or invalid permission: reject. Revoking Owner through DiagramAccess: not allowed. |
| **Priority** | High |
| **Business rules** | BR-03, BR-04, BR-05, BR-19. |
#### UC-12 Delete Diagram

| Field | Specification |
|---|---|
| **Owner** | M4 |
| **Primary actor** | Owner |
| **Secondary actors** | None |
| **Description** | The Owner deletes a Diagram and dependent data after safely ending the session and evicting the LiveDocument. |
| **Trigger** | The Owner selects Delete on a Diagram. |
| **Preconditions** | The actor is Owner and the Diagram exists. |
| **Postconditions** | The Diagram and related data are deleted; no active session or LiveDocument remains. |
| **Normal flow** | 1. Owner confirms deletion.<br>2. Server verifies ownership.<br>3. Force-end any active session.<br>4. Final flush if needed.<br>5. Evict LiveDocument.<br>6. Delete access, versions, participants, sessions and Diagram.<br>7. Refresh workspace. |
| **Alternative flows** | No session: skip the close step. |
| **Exceptions** | Final flush fails: delete nothing, return an error and allow retry. Partial deletion must roll back. |
| **Priority** | High |
| **Business rules** | BR-01, BR-19. |

#### UC-13 Create Version Snapshot

| Field | Specification |
|---|---|
| **Owner** | M5 |
| **Primary actor** | Owner |
| **Secondary actors** | None |
| **Description** | The Owner creates an immutable `DiagramVersion` from the current Diagram state. |
| **Trigger** | The Owner selects Create Snapshot. |
| **Preconditions** | The actor is Owner; the Diagram exists and its current content can be read. |
| **Postconditions** | A new `source=MANUAL` version is stored; `currentVersionId` points to it; old versions are unchanged. |
| **Normal flow** | 1. Enter a description.<br>2. Server verifies ownership.<br>3. Serialize LiveDocument, or read DB when no session exists.<br>4. Capture current `serverSeq`.<br>5. Create a MANUAL version.<br>6. Insert it.<br>7. Update `Diagram.currentVersionId`. |
| **Alternative flows** | No LiveDocument: use the flushed `Diagram.content` and `serverSeq`. |
| **Exceptions** | Lock/version conflict: bounded retry; never create two versions for one request. |
| **Priority** | High |
| **Business rules** | BR-10, BR-17. |

#### UC-14 View Version History

| Field | Specification |
|---|---|
| **Owner** | M5 |
| **Primary actor** | Owner |
| **Secondary actors** | None |
| **Description** | The Owner views the version list and metadata/details for a Diagram. |
| **Trigger** | The Owner opens History. |
| **Preconditions** | The actor is Owner. |
| **Postconditions** | Read-only operation; no data changes. |
| **Normal flow** | 1. Open history.<br>2. Server verifies ownership.<br>3. Query versions in order.<br>4. Render the list.<br>5. Select a version to inspect metadata/details. |
| **Alternative flows** | No versions: show an empty-history message. |
| **Exceptions** | Missing version or a version belonging to another Diagram: not found. |
| **Priority** | Medium |
| **Business rules** | BR-10, BR-19. |

#### UC-15 Restore Diagram Version

| Field | Specification |
|---|---|
| **Owner** | M5 |
| **Primary actor** | Owner |
| **Secondary actors** | Active participants |
| **Description** | The Owner restores content from an older version; the system creates a new RESTORE version and synchronizes active participants. |
| **Trigger** | The Owner selects Restore on a version. |
| **Preconditions** | The actor is Owner and the version belongs to the Diagram. |
| **Postconditions** | `Diagram.content` reflects the selected snapshot; a new RESTORE version exists; `currentVersionId` points to it; old versions remain. |
| **Normal flow** | 1. Select a version.<br>2. Server verifies ownership.<br>3. Load the snapshot.<br>4. Acquire the diagram lock.<br>5. Create a RESTORE version and update Diagram content/currentVersionId with `@Version` in one DB transaction.<br>6. The DB transaction commits.<br>7. Replace the authoritative LiveDocument state.<br>8. Assign the restore `serverSeq`.<br>9. Broadcast to participants.<br>10. Release the lock. |
| **Alternative flows** | No participants: skip broadcast but still create the RESTORE version. |
| **Exceptions** | Missing/corrupt snapshot, lock timeout or optimistic conflict: abort without a partial state. |
| **Priority** | High |
| **Business rules** | BR-11, BR-18, BR-24. |

#### UC-16 Manage Collaboration Session

| Field | Specification |
|---|---|
| **Owner** | M5 |
| **Primary actor** | Owner |
| **Secondary actors** | Active participants |
| **Description** | The Owner inspects participants of the ACTIVE session and may forcibly end it. |
| **Trigger** | The Owner opens Session Administration. |
| **Preconditions** | The actor is Owner; the Diagram has an ACTIVE or historical session. |
| **Postconditions** | Session information is displayed; force end performs final flush, ENDED and safe eviction. |
| **Normal flow** | 1. View the session.<br>2. Server returns participants/status.<br>3. Owner selects Force End.<br>4. Server verifies ownership.<br>5. Final flush.<br>6. Create FINAL_FLUSH if changed.<br>7. Set ENDED and `endedAt`.<br>8. Disconnect participants.<br>9. Evict LiveDocument. |
| **Alternative flows** | Inspect only: no state change. |
| **Exceptions** | Final flush failure: keep ACTIVE, do not evict, allow retry. A repeated sweep must not create a duplicate version. |
| **Priority** | Medium |
| **Business rules** | BR-12, BR-14, BR-19, BR-32. |
### 3.3 Business rules

| ID | Rule |
|---|---|
| BR-01 | Every Diagram has exactly one Owner. |
| BR-02 | One User may own multiple Diagrams. |
| BR-03 | One Diagram may be shared with multiple Users. |
| BR-04 | Only authorized users may access a private Diagram. |
| BR-05 | The role hierarchy is Owner → Editor → Viewer → User. |
| BR-06 | A higher role inherits every use case and permission of the role immediately below it. |
| BR-07 | User is the system-level base role; Viewer, Editor and Owner are contextual roles assigned per Diagram. |
| BR-08 | Only Owner and Editor may modify Diagram content. |
| BR-09 | Viewer is read-only. |
| BR-10 | One Diagram may have multiple historical versions. |
| BR-11 | Historical versions are never overwritten by restore. |
| BR-12 | Every collaboration session belongs to exactly one Diagram. |
| BR-13 | Every SessionParticipant belongs to exactly one User and one DiagramSession. |
| BR-14 | Participant join and leave times must be recorded. |
| BR-15 | Leaving a session does not automatically revoke DiagramAccess. |
| BR-16 | Changes made by participants must be synchronized to authorized connected users. |
| BR-17 | Auto Save and Version Snapshot are separate mechanisms. |
| BR-18 | A restore operation creates a new historical version. |
| BR-19 | Authorization is checked on the server, not only in the frontend. |
| BR-20 | LiveDocument resides in server RAM; only FlushScheduler writes to the database through three tiers: dirty flush 250–1000 ms, temp snapshot 5 s and final flush after a two-minute grace period. |
| BR-21 | Every transaction writing a Diagram is serialized by `diagramId`; inside the lock it follows authz → apply Y.Doc → assign `serverSeq` → ring buffer → broadcast before release. |
| BR-22 | The server broadcasts only accepted transactions with a `serverSeq`; rejected/rolled-back transactions get no sequence and no broadcast. DB `afterCommit` is only for flush notifications. |
| BR-23 | Every Diagram DB write checks `@Version objectVersion` with bounded retry; exhaustion keeps the RAM state dirty, never overwrites newer data and never rolls back a broadcast op. |
| BR-24 | Whole-document autosave without a version check is forbidden in the realtime path; while ACTIVE, `Diagram.content` is written only through FlushScheduler/restore. Other checkpoints require `expectedVersion` and `expectedServerSeq`, returning 409 on mismatch. |
| BR-25 | The editor sends minimal field sets: MOVE sets only `x`,`y`; text/style/size set only changed fields; CREATE may set the whole object. The server does not validate fields inside binary Yjs updates. |
| BR-26 | Receivers merge per field through Yjs; a remote op touching an object being dragged rebases the delta; a remotely deleted object cancels the drag without commit or resurrection; object IDs are not reused in a session. |
| BR-27 | Undo/redo is an inverse object/field transaction owned by the author's client and sent as a new transaction with `serverSeq`; only the author's ops are undone; the stack is cleared on leave. |
| BR-28 | `serverSeq` is monotonic per Diagram, one per accepted transaction, persisted in `Diagram.serverSeq`, and survives sessions; scale-out requires shared/leased sequencing. |
| BR-29 | Clients apply transactions through an ordered buffer and dedupe by sequence/transaction ID; a gap requires REQUEST_REPLAY and a late op is never applied directly. |
| BR-30 | Reconnect uses `JOIN {lastSeq}` → REPLAY when the ring buffer covers it, otherwise RESYNC_FULL_STATE; no new transaction before handshake; disconnected-time operations queue locally. |
| BR-31 | Cursor/drag is ephemeral over Awareness: no DB, sequence, replay or flush; drop/coalesce is latest-wins; only the mouse-release transaction is durable. |
| BR-32 | Dirty flush/temp snapshot never creates or touches DiagramVersion; final flush creates at most one FINAL_FLUSH when content changed and skips otherwise. |
| BR-33 | Membership is checked once at subscribe into the RAM authz cache and evicted on downgrade/revoke/leave/close; cursor/ephemeral handlers make no DB query. SessionParticipant only audits join/leave. |
| BR-34 | The presence online list comes from Yjs Awareness; Spring's RAM cache is only authorization truth. Presence payload changes only on join/leave/role change. |
| BR-35 | During drag, the client streams ephemeral drag at 30–60 Hz, coalesced by rAF; remote users see a ghost; mouse release sends exactly one `{x,y}` transaction. |
| BR-36 | Remote cursor/ghost stays outside React state and SVG: external store plus DOM overlay transform via rAF; setState/full-canvas rerender on cursor movement is forbidden. |
| BR-37 | Temp snapshots must be persisted through FlushScheduler; a RAM-only snapshot must not be described as crash recovery. |

### 3.4 External interfaces

**User interfaces**

| ID | Interface | Requirement |
|---|---|---|
| UI-01 | Workspace | Diagram list, search, create action, empty/error states |
| UI-02 | Diagram editor | Canvas, shape palette, property panel, zoom, undo/redo |
| UI-03 | Sharing | Invite users, choose permission, change/revoke access |
| UI-04 | Version history | Version list, metadata, snapshot creation, confirmed restore |
| UI-05 | Presence | Participant list, cursor/ghost, connection status |
| UI-06 | Session administration | Participants, session status, force end |
| UI-07 | Reconnect banner | Reconnecting, backoff, resynced, unrecoverable error |
| UI-08 | Access denied / not found | Never reveals an unauthorized Diagram |

**Software interfaces**

| ID | Interface | Description |
|---|---|---|
| SW-01 | Spring REST/STOMP API | Diagram, access, version, session, presence notification |
| SW-02 | Node.js Yjs sidecar | Binary WebSocket for Yjs sync and Awareness |
| SW-03 | MySQL | Six entities, generated columns, unique/indexes, Flyway |
| SW-04 | Prometheus | Broadcast, flush, lock, gap, reconnect and membership metrics |

**Hardware interfaces:** HW-01 browser device; HW-02 server host for application, sidecar and database.

**Communication interfaces:** COM-01 HTTPS for REST; COM-02 binary WebSocket for Yjs/Awareness; COM-03 STOMP for presence/flush notifications; COM-04 internal JDBC and metrics scraping.

### 3.5 Non-functional requirements

| ID | Requirement | Verification criterion |
|---|---|---|
| NFR-01 | Responsive interaction | UI actions stay within the team's performance budget; cursor streaming never blocks the UI |
| NFR-02 | Real-time updates below 500 ms on a stable network | Load test measures E2E send→apply: p95 < 500 ms; publish p50/p95/p99 |
| NFR-03 | Multiple concurrent participants | 100 WebSocket clients; at least one Diagram with several editors on the same object |
| NFR-04 | Authorized access only | Server-side authz for every read/write; IDOR and revocation tests |
| NFR-05 | Preserve historical versions | Restore creates a new version; old versions remain readable |
| NFR-06 | Recover from temporary network interruptions | Gap/reconnect tests: no skipped gap; correct REPLAY or RESYNC |
| NFR-07 | Modern browsers | Supported Chrome/Edge/Firefox/Safari releases |
| NFR-08 | Extensible diagram types | Add a type through the registry without changing the core flow |
| NFR-09 | Structured, editable storage | JSON/Yjs content survives serialization and recovery |
| NFR-10 | Consistency under concurrency | Lock + sequence + broadcast-before-release; Yjs field merge/rebase; convergence fault test |

**Required observability:** broadcast latency p50/p95/p99; end-to-end latency; sequence gaps/replay/resync; flush lag, duration and failures; lock wait; `@Version` retries; RAM residency; cursor drop/coalesce; database queries from cursor handlers (target 0); membership evictions; reconnect outcome.

**Numeric acceptance matrix**

| Number | Verification | Pass criterion |
|---|---|---|
| < 500 ms | E2E send→apply | p95 < 500 ms |
| Debounce 250–1000 ms | Flush-lag metric | p95 lag ≤ ~1 s while flush is healthy |
| Temp snapshot 5 s | Crash-before-flush fault test | Actual loss within the flush-window limit |
| Grace 2 minutes | Rejoin at minute 1; wait past 2 minutes | Rejoin reuses session with no version; expiry yields at most one FINAL_FLUSH + ENDED |
| 100 WS clients | Mixed load test | Zero unrecovered gaps, zero lost transactions, zero cursor DB queries |

**Required fault tests:** kill/reconnect; crash before flush; concurrent same-object editing; grace behavior; stale writer with an old `@Version`; cursor/ephemeral traffic with no DB query and no canvas rerender.

### 3.6 Data requirements summary

| Entity | Responsibility | Main attributes |
|---|---|---|
| User | Identity and participant | userId, fullName, email, passwordHash, createdAt |
| Diagram | Central entity | diagramId, ownerId, name, description, diagramType, content, currentVersionId, serverSeq, lastFlushedSeq, flushedAt, objectVersion |
| DiagramVersion | Immutable snapshot | versionId, diagramId, versionNumber, snapshot, createdBy, sessionId, serverSeq, source, createdAt |
| DiagramSession | Collaboration session | sessionId, diagramId, status, startedAt, endedAt, lastActiveAt, tempSnapshot, lastSnapshotAt, lastSnapshotSeq, flushedSeq, flushedAt |
| SessionParticipant | Participation history | participantId, sessionId, userId, role, joinedAt, leftAt, connectionStatus |
| DiagramAccess | Permission grant | accessId, diagramId, userId, permission, grantedAt |

Runtime state is outside the ERD: `LiveDocument`, per-diagram lock, replay ring buffer, membership cache, undo stack and Yjs awareness. There is no op-log table in v1.2.

## References

- [DIS Master Project Context](../DIS_Master_Project_Context.md)
- [Business Requirements](01-business-requirements.md)
- [Analysis Model](03-analysis-model.md)
- [Architecture and Detailed Design](04-architecture-design.md)
- ISO/IEC/IEEE 29148, Systems and software engineering — Life cycle processes — Requirements engineering.