# Document 03: Analysis Model

**Project:** Diagram Interaction & Collaboration System (DICS)  
**Version:** 1.2  
**Last Updated:** 2024-12-16

## 1. Introduction

### 1.1 Purpose

This document presents the analysis model for DICS, covering both static structure (entity classes, boundary classes, control classes) and dynamic behavior (communication diagrams, state diagrams, activity diagrams). The analysis model bridges requirements (Document 02) and design (Document 04).

### 1.2 Scope

**Phase B Analysis Modeling** per COMET methodology:
- **Item 7.a — Static Analysis:** Entity classes, context diagram, boundary classes, control classes, class inventory
- **Item 7.b — Dynamic Analysis:** Communication diagrams (CD-01 to CD-21), state diagrams (STD-01 to STD-05), activity diagrams (ACT-01 to ACT-03)

### 1.3 References

- [DIS_Master_Project_Context.md](../DIS_Master_Project_Context.md) v1.2 — §5–7 (entities), §9 (collaboration rules), §13 (UML design requirements)
- [plan.md](../plan.md) — Items 7.a and 7.b, decision table DEC-01 to DEC-10
- [01-business-requirements.md](01-business-requirements.md) — Business processes BP-1 to BP-5
- [02-software-requirements.md](02-software-requirements.md) — Use cases UC-01 to UC-25

## 2. Static Analysis Model (Item 7.a)

### 2.1 Entity Class Diagram (D2a-03)

**Diagram:** `diagrams/analysis/classes/DICS-B-CLS-03-Entity.drawio`

#### 2.1.1 Six Core Entities

The system is built on **exactly six core entities** (§14.16, §14.19). `Diagram` is the central entity.

| Entity | Attributes | Responsibility |
|---|---|---|
| **User** | `userId` (PK), `fullName`, `email`, `passwordHash`, `createdAt` | Authenticated account holder; owns diagrams; participates in sessions; receives access grants; creates versions |
| **Diagram** | `diagramId` (PK), `ownerId` (FK→User), `name`, `description`, `diagramType`, `content` (JSON), `currentVersionId` (FK→DiagramVersion), `createdAt`, `updatedAt`, `serverSeq`, `lastFlushedSeq`, `flushedAt`, `objectVersion` (@Version) | Current working state of a diagram; connects versions, sessions, and access grants |
| **DiagramVersion** | `versionId` (PK), `diagramId` (FK→Diagram), `versionNumber`, `snapshot` (JSON), `createdBy` (FK→User), `description`, `createdAt`, `sessionId` (FK→DiagramSession), `serverSeq`, `source` (MANUAL/FINAL_FLUSH/RESTORE) | Immutable historical checkpoint; supports history/compare/restore |
| **DiagramSession** | `sessionId` (PK), `diagramId` (FK→Diagram), `status` (Created/Active/Ended), `startedAt`, `endedAt`, `lastActiveAt`, `tempSnapshot` (JSON), `lastSnapshotAt`, `lastSnapshotSeq`, `flushedSeq`, `flushedAt`, `activeDiagramId` (generated, UNIQUE when Active), `finalFlushSessionId` (UNIQUE) | One collaborative work episode on a diagram; lifecycle management |
| **SessionParticipant** | `participantId` (PK), `sessionId` (FK→DiagramSession), `userId` (FK→User), `role` (snapshot: Owner/Editor/Viewer), `joinedAt`, `leftAt`, `connectionStatus` (Joined/Connected/Disconnected/Left) | Participation history and connection state; belongs to exactly one User and one Session |
| **DiagramAccess** | `accessId` (PK), `diagramId` (FK→Diagram), `userId` (FK→User), `permission` (Viewer/Editor), `grantedAt` | Persistent permission grant; different from SessionParticipant (has access ≠ currently online) |

#### 2.1.2 Relationships and Cardinalities

```
User 1 ──owns──> 0..* Diagram {exactly one owner per Diagram}
User 1 ──creates──> 0..* DiagramVersion
User 1 ──participates-in──> 0..* SessionParticipant
User 1 ──receives──> 0..* DiagramAccess

Diagram 1 ──has──> 0..* DiagramVersion
Diagram 1 ──has──> 0..* DiagramSession
Diagram 1 ──grants──> 0..* DiagramAccess
Diagram 1 ──references-current──> 0..1 DiagramVersion

DiagramSession 1 ──contains──> 0..* SessionParticipant
```

#### 2.1.3 Key Domain Distinctions (§7)

**Mandatory terminology clarifications:**

1. **Diagram vs DiagramVersion:** `Diagram` is the "living document" (current working state). `DiagramVersion` is an immutable historical snapshot. AutoSave does NOT create versions (BR-17).

2. **DiagramSession vs DiagramVersion:** Session tracks who is online editing. Version is a saved checkpoint. They are independent (BR-17).

3. **SessionParticipant vs DiagramAccess:** `SessionParticipant` records a specific participation instance (join/leave history). `DiagramAccess` is persistent permission. Leaving a session does NOT revoke access (BR-15).

4. **Owner vs DiagramAccess:** Owner is recorded via `Diagram.ownerId`. Owner does NOT have a redundant `DiagramAccess` row (§5.6).

5. **LiveDocument vs Diagram.content (v1.2):** LiveDocument is the RAM-resident working state on the collaboration sidecar during an Active session. `Diagram.content` is the persisted flushed state, which may lag behind LiveDocument by up to one flush window (250-1000ms). Cold-load overlays `DiagramSession.tempSnapshot` if `lastSnapshotSeq > lastFlushedSeq`.

6. **serverSeq (v1.2):** Monotonic sequence number assigned per diagram to each accepted Yjs transaction. Provides total order for gap detection, replay, and resynchronization. Persisted in `Diagram.serverSeq`.

7. **Ephemeral channel (v1.2):** Yjs Awareness channel for cursor/drag/presence. No `serverSeq`, no DB persistence, no flush, no replay. Latest-wins, coalesced rAF rendering.

8. **Grace period (v1.2, DEC-06):** 2-minute window after last participant leaves. Session remains Active, LiveDocument stays in RAM. Rejoin within grace reuses the same session (no new row, no version created). Grace expiry triggers final flush.

**Entity Class Diagram Notes:**

- Attributes shown in box follow DEC-10: own-attributes only; FKs shown via association arrows
- Exception: `ownerId` and `currentVersionId` shown in italics/dashed with footnote referencing the association
- `diagramType` is an attribute/enum key (references DiagramTypeRegistry), NOT a 7th entity
- Full FK mapping in footnote for ERD-01 reference

**Constraints:**
- BR-01: Each Diagram has exactly one Owner (User)
- BR-17: AutoSave ≠ Snapshot (dirty flush and temp snapshot do NOT create DiagramVersion)
- BR-18: Restore creates a NEW version (never overwrites existing versions)
- DEC-06: Exactly one Active DiagramSession per Diagram at any time (including grace period)

---

### 2.2 Context Diagram (D2a-01)

**Diagram:** `diagrams/analysis/classes/DICS-B-CLS-01-Context.drawio`

#### 2.2.1 System Boundary

**System:** Diagram Interaction & Collaboration System (DICS)

**Internal Subsystems (5 modules):**
1. **M1 — Diagram Editing:** Create, edit content, type selection, operations
2. **M2 — Diagram Storage:** Save, load, search, delete, structured storage
3. **M3 — Sharing & Access Control:** Share, invite, grant/revoke permissions
4. **M4 — Real-time Collaboration:** Join/leave sessions, presence, cursor, synchronization
5. **M5 — Version Management:** Snapshot, history, compare, restore

#### 2.2.2 External Actors and Systems

**Actors (with generalization hierarchy):**
- `User` (base authenticated role)
  - `Viewer` (read-only access to specific diagrams)
    - `Editor` (edit access to specific diagrams)
      - `Owner` (owns specific diagrams)

**External Systems (PIM names, dashed boxes):**
- **Web Browser Client:** Modern browser running React frontend
- **Persistence Store:** Relational database (MySQL in PSM)
- **Collaboration Sidecar:** Node.js service holding LiveDocument (Y.Doc), applies Yjs transactions under per-diagram lock, assigns serverSeq, broadcasts (Hocuspocus/y-websocket in PSM)
- **File/Object Storage:** Optional for large snapshots/exports (PROPOSAL)

**Data Flows:**
- User ↔ DICS: Authentication, diagram operations, collaboration, version operations
- DICS ↔ Web Browser Client: UI rendering, user input
- DICS ↔ Persistence Store: CRUD operations, flush, queries
- DICS ↔ Collaboration Sidecar: Authorization callback, flush delegation, LiveDocument management
- DICS ↔ File/Object Storage: Snapshot storage, export (optional)

**Technology-Agnostic Rule:** This context diagram uses PIM (Platform-Independent Model) terminology. Specific product names (MySQL, Hocuspocus, Spring Boot) appear only in PSM artifacts (Phase C, Item 13).

---

### 2.3 Boundary Class Diagram (D2a-02)

**Diagram:** `diagrams/analysis/classes/DICS-B-CLS-02-Boundary.drawio`

#### 2.3.1 Boundary Classes (13 classes)

Boundary classes represent UI components and system interfaces. Each boundary class is stereotyped `<<boundary>>`.

