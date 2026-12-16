# Document 02: Software Requirements Specification

**Project:** Diagram Interaction & Collaboration System (DICS)  
**Version:** 1.2  
**Last Updated:** 2024-12-16

## 1. Introduction

### 1.1 Purpose

This Software Requirements Specification (SRS) defines the functional and non-functional requirements, use cases, actors, interfaces, and business rules for DICS. It serves as the contract between stakeholders and the development team.

### 1.2 Intended Audience

- Development Team (backend, frontend, sidecar)
- System Analysts
- QA/Test Engineers
- Project Managers
- Academic Reviewers (SWD392)

### 1.3 Product Scope

DICS is a **diagram-centric** web-based platform for creating, editing, storing, sharing, and collaborating on diagrams in real time. See [01-business-requirements.md](01-business-requirements.md) for business context.

### 1.4 References

- [DIS_Master_Project_Context.md](../DIS_Master_Project_Context.md) v1.2
- [plan.md](../plan.md) — Items 1-13
- [01-business-requirements.md](01-business-requirements.md)

## 2. Overall Description

### 2.1 Product Perspective

DICS integrates:
- Diagram editor (draw.io-inspired)
- Cloud storage platform
- Sharing platform with role-based access control
- Real-time collaboration engine (Yjs-based)
- Version control system

**Architecture:** Modular monolith (Spring Boot + React + MySQL) + Node.js Yjs collaboration sidecar

**Transport:**
- Client ↔ Sidecar: WebSocket binary (Hocuspocus/y-websocket) for Yjs sync + Awareness
- Client ↔ Spring: STOMP for presence/flush-notifications, REST for CRUD/sharing/version

### 2.2 Product Functions (High-Level)

1. **Diagram Editing:** Create, edit, style, undo/redo
2. **Diagram Storage:** Save, load, search, delete, structured JSON
3. **Sharing & Access Control:** Share, invite, grant/revoke (Owner → Editor → Viewer → User)
4. **Real-time Collaboration:** Join/leave, presence, cursor, synchronization, reconnect
5. **Version Management:** Snapshot (manual/policy/FINAL_FLUSH), history, compare, restore

### 2.3 User Classes and Characteristics

| User Class | Characteristics | Technical Expertise | Frequency of Use |
|---|---|---|---|
| **Diagram Owner** | Content creator/owner, manages sharing/versions | Medium | Daily |
| **Diagram Editor** | Collaborator with edit rights | Medium | Daily |
| **Diagram Viewer** | Observer, read-only access | Low-Medium | Occasional |
| **System Administrator** | Platform operator, monitoring | High | Daily (ops tasks) |

### 2.4 Operating Environment

**Client-side:**
- Modern web browsers (Chrome 90+, Firefox 88+, Safari 14+, Edge 90+) — PROPOSAL, finalized Phase C
- JavaScript enabled
- WebSocket support

**Server-side:**
- Spring Boot 3.2 on Java 17+
- Node.js 18+ for Yjs sidecar
- MySQL 8.0+
- Linux/Windows Server

**Network:**
- HTTPS for REST/STOMP
- WSS (WebSocket Secure) for Yjs sync

### 2.5 Design and Implementation Constraints

- **Six core entities only:** User, Diagram, DiagramVersion, DiagramSession, SessionParticipant, DiagramAccess (§14.16/19)
- **v1 single-instance:** No multi-instance deployment until scale-out gate §12.6
- **Flyway migrations:** Explicit DDL, no ddl-auto=update
- **Server-side permission checks:** Every operation (BR-19)
- **No classroom/course/teacher/student modules** (§14.13-14)

### 2.6 Assumptions and Dependencies

**Assumptions:**
- Users have stable internet connection (NFR-02 target <500ms assumes normal network)
- Users are authenticated (no guest/anonymous editing)
- Diagram content fits in RAM during active session (v1 no pagination)

**Dependencies:**
- Yjs library for CRDT synchronization
- Hocuspocus/y-websocket for collaboration sidecar
- MySQL 8.0+ for generated columns (activeDiagramId UNIQUE)
- Flyway for schema versioning

## 3. Use Cases

### 3.1 Actors

**Actor Generalization Hierarchy (cumulative inheritance):**

```
Owner --|> Editor --|> Viewer --|> User
```

**Actor Definitions:**

- **User (base role):** Authenticated account holder; system-level role
- **Viewer:** User granted read-only access to a specific Diagram
- **Editor:** Viewer granted edit access to a specific Diagram
- **Owner:** User who owns a specific Diagram (Diagram.ownerId)

**Key Principle:** Each Use Case associated with **lowest authorized role**; higher roles inherit via generalization.

### 3.2 Use Case Diagram

**Diagram:** `diagrams/requirements/DICS-A-UC-01.drawio`

**Functional Groups:**
1. Basic User/Application Access
2. Diagram Editing
3. Diagram Storage
4. Diagram Sharing
5. Real-time Collaboration
6. Version Management

### 3.3 Use Case Descriptions

#### 3.3.1 Basic User/Application Access

---

**UC-01: Manage Basic Account & Session** *(PROPOSAL)*

**Actor:** User  
**Priority:** Standard  
**Status:** PROPOSAL (DEC-08: email+password minimal; OAuth out of scope unless decided)

**Goal:** Authenticate and manage basic account/session

**Trigger:** User accesses application

**Preconditions:** None

**Main Flow:**
1. User navigates to login page
2. User enters email and password
3. System validates credentials
4. System creates session, returns token
5. User accesses application features

**Postconditions:** User authenticated, session active

**Alternative Flows:**
- 3a. Invalid credentials → System rejects, user retries
- 3b. Account locked → System shows message

**Business Rules:** BR-19

**Related:** UI-01, COM-01

---

#### 3.3.2 Diagram Storage

---

**UC-02: View Accessible Diagram Workspace/List** *(FULL DETAIL)*

**Actor:** User  
**Priority:** High  
**Status:** CONFIRMED

**Goal:** View list of diagrams user can access

**Trigger:** User opens workspace/dashboard

**Preconditions:** User authenticated

**Main Flow:**
1. User accesses diagram list
2. System queries: (a) diagrams owned by user (Diagram.ownerId=userId), (b) diagrams granted access (DiagramAccess.userId=userId)
3. System returns list with metadata: name, type, role badge (Owner/Editor/Viewer), last modified
4. System displays list sorted by updatedAt descending

**Postconditions:** User sees accessible diagrams

**Alternative Flows:**
- 2a. No diagrams found → Empty list displayed
- 2b. Pagination required → System paginates (page size PROPOSAL: 20)

**Business Rules:** BR-02, BR-04, DEC-05

**Related:** UC-03, UI-02, COM-01

---

**UC-03: Search Diagrams** *(STANDARD)*

**Actor:** User  
**Priority:** Medium

**Goal:** Find diagrams by name/type

**Trigger:** User enters search query

**Preconditions:** User authenticated

**Main Flow:**
1. User enters search term
2. System searches within authorized scope (owned + granted, DEC-05)
3. System returns matching diagrams
4. User selects diagram to open

**Postconditions:** Search results displayed

**Business Rules:** BR-04, DEC-05

**Related:** UC-02, UI-02, COM-01

---

**UC-04: Create New Diagram** *(FULL DETAIL)*

**Actor:** User  
**Priority:** High  
**Status:** CONFIRMED

**Goal:** Create a new diagram

**Trigger:** User clicks "New Diagram"

**Preconditions:** User authenticated

**Main Flow:**
1. User initiates diagram creation
2. System presents DiagramTypeSelector with 8 initial types (extensible registry, NFR-08)
3. User selects diagram type
4. System validates type against registry
5. System creates Diagram entity:
   - `ownerId` = userId (BR-01: creator becomes Owner)
   - `diagramType` = selected type
   - `content` = empty JSON structure for type
   - `createdAt` = now
6. System creates DiagramSession (status=Active)
7. System creates SessionParticipant (userId, role=Owner)
8. System initializes LiveDocument on RAM (Y.Doc)
9. System opens editor UI with blank canvas

**Postconditions:**
- New Diagram created with user as Owner
- DiagramSession created (Active)
- SessionParticipant created
- No DiagramAccess created for Owner (§5.6: redundant)

**Alternative Flows:**
- 3a. User cancels → No diagram created
- 4a. Invalid type → System rejects, user re-selects

**Business Rules:** BR-01, BR-02, NFR-08

**Related:** UC-05, UC-12, BP-1, UI-03, UI-04, COM-01

---

**UC-05: Open Diagram** *(FULL DETAIL)*

**Actor:** User (lowest role authorized)  
**Priority:** High  
**Status:** CONFIRMED (DEC-01)

**Goal:** Open diagram for viewing/editing

**Trigger:** User selects diagram from list

**Preconditions:**
- User authenticated
- User has access (is Owner OR has DiagramAccess OR diagram is public per DEC-05)

**Main Flow:**
1. User clicks diagram
2. System checks permission (BR-04, BR-19): `PermissionChecker.canAccess(userId, diagramId)`
3. System resolves effective role: Owner/Editor/Viewer/User
4. System cold-loads diagram:
   - Load `Diagram.content` from DB
   - If `DiagramSession.lastSnapshotSeq > Diagram.lastFlushedSeq`: overlay `tempSnapshot`
   - Seed `serverSeq` from `Diagram.serverSeq`
5. System opens editor UI
6. If user intends to collaborate: Continue to UC-09

**Postconditions:** Diagram loaded in editor

**Alternative Flows:**
- 2a. No permission → System shows "Access Denied" (BR-04)
- 4a. Diagram deleted → System shows "Not Found"

**Business Rules:** BR-04, BR-19, BR-20, DEC-01

**Related:** UC-06, UC-09, CD-03, UI-04, COM-01

---

**UC-20: Delete Diagram** *(FULL DETAIL)*

**Actor:** Owner  
**Priority:** High

**Goal:** Permanently delete diagram

**Trigger:** Owner selects delete option

**Preconditions:**
- User is Owner of diagram
- User authenticated

**Main Flow:**
1. Owner clicks delete
2. System confirms ownership: `PermissionChecker.isOwner(userId, diagramId)`
3. System shows confirmation dialog
4. Owner confirms
5. If DiagramSession status=Active:
   - System force-flushes LiveDocument
   - If content changed: Create DiagramVersion(source=FINAL_FLUSH)
   - System marks session Ended
   - System evicts LiveDocument from RAM
   - System evicts membership cache
6. System deletes related records (cascade decision per UC spec):
   - Delete DiagramVersion records
   - Delete DiagramSession records (and SessionParticipant)
   - Delete DiagramAccess records
   - Delete Diagram
7. System shows success message

**Postconditions:**
- Diagram and related records deleted
- Active session ended
- LiveDocument evicted

**Alternative Flows:**
- 2a. User is not Owner → System rejects (BR-01, BR-19)
- 4a. Owner cancels → No deletion

**Business Rules:** BR-01, BR-19, BR-20

**Related:** UC-02, CD-16, UI-02, COM-01

---

#### 3.3.3 Diagram Editing

---

**UC-06: View Shared Diagram Read-Only** *(STANDARD)*

**Actor:** Viewer  
**Priority:** Medium  
**Status:** CONFIRMED (DEC-01: specialization of UC-05)

**Goal:** View diagram without editing capability

**Trigger:** Viewer opens shared diagram

**Preconditions:**
- Viewer has DiagramAccess with permission=Viewer
- Diagram loaded per UC-05

**Main Flow:**
1. Viewer opens diagram (UC-05)
2. System resolves role = Viewer
3. System displays editor UI with edit controls disabled
4. Viewer can zoom, navigate, view content
5. Viewer can follow real-time updates (UC-07)