| Boundary Class | Use Cases | Responsibility | Key Operations |
|---|---|---|---|
| `LoginSessionPage` | UC-01 | Authentication UI | `displayLoginForm()`, `submitCredentials()`, `showError()` |
| `DiagramListWorkspacePage` | UC-02, UC-03 | Dashboard, diagram list, search | `displayDiagramList()`, `showSearchResults()`, `filterByRole()` |
| `DiagramTypeSelectorUI` | UC-04 | Type selection dialog | `displayTypeOptions()`, `selectType()`, `validateType()` |
| `DiagramEditorPage` | UC-04, UC-05, UC-06, UC-12, UC-14 | Main editor canvas and toolbar | `renderCanvas()`, `displayToolbar()`, `handleShapeOperation()`, `showZoomControls()` |
| `ShareAccessSettingsUI` | UC-18, UC-21 | Sharing panel (Owner only) | `displayAccessList()`, `showInviteForm()`, `displaySettings()` |
| `GrantAccessDialog` | UC-18, UC-19 | Invite/change permission dialog | `showInviteDialog()`, `selectPermission()`, `generateShareLink()`, `confirmRevoke()` |
| `CollaborationSessionUI` | UC-09, UC-10, UC-22 | Session join/leave controls | `showJoinButton()`, `displayLeaveOption()`, `showSessionAdmin()` |
| `PresencePanelUI` | UC-08 | Online participants list | `displayParticipants()`, `updateConnectionStatus()`, `showRoleBadges()` |
| `ParticipantCursorLayer` | UC-07, UC-08 | Remote cursor/drag overlay | `renderRemoteCursor()`, `updateCursorPosition()`, `showDragGhost()` |
| `AutoSaveStatusIndicator` | UC-14 | AutoSave status display | `showStatus()` (Clean/Dirty/Flushing/Failed) |
| `VersionHistoryUI` | UC-23 | Version list and details | `displayVersionList()`, `showVersionDetail()`, `previewSnapshot()` |
| `VersionCompareUI` | UC-24 | Side-by-side comparison | `displayComparison()`, `highlightDifferences()` |
| `RestoreVersionDialog` | UC-25 | Restore confirmation | `showRestoreWarning()`, `confirmRestore()` (creates new version) |

#### 2.3.2 Mapping to Interface Descriptions

| UI Spec | Boundary Classes |
|---|---|
| UI-01 Authentication/Account | `LoginSessionPage` |
| UI-02 Dashboard/Workspace List | `DiagramListWorkspacePage` |
| UI-03 Create Diagram Dialog | `DiagramTypeSelectorUI` |
| UI-04 Diagram Editor | `DiagramEditorPage`, `ParticipantCursorLayer` |
| UI-05 Presence/Collaboration Panel | `CollaborationSessionUI`, `PresencePanelUI` |
| UI-06 Sharing & Access Panel | `ShareAccessSettingsUI`, `GrantAccessDialog` |
| UI-07 Version History Panel | `VersionHistoryUI`, `VersionCompareUI`, `RestoreVersionDialog` |
| UI-08 Import/Export Dialogs | `DiagramEditorPage` (actions) |

#### 2.3.3 Critical Design Notes

**ParticipantCursorLayer (NFR-01, BR-36):**
- Remote cursor rendering uses DOM overlay with `transform: translate3d()` via `requestAnimationFrame`
- **Outside React state/SVG rendering** to avoid re-rendering entire canvas on each cursor move
- Cursor updates stream at 30-60 FPS via ephemeral Awareness channel
- Server-side: **0 database queries** for cursor handler (ephemeral, no serverSeq, no flush, no replay)
- Database writes only occur for session events (join/leave/reconnect → `SessionParticipant`)
- In-progress drag streams ephemeral ghost; transaction with serverSeq created **only when mouse released**

**AutoSaveStatusIndicator (STD-04):**
- Reflects server-side flush state: Clean, Dirty, Flushing, Failed
- Does NOT reflect whole-content writes from client (client writes prohibited during Active session)

---

### 2.4 Control Class Hierarchy (D2a-04)

**Diagram:** `diagrams/analysis/classes/DICS-B-CLS-04-Control.drawio`

#### 2.4.1 Control Classes by Module

Control classes contain business logic and coordinate between boundary and entity classes. Each is stereotyped `<<control>>`.

**Root:** `DICS Control Layer`

**[M1 — Diagram Editing]**
- `DiagramEditorController`: Create, open, edit, save coordination
- `CanvasController`: Object operations (add/move/resize/rotate/delete, connect, style, undo/redo); operations sent as field-sets (MOVE sends only x,y)
- `DiagramTypeRegistry`: Maps typeId → shapes/connectors/rules; extensibility (NFR-08)
- `DiagramObjectController`: Shape/connector property editing by field

**[M2 — Diagram Storage]**
- `DiagramStorageService`: Save, load, update, search, delete; delegates AutoSave to `AutoSaveService`
- `PersistenceGateway`: PIM abstraction for Persistence Store/file storage access

**[M3 — Sharing & Access Control]**
- `AccessService`: Share, invite, grant, change, revoke; create/redeem share links (DEC-04); when revoking/downgrading: evict membership cache + force-disconnect affected participant
- `PermissionChecker`: Resolve effective role (Owner/Editor/Viewer/User with cumulative inheritance); check authorization for all operations (BR-19); for real-time: check once at subscribe → load RAM membership cache (no DB query per operation)
- `DiagramAccessController`: CRUD for `DiagramAccess` entity

**[M4 — Real-time Collaboration]**
- `CollaborationService`: Get-or-create Active session (exactly one Active per Diagram including grace, DEC-06); join, leave; on grace expiry
- `SessionParticipantService`: Manage participation history (`joinedAt`, `leftAt`, `connectionStatus`)
- `SynchronizationService`: PIM name "concurrent-state synchronization"; authz callback → per-diagram lock → apply field-set → assign `serverSeq` → ring-buffer → broadcast before lock release; handles JOIN handshake (REPLAY/RESYNC), gap detection, conflict resolution
- `PresenceService`: Presence/cursor/drag ephemeral channel; RAM membership cache is authz truth; not on durable operation path

**[M5 — Version Management]**
- `VersionService`: Create snapshot (manual + policy DEC-07 + final flush on grace expiry); history, compare, restore (creates new version via LiveDocument)
- `AutoSaveService`: Canonical Phase B name; **delegates all writing to server-side flush single-writer** (does not directly write `Diagram.content` or `tempSnapshot`); does NOT create versions (BR-17); runtime Phase C name appears in §8.2 design

**[Cross-Cutting]**
- `AuthenticationController`: Basic account/session (UC-01)
- `DiagramControllerFacade`: Single entry point from boundary; **always calls `PermissionChecker` before** delegating to control modules

#### 2.4.2 State-Dependent Control Objects

Control objects marked for state diagrams (Item 7.b.2):
- `CollaborationService` → STD-01 (DiagramSession states)
- `SessionParticipantService` → STD-02 (SessionParticipant states)
- `SynchronizationService` → STD-03 (Synchronization states)
- `AutoSaveService` → STD-04 (AutoSave states)
- `VersionService` → STD-05 (Version/Restore states)

#### 2.4.3 Canonical Naming (GATE-B1 enforcement)

**These are the ONLY valid control class names for Phase B:**

✅ Allowed:
- `AccessService`, `CollaborationService`, `SynchronizationService`, `VersionService`, `AutoSaveService`
- `DiagramStorageService`, `SessionParticipantService`, `PresenceService`
- All classes listed in §2.4.1

❌ Deprecated/Forbidden:
- `AccessController` → use `AccessService`
- `CollaborationController` → use `CollaborationService`
- `SynchronizationController` → use `SynchronizationService`
- `VersionController` → use `VersionService`
- `AutoSaveController` → use `AutoSaveService`
- Any runtime classes from Master §13.4 (e.g., `FlushScheduler`, `LiveDocument`, `RingBuffer`) — these appear only in Phase C design, not Phase B analysis

**Rule:** All Communication Diagrams, State Diagrams, and analysis documents must use only the canonical names above. GATE-B1 rejects any name not in the approved catalogue.

---

### 2.5 Class Inventory (D2a-05)

**Complete inventory table with traceability:**

| # | Class | Stereotype | Module | Use Cases | Responsibility | Key Attributes | Key Operations |
|---|---|---|---|---|---|---|---|
| 1 | User | entity | — | All | Authenticated account holder | userId (PK), fullName, email, passwordHash, createdAt | authenticate(), updateProfile() |
| 2 | Diagram | entity | M1, M2 | UC-02 to UC-06, UC-12, UC-14 to UC-16, UC-20 | Current diagram state | diagramId (PK), ownerId (FK), name, description, diagramType, content (JSON), currentVersionId (FK), createdAt, updatedAt, serverSeq, lastFlushedSeq, flushedAt, objectVersion | — |
| 3 | DiagramVersion | entity | M5 | UC-17, UC-23 to UC-25 | Immutable snapshot | versionId (PK), diagramId (FK), versionNumber, snapshot (JSON), createdBy (FK), description, createdAt, sessionId (FK), serverSeq, source | — |
| 4 | DiagramSession | entity | M4 | UC-09 to UC-11, UC-22 | Collaboration session | sessionId (PK), diagramId (FK), status, startedAt, endedAt, lastActiveAt, tempSnapshot (JSON), lastSnapshotAt, lastSnapshotSeq, flushedSeq, flushedAt, activeDiagramId (generated), finalFlushSessionId | — |
| 5 | SessionParticipant | entity | M4 | UC-08 to UC-11, UC-19, UC-22 | Participation record | participantId (PK), sessionId (FK), userId (FK), role (snapshot), joinedAt, leftAt, connectionStatus | — |
| 6 | DiagramAccess | entity | M3 | UC-18, UC-19 | Permission grant | accessId (PK), diagramId (FK), userId (FK), permission, grantedAt | — |
| 7 | LoginSessionPage | boundary | Auth | UC-01 | Login UI | — | displayLoginForm(), submitCredentials(), showError() |
| 8 | DiagramListWorkspacePage | boundary | M2 | UC-02, UC-03 | Dashboard | — | displayDiagramList(), showSearchResults(), filterByRole() |
| 9 | DiagramTypeSelectorUI | boundary | M1 | UC-04 | Type selection | — | displayTypeOptions(), selectType(), validateType() |
| 10 | DiagramEditorPage | boundary | M1, M2 | UC-04 to UC-06, UC-12, UC-14 to UC-16 | Main editor | — | renderCanvas(), displayToolbar(), handleShapeOperation() |
| 11 | ShareAccessSettingsUI | boundary | M3 | UC-18, UC-21 | Sharing panel | — | displayAccessList(), showInviteForm() |
| 12 | GrantAccessDialog | boundary | M3 | UC-18, UC-19 | Grant/revoke dialog | — | showInviteDialog(), selectPermission(), confirmRevoke() |
| 13 | CollaborationSessionUI | boundary | M4 | UC-09, UC-10, UC-22 | Session controls | — | showJoinButton(), displayLeaveOption() |
| 14 | PresencePanelUI | boundary | M4 | UC-08 | Participants list | — | displayParticipants(), updateConnectionStatus() |
| 15 | ParticipantCursorLayer | boundary | M4 | UC-07, UC-08 | Cursor overlay | — | renderRemoteCursor(), updateCursorPosition() |
| 16 | AutoSaveStatusIndicator | boundary | M5 | UC-14 | Status display | — | showStatus() |
| 17 | VersionHistoryUI | boundary | M5 | UC-23 | Version list | — | displayVersionList(), showVersionDetail() |
| 18 | VersionCompareUI | boundary | M5 | UC-24 | Comparison view | — | displayComparison(), highlightDifferences() |
| 19 | RestoreVersionDialog | boundary | M5 | UC-25 | Restore confirm | — | showRestoreWarning(), confirmRestore() |
| 20 | DiagramEditorController | control | M1 | UC-04, UC-05, UC-12, UC-14 | Edit coordination | — | createDiagram(), openDiagram(), saveDiagram() |
| 21 | CanvasController | control | M1 | UC-12 | Canvas operations | — | addShape(), moveShape(), resizeShape(), deleteShape(), connect(), styleObject(), undo(), redo() |
| 22 | DiagramTypeRegistry | control | M1 | UC-04, UC-15 | Type management | — | getType(id), listTypes(), validateAgainstRules() |
| 23 | DiagramObjectController | control | M1 | UC-12 | Object properties | — | updateProperties(), setFieldValue() |
| 24 | DiagramStorageService | control | M2 | UC-02, UC-03, UC-05, UC-14, UC-20 | Storage operations | — | save(), load(), searchOwnedAndGranted(), deleteDiagram() |
| 25 | PersistenceGateway | control | M2 | All DB operations | DB abstraction | — | query(), persist(), delete() |
| 26 | AccessService | control | M3 | UC-18, UC-19, UC-21 | Access control | — | shareDiagram(), inviteUser(), grantAccess(), changePermission(), revokeAccess(), redeemShareLink(), evictMembership(), forceDisconnectParticipant() |
| 27 | PermissionChecker | control | M3 | All | Authorization | — | canEdit(), canShare(), canRestore(), assertAuthorized(), isOwner(), isEditor(), isViewer(), checkMembershipAtSubscribe() |
| 28 | DiagramAccessController | control | M3 | UC-18, UC-19 | Access CRUD | — | createAccess(), updateAccess(), deleteAccess() |
| 29 | CollaborationService | control | M4 | UC-09, UC-10, UC-22 | Session lifecycle | — | getOrCreateActiveSession(), joinSession(), leaveSession(), onGraceExpired() |
| 30 | SessionParticipantService | control | M4 | UC-09 to UC-11, UC-19 | Participant mgmt | — | createParticipant(), recordJoin(), recordLeave(), updateConnectionStatus() |
| 31 | SynchronizationService | control | M4 | UC-07, UC-11, UC-13 | Real-time sync | — | authorizeOnceAtSubscribe(), applyFieldSetUnderLock(), assignServerSeq(), appendToRingBuffer(), broadcastInLock(), handleJoinHandshake(), handleGap(), resolveConflict() |
| 32 | PresenceService | control | M4 | UC-08 | Presence/cursor | — | updatePresence(), updateCursor(), streamDragGhost() |
| 33 | VersionService | control | M5 | UC-17, UC-23 to UC-25 | Version mgmt | — | createSnapshot(), createPolicySnapshot(), createFinalFlushVersionIfChanged(), listHistory(), getVersionDetail(), compare(), restoreAsNewVersion() |
| 34 | AutoSaveService | control | M5 | UC-14 | AutoSave delegate | — | delegateToServerSideFlush() |
| 35 | AuthenticationController | control | Auth | UC-01 | Authentication | — | login(), logout(), validateCredentials() |
| 36 | DiagramControllerFacade | control | — | All | Entry point | — | route(), checkPermission() |

**Traceability Matrix: UC → Classes**

(Matrix showing each UC-01 to UC-25 mapped to Boundary + Control + Entity classes involved — omitted for brevity; full matrix in GATE-B1 checklist)

---

## 3. Dynamic Analysis Model (Item 7.b)

### 3.1 Communication Diagrams (CD-01 to CD-21)

Communication Diagrams show object interactions and message sequences. All diagrams follow these conventions:
- Actor at lowest authorized role (from UC diagram)
- Lifelines use canonical class names from inventory (D2a-05)
- Messages numbered with operation names matching inventory
- Alternative flows include BR/NFR guards
- State impact noted for each diagram

**Diagram Directory:** `diagrams/analysis/communication/`

#### 3.1.1 CD-01: Create Diagram (UC-04)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-01-CreateDiagram.drawio`

**Actor:** User  
**Participants:** `DiagramTypeSelectorUI`, `DiagramEditorController`, `PermissionChecker`, `DiagramTypeRegistry`, `DiagramStorageService`, `Diagram`, `PersistenceGateway`

**Main Flow:**
1. User → `DiagramTypeSelectorUI`: select diagram type
2. `DiagramTypeSelectorUI` → `DiagramTypeRegistry`: validateType(typeId)
3. `DiagramTypeRegistry` → `DiagramTypeSelectorUI`: valid
4. `DiagramTypeSelectorUI` → `DiagramEditorController`: createDiagram(name, typeId, userId)
5. `DiagramEditorController` → `Diagram`: new Diagram(ownerId=userId, type, content=emptyStructure)
6. `DiagramEditorController` → `DiagramStorageService`: save(diagram)
7. `DiagramStorageService` → `PersistenceGateway`: persist(diagram)
8. `PersistenceGateway` → `DiagramStorageService`: success
9. `DiagramStorageService` → `DiagramEditorController`: diagramId
10. `DiagramEditorController` → `DiagramTypeSelectorUI`: openEditor(diagramId)

**Alternative Flows:**
- 2a. Invalid type → `DiagramTypeRegistry` rejects, user must reselect
- 7a. Persistence failure → show error, rollback

**Business Rules:** BR-01 (creator becomes Owner)

**State Impact:** None (no session/version created yet; DiagramSession created on first join UC-09 or individual editing UC-12)

**Companion:** SEQ-01

---

#### 3.1.2 CD-02: View List & Search Diagrams (UC-02, UC-03)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-02-ListSearch.drawio`

**Actor:** User  
**Participants:** `DiagramListWorkspacePage`, `DiagramStorageService`, `Diagram`, `DiagramAccess`, `PermissionChecker`

**Main Flow:**
1. User → `DiagramListWorkspacePage`: open workspace
2. `DiagramListWorkspacePage` → `DiagramStorageService`: searchOwnedAndGranted(userId)
3. `DiagramStorageService` → `Diagram`: query WHERE ownerId=userId
4. `DiagramStorageService` → `DiagramAccess`: query WHERE userId=userId
5. `DiagramStorageService` → `PermissionChecker`: resolveEffectiveRole(userId, diagramId) for each
6. `PermissionChecker` → `DiagramStorageService`: role badge (Owner/Editor/Viewer)
7. `DiagramStorageService` → `DiagramListWorkspacePage`: list with metadata + role badges
8. `DiagramListWorkspacePage` → User: display sorted by updatedAt DESC

**Alternative Flows:**
- 3-4a. No results → empty list
- Search variant: filter by name/type within authorized scope (DEC-05: no public access in v1)

**Business Rules:** BR-02, BR-04, DEC-05 (owned + granted only)

**State Impact:** None

**Companion:** SEQ-02

---

#### 3.1.3 CD-03: Open Diagram & View Read-Only (UC-05, UC-06)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-03-OpenDiagram.drawio`

**Actor:** User (UC-05 covers all roles; UC-06 specifies Viewer read-only behavior)  
**Participants:** `DiagramEditorPage`, `DiagramControllerFacade`, `PermissionChecker`, `DiagramStorageService`, `Diagram`, `DiagramSession`, `PersistenceGateway`

**Main Flow:**
1. User → `DiagramEditorPage`: select diagram from list
2. `DiagramEditorPage` → `DiagramControllerFacade`: openDiagram(diagramId, userId)
3. `DiagramControllerFacade` → `PermissionChecker`: canAccess(userId, diagramId)
4. `PermissionChecker` → `Diagram`/`DiagramAccess`: check ownerId OR DiagramAccess.permission
5. `PermissionChecker` → `PermissionChecker`: resolveEffectiveRole() → Owner/Editor/Viewer/User
6. `PermissionChecker` → `DiagramControllerFacade`: authorized (role)
7. `DiagramControllerFacade` → `DiagramStorageService`: load(diagramId)
8. `DiagramStorageService` → `Diagram`: load content
9. `DiagramStorageService` → `DiagramSession`: query Active session for this diagram
10. **Cold-load logic (v1.2):**
    - If `DiagramSession.lastSnapshotSeq > Diagram.lastFlushedSeq`: overlay `tempSnapshot`
    - Else: use `Diagram.content` as-is
    - Seed `serverSeq` from `Diagram.serverSeq`
11. `DiagramStorageService` → `DiagramControllerFacade`: diagram data + serverSeq
12. `DiagramControllerFacade` → `DiagramEditorPage`: renderEditor(content, role)
13. If role=Viewer: disable edit controls (UI only; server still checks BR-19)

**Alternative Flows:**
- 4a. No permission → `PermissionChecker` rejects, show "Access Denied"
- 8a. Diagram not found/deleted → show "Not Found"

**Business Rules:** BR-04, BR-19, BR-20, DEC-01

**State Impact:** STD-03 (seed serverSeq for client ordered-buffer)

**Note:** Opening/viewing (UC-05/06) does NOT create LiveDocument or join session. LiveDocument created only on join (UC-09) or when first edit occurs (UC-12 individual). Open reads flushed content + overlay.