**Postconditions:** Diagram displayed in read-only mode

**Business Rules:** BR-08, BR-09

**Related:** UC-05, UC-07, UI-04

---

**UC-12: Edit Diagram Content** *(FULL DETAIL)*

**Actor:** Editor  
**Priority:** High  
**Status:** CONFIRMED

**Goal:** Modify diagram content

**Trigger:** Editor interacts with canvas

**Preconditions:**
- Editor has edit access (is Editor or Owner)
- Diagram open (UC-05)
- Session active or created

**Main Flow:**
1. Editor performs edit operation:
   - Add shape (CREATE: set all fields of new Y.Map object)
   - Move shape (MOVE: set only `x`, `y` fields, BR-25)
   - Resize (set `width`, `height`)
   - Rotate (set `rotation`)
   - Delete shape (DELETE key on Y.Map)
   - Edit text (set `text` field)
   - Edit properties (set changed fields only)
   - Connect objects (create connector Y.Map with `sourceId`, `targetId`)
   - Customize style (set `color`, `border`, `font`, etc.)
2. System validates permission: `PermissionChecker.canEdit(userId, diagramId)`
3. Editor client creates Yjs transaction with field-set changes (BR-25)
4. If session Active and collaborative (UC-13 path):
   - Transaction goes through per-diagram lock (BR-21)
   - System assigns serverSeq
   - System broadcasts to other participants
5. If individual editing (not joined UC-09):
   - Changes still go through Yjs/serverSeq/flush path (one-participant session)
6. System marks diagram dirty → triggers flush timers (UC-14)
7. Editor can undo/redo (BR-27):
   - Undo: Send inverse transaction (MOVE→old x,y; PATCH→old fields; CREATE→delete; DELETE→restore)
   - Undo stack client-owned, cleared on leave

**Postconditions:**
- Diagram content modified
- Changes in LiveDocument (RAM)
- Dirty flush scheduled
- If collaborative: Changes broadcast to others

**Alternative Flows:**
- 2a. User is Viewer → Server rejects operation (BR-08, BR-19)
- 2b. Permission revoked mid-session → Server rejects, client disconnected
- 7a. Undo with no history → No-op

**Business Rules:** BR-08, BR-19, BR-20, BR-21, BR-25, BR-27, BR-35

**Related:** UC-13, UC-14, CD-04, UI-04, COM-02

---

**UC-15: Import Diagram** *(STANDARD)*

**Actor:** Editor  
**Priority:** Medium  
**Status:** PROPOSAL (DEC-08: JSON format)

**Goal:** Import diagram from file

**Trigger:** Editor selects import

**Preconditions:** Editor has edit access

**Main Flow:**
1. Editor clicks import
2. System shows file picker
3. Editor selects JSON file
4. System validates JSON against Diagram Content Schema
5. System validates against diagram type rules (via DiagramTypeRegistry)
6. System writes checkpoint with `expectedVersion` + `expectedServerSeq` (BR-24)
7. If version/seq mismatch → 409 Conflict
8. System updates diagram content via FlushScheduler
9. System broadcasts to active participants

**Postconditions:** Diagram content replaced with imported data

**Alternative Flows:**
- 4a. Invalid JSON → System rejects, shows error
- 5a. Rule violations → System rejects, shows validation errors
- 7a. Conflict → System prompts user to reload

**Business Rules:** BR-19, BR-24

**Related:** UC-16, CD-17, UI-08, COM-01

---

**UC-16: Export Diagram** *(STANDARD)*

**Actor:** Editor  
**Priority:** Medium  
**Status:** PROPOSAL (DEC-08: JSON + PNG)

**Goal:** Export diagram to file

**Trigger:** Editor selects export

**Preconditions:** Editor has edit access (or Viewer if policy allows — DEC-08: default Editor+)

**Main Flow:**
1. Editor clicks export
2. System shows format selection: JSON, PNG (PROPOSAL)
3. Editor selects format
4. System serializes current content
5. System generates file
6. Browser downloads file

**Postconditions:** File downloaded to user's device

**Business Rules:** BR-19

**Related:** UC-15, CD-18, UI-08, COM-01

---

#### 3.3.4 Diagram Sharing

---

**UC-18: Share Diagram — Invite & Grant Access** *(FULL DETAIL)*

**Actor:** Owner  
**Priority:** High  
**Status:** CONFIRMED

**Goal:** Share diagram with other users

**Trigger:** Owner wants to collaborate with others

**Preconditions:** User is Owner of diagram

**Main Flow (Direct Invite):**
1. Owner opens sharing settings UI
2. Owner enters invitee email/username
3. Owner selects permission: Viewer or Editor
4. System validates invitee exists
5. System creates DiagramAccess(diagramId, inviteeUserId, permission, grantedAt=now)
6. System sends notification (optional, out of scope §14.13)
7. Invitee can now access diagram (UC-05)

**Main Flow (Shareable Link, DEC-04):**
1. Owner opens sharing settings
2. Owner clicks "Generate Link"
3. Owner selects default permission: Viewer or Editor
4. Owner sets expiry (optional)
5. System generates link: `https://app/share/{diagramId}/{token}`
6. Owner copies link, shares externally
7. Recipient (must be authenticated) opens link
8. System validates token (not expired, not revoked)
9. System creates DiagramAccess(diagramId, recipientUserId, permission, grantedAt=now)
10. System redirects to diagram (UC-05)

**Postconditions:**
- DiagramAccess created
- User can access diagram with granted permission

**Alternative Flows:**
- 2a. Non-Owner attempts to share → System rejects (BR-19)
- 4a. Invitee not found → System shows error
- 8a. Token expired/revoked → System shows "Invalid link"
- 8b. Anonymous user → System redirects to login (DEC-04: no anonymous)

**Business Rules:** BR-01, BR-03, BR-04, BR-19, DEC-04

**Related:** UC-19, UC-21, CD-05, UI-06, COM-01