**Companion:** SEQ-03

---

#### 3.1.4 CD-04: Edit Diagram Content (UC-12)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-04-EditContent.drawio`

**Actor:** Editor  
**Participants:** `DiagramEditorPage`, `CanvasController`, `DiagramObjectController`, `PermissionChecker`, `SynchronizationService`, `AutoSaveService`

**Main Flow:**
1. Editor → `DiagramEditorPage`: perform edit (add/move/resize/rotate/delete/text/style/connect/undo/redo)
2. `DiagramEditorPage` → `CanvasController`: operation(shapeId, fieldSet)
3. **Field-set reduction (BR-25):**
   - MOVE: send only `{x, y}` fields
   - Text/style: send only changed fields
   - CREATE: send all fields of new object
   - DELETE: delete key on Y.Map
4. `CanvasController` → `PermissionChecker`: canEdit(userId, diagramId)
5. `PermissionChecker` → `CanvasController`: authorized
6. If session Active (collaborative editing):
   - `CanvasController` → `SynchronizationService`: applyFieldSetUnderLock(diagramId, fieldSet) [see CD-08]
7. If individual editing (not joined):
   - Create single-participant session on first edit
   - Apply through same sync pipeline (one participant)
8. `SynchronizationService` → `AutoSaveService`: markDirty()
9. **Undo/redo (BR-27):**
   - Undo: send inverse transaction (MOVE→old x,y; text→old value; CREATE→delete; DELETE→restore)
   - Undo stack client-owned, cleared on leave
   - Each undo operation gets new `serverSeq`

**Alternative Flows:**
- 4a. Viewer sends edit op → server rejects (BR-08, BR-19)
- 4b. Permission revoked mid-session → server rejects, evicts membership, disconnects client
- Operation conflicts → resolved per CD-08 (Yjs merge by field, STD-03)

**Business Rules:** BR-08, BR-19, BR-20, BR-21, BR-25, BR-27, BR-35

**State Impact:** STD-03 (sync state), STD-04 (mark dirty for flush)

**Companion:** SEQ-04

---

#### 3.1.5 CD-05: Share Diagram — Invite & Grant (+Redeem Link) (UC-18)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-05-Share.drawio`

**Actor:** Owner  
**Participants:** `ShareAccessSettingsUI`, `GrantAccessDialog`, `AccessService`, `PermissionChecker`, `DiagramAccess`, `User`, `PersistenceGateway`

**Main Flow (Direct Invite):**
1. Owner → `ShareAccessSettingsUI`: open sharing settings
2. `ShareAccessSettingsUI` → `GrantAccessDialog`: show invite form
3. Owner → `GrantAccessDialog`: enter invitee email/username, select permission (Viewer/Editor)
4. `GrantAccessDialog` → `AccessService`: inviteUser(diagramId, inviteeEmail, permission)
5. `AccessService` → `PermissionChecker`: isOwner(userId, diagramId)
6. `PermissionChecker` → `AccessService`: confirmed
7. `AccessService` → `User`: query invitee by email
8. `User` → `AccessService`: inviteeUserId
9. `AccessService` → `DiagramAccess`: new DiagramAccess(diagramId, inviteeUserId, permission, grantedAt=now)
10. `AccessService` → `PersistenceGateway`: persist(diagramAccess)
11. `AccessService` → `ShareAccessSettingsUI`: success
12. `ShareAccessSettingsUI` → Owner: show updated access list

**Main Flow (Shareable Link, DEC-04):**
1. Owner → `ShareAccessSettingsUI`: click "Generate Link"
2. `ShareAccessSettingsUI` → `GrantAccessDialog`: show link options
3. Owner → `GrantAccessDialog`: select default permission, optional expiry
4. `GrantAccessDialog` → `AccessService`: generateShareLink(diagramId, permission, expiry)
5. `AccessService` → `AccessService`: create token (encrypt diagramId + metadata)
6. `AccessService` → `GrantAccessDialog`: link URL
7. Owner: copy link, share externally
8. Recipient (authenticated) → `AccessService`: redeemShareLink(token, userId)
9. `AccessService` → `AccessService`: validate token (not expired, not revoked)
10. `AccessService` → `DiagramAccess`: create as in direct invite
11. `AccessService` → Recipient: redirect to diagram (UC-05)

**Alternative Flows:**
- 5a. Non-Owner attempts to share → `PermissionChecker` rejects (BR-01, BR-19)
- 7a. Invitee not found → show error
- 9a. Token expired/revoked → show "Invalid link"
- 9b. Anonymous user → redirect to login (DEC-04: no anonymous access)

**Business Rules:** BR-01, BR-03, BR-04, BR-19, DEC-04

**State Impact:** STD-02 (if affected participant currently in session, see CD-06)

**Companion:** SEQ-05

---

#### 3.1.6 CD-06: Change or Revoke Access Permissions (UC-19)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-06-RevokeAccess.drawio`

**Actor:** Owner  
**Participants:** `GrantAccessDialog`, `AccessService`, `PermissionChecker`, `DiagramAccess`, `CollaborationService`, `SessionParticipantService`, `PresenceService`

**Main Flow (Change Permission):**
1. Owner → `ShareAccessSettingsUI`: select user from access list
2. `ShareAccessSettingsUI` → `GrantAccessDialog`: show change dialog
3. Owner → `GrantAccessDialog`: change permission (Viewer ↔ Editor)
4. `GrantAccessDialog` → `AccessService`: changePermission(accessId, newPermission)
5. `AccessService` → `PermissionChecker`: isOwner(userId, diagramId)
6. `PermissionChecker` → `AccessService`: confirmed
7. `AccessService` → `DiagramAccess`: update permission
8. If downgraded to Viewer AND user currently in session:
   - `AccessService` → `AccessService`: evictMembership(userId, diagramId) [remove from RAM cache]
   - `AccessService` → `CollaborationService`: forceDisconnectParticipant(userId, sessionId)
   - `CollaborationService` → `SessionParticipantService`: recordLeave(forced)
   - `CollaborationService` → `PresenceService`: removeFromAwareness(userId)
   - Close WebSocket/subscription for that user
9. `AccessService` → `ShareAccessSettingsUI`: success

**Main Flow (Revoke Access, DEC-09):**
1. Owner → `ShareAccessSettingsUI`: select user, click "Revoke Access"
2. `ShareAccessSettingsUI` → `GrantAccessDialog`: show confirmation
3. Owner → `GrantAccessDialog`: confirm
4. `GrantAccessDialog` → `AccessService`: revokeAccess(accessId)
5. Steps 5-6: same as change permission
6. `AccessService` → `DiagramAccess`: delete DiagramAccess record
7. If user currently in session:
   - Same as step 8 above: evict, force disconnect, record leave
   - **SessionParticipant history preserved** (BR-15: record kept, only `leftAt` updated)
8. User can no longer access diagram

**Alternative Flows:**
- 5a. Non-Owner attempts → `PermissionChecker` rejects (BR-19)
- 3a. Owner cancels → no revocation

**Business Rules:** BR-15 (leaving ≠ revoking, history preserved), BR-19, BR-33 (evict membership cache), DEC-09 (force disconnect)

**State Impact:** STD-02 (forced-disconnect transition)

**Companion:** SEQ-06

---

#### 3.1.7 CD-07: Join Collaboration Session (UC-09, UC-08)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-07-JoinSession.drawio`

**Actor:** Viewer  
**Participants:** `CollaborationSessionUI`, `CollaborationService`, `PermissionChecker`, `DiagramSession`, `SessionParticipantService`, `SessionParticipant`, `SynchronizationService`, `PresenceService`

**Main Flow:**
1. User → `CollaborationSessionUI`: click "Join Collaboration"
2. `CollaborationSessionUI` → `CollaborationService`: joinSession(diagramId, userId)
3. `CollaborationService` → `PermissionChecker`: checkMembershipAtSubscribe(userId, diagramId)
4. `PermissionChecker` → `PermissionChecker`: resolveEffectiveRole() → Owner/Editor/Viewer
5. `PermissionChecker` → `PermissionChecker`: cache membership in RAM: (diagramId, userId) → {role, connected, checkedAt}
6. `PermissionChecker` → `CollaborationService`: authorized (role)
7. `CollaborationService` → `DiagramSession`: query Active session for diagramId (DEC-06)
8. **Session logic (v1.2, DEC-06):**
   - If Active session exists (including grace): reuse that session
   - If no Active session: create new DiagramSession(status=Active, startedAt=now)
   - Unique constraint on `activeDiagramId` (generated column) prevents duplicates
9. `CollaborationService` → `SessionParticipantService`: createParticipant(sessionId, userId, role)
10. `SessionParticipantService` → `SessionParticipant`: new SessionParticipant(joinedAt=now, role=snapshot, connectionStatus=Joined)
11. `CollaborationService` → `SynchronizationService`: prepareSync(sessionId, diagramId)
12. **LiveDocument management:**
    - If LiveDocument already in RAM: reuse
    - Else: load from DB (Diagram.content + overlay tempSnapshot if lastSnapshotSeq > lastFlushedSeq)
    - Initialize Y.Doc, seed serverSeq from Diagram.serverSeq
13. **JOIN handshake (v1.2, BR-30):**
    - Client → `SynchronizationService`: JOIN {clientId, lastSeq}
    - If lastSeq still in ring-buffer: `SynchronizationService` → Client: REPLAY {transactions with serverSeq > lastSeq, ascending}
    - Else: `SynchronizationService` → Client: RESYNC_FULL_STATE {snapshot, currentServerSeq}
14. Client applies replay/resync, marks ready
15. `CollaborationService` → `PresenceService`: addToAwareness(userId, role, color)
16. `PresenceService` → all participants: broadcast presence update (ephemeral)
17. `CollaborationService` → `CollaborationSessionUI`: joined (can now edit if Editor/Owner, or view if Viewer)

**Alternative Flows:**
- 3a. No permission → `PermissionChecker` rejects (BR-04, BR-19)
- 8a. Race creating second Active session → Duplicate key on `activeDiagramId`, retry reuses existing
- 13a. Network disconnect → Client reconnects, retries JOIN (UC-11)

**Business Rules:** BR-04, BR-12-14, BR-20, BR-30, BR-33, DEC-06

**State Impact:** STD-01 (session state), STD-02 (participant state), STD-03 (sync initialization)

**Companion:** SEQ-07

---

#### 3.1.8 CD-08: Real-Time Collaborative Editing (UC-13)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-08-CollaborativeEditing.drawio`

**Actor:** Editor  
**Participants:** `DiagramEditorPage`, `CanvasController`, `SynchronizationService`, `PermissionChecker` (callback/cache), `AutoSaveService`, all active participants

**Main Flow (Canonical v1.2 sequence, BR-21-22):**
1. Editor → `DiagramEditorPage`: perform edit operation
2. `DiagramEditorPage` → `CanvasController`: operation with field-set (MOVE: only x,y)
3. `CanvasController` → Yjs client: create transaction
4. Transaction → `SynchronizationService` (via WebSocket binary): Yjs update
5. **Sidecar per-diagram lock acquired** (BR-21)
6. `SynchronizationService` → `PermissionChecker`: canEdit(userId, diagramId) [callback to Spring, checks RAM cache]
7. If authorized:
   - `SynchronizationService` → Y.Doc (LiveDocument): apply transaction (Yjs CRDT merge by field, BR-26)
   - `SynchronizationService` → `SynchronizationService`: assignServerSeq() [1 transaction = 1 seq, BR-28]
   - `SynchronizationService` → Ring-buffer: appendToRingBuffer(transaction, serverSeq)
   - **`SynchronizationService` → all participants: broadcast {serverSeq, clientId, transactionData} BEFORE releasing lock** (BR-21, BR-22)
8. If rejected: no seq, no broadcast, no increment (BR-22)
9. **After broadcast (async, outside lock):**
   - `SynchronizationService` → `AutoSaveService`: markDirty()
   - Triggers flush timers (see CD-12)
10. **Other participants receive broadcast:**
    - Validate seq via ordered buffer (BR-29)
    - Apply transaction to local Y.Doc
    - Update canvas rendering
11. **Conflict resolution (BR-26):**
    - Different fields on same object: both kept (Yjs merge)
    - Same field: Yjs CRDT resolves (not by seq — seq only for total order)
    - Drag in progress: rebase origin, keep delta (or cancel if object deleted remotely)

**Alternative Flows:**
- 6a. Permission revoked → server rejects, evicts membership from RAM cache, disconnects client (DEC-09)
- 6b. Viewer sends edit op → server rejects (BR-08, BR-19)
- 11a. Object being dragged deleted remotely → cancel drag, don't commit (BR-26)

**Business Rules:** BR-08, BR-16, BR-19, BR-21-22, BR-25-26, BR-28-29

**State Impact:** STD-03 (sync states), STD-04 (mark dirty)

**Companion:** SEQ-08 (shows lock/seq/broadcast sequence explicitly)

---

#### 3.1.9 CD-09: Presence & Remote Cursor (UC-08, UC-07)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-09-PresenceCursor.drawio`

**Actor:** Viewer  
**Participants:** `PresencePanelUI`, `ParticipantCursorLayer`, `PresenceService` (Awareness channel client↔sidecar)

**Main Flow:**
1. User joins session (CD-07)
2. User client → Yjs Awareness: connect to ephemeral channel
3. `PresenceService` → Awareness: publish presence {userId, color, role, connected}
4. Awareness → all participants: broadcast presence list
5. `PresencePanelUI` ← Awareness: receive participant list (single source of truth, BR-34)
6. `PresencePanelUI` → User: display online participants with connection status
7. User moves cursor → `ParticipantCursorLayer`: capture position
8. `ParticipantCursorLayer` → Awareness: publish cursor {userId, x, y, timestamp}
9. Awareness → other participants: broadcast cursor update (30-60/s, coalesced rAF, BR-31)
10. Other participants' `ParticipantCursorLayer` ← Awareness: receive cursor update
11. `ParticipantCursorLayer`: render remote cursor using DOM overlay + `transform: translate3d()` via requestAnimationFrame (outside React/SVG, BR-36)
12. **Drag operation:**
    - User drags shape → stream drag ghost via Awareness (ephemeral, coalesced)
    - On mouse release → create transaction with final position (gets serverSeq, durable)
    - Commit transaction ONLY when drop (BR-31)
13. Participant leaves → Awareness removes from list, cursor disappears

**Server-Side Characteristics (Critical):**
- **Handler DB queries for cursor/drag ephemeral: 0** (no DB access, BR-31)
- **Database writes only for session events:** join/leave/reconnect → `SessionParticipant` (see CD-07/CD-10)
- **No serverSeq, no flush, no replay for ephemeral channel** (BR-31, BR-34)
- Dropped/coalesced packets acceptable (lossy, latest-wins)

**Alternative Flows:**
- 9a. Network congestion → cursor updates coalesced/dropped (acceptable for ephemeral)

**Business Rules:** BR-31 (ephemeral channel separate), BR-33 (membership cache), BR-34 (Awareness single source for online list), BR-36 (cursor outside React/SVG)

**State Impact:** STD-02 (participant presence)

**Companion:** SEQ-09

---

#### 3.1.10 CD-10: Leave Collaboration Session (UC-10)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-10-LeaveSession.drawio`

**Actor:** Viewer  
**Participants:** `CollaborationSessionUI`, `CollaborationService`, `SessionParticipantService`, `SessionParticipant`, `DiagramSession`, `PresenceService`

**Main Flow:**
1. User → `CollaborationSessionUI`: click "Leave" or close browser
2. `CollaborationSessionUI` → `CollaborationService`: leaveSession(sessionId, userId)
3. `CollaborationService` → `SessionParticipantService`: recordLeave(userId, sessionId)
4. `SessionParticipantService` → `SessionParticipant`: update leftAt=now, connectionStatus=Left
5. `CollaborationService` → `DiagramSession`: update lastActiveAt=now
6. **Does NOT delete DiagramAccess** (BR-15: leaving ≠ revoking)
7. `CollaborationService` → `CollaborationService`: count remaining participants with connectionStatus ∈ {Joined, Connected}
8. **If last participant (count=0, v1.2 DEC-06):**
   - Session remains Active, enters 2-minute grace period
   - LiveDocument stays on RAM
   - Rejoin within grace reuses this session (no new row, no version)
   - Start grace timer from lastActiveAt
9. If NOT last participant:
   - Session continues Active
10. `CollaborationService` → `PresenceService`: removeFromAwareness(userId)
11. `PresenceService` → all participants: broadcast participant-left (ephemeral)
12. Client disconnects WebSocket/STOMP

**Alternative Flows:**
- 8a. Owner forces end-session via UC-22 → skip grace, immediate final flush + Ended (see CD-16 flow)
- Leave twice → idempotent/no-op

**Business Rules:** BR-14 (leave recorded), BR-15 (DiagramAccess preserved), BR-20, DEC-06 (grace period)

**State Impact:** STD-01 (session → GraceWaiting if last), STD-02 (participant → Left)

**Companion:** SEQ-10

---

#### 3.1.11 CD-11: Reconnect & Resynchronize State (UC-11)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-11-Reconnect.drawio`

**Actor:** Viewer  
**Participants:** `CollaborationSessionUI`, `SynchronizationService`, `SessionParticipantService`, `Diagram`

**Main Flow:**
1. Client detects WebSocket disconnect
2. Client queues outgoing transactions locally (not sent yet)
3. Client attempts reconnect with exponential backoff
4. Connection restored
5. Client → `SynchronizationService`: JOIN {clientId, lastSeq} [lastSeq = highest seq client applied]
6. `SynchronizationService` → `SynchronizationService`: check session still Active (including grace)
7. `SynchronizationService` → `SynchronizationService`: check lastSeq in ring-buffer bounds
8. **If in ring-buffer AND LiveDocument not evicted (v1.2):**
   - `SynchronizationService` → Client: REPLAY {transactions with serverSeq in (lastSeq, currentSeq], ascending}
   - Client maintains ordered buffer (BR-29)
   - Client applies transactions when seq == lastApplied + 1
   - Client deduplicates by serverSeq/transactionId (including own ops)
9. **If NOT in ring-buffer OR LiveDocument evicted:**
   - `SynchronizationService` → Client: RESYNC_FULL_STATE {snapshot, currentServerSeq}
   - Client replaces entire local state
10. After handshake complete:
    - Client sends queued transactions
    - `SessionParticipantService`: update connectionStatus = Connected
11. `SynchronizationService` → Client: sync complete

**Alternative Flows:**
- 6a. Session Ended (grace expired) → Client re-joins as new session (CD-07)
- 8a. Gap detected during replay → Client: REQUEST_REPLAY {lastSeq}
- 8b. Gap persists or timeout → fall back to RESYNC_FULL_STATE

**Business Rules:** BR-29 (ordered buffer), BR-30 (JOIN handshake), NFR-06 (recovery)

**State Impact:** STD-01 (session state check), STD-02 (reconnect transition), STD-03 (replay/resync states)

**Companion:** SEQ-11 (shows handshake flow explicitly)

---

#### 3.1.12 CD-12: AutoSave & Create Version Snapshot (UC-14, UC-17)

**Diagram:** `diagrams/analysis/communication/DICS-B-CD-12-AutoSaveSnapshot.drawio`

**Actor:** Editor (for snapshot UC-17)  
**Participants:** `AutoSaveStatusIndicator`, `AutoSaveService`, server-side flush (single writer), `DiagramStorageService`, `Diagram`, `DiagramSession`, `VersionService`, `DiagramVersion`

**Three-Layer Flush (v1.2, single writer, DEC-07):**