---

**UC-19: Change or Revoke Access Permissions** *(FULL DETAIL)*

**Actor:** Owner  
**Priority:** High

**Goal:** Modify or remove user access

**Trigger:** Owner wants to change collaboration permissions

**Preconditions:** User is Owner

**Main Flow (Change Permission):**
1. Owner opens sharing settings
2. Owner selects user from access list
3. Owner changes permission: Viewer ↔ Editor
4. System updates DiagramAccess.permission
5. If user currently in session and permission downgraded to Viewer:
   - System evicts membership from RAM cache (BR-33)
   - System forces disconnect participant (DEC-09)
   - System preserves SessionParticipant history (BR-15)
6. System shows success message

**Main Flow (Revoke Access):**
1. Owner opens sharing settings
2. Owner selects user from access list
3. Owner clicks "Revoke Access"
4. System confirms
5. Owner confirms
6. System deletes DiagramAccess record
7. If user currently in session:
   - System evicts membership from RAM cache
   - System forces disconnect (closes WebSocket, subscription ended)
   - System preserves SessionParticipant history
8. User can no longer access diagram

**Postconditions:**
- DiagramAccess updated or deleted
- If online: User disconnected
- SessionParticipant history preserved

**Alternative Flows:**
- 1a. Non-Owner attempts → System rejects (BR-19)
- 5a. Owner cancels → No revocation

**Business Rules:** BR-15, BR-19, BR-33, DEC-09

**Related:** UC-18, CD-06, UI-06, COM-01

---

**UC-21: Manage Diagram Settings** *(STANDARD)*

**Actor:** Owner  
**Priority:** Low

**Goal:** Configure diagram-level settings

**Trigger:** Owner opens settings

**Preconditions:** User is Owner

**Main Flow:**
1. Owner opens diagram settings
2. Owner configures:
   - `policyAllowsEditorSnapshot` (default: true, DEC-03)
   - `allowEditorRestore` (default: false, DEC-03)
   - Other diagram metadata (name, description)
3. System validates and saves settings
4. System shows success message

**Postconditions:** Diagram settings updated

**Business Rules:** BR-01, BR-19, DEC-03

**Related:** UC-17, UC-25, CD-19, UI-06

---

#### 3.3.5 Real-time Collaboration

---

**UC-07: Follow Real-Time Diagram Updates** *(STANDARD)*

**Actor:** Viewer  
**Priority:** High

**Goal:** See live updates from other editors

**Trigger:** Viewer has diagram open while others edit

**Preconditions:**
- Viewer has access
- Diagram open
- Viewer joined session (UC-09) or subscribed to updates

**Main Flow:**
1. Viewer's client subscribes to Yjs sync stream
2. Editor makes change (UC-13)
3. Server broadcasts transaction with serverSeq
4. Viewer's client receives transaction
5. Client validates seq (ordered buffer, BR-29)
6. Client applies transaction to local Y.Doc
7. Canvas updates to show change
8. Viewer sees remote cursors via ephemeral Awareness channel (BR-31, BR-36)

**Postconditions:** Viewer sees latest diagram state

**Alternative Flows:**
- 5a. Gap detected → Client requests REPLAY (UC-11)
- 8a. Viewer attempts to edit → Server rejects (BR-08, BR-09)

**Business Rules:** BR-08, BR-09, BR-16, BR-29, BR-31, BR-36

**Related:** UC-08, UC-13, CD-21, UI-04, COM-02

---

**UC-08: View Participants, Presence & Cursors** *(STANDARD)*

**Actor:** Viewer  
**Priority:** Medium

**Goal:** See who else is currently viewing/editing

**Trigger:** User joins session

**Preconditions:** Session active

**Main Flow:**
1. User joins session (UC-09)
2. User's client connects to Yjs Awareness (ephemeral channel, BR-34)
3. System broadcasts presence: {userId, color, role, connected}
4. Client displays participant list from Awareness (single source of truth, BR-34)
5. Other participants' cursors shown on canvas overlay (outside React/SVG, BR-36)
6. Cursor positions update 30-60/s via Awareness (coalesced rAF, no DB, no seq, BR-31)
7. When participant leaves: Awareness removes from list, cursor disappears

**Postconditions:** Participants visible, cursors displayed

**Alternative Flows:**
- 6a. Network congestion → Cursor updates coalesced/dropped (lossy, latest-wins)

**Business Rules:** BR-31, BR-33, BR-34, BR-36

**Related:** UC-07, UC-09, CD-09, UI-05, COM-02

---

**UC-09: Join Collaboration Session** *(FULL DETAIL)*

**Actor:** Viewer  
**Priority:** High  
**Status:** CONFIRMED

**Goal:** Enter collaborative editing session

**Trigger:** User opens diagram and wants to collaborate

**Preconditions:**
- User has access (BR-04)
- Diagram open (UC-05)

**Main Flow:**
1. User clicks "Join Collaboration" or auto-joins
2. System checks permission once at subscribe (BR-33): `PermissionChecker.canAccess(userId, diagramId)`
3. System caches membership in RAM: `(diagramId, userId) → {role, connected, checkedAt}`
4. System finds or creates DiagramSession:
   - Query existing Active session for diagramId (DEC-06, BR-20)
   - If Active session exists (including grace): Reuse
   - If no Active session: Create new DiagramSession(status=Active, startedAt=now)
   - Unique constraint on `activeDiagramId` prevents duplicates (§12.5)
5. System creates SessionParticipant(sessionId, userId, role=resolved, joinedAt=now, connectionStatus=Joined)
6. System loads or reuses LiveDocument:
   - If LiveDocument in RAM: Use existing
   - Else: Load from DB (Diagram.content + overlay tempSnapshot if newer)
   - Initialize Y.Doc, seed serverSeq from Diagram.serverSeq
7. Client sends JOIN handshake: `JOIN {clientId, lastSeq}` (BR-30)
8. Server responds:
   - If lastSeq still in ring-buffer: `REPLAY {transactions with serverSeq > lastSeq, ascending}`
   - Else: `RESYNC_FULL_STATE {snapshot, serverSeq}`
9. Client applies replay/resync, marks ready
10. Client connects to Awareness (presence/cursor, UC-08)
11. User can now edit (if Editor/Owner) or view (if Viewer)

**Postconditions:**
- SessionParticipant created
- DiagramSession Active (reused or new)
- LiveDocument on RAM
- Membership cached
- Client synchronized

**Alternative Flows:**
- 2a. No permission → System rejects (BR-04, BR-19)
- 4a. Race creating second Active session → Duplicate key, retry reuses existing
- 7a. Network disconnect → Client reconnects, retries JOIN (UC-11)

**Business Rules:** BR-04, BR-12-14, BR-20, BR-30, BR-33, DEC-06

**Related:** UC-10, UC-11, UC-13, CD-07, UI-05, COM-02

---

**UC-10: Leave Collaboration Session** *(STANDARD)*

**Actor:** Viewer  
**Priority:** High

**Goal:** Exit session while retaining access

**Trigger:** User clicks leave or closes browser

**Preconditions:** User in session

**Main Flow:**
1. User leaves (explicit or connection closed)
2. System records SessionParticipant: `leftAt=now`, `connectionStatus=Left`
3. System updates DiagramSession.lastActiveAt
4. System does NOT delete DiagramAccess (BR-15: leaving ≠ revoking)
5. If last participant (count=0):
   - Session remains Active, enters 2-minute grace period
   - LiveDocument stays on RAM
   - Rejoin within grace reuses this session (no new row, no version)
6. System broadcasts participant-left via Awareness
7. Client disconnects WebSocket/STOMP

**Postconditions:**
- SessionParticipant.leftAt recorded
- DiagramAccess preserved
- If last: Grace period starts

**Alternative Flows:**
- 5a. Owner forces end-session (UC-22) → Skip grace, immediate final flush + Ended

**Business Rules:** BR-14, BR-15, BR-20, DEC-06

**Related:** UC-09, UC-11, CD-10, UI-05, COM-02

---

**UC-11: Reconnect & Resynchronize State** *(FULL DETAIL)*

**Actor:** Viewer  
**Priority:** High  
**Status:** CONFIRMED (NFR-06)

**Goal:** Recover from temporary network interruption

**Trigger:** Network connection lost and restored

**Preconditions:** User was in session

**Main Flow:**
1. Client detects WebSocket disconnect
2. Client queues outgoing transactions locally (not sent yet)
3. Client attempts reconnect with exponential backoff
4. Connection restored
5. Client sends JOIN handshake: `JOIN {clientId, lastSeq}` (lastSeq = highest seq client applied)
6. Server checks:
   - Is session still Active (including grace)? Yes → Continue
   - Is lastSeq still in ring-buffer? Check bounds
7. If in ring-buffer and LiveDocument not evicted:
   - Server: `REPLAY {transactions with serverSeq in (lastSeq, currentSeq], ascending}`
   - Client maintains ordered buffer (BR-29)
   - Client applies transactions when seq == lastApplied + 1
   - Client deduplicates by seq/transactionId (including own ops)
8. If not in ring-buffer or LiveDocument evicted:
   - Server: `RESYNC_FULL_STATE {snapshot, currentServerSeq}`
   - Client replaces entire state
9. After handshake complete, client sends queued transactions
10. Client updates SessionParticipant.connectionStatus = Connected

**Postconditions:**
- State synchronized
- No lost updates (confirmed transactions preserved)
- Participant reconnected

**Alternative Flows:**
- 6a. Session Ended (grace expired) → Client re-joins as new session (UC-09)
- 7a. Gap detected during replay → Client requests `REQUEST_REPLAY {lastSeq}`
- 7b. Gap persists or timeout → Fall back to RESYNC_FULL_STATE

**Business Rules:** BR-29, BR-30, NFR-06

**Related:** UC-09, UC-10, CD-11, COM-02

---

**UC-13: Participate in Real-Time Collaborative Editing** *(FULL DETAIL)*

**Actor:** Editor  
**Priority:** High  
**Status:** CONFIRMED

**Goal:** Edit diagram simultaneously with others

**Trigger:** Editor in session makes changes

**Preconditions:**
- Editor has edit permission
- Session Active (UC-09)
- LiveDocument on RAM

**Main Flow:**
1. Editor performs edit (see UC-12 for edit types)
2. Editor client creates Yjs transaction with field-set changes (BR-25):
   - MOVE: set only `x`, `y` fields
   - Text/style: set only changed fields
   - CREATE: set all fields of new object
3. Transaction sent to Yjs sidecar via WebSocket binary
4. **Sidecar per-diagram lock acquired** (BR-21)
5. Sidecar calls Spring authz callback: `PermissionChecker.canEdit(userId, diagramId)` (checks RAM cache, BR-33)
6. If authorized:
   - Sidecar applies transaction to Y.Doc (Yjs CRDT merge by field, BR-26)
   - Sidecar assigns serverSeq (1 transaction = 1 seq, BR-28)
   - Sidecar writes transaction to RAM ring-buffer
   - **Sidecar broadcasts transaction with {serverSeq, clientId, transactionData} BEFORE releasing lock** (BR-21, BR-22)
7. If rejected: No seq, no broadcast, no increment (BR-22)
8. After broadcast (async, outside lock): FlushScheduler marks diagram dirty → triggers timers (UC-14)
9. Other participants' clients receive broadcast:
   - Validate seq via ordered buffer (BR-29)
   - Apply transaction to local Y.Doc
   - Update canvas
10. Conflict resolution (BR-26):
    - Different fields on same object: Both kept (Yjs merge)
    - Same field: Yjs CRDT resolves (not by seq)
    - Drag in progress: Rebase origin, keep delta (or cancel if object deleted remotely)