**Layer A — Dirty Flush (250-1000ms debounce, BR-17, BR-23):**
1. `SynchronizationService` → `AutoSaveService`: markDirty() [after broadcast in CD-08]
2. `AutoSaveService`: start/reset debounce timer (default 500ms)
3. Timer expires → `AutoSaveService` → server-side flush: delegateToServerSideFlush()
4. Server-side flush: serialize entire Y.Doc
5. Server-side flush → `DiagramStorageService`: writeCheckpoint(content, expectedObjectVersion)
6. `DiagramStorageService` → `Diagram`: update content WITH @Version check (optimistic lock, BR-23)
7. If success:
   - Update `Diagram.lastFlushedSeq`, `flushedAt`
   - `AutoSaveStatusIndicator`: show "Clean"
8. If `OptimisticLockException`:
   - Retry with backoff (3-5 times)
   - If retry exhausted: keep dirty on RAM, next cycle retries
   - `AutoSaveStatusIndicator`: show "Failed"
9. **Does NOT create DiagramVersion** (BR-17)

**Layer B — Temp Snapshot (every 5s when dirty, BR-32, BR-37):**
1. Temp snapshot timer (5s) → `AutoSaveService`: tempSnapshotDue()
2. Server-side flush: serialize Y.Doc
3. Server-side flush → `DiagramSession`: update tempSnapshot (DB column, NOT DiagramVersion)
4. Update `DiagramSession.lastSnapshotAt`, `lastSnapshotSeq`
5. If same content as just flushed: only update metadata (coalescing)
6. **Does NOT create DiagramVersion** (BR-32, BR-37)
7. **Does NOT touch `Diagram.currentVersionId`**

**Layer C — Final Flush (on grace expiry, DEC-07 path iv):**
1. Grace timer expires (2 minutes after lastActiveAt)
2. `CollaborationService` → `AutoSaveService`: finalFlush(sessionId, diagramId)
3. Server-side flush: serialize Y.Doc final state
4. Server-side flush → `DiagramStorageService`: write final `Diagram.content`
5. `AutoSaveService`: check if content changed (compare `serverSeq` vs session start serverSeq, or hash)
6. **If changed:**
   - `AutoSaveService` → `VersionService`: createFinalFlushVersionIfChanged(diagramId, sessionId, lastEditorUserId)
   - `VersionService` → `DiagramVersion`: new DiagramVersion(source=FINAL_FLUSH, sessionId, serverSeq, createdBy=last editor or session creator)
   - Check `DiagramVersion.finalFlushSessionId` UNIQUE constraint (prevents duplicate version if sweeper reruns)
   - Update `Diagram.currentVersionId`
7. **If not changed:** skip version creation (idempotent)
8. `CollaborationService`: mark session Ended, evict LiveDocument/membership

**Layer D — Manual/Policy Snapshot (UC-17, DEC-07 paths i-ii):**
1. Editor → `VersionHistoryUI`: click "Create Snapshot"
2. `VersionHistoryUI` → `VersionService`: createSnapshot(diagramId, userId, description)
3. `VersionService` → `PermissionChecker`: check snapshot permission (Editor if `policyAllowsEditorSnapshot=true`, else Owner only, DEC-03)
4. `PermissionChecker` → `VersionService`: authorized
5. `VersionService`: serialize current LiveDocument (or Diagram.content if not Active)
6. `VersionService` → `DiagramVersion`: new DiagramVersion(versionNumber=max+1, source=MANUAL, snapshot, createdBy=userId, sessionId, serverSeq)
7. `VersionService` → `Diagram`: update currentVersionId
8. `VersionService` → `VersionHistoryUI`: success

**Policy-triggered (timer/milestone, PROPOSAL):**
- Same as manual, but initiated by system timer/milestone condition
- `source=MANUAL`, `createdBy`=last editor or Owner

**Alternative Flows:**
- Layer A step 8: Flush fails after retries → keep dirty, show Failed indicator
- Layer A step 6: Whole-content write conflicts with concurrent flush → 409, user reloads
- Layer D step 3: Editor forbidden by policy → reject, show message

**Business Rules:** BR-10, BR-17 (AutoSave ≠ Snapshot), BR-20, BR-23 (@Version), BR-24, BR-32 (tempSnapshot not DiagramVersion), BR-37, DEC-03 (snapshot policy), DEC-07 (four paths)

**State Impact:** STD-04 (AutoSave states), STD-05 (version creation for Layer C/D only)

**Note:** Restore path (`source=RESTORE`) is excluded from CD-12; see CD-15.

**Companion:** SEQ-12

---

#### 3.1.13 CD-13 to CD-21 (Summary)

Due to document length, the remaining Communication Diagrams are summarized below. Full diagrams are located in `diagrams/analysis/communication/`.

**CD-13: View Version History & Details (UC-23)**
- Actor: Editor
- Flow: Query DiagramVersion WHERE diagramId, display list with metadata, show preview
- Alt: Viewer attempts → reject (DEC-02)
- State: STD-05 (Idle → ViewingHistory)
- Companion: SEQ-13

**CD-14: Compare Two Versions (UC-24)**
- Actor: Editor
- Flow: Retrieve two snapshots, parse JSON per Diagram Content Schema, diff objects/properties, display side-by-side
- Alt: Schema version mismatch → apply version-specific diff rules
- State: STD-05 (Idle → Comparing)
- Companion: SEQ-14