**Postconditions:**
- Change applied to LiveDocument
- serverSeq incremented
- Transaction broadcast to all participants
- Diagram marked dirty

**Alternative Flows:**
- 5a. Permission revoked → Server rejects, evicts membership, disconnects client (DEC-09)
- 6a. Viewer sends edit op → Server rejects (BR-08, BR-19)
- 10a. Object being dragged deleted remotely → Cancel drag, don't commit (BR-26)

**Business Rules:** BR-08, BR-16, BR-19, BR-21-22, BR-25-26, BR-28-29

**Related:** UC-12, UC-14, CD-08, UI-04, COM-02

---

**UC-22: Manage Collaboration Sessions & Participant Access** *(STANDARD)*

**Actor:** Owner  
**Priority:** Low

**Goal:** Administer active sessions

**Trigger:** Owner wants to manage who's in session

**Preconditions:** User is Owner

**Main Flow:**
1. Owner opens session management UI
2. System shows active sessions and participants
3. Owner can:
   - View participant list (SessionParticipant records)
   - Force end session (triggers final flush immediately, skips grace)
   - Remove participant (force disconnect)
4. System executes action
5. System shows updated status

**Postconditions:** Session/participants managed per Owner action

**Business Rules:** BR-01, BR-19

**Related:** UC-09, UC-10, CD-19, UI-05

---

#### 3.3.6 Version Management

---

**UC-14: Save Diagram Changes** *(FULL DETAIL)*

**Actor:** Editor  
**Priority:** High  
**Status:** CONFIRMED

**Goal:** Persist diagram changes to database

**Trigger:** Changes made to diagram

**Preconditions:** Editor has edit permission

**Main Flow (Automatic — Server-Side Flush):**
1. Editor makes changes (UC-12/UC-13)
2. Changes applied to LiveDocument on RAM, assigned serverSeq
3. **Dirty flush debounce (250-1000ms, default 500ms):**
   - FlushScheduler marks diagram dirty
   - After debounce: Serializes entire Y.Doc
   - Writes to `Diagram.content` with `@Version objectVersion` check (BR-23)
   - On success: Updates `Diagram.lastFlushedSeq`, `flushedAt`
   - On `OptimisticLockException`: Retry with backoff (3-5 times)
   - On retry exhausted: Keep dirty on RAM, next cycle retries
4. **Temp snapshot (every 5s when dirty):**
   - FlushScheduler serializes Y.Doc
   - Writes to `DiagramSession.tempSnapshot` (DB column, NOT DiagramVersion, BR-32, BR-37)
   - Updates `lastSnapshotAt`, `lastSnapshotSeq`
   - If same content as just flushed: Only update metadata (coalescing)
5. Changes do NOT create DiagramVersion (BR-17, BR-32)

**Main Flow (Manual Save — Optional, if endpoint kept):**
1. Editor clicks "Save"
2. If session Active: No-op or trigger immediate flush
3. If session not Active: Write whole content via FlushScheduler with `expectedVersion` + `expectedServerSeq` (BR-24)
4. If conflict (409): Prompt user to reload

**Postconditions:**
- Diagram.content updated (may lag RAM by flush window)
- tempSnapshot updated every 5s
- No DiagramVersion created

**Alternative Flows:**
- 3a. Flush fails → Retry bounded, show indicator, keep dirty
- 3b. Network partition during Active session → Flush queues, retries when restored
- 4a. Whole-content write conflicts with concurrent flush → 409, user reloads

**Business Rules:** BR-17, BR-20, BR-23-24, BR-32, BR-37

**Related:** UC-12, UC-13, UC-17, CD-12, STD-04

---

**UC-17: Create Version Snapshot** *(FULL DETAIL)*

**Actor:** Editor (if policy allows)  
**Priority:** High  
**Status:** CONFIRMED

**Goal:** Create immutable version checkpoint

**Trigger:** User clicks "Create Snapshot" OR system policy triggers

**Preconditions:**
- Editor has snapshot permission (default: allowed, Owner can disable via DEC-03)
- Diagram open

**Main Flow (Manual, source=MANUAL):**
1. Editor clicks "Create Snapshot"
2. System checks `Diagram.policyAllowsEditorSnapshot` (default: true)
3. If Editor and policy disabled → Reject
4. System calls `VersionService.createSnapshot(diagramId, userId, description)`
5. System creates DiagramVersion:
   - `versionNumber` = max(versionNumber) + 1
   - `snapshot` = serialize current LiveDocument (or Diagram.content if not Active)
   - `createdBy` = userId
   - `createdAt` = now
   - `source` = MANUAL
   - `sessionId` = current sessionId (if Active)
   - `serverSeq` = current serverSeq
6. System updates `Diagram.currentVersionId`
7. System shows success message

**Main Flow (Policy-Triggered, source=MANUAL):**
1. Timer or milestone condition met (e.g., every hour, or every 100 ops — PROPOSAL)
2. System calls `VersionService.createPolicySnapshot(diagramId)`
3. System creates DiagramVersion(source=MANUAL, createdBy=lastEditor or Owner)
4. Similar to manual flow, but no user confirmation

**Main Flow (System-Triggered Final Flush, source=FINAL_FLUSH):**
See UC-10 flow + §8.2 Layer C. This is NOT part of UC-17 actor-driven flow; it's a system consequence of grace expiry.

**Postconditions:** New DiagramVersion created

**Alternative Flows:**
- 2a. Editor forbidden by policy → System rejects, shows message
- 5a. Database error → System shows error, no version created

**Business Rules:** BR-10, BR-17, BR-32, DEC-03, DEC-07

**Related:** UC-14, UC-23, UC-25, CD-12, UI-07, COM-01

---

**UC-23: View Version History & Details** *(FULL DETAIL)*

**Actor:** Editor (DEC-02: read-only view)  
**Priority:** Medium

**Goal:** Browse diagram version history

**Trigger:** Editor opens version history