**CD-15: Restore Previous Version (UC-25)**
- Actor: Owner
- Flow: 6-step restoration (§8.4, BR-18):
  1. Retrieve DiagramVersion[N].snapshot
  2. Verify permission (Owner or Editor with `allowEditorRestore=true`, DEC-03)
  3. Create NEW DiagramVersion M (source=RESTORE, snapshot=copy of N, createdBy=restorer, sessionId=N's sessionId)
  4. Apply snapshot to LiveDocument under per-diagram lock (assign serverSeq, broadcast in-lock)
  5. Update Diagram.content and currentVersionId via flush
  6. Broadcast restored state to active participants
- Alt: Editor without flag → reject; Owner cancels → no restoration
- State: STD-05 (Restoring), STD-03 (apply under lock), STD-04 (flush)
- BR-11, BR-18 (new version, all history preserved)
- Companion: SEQ-15 (shows lock sequence explicitly)

**CD-16: Delete Diagram (UC-20)**
- Actor: Owner
- Flow: Confirm ownership → if session Active: force final flush → mark session Ended → evict LiveDocument/membership → delete Diagram and related records (cascade)
- Alt: Non-Owner → reject
- State: STD-01 (force Ended)
- Companion: SEQ-16

**CD-17: Import Diagram (UC-15)**
- Actor: Editor
- Flow: Upload JSON → validate against Diagram Content Schema + type rules → write checkpoint with `expectedVersion`+`expectedServerSeq` (BR-24) → if conflict 409 → reload
- Alt: Invalid JSON/rules → reject
- State: STD-04 (Dirty → Flushing)
- Companion: SEQ-17

**CD-18: Export Diagram (UC-16)**
- Actor: Editor
- Flow: Serialize current content (JSON + PNG PROPOSAL, DEC-08) → download file
- State: None
- Companion: SEQ-18

**CD-19: Manage Diagram Settings & Session Admin (UC-21, UC-22)**
- Actor: Owner
- Flow: Configure `policyAllowsEditorSnapshot`, `allowEditorRestore` (DEC-03); manage active sessions/participants
- Alt: Non-Owner → reject
- State: STD-01, STD-02 (session/participant admin)
- Companion: SEQ-19

**CD-20: Basic Account & Session (UC-01)**
- Actor: User
- Flow: Login with email+passwordHash (PROPOSAL DEC-08) → validate → create session → access features
- Alt: Invalid credentials → reject
- State: None
- Companion: SEQ-20

**CD-21: Follow Real-Time Diagram Updates (UC-07)**
- Actor: Viewer
- Flow: Subscribe to Yjs sync stream → receive broadcasts from CD-08 → validate seq via ordered buffer (BR-29) → apply to local Y.Doc → update canvas; cursor/ghost via ephemeral (separate channel)
- Alt: Gap detected → REQUEST_REPLAY; Viewer sends edit op → server rejects (BR-08/09/19)
- State: STD-03 (ordered buffer/gap handling)
- Companion: (included in SEQ-08 as receiver side)

**Coverage Matrix (GATE-B2 requirement):**

| UC | CD |
|---|---|
| UC-01 | CD-20 |
| UC-02 | CD-02 |
| UC-03 | CD-02 |
| UC-04 | CD-01 |
| UC-05 | CD-03 |
| UC-06 | CD-03 |
| UC-07 | CD-21 |
| UC-08 | CD-07, CD-09 |
| UC-09 | CD-07 |
| UC-10 | CD-10 |
| UC-11 | CD-11 |
| UC-12 | CD-04 |
| UC-13 | CD-08 |
| UC-14 | CD-12 (Layer A) |
| UC-15 | CD-17 |
| UC-16 | CD-18 |
| UC-17 | CD-12 (Layer D) |
| UC-18 | CD-05 |
| UC-19 | CD-06 |
| UC-20 | CD-16 |
| UC-21 | CD-19 |
| UC-22 | CD-19 |
| UC-23 | CD-13 |
| UC-24 | CD-14 |
| UC-25 | CD-15 |

All 25 UCs covered. ✓ GATE-B2 passed.

---

### 3.2 State Diagrams (STD-01 to STD-05)

State diagrams model the lifecycle of state-dependent control objects.

**Diagram Directory:** `diagrams/analysis/state/`

#### 3.2.1 STD-01: State of DiagramSession (via CollaborationService)

**Diagram:** `diagrams/analysis/state/DICS-B-STD-01-DiagramSession.drawio`

**States:**
- `Created`: Session object created but no participants yet
- `Active`: Has participants or in grace period (composite state with substate `GraceWaiting`)
  - `Active.Normal`: Has ≥1 connected/joined participant
  - `Active.GraceWaiting`: 0 participants, 2-minute grace period running
- `Ended`: Session completed, LiveDocument evicted

**Transitions:**
1. `Created` → `Active.Normal`: First participant joins with valid permission (guard: no other Active session for this diagram, DEC-06)
2. `Active.Normal` → `Active.GraceWaiting`: Last participant leaves (count=0); session remains Active, LiveDocument kept on RAM, grace timer starts from lastActiveAt
3. `Active.GraceWaiting` → `Active.Normal`: Participant joins/rejoins within grace (cancels shutdown, reuses session)
4. `Active.GraceWaiting` → `Ended`: Grace expires (2 minutes); trigger final flush (max 1 DiagramVersion with source=FINAL_FLUSH if content changed, DEC-07), evict LiveDocument, record endedAt
5. `Active` → `Ended`: Owner forces end via UC-22 (force-flush before end) OR Diagram deleted via UC-20

**Guards:**
- DEC-06: Only one Active session (including grace) per Diagram at any time
- Unique constraint on `activeDiagramId` (generated column) enforces this

**No transitions:** `Ended` → any state (terminal), `Active` → `Created` (nonsensical)

**Referenced CDs:** CD-07 (join), CD-10 (leave/grace), CD-11 (rejoin in grace), CD-16 (delete), CD-19 (admin)

---

#### 3.2.2 STD-02: State of SessionParticipant (via SessionParticipantService)

**Diagram:** `diagrams/analysis/state/DICS-B-STD-02-SessionParticipant.drawio`

**States:**
- `Joined`: Participant record created, connecting to real-time channel
- `Connected`: Real-time handshake (JOIN) successful, fully synchronized
- `Disconnected`: Network connection lost, attempting reconnect
- `Left`: Participant has left session (terminal for this participation instance)

**Transitions:**
1. (entry) → `Joined`: SessionParticipant created on join (CD-07), record `joinedAt`, `role` (snapshot), `connectionStatus=Joined`
2. `Joined` → `Connected`: JOIN handshake successful (REPLAY or RESYNC), client ready
3. `Connected` → `Disconnected`: Network connection lost
4. `Disconnected` → `Connected`: Reconnect successful within same Active session (CD-11), including during grace
5. `Connected` → `Left`: User leaves voluntarily (CD-10), Owner closes session, OR forced disconnect due to revoke/downgrade (CD-06, DEC-09); record `leftAt`
6. `Disconnected` → `Left`: Same triggers as (5)
7. `Joined` → `Left`: Connection fails before handshake completes, then leave/force-disconnect

**Terminal State:** `Left` preserves `leftAt` and `role` snapshot history. Rejoining creates NEW SessionParticipant record (does not reuse Left record).

**Database Writes (Critical):** Writes to `SessionParticipant` occur ONLY on these state transitions (session events: join/leave/reconnect status changes). Cursor/drag handlers do NOT write to DB (ephemeral, see CD-09).

**Last participant transition to `Left`:** Does NOT end session immediately (see STD-01 grace period).

**Referenced CDs:** CD-07 (join), CD-10 (leave), CD-11 (reconnect), CD-06 (forced disconnect), CD-09 (presence, no DB write for cursor)

---

#### 3.2.3 STD-03: State of Synchronization (via SynchronizationService)

**Diagram:** `diagrams/analysis/state/DICS-B-STD-03-Synchronization.drawio`

**States:**
- `Synchronized`: Client state matches server, no pending operations
- `Syncing`: Processing new field-set operation
- `Buffering`: Received out-of-order message, waiting for missing seq
- `GapDetected`: Missing serverSeq detected, requesting replay
- `Replaying`: Applying replayed transactions from ring-buffer
- `Resyncing`: Full state resync (RESYNC_FULL_STATE)
- `ConflictResolving`: Concurrent edit conflict being merged

**Transitions:**
1. `Synchronized` → `Syncing`: New field-set operation arrives (CD-08 sender) or received (CD-21 receiver)
2. `Syncing` → `Synchronized`: Operation applied, broadcast in-lock complete (sender), or applied locally (receiver), seq matches expected
3. `Syncing` → `Buffering`: Received message with serverSeq > lastApplied + 1 (out of order)
4. `Buffering` → `GapDetected`: Timeout or explicit gap detection (missing seq in expected range)
5. `GapDetected` → `Replaying`: REQUEST_REPLAY sent, server responds with transactions (serverSeq > lastSeq, ascending) from ring-buffer
6. `Replaying` → `Synchronized`: All replayed transactions applied, gap filled
7. `Synchronized` → `Resyncing`: JOIN handshake with lastSeq outside ring-buffer bounds OR LiveDocument evicted → RESYNC_FULL_STATE
8. `Resyncing` → `Synchronized`: Full snapshot applied, serverSeq reset
9. `Syncing` → `ConflictResolving`: Two Editors edit same field concurrently (Yjs merge per field, BR-26; serverSeq provides total order)
10. `ConflictResolving` → `Synchronized`: Yjs CRDT resolution complete (both changes merged or deterministic winner), drag rebased or canceled if object deleted

**Guards:**
- Ordered buffer: apply transaction only when seq == lastApplied + 1 (BR-29)
- Deduplication by serverSeq/transactionId (including client's own echoed ops)
- Ring-buffer bound (PROPOSAL: e.g., 1000 ops or 10 minutes): defines REPLAY vs RESYNC boundary

**Ephemeral channel (cursor/drag):** Does NOT go through these states (separate Awareness channel, no serverSeq, no replay, latest-wins).

**Referenced CDs:** CD-08 (collaborative edit), CD-11 (reconnect/REPLAY/RESYNC), CD-21 (follow updates), CD-04 (conflict resolution)

---

#### 3.2.4 STD-04: State of AutoSave (via AutoSaveService)

**Diagram:** `diagrams/analysis/state/DICS-B-STD-04-AutoSave.drawio`

**Title Note:** Phase B title remains "State of AutoSave"; subject becomes `FlushScheduler` in design phase (§8.2 conversion table), but STD-04 ID unchanged.

**States:**
- `Clean`: LiveDocument matches last flushed `Diagram.content`
- `Dirty`: LiveDocument has changes not yet flushed
- `Flushing`: Writing `Diagram.content` with @Version check + bounded retry
- `SnapshotDue`: 5-second temp snapshot timer triggered
- `FinalFlushing`: Grace expired, performing final flush (may create DiagramVersion with source=FINAL_FLUSH if changed)
- `Failed`: Flush failed after retries, dirty state retained

**Transitions:**
1. `Clean` → `Dirty`: Field-set operation broadcast (CD-08 step 9), markDirty() called
2. `Dirty` → `Flushing`: Debounce timer expires (250-1000ms default 500ms), delegateToServerSideFlush()
3. `Flushing` → `Clean`: Write `Diagram.content` successful with @Version check, update `lastFlushedSeq`/`flushedAt` (CD-12 Layer A)
4. `Flushing` → `Dirty`: @Version optimistic lock failed, retry (bounded 3-5 times)
5. `Flushing` → `Failed`: Retries exhausted, error persisted
6. `Failed` → `Dirty`: Retry triggered by new operation or manual retry
7. `Clean` → `SnapshotDue`: 5-second temp snapshot timer fires
8. `Dirty` → `SnapshotDue`: 5-second temp snapshot timer fires (can transition from both Clean and Dirty)
9. `SnapshotDue` → `Flushing`: Write `DiagramSession.tempSnapshot` (DB column, NOT DiagramVersion, BR-32/37), update `lastSnapshotAt`/`lastSnapshotSeq`
10. `Flushing` (from SnapshotDue) → `Clean` or `Dirty`: Depending on whether LiveDocument still has unflushed changes after temp snapshot written
11. `Dirty` → `FinalFlushing`: Grace period expires (STD-01 transition), last flush before Ended
12. `FinalFlushing`: Execute final flush:
    - Write final `Diagram.content`
    - Check if changed (compare serverSeq vs session start, or hash)
    - If changed: create DiagramVersion(source=FINAL_FLUSH, sessionId, serverSeq, createdBy) max 1 per session (`finalFlushSessionId` UNIQUE)
    - If not changed: skip version creation (idempotent)
13. `FinalFlushing` → `Clean` → (session ends, STD-01 Ended)

**Critical Rules:**
- Transitions 2, 3, 9, 11-12: **Do NOT create DiagramVersion** (except FinalFlushing if changed, BR-17/32/37)
- Transition 9: **Do NOT touch `Diagram.currentVersionId`** (BR-32)
- @Version check prevents lost updates under concurrent flush attempts (BR-23)
- Checkpoint writes outside real-time (import, manual save when not Active) also go through this state machine with `expectedVersion`+`expectedServerSeq` (BR-24, CD-17)

**Referenced CDs:** CD-12 (all three layers), CD-04/08 (mark dirty), CD-10 (final flush on grace expiry), CD-17 (import checkpoint)

---

#### 3.2.5 STD-05: State of Version/Restore (via VersionService)

**Diagram:** `diagrams/analysis/state/DICS-B-STD-05-VersionRestore.drawio`

**States:**
- `Idle`: No version operation in progress
- `CreatingSnapshot`: Creating new DiagramVersion
- `ViewingHistory`: Displaying version list (UC-23)
- `Comparing`: Comparing two versions (UC-24)
- `Restoring`: Restoring previous version (UC-25)
- `RestoreCompleted`: Restore operation completed, new version created

**Transitions:**
1. `Idle` → `CreatingSnapshot`: Triggered by:
   - UC-17 manual (Editor+ with policy, `source=MANUAL`, createdBy=userId)
   - Policy timer/milestone (`source=MANUAL`, createdBy=last editor or Owner per DEC-07)
   - Final flush on grace expiry (`source=FINAL_FLUSH`, max 1 per session, createdBy=last editor/session creator, CD-12 Layer C)
2. `CreatingSnapshot` → `Idle`: DiagramVersion created, `Diagram.currentVersionId` updated (except FINAL_FLUSH only updates if version actually created)
3. `Idle` → `ViewingHistory`: Editor opens version history (UC-23, CD-13)
4. `ViewingHistory` → `Idle`: Close history panel
5. `Idle` → `Comparing`: Editor selects two versions to compare (UC-24, CD-14)
6. `Comparing` → `Idle`: Close comparison view
7. `Idle` → `Restoring`: Owner (or Editor with `allowEditorRestore=true`, DEC-03) initiates restore (UC-25, CD-15)
8. `Restoring`: Execute 6-step restoration (BR-18):
   - Retrieve DiagramVersion[N].snapshot
   - Verify permission (guard: DEC-03)
   - Create NEW DiagramVersion M (source=RESTORE, snapshot=copy of N, sessionId=N's sessionId, createdBy=restorer)
   - Apply snapshot to LiveDocument under per-diagram lock (assign serverSeq, broadcast in-lock)
   - Flush update to `Diagram.content`/`currentVersionId` via FlushScheduler
   - Broadcast restored state to active participants
9. `Restoring` → `RestoreCompleted`: New version M created, content updated, broadcast complete
10. `RestoreCompleted` → `Idle`: Operation acknowledged

**Critical Rules:**
- Transition 8: **Always creates NEW version**, NEVER overwrites existing (BR-11, BR-18)
- All versions remain queryable after restore (N, and all versions between N and M)
- Dirty flush and temp snapshot (STD-04) **do NOT** go through STD-05 (separate concerns)
- Restore path (`source=RESTORE`) excluded from CD-12 AutoSave flows; handled by CD-15 only

**Guards:**
- DEC-03: Editor restore requires `Diagram.allowEditorRestore=true`
- DEC-07: Four distinct paths to version creation (manual, policy, final flush, restore)

**Referenced CDs:** CD-12 (snapshot creation, layers C/D), CD-13 (view history), CD-14 (compare), CD-15 (restore)

---

### 3.3 Activity Diagrams (ACT-01 to ACT-03)

Activity diagrams refine business process flows from Phase A (BP-1 to BP-5) with Phase B precision.

**Diagram Directory:** `diagrams/analysis/activity/`

#### 3.3.1 ACT-01: Activity — Diagram Creation (from BP-1)

**Diagram:** `diagrams/analysis/activity/DICS-B-ACT-01-Creation.drawio`

**Flow:**
1. **Start:** User authenticated
2. **Activity:** Click "New Diagram"
3. **Activity:** Select diagram type from registry (8 initial types, extensible)
4. **Decision:** Type valid?
   - No → Show error, return to step 2
   - Yes → Continue
5. **Activity:** `DiagramEditorController.createDiagram()`
6. **Activity:** Create `Diagram` entity (ownerId=userId, BR-01)
7. **Activity:** Persist to database via `DiagramStorageService`
8. **Decision:** Save successful?
   - No → Show error, rollback
   - Yes → Continue
9. **Activity:** Open editor UI with blank canvas
10. **End:** Diagram created, user is Owner

**Swimlanes:** User, System (DiagramEditorController), Persistence

**Referenced:** UC-04, CD-01, BR-01

---

#### 3.3.2 ACT-02: Activity — Joining a Collaboration Session (from BP-3)

**Diagram:** `diagrams/analysis/activity/DICS-B-ACT-02-JoinSession.drawio`

**Flow:**
1. **Start:** User has opened diagram (UC-05)
2. **Activity:** Click "Join Collaboration"
3. **Activity:** `PermissionChecker.checkMembershipAtSubscribe()` → cache in RAM
4. **Decision:** Has access?
   - No → Show "Access Denied", End
   - Yes → Continue
5. **Activity:** `CollaborationService.getOrCreateActiveSession()`
6. **Decision:** Active session exists for this diagram? (DEC-06, including grace)
   - Yes → Reuse existing session (branch A)
   - No → Create new DiagramSession(status=Active) (branch B)
7. **Merge branches A+B**
8. **Activity:** Create `SessionParticipant` (joinedAt, role snapshot, connectionStatus=Joined)
9. **Decision:** LiveDocument already in RAM?
   - Yes → Reuse (branch C)
   - No → Load from DB: `Diagram.content` + overlay `tempSnapshot` if `lastSnapshotSeq > lastFlushedSeq`, seed serverSeq (branch D)
10. **Merge branches C+D**
11. **Activity:** Client sends JOIN handshake: `JOIN {clientId, lastSeq}`
12. **Decision (v1.2):** lastSeq in ring-buffer bounds AND LiveDocument not evicted?
    - Yes → REPLAY {transactions serverSeq > lastSeq} (branch E)
    - No → RESYNC_FULL_STATE {snapshot, currentServerSeq} (branch F)
13. **Merge branches E+F**
14. **Activity:** Client applies replay/resync, marks ready
15. **Activity:** Update `connectionStatus=Connected`
16. **Activity:** `PresenceService` adds to Awareness (ephemeral channel)
17. **Activity:** Broadcast presence to other participants
18. **End:** Joined, can edit (if Editor/Owner) or view (if Viewer)

**Alternative Flows:**
- Reconnect during grace (step 6, branch A): rejoins without creating new session
- Network failure during handshake → retry with exponential backoff (UC-11)

**Swimlanes:** User, CollaborationService, SynchronizationService, PresenceService

**Referenced:** UC-09, CD-07, CD-11, STD-01, STD-02, STD-03, BR-30, DEC-06

---

#### 3.3.3 ACT-03: Activity — Collaborative Editing (from BP-3, CD-08)

**Diagram:** `diagrams/analysis/activity/DICS-B-ACT-03-CollaborativeEditing.drawio`

**Flow:**
1. **Start:** Editor in Active session (Connected state)
2. **Activity:** Editor performs edit operation (add/move/resize/text/style/connect)
3. **Activity:** Client creates Yjs transaction with field-set (MOVE: only x,y, BR-25)
4. **Activity:** Send transaction to Collaboration Sidecar via WebSocket binary
5. **Activity:** **Acquire per-diagram lock** (BR-21)
6. **Activity:** Authz callback: `PermissionChecker.canEdit()` [checks RAM cache, BR-33]
7. **Decision:** Authorized?
   - No → Reject, no seq, no broadcast (BR-22), release lock → branch REJECT
   - Yes → Continue
8. **Activity:** Apply transaction to Y.Doc (Yjs CRDT merge by field, BR-26)
9. **Activity:** Assign `serverSeq` (1 per transaction, monotonic, BR-28)
10. **Activity:** Append to ring-buffer (RAM, sizing PROPOSAL)
11. **Activity:** **Broadcast {serverSeq, clientId, transactionData} to all participants BEFORE releasing lock** (BR-21, BR-22)
12. **Activity:** Release per-diagram lock
13. **Activity (async, outside lock):** Mark dirty → `AutoSaveService` starts/resets debounce timer
14. **Fork to two parallel flows:**
    - **Flow A (Other Participants):**
      1. Receive broadcast
      2. Validate seq via ordered buffer (BR-29)
      3. **Decision:** seq == lastApplied + 1?
         - Yes → Apply transaction to local Y.Doc, update canvas
         - No → Buffer, detect gap, REQUEST_REPLAY (STD-03)
      4. Rendering updated
    - **Flow B (AutoSave):**
      1. Debounce timer (250-1000ms) expires
      2. Serialize Y.Doc
      3. Write `Diagram.content` with @Version check (BR-23)
      4. **Does NOT create DiagramVersion** (BR-17)
15. **Merge** parallel flows
16. **Decision:** More edits?
    - Yes → Return to step 2
    - No → Continue idle
17. **End:** Edits applied, synchronized, flushed

**Branch REJECT (from step 7):**
1. Release lock
2. Send rejection to client
3. Evict membership if permission revoked (DEC-09)
4. Force disconnect participant
5. End (rejected)

**Conflict Resolution (embedded in step 8):**
- Different fields on same object: Yjs keeps both changes (merge)
- Same field: Yjs CRDT deterministic resolution (not by serverSeq — seq only for total order)
- Drag in progress when remote change: rebase origin, keep delta OR cancel if object deleted (BR-26)

**Ephemeral Channel (Cursor/Drag, parallel to main flow):**
- Cursor move → Awareness stream (30-60/s, coalesced rAF, no DB, no serverSeq, BR-31)
- Drag ghost → Awareness stream (ephemeral, coalesced)
- **Commit transaction with serverSeq ONLY when mouse released** (BR-31)
- Cursor handler: 0 DB queries (BR-36)

**Swimlanes:** Editor Client, Collaboration Sidecar (Sync Service), Viewer Clients, AutoSave Service

**Referenced:** UC-13, CD-08, CD-21, STD-03, STD-04, BR-16, BR-19, BR-21-29, BR-31, BR-33, BR-36

---

## 4. Traceability and Consistency

### 4.1 UC to Class Coverage

Each UC-01 to UC-25 traces to:
- At least one Boundary class
- At least one Control class
- At least one Entity class

Full traceability matrix in [00-brief-traceability.md](00-brief-traceability.md).

### 4.2 BR to Analysis Artifact Trace

Each BR-01 to BR-37 is enforced by:
- Entity attributes/associations (structural)
- Control operations (behavioral)
- Communication diagram guards (dynamic)
- State diagram transitions (lifecycle)

Examples:
- BR-01 (creator → Owner): `Diagram.ownerId` set in CD-01
- BR-17 (AutoSave ≠ Snapshot): STD-04 transitions do not create DiagramVersion (except FINAL_FLUSH)
- BR-21 (broadcast in lock): CD-08 step 11, ACT-03 step 11
- BR-33 (membership cache): `PermissionChecker.checkMembershipAtSubscribe()` in CD-07

### 4.3 GATE-B2 Exit Criteria

✓ All 25 UCs have corresponding Communication Diagrams  
✓ All state-dependent control objects have State Diagrams  
✓ CD v2 updated with state guards from STDs  
✓ Canonical class names enforced (GATE-B1 catalogue)  
✓ No orphan classes in inventory  
✓ Activity diagrams refine key business processes  
✓ Ready for Phase C (Design Modeling)

---

## 5. Approval

| Role | Name | Signature | Date |
|---|---|---|---|
| Analysis Lead | TBD | | |
| System Analyst | TBD | | |
| Technical Reviewer | TBD | | |

---

**Next Document:** [04-architecture-design.md](04-architecture-design.md) — Architecture, Design Class Diagram, ERD, Implementation Spec