**Preconditions:**
- Editor has at least Editor permission (Viewer cannot view, DEC-02)
- Diagram has ≥1 version

**Main Flow:**
1. Editor clicks "Version History"
2. System queries DiagramVersion WHERE diagramId=X ORDER BY versionNumber DESC
3. System displays list:
   - versionNumber
   - createdAt, createdBy (user name)
   - description
   - source (MANUAL/FINAL_FLUSH/RESTORE)
   - sessionId (if applicable)
4. Editor selects version
5. System shows details:
   - Full metadata
   - Snapshot preview (rendered diagram)
6. Editor can compare (UC-24) or restore (UC-25, Owner only)

**Postconditions:** Version history displayed

**Alternative Flows:**
- 1a. Viewer attempts → System rejects (DEC-02)
- 2a. No versions → Empty list

**Business Rules:** BR-10, DEC-02

**Related:** UC-24, UC-25, CD-13, UI-07, COM-01

---

**UC-24: Compare Two Versions** *(FULL DETAIL)*

**Actor:** Editor  
**Priority:** Medium

**Goal:** See differences between versions

**Trigger:** Editor selects two versions to compare

**Preconditions:** Editor permission, ≥2 versions exist

**Main Flow:**
1. Editor opens version history (UC-23)
2. Editor selects version A and version B
3. System retrieves snapshots for A and B
4. System parses JSON according to Diagram Content Schema (§8.5)
5. System compares:
   - Objects added/removed/modified
   - Property changes (field-level diff)
6. System displays side-by-side or diff view
7. Editor reviews differences

**Postconditions:** Comparison shown

**Alternative Flows:**
- 3a. Snapshot corrupted → System shows error
- 4a. Schema version mismatch → System applies version-specific diff rules

**Business Rules:** BR-10, DEC-02

**Related:** UC-23, UC-25, CD-14, UI-07, COM-01

---

**UC-25: Restore Previous Version** *(FULL DETAIL)*

**Actor:** Owner (Editor if explicitly enabled, DEC-03)  
**Priority:** High  
**Status:** CONFIRMED

**Goal:** Revert diagram to historical version

**Trigger:** Owner decides to restore old version

**Preconditions:**
- User is Owner (or Editor with `allowEditorRestore=true`)
- Target version exists

**Main Flow:**
1. Owner opens version history (UC-23)
2. Owner selects version N
3. Owner clicks "Restore"
4. System checks restore permission:
   - If Owner: Always allowed
   - If Editor: Check `Diagram.allowEditorRestore` (default: false, DEC-03)
5. System shows confirmation: "This will create a new version. Version N and all subsequent versions will remain accessible."
6. Owner confirms
7. System performs 6-step restoration (§8.4, BR-18):
   a. Retrieve `DiagramVersion[N].snapshot`
   b. Verify permission (already checked step 4)
   c. **Create NEW DiagramVersion M:**
      - `versionNumber` = max + 1
      - `snapshot` = copy of version N snapshot
      - `source` = RESTORE
      - `sessionId` = version N's sessionId (provenance)
      - `createdBy` = userId (restorer)
      - `createdAt` = now
   d. Apply snapshot content to LiveDocument (if Active):
      - Acquire per-diagram lock
      - Replace Y.Doc content
      - Assign new serverSeq
      - Broadcast BEFORE releasing lock
   e. Update `Diagram.content` and `currentVersionId=M` via FlushScheduler
   f. Broadcast restored state to active participants
8. System shows success: "Restored to version N as new version M"
9. Version N, and all versions between N and M, **remain in database** (BR-11)

**Postconditions:**
- New version M created with content of N
- All historical versions preserved
- If Active: Participants see restored content

**Alternative Flows:**
- 4a. Editor without flag → System rejects
- 6a. Owner cancels → No restoration
- 7d. Lock acquisition fails → Retry, then error

**Business Rules:** BR-11, BR-18, DEC-03

**Related:** UC-23, UC-24, CD-15, UI-07, COM-01

---

## 4. System Interfaces

### 4.1 User Interfaces (UI-01 to UI-08)

**UI-01: Authentication/Account** (UC-01)  
Email + password login form; session management (PROPOSAL)

**UI-02: Dashboard/Workspace List + Search** (UC-02, UC-03)  
Diagram list with role badges (Owner/Editor/Viewer), search bar, filters

**UI-03: Create Diagram Dialog** (UC-04)  
Diagram type selector (8 types from registry), name/description inputs

**UI-04: Diagram Editor** (UC-05, UC-06, UC-12, UC-13, UC-07)  
- Canvas with shapes, connectors, properties panel
- Toolbar: add/move/resize/rotate/delete, style, zoom, undo/redo
- **Remote cursors:** Overlay DOM layer, `pointer-events:none`, `transform: translate3d()` via rAF (BR-36)
- **Viewer mode:** Edit controls disabled, server-side check remains (BR-19)
- **Status indicators:** AutoSave status (Clean/Dirty/Flushing/Failed from STD-04)

**UI-05: Presence/Collaboration Panel** (UC-08, UC-09, UC-10)  
- Online participant list from Yjs Awareness (single source, BR-34)
- Connection status per participant
- Join/Leave buttons

**UI-06: Sharing & Access Panel** (UC-18, UC-19, UC-21)  
Owner-only: invite form, access list with permission dropdowns, generate link, settings

**UI-07: Version History Panel** (UC-23, UC-24, UC-25)  
Version list, detail view, compare UI, restore confirmation dialog

**UI-08: Import/Export Dialogs** (UC-15, UC-16)  
File picker (import), format selector (export)

### 4.2 Software Interfaces (SW-01 to SW-04)

**SW-01: Web Browser** (NFR-07)  
Modern browsers (Chrome 90+, Firefox 88+, Safari 14+, Edge 90+) — PROPOSAL, finalized Phase C

**SW-02: Persistence Store** (MySQL 8.0+)  
- Six core entities + v1.2 columns (§5.x, §12.5)
- Accessed via Spring Data JPA
- **Flyway migrations:** Explicit DDL, dedupe-before-UNIQUE

**SW-02 (continued): Collaboration Sidecar** (Node.js + Yjs)  
- Hocuspocus/y-websocket style sidecar
- Holds Y.Doc/LiveDocument on RAM
- Calls Spring authz callback before accepting transactions
- Not an external system in production sense (co-deployed), but separate process

**SW-03: File/Object Storage** (Optional, PROPOSAL)  
For large snapshots or exports; v1 may store in DB

**SW-04: Diagram Type Registry**  
Plugin interface for extensible diagram types (NFR-08)

### 4.3 Hardware Interfaces (HW-01 to HW-02)

**HW-01: Client Workstation**  
Standard PC/laptop with keyboard, mouse, display; browser support

**HW-02: Hosting Infrastructure**  
Server hardware (physical or VM) for Spring Boot, MySQL, Node.js sidecar

### 4.4 Communication Interfaces (COM-01 to COM-04)

**COM-01: REST HTTPS** (Client ↔ Spring)  
CRUD operations, sharing, version management  
Base: `/api/diagrams`, `/api/users`, `/api/versions`, `/api/access`

**COM-02: WebSocket Binary** (Client ↔ Sidecar)  
Hocuspocus/y-websocket protocol for Yjs sync + Awareness (presence/cursor/drag ephemeral)  
Endpoint: `wss://host:1234`

**COM-02 (continued): STOMP WebSocket** (Client ↔ Spring)  
Presence/flush notifications ONLY; not for ops (BR-20)  
Topics: `/topic/presence/{diagramId}`, `/topic/flush/{diagramId}`

**COM-03: Synchronization Protocol** (Yjs-based, CONFIRMED v1.2)  
- Yjs binary updates for field-level CRDT merge
- serverSeq for total order, gap detection, replay/resync
- Not Socket.IO; not "STOMP for ops"

**COM-04: Email/Notifications** (PROPOSAL, out of scope unless decided)  
Invite emails (DEC-04 link sharing is primary)

## 5. Non-Functional Requirements (NFR-01 to NFR-10)

**NFR-01: Responsive Interaction**  
Editor must respond to user input without perceivable lag. Remote cursor overlay must be smooth (rAF, no React rerender, BR-36).  
**Verification:** Profiler confirms no setState/SVG render on cursor move.

**NFR-02: Real-Time Update Latency <500ms (p95)**  
Under normal stable network, updates propagate to other clients in <500ms (p95).  
**Verification:** Load test with 100 WS clients, E2E latency metrics (§11.3).  
**Status:** CONFIRMED (only <500ms p95 is verified budget; p50/p99 are observations, not commitments).

**NFR-03: Multiple Concurrent Participants**  
System must support multiple users editing simultaneously without data loss.  
**Verification:** Load test 100 WS clients, concurrent same-object test (§11.4).  
**Note:** v1.2 does NOT commit to specific max user count; "100 clients" is load test scale for NFR-02, not a product capacity promise.

**NFR-04: Authorized Access Only**  
All operations checked server-side (BR-19); no client-only permission enforcement.  
**Verification:** Viewer-write and non-Owner-share tests rejected at server.

**NFR-05: Preserve Historical Versions**  
Restoration must not overwrite or delete old versions (BR-11, BR-18).  
**Verification:** Restore V2 between V1-V4 → V5 created, V3/V4 still queryable.

**NFR-06: Recover from Temporary Network Interruptions**  
Reconnect handshake (JOIN{lastSeq} → REPLAY/RESYNC) must not lose confirmed updates.  
**Verification:** Kill/reconnect test, gap test, fault test §11.4.

**NFR-07: Modern Browser Support**  
Chrome 90+, Firefox 88+, Safari 14+, Edge 90+ (PROPOSAL, finalized Phase C).

**NFR-08: Extensible Diagram Types**  
Add new types via registry without redesigning editor core.  
**Verification:** Register 9th type, verify editor loads it.

**NFR-09: Structured Editable Storage**  
Diagram content in JSON, round-trip load/edit/save without corruption.  
**Verification:** Round-trip test with complex diagram.

**NFR-10: Consistency Under Concurrency**  
Concurrent edits must converge without lost updates (BR-21-22, BR-26).  
**Verification:** Concurrent same-object test, field merge/rebase test (§11.4).

## 6. Quality Attributes (Q1-Q6)

| ID | Attribute | Priority | Scenario |
|---|---|---|---|
| **Q1** | Real-time Performance | High | Stimulus: Editor moves shape. Response: Other clients see update <500ms (p95). Measure: E2E latency. |
| **Q2** | Security/Authorization | High | Stimulus: Viewer sends edit op. Response: Server rejects, no state change. Measure: 100% rejection. |
| **Q3** | Consistency & Data Integrity | High | Stimulus: Two Editors edit same field. Response: Yjs merge, no lost update. Measure: Final state includes both changes (or deterministic CRDT winner). |
| **Q4** | Availability/Recoverability | Medium | Stimulus: Network disconnect 30s. Response: Reconnect, REPLAY, no data loss. Measure: All confirmed ops present. |
| **Q5** | Extensibility | Medium | Stimulus: Add new diagram type. Response: Register config, editor loads. Measure: No code change to editor core. |
| **Q6** | Usability/Portability | Medium | Stimulus: User on Chrome/Firefox/Safari. Response: Full functionality. Measure: Cross-browser test pass. |

## 7. Glossary

See [01-business-requirements.md](01-business-requirements.md) §9 for complete glossary.

## 8. Approval

| Role | Name | Signature | Date |
|---|---|---|---|
| Requirements Lead | TBD | | |
| System Analyst | TBD | | |
| Project Manager | TBD | | |

---

**Next Document:** [03-analysis-model.md](03-analysis-model.md) — Static & Dynamic Analysis
