# MASTER PROJECT CONTEXT

# DIAGRAM INTERACTION SYSTEM (DIS)

**Document Type:** System Context / Project Foundation\
**Version:** 1.2\
**Supersedes:** v1.1\
**Project Category:** Web-based Collaborative Diagram Editor\
**Core Concept:** Diagram-centric Real-time Collaboration Platform

**Change summary (v1.2):** Live document trên RAM của server + Yjs sidecar đồng bộ hiển thị; broadcast ngay sau commit điểm RAM kèm `serverSeq`; flush xuống DB không đồng bộ theo lô qua một writer duy nhất (`FlushScheduler`, debounce 250–1000ms ghi `Diagram.content`); snapshot tạm thời 5 giây lưu cột DB (`DiagramSession.tempSnapshot`, không phải `DiagramVersion`); flush cuối sau 2 phút grace period tạo tối đa một `DiagramVersion(source=FINAL_FLUSH)` nếu nội dung thay đổi. Cursor/presence/drag ephemeral tách khỏi DB và React state. Bỏ đường autosave ghi-toàn-bộ khỏi luồng realtime. Thêm metrics, load test 100 WS client và scale-out gate. Không thêm thực thể miền thứ bảy trong v1.2 (op-log chỉ qua đề xuất §14.20).

Thuật ngữ thống nhất trong toàn văn: **LiveDocument** = tài liệu sống trên RAM; **temp snapshot** != version; **dirty flush** = ghi toàn bộ nội dung đã serialize từ RAM xuống DB theo lô (không phải op-log bền); **serverSeq** = số thứ tự server cấp cho mỗi Yjs transaction được chấp nhận; **ephemeral channel** = kênh cursor/drag/awareness không `serverSeq`, không DB.



---



# 1. PROJECT OVERVIEW

## 1.1. Project Vision

The project aims to develop a web-based Diagram Interaction & Collaboration System (DICS), a collaborative diagram editing platform inspired by tools such as draw\.io (diagrams.net).

The system allows users to create, edit, save, store, share, and collaborate on diagrams in real time.

The most important aspect of the system is not classroom management, project management, or user management. Its primary purpose is to provide an interactive environment where users can work together on the same diagram.

The central entity of the entire system is **Diagram**.

Users interact with diagrams through individual editing or real-time collaborative sessions.

The platform must support:

- Creating and editing diagrams.
- Saving and storing diagrams.
- Sharing diagrams with other users.
- Allowing multiple users to participate in the same diagram.
- Real-time synchronization of editing operations.
- Tracking collaboration participants.
- Managing diagram versions and editing history.
- Comparing and restoring previous diagram versions.
- Supporting multiple diagram types with an extensible architecture.

## 1.2. Product Direction

The system is a combination of:

1. A diagram editor similar to draw\.io.
2. An online diagram storage platform.
3. A diagram-sharing platform.
4. A real-time collaborative editing environment.
5. A diagram version-control system.

These capabilities must be integrated into one unified application.

The product should be simple and focused rather than becoming a large enterprise management platform.



---



# 2. SYSTEM SCOPE

## 2.1. Core Functional Modules

The system consists of five primary functional modules.

### Module 1: Diagram Editing

Responsible for creating and editing diagrams.

Main capabilities:

- Create a new diagram.
- Select diagram type.
- Add shapes and objects to the canvas.
- Move, resize, rotate, and delete objects.
- Edit text and object properties.
- Connect objects using connectors and relationships.
- Customize colors, borders, fonts, and styles.
- Zoom and navigate the canvas.
- Undo and redo operations.
- Import and export diagrams.

### Module 2: Diagram Storage

Responsible for storing and retrieving diagrams.

Main capabilities:

- Load existing diagrams from persistent storage into the live editing state when an editing episode begins.
- Hold the actively edited diagram content in server RAM as a **LiveDocument** (xem §7.6, §9.1), không ghi trực tiếp xuống DB trên đường broadcast realtime.
- Flush thay đổi xuống DB không đồng bộ theo lô qua **một writer duy nhất** `FlushScheduler` (§12.3): debounce 250–1000ms ghi toàn bộ nội dung đã serialize vào `Diagram.content`; timer 5 giây ghi `DiagramSession.tempSnapshot` (cột DB, xem §8.2). Hai timer chỉ đánh dấu việc đến hạn, không phải hai writer độc lập.
- Tạo temp snapshot mỗi 5 giây cho diagram đang dirty — temp snapshot **không phải** `DiagramVersion` (không `versionNumber`, không restore được, bị ghi đè).
- Khi participant cuối cùng rời khỏi và hết 2 phút grace period, flush cuối: ghi `Diagram.content`, tạo tối đa một `DiagramVersion(source=FINAL_FLUSH)` nếu nội dung thay đổi so với điểm đầu phiên, đóng phiên (xem §8.2, §8.3, §12.4).
- View diagrams owned by the current user.
- Search diagrams.
- Delete diagrams.
- Preserve diagram data in an editable structured format.

`Diagram.content` chỉ được cập nhật qua flush phía server có kiểm tra `@Version` (§9.3, §12.2), không qua ghi-toàn-bộ không kiểm tra version từ client trong luồng realtime.

### Module 3: Diagram Sharing & Access Control

Responsible for sharing diagrams with other users.

Main capabilities:

- Share diagrams with other users.
- Generate shareable links.
- Invite users to access diagrams.
- Assign access permissions.
- Revoke access.
- Allow authorized users to open shared diagrams.

The access-control model contains four roles arranged in an inheritance hierarchy:

**Owner → Editor → Viewer → User**

Each higher role inherits all Use Cases and permissions of the role immediately below it, then adds its own capabilities.

- **User (base role):** General authenticated system user. Can access the application, view and search diagrams they are authorized to discover, create a new diagram, and manage their own basic account/session.
- **Viewer:** Inherits all User Use Cases and can additionally open and view a diagram shared with them, view permitted participants, and follow real-time updates. Cannot modify diagram content.
- **Editor:** Inherits all Viewer and User Use Cases and can additionally modify diagram content, participate in real-time editing, and save changes. Cannot manage sharing permissions or ownership.
- **Owner:** Inherits all Editor, Viewer, and User Use Cases and can additionally manage the diagram, delete it, share it, invite users, grant/revoke access, manage permissions, and manage/restore versions and collaboration sessions.

The hierarchy describes cumulative capabilities. A role higher in the hierarchy can perform the Use Cases of every lower role.

Owner, Editor, and Viewer are diagram-level roles assigned to a User for a particular Diagram. User is the base system-level role held by every authenticated account. A user can therefore be Owner of one Diagram, Editor of another, and Viewer of a third.

When a User creates a Diagram, that user becomes its Owner.

### Module 4: Real-time Collaboration

Responsible for allowing multiple users to interact with the same diagram simultaneously.

Main capabilities:

- Join a diagram.
- Leave a diagram.
- Create or join a collaboration session.
- Display currently connected participants.
- Display participant cursors.
- Synchronize editing operations.
- Update diagram content across connected clients.
- Track participant connection status.
- Manage participant permissions.
- Keep the live document of the diagram in server RAM for the duration of the editing episode: nạp từ DB ở lần join đầu tiên (checkpoint → temp snapshot mới hơn nếu có), đồng bộ realtime bằng Yjs ở sidecar (§9.1, §12.1), chỉ evict khỏi RAM sau flush cuối hoàn tất và tài liệu sạch (§12.3).
- Recover after reconnection bằng handshake `JOIN {lastSeq}`: replay các transaction còn trong RAM ring-buffer theo `serverSeq`, hoặc `RESYNC_FULL_STATE` khi không replay được (§9.4).
- Khi participant cuối cùng rời khỏi: phiên ở trạng thái chờ (grace) 2 phút, vẫn `ACTIVE`, LiveDocument vẫn trên RAM; rejoin tiếp tục cùng phiên. Hết 2 phút không hoạt động mới flush cuối, ghi nhận lần chỉnh sửa và đóng phiên (§7.9, §12.4).

**Individual Editing Mode:** một user mở diagram cũng khởi tạo đúng một phiên LiveDocument như collaborative editing (một participant); thay đổi đi qua cùng đường Yjs/`serverSeq`/flush như khi có nhiều người — không có đường autosave ghi-toàn-bộ riêng.

**Collaborative Editing Mode:** changes synchronized in real time; conflicting modifications handled safely bằng Yjs merge theo trường + rebase thao tác đang kéo (§9.3), không bằng ghi đè toàn bộ object.

### Module 5: Version Management

Responsible for managing diagram editing history.

Main capabilities:

- Automatically save current diagram content.
- Create version snapshots.
- View version history.
- View version details.
- Identify who created a version.
- Record version creation timestamps.
- Compare two versions.
- Restore a previous version.
- Preserve historical versions after restoration.

Version restoration must not overwrite or delete historical records.

Restoring an old version must create a new version based on the selected historical snapshot.



---



# 3. DIAGRAM TYPES AND EXTENSIBILITY

The system must support multiple diagram types.

Initial supported types include:

- UML Use Case Diagram.
- UML Class Diagram.
- UML Activity Diagram.
- UML Sequence Diagram.
- Entity Relationship Diagram (ERD).
- Flowchart.
- Mind Map.
- Network Diagram.

The system must not be hardcoded to support only these diagram types.

It should implement an extensible architecture using a Diagram Type Registry or equivalent plugin-based design.

Each diagram type may define:

- Type identifier.
- Type name.
- Supported shapes.
- Supported connectors.
- Shape properties.
- Connection rules.
- Validation rules.
- Import/export behavior.
- Rendering configuration.

New diagram types should be added without redesigning the entire diagram editor.



---



# 4. ACTORS AND ROLE INHERITANCE MODEL

The system has four related actors/roles:

- User
- Viewer
- Editor
- Owner

The role hierarchy is:

**Owner —|> Editor —|> Viewer —|> User**

This is an actor generalization hierarchy for Use Case modeling. Owner is the most privileged specialized actor; User is the general/base actor.

## 4.1. User (Base Role)

User represents any authenticated person using the application.

Base Use Cases:

- Access the application.
- View the user's accessible diagram list/workspace.
- Search diagrams the user is authorized to discover.
- Create a new diagram.
- Open diagrams for which the user has access.
- Manage basic account/session actions.

When a User creates a Diagram, the creator becomes that Diagram's Owner.

## 4.2. Viewer

Viewer is a User who has been granted read-only access to a particular Diagram.

Viewer inherits all User Use Cases and adds:

- Open a shared diagram.
- View diagram content.
- View other participants when presence visibility is permitted.
- Follow real-time diagram updates.

Restrictions:

- Cannot modify diagram content.
- Cannot create, update, or delete diagram versions.
- Cannot change sharing settings or access permissions.

## 4.3. Editor

Editor is a Viewer who has been granted editing access to a particular Diagram.

Editor inherits all Viewer and User Use Cases and adds:

- Edit diagram content.
- Add, modify, move, resize, and delete diagram objects.
- Participate in real-time collaborative editing.
- Save diagram changes.
- Use undo and redo for editing operations.
- Create a version snapshot if the configured policy allows Editors to do so.

Restrictions:

- Cannot transfer ownership.
- Cannot grant, revoke, or change another user's access.
- Cannot delete the Diagram.
- Cannot restore a historical version unless the Owner explicitly enables that capability.

## 4.4. Owner

Owner is the User who owns a particular Diagram.

Owner inherits all Editor, Viewer, and User Use Cases and adds:

- Delete the Diagram.
- Share the Diagram.
- Invite other users.
- Grant, change, and revoke diagram access.
- Manage the Diagram's access permissions.
- View and manage version history.
- Restore a previous version.
- Manage collaboration sessions and participant access.
- Manage diagram-level settings.

Each Diagram must have exactly one Owner.

## 4.5. Role Assignment and Scope

- User is the base system-level role for every authenticated account.
- Viewer, Editor, and Owner are contextual roles assigned per Diagram.
- A user may hold different diagram-level roles on different Diagrams.
- For a given Diagram, a user has one effective highest role: Owner, Editor, Viewer, or base User access.
- The effective permissions are cumulative through inheritance; permissions must not be duplicated as unrelated role definitions.
- The Owner is represented by `Diagram.ownerId`. Other diagram-level grants are represented by `DiagramAccess`.
- A user without a DiagramAccess record may still access a Diagram if it is public or otherwise explicitly discoverable under the system's access policy; private access must always be validated.

Do not introduce Teacher, Student, Classroom Manager, or other business-specific actors.



---



# 5. CORE DOMAIN MODEL

The entire system must be designed around Diagram as the central business entity.

The recommended initial domain model contains six core entities.

## 5.1. User

Represents an application user.

Main attributes:

- userId
- fullName
- email
- passwordHash
- createdAt

Responsibilities:

- Identify users.
- Provide the base User role and common Use Cases.
- Own diagrams.
- Participate in collaboration sessions.
- Receive diagram access permissions.
- Create diagram versions.

## 5.2. Diagram

The central entity of the system.

Main attributes:

- diagramId
- ownerId
- name
- description
- diagramType
- content
- currentVersionId
- createdAt
- updatedAt

Responsibilities:

- Represent a diagram.
- Store current diagram content.
- Identify the diagram owner.
- Connect diagram versions.
- Connect collaboration sessions.
- Connect access permissions.

Diagram content should use a structured, editable data format such as JSON.

## 5.3. DiagramVersion

Represents a historical snapshot of a diagram.

Main attributes:

- versionId
- diagramId
- versionNumber
- snapshot
- createdBy
- description
- createdAt

Responsibilities:

- Preserve diagram snapshots.
- Record version creation information.
- Support version history.
- Support version comparison.
- Support restoration.

Each version belongs to exactly one Diagram.

## 5.4. DiagramSession

Represents a collaborative working session associated with a Diagram.

Main attributes:

- sessionId
- diagramId
- status
- startedAt
- endedAt

Responsibilities:

- Represent a collaboration session.
- Track session lifecycle.
- Associate participants with a particular diagram session.

A Diagram can have multiple historical sessions.

The system should prevent multiple conflicting active editing sessions from corrupting the same diagram. Multiple sessions may be supported when the synchronization architecture can maintain a consistent shared state.

## 5.5. SessionParticipant

Represents the participation of a User in a DiagramSession.

Main attributes:

- participantId
- sessionId
- userId
- role
- joinedAt
- leftAt
- connectionStatus

Responsibilities:

- Record who joined a session.
- Record when a user joined.
- Record when a user left.
- Record the user's session permission.
- Track participation history.

A User may participate in multiple sessions.

A Session may contain multiple participants.

Participation history should be preserved after a user leaves.

## 5.6. DiagramAccess

Represents the access permission granted to a User for a Diagram.

Main attributes:

- accessId
- diagramId
- userId
- permission
- grantedAt

Responsibilities:

- Associate users with diagrams.
- Store permission levels.
- Support sharing.
- Support permission changes.
- Support access revocation.

The Owner is the diagram owner and should not need a redundant DiagramAccess record unless the implementation has a specific reason.

#### 5.x. Cột bổ sung cho LiveDocument / flush / `serverSeq` (v1.2, không thêm thực thể)

Chỉ thêm cột và ràng buộc trên sáu thực thể hiện có; chi tiết index/unique xem §12.5, §13.7:

- `Diagram`: `serverSeq` (authoritative, §9.4), `lastFlushedSeq`, `flushedAt`, `objectVersion` (`@Version`, phân biệt với `DiagramVersion.versionNumber`).
- `DiagramSession`: `lastActiveAt`, `tempSnapshot` (nullable, lưu DB — RAM-only bị cấm, §8.2), `lastSnapshotAt`, `lastSnapshotSeq`, `flushedSeq` (mốc flush *trong phiên*), `flushedAt`, generated column `activeDiagramId` (§12.5). Lưu ý: `Diagram.serverSeq` là nguồn sự thật duy nhất cho sequence; `DiagramSession.flushedSeq` chỉ là mốc tiến độ flush của phiên, không phải sequence authority thứ hai.
- `DiagramVersion`: `sessionId` (nullable, provenance cho `FINAL_FLUSH`/`RESTORE`), `serverSeq` tại thời điểm chốt, `source` ∈ {`MANUAL`, `FINAL_FLUSH`, `RESTORE`}. Cột `snapshot` giữ nguyên format.

LiveDocument, per-diagram lock, replay ring-buffer (RAM), undo stack (client) và membership cache là runtime state, không phải cột, không phải thực thể (§13.4). Op-log bền nếu muốn dùng phải qua đề xuất thực thể thứ bảy tại §14.20 — v1.2 không có op-log table.




---



# 6. CORE ENTITY RELATIONSHIPS

The initial cardinalities are:

1. User (1) — owns — (0..\*) Diagram.
2. Diagram (1) — has — (0..\*) DiagramVersion.
3. Diagram (1) — has — (0..\*) DiagramSession.
4. DiagramSession (1) — contains — (0..\*) SessionParticipant.
5. User (1) — participates in — (0..\*) SessionParticipant.
6. Diagram (1) — grants — (0..\*) DiagramAccess.
7. User (1) — receives — (0..\*) DiagramAccess.
8. User (1) — creates — (0..\*) DiagramVersion.

Important domain rules:

- Each Diagram has exactly one Owner.
- Each DiagramVersion belongs to exactly one Diagram.
- Each DiagramSession belongs to exactly one Diagram.
- Each SessionParticipant belongs to exactly one User and one DiagramSession.
- Each DiagramAccess belongs to exactly one User and one Diagram.
- A user must have valid access before joining a private collaboration session.

Avoid introducing unnecessary entities without a clear business requirement.



---



# 7. IMPORTANT DOMAIN DISTINCTIONS

The following concepts must never be confused or merged.

## 7.1. Diagram

Represents the actual diagram and its current editable content.

## 7.2. DiagramVersion

Represents a saved historical snapshot of Diagram content.

A version is not a collaboration session.

## 7.3. DiagramSession

Represents a period of collaborative work on a Diagram.

A session is not a diagram version.

## 7.4. SessionParticipant

Represents a User participating in a particular session.

It records participation history, not diagram ownership.

## 7.5. DiagramAccess

Represents a user's authorization to access a Diagram.

It is different from actual session participation.

A user can have permission to edit a diagram without currently participating in a session.

A user can leave a session while retaining access permission.

## 7.6. LiveDocument (RAM) vs Persisted Diagram Content

LiveDocument là bản đang chỉnh sửa của một Diagram trên RAM của server (một `Y.Doc` mỗi diagram, do sidecar Yjs giữ — §9.1, §12.1). Nó là trạng thái được broadcast/merge realtime, **không phải** thực thể miền và không phải `Diagram.content`.

- `Diagram.content` là trạng thái đã flush gần nhất; có thể chậm hơn LiveDocument tối đa trong cửa sổ dirty flush (§12.3).
- Cold load: nạp `Diagram.content`, phủ temp snapshot nếu `lastSnapshotSeq` mới hơn, đặt `serverSeq` hiện tại theo `Diagram.serverSeq`.

## 7.7. Temporary Snapshot vs DiagramVersion

Temp snapshot là checkpoint phục hồi crash, lưu **trên DB** tại `DiagramSession.tempSnapshot` kèm `lastSnapshotSeq`/`lastSnapshotAt`, tạo mỗi 5 giây khi dirty. Nó bị ghi đè, không `versionNumber`, không vào lịch sử, không restore được từ UI. Snapshot chỉ nằm trên RAM không sống sót sau crash và bị cấm mô tả là recovery snapshot.

**Giới hạn mất dữ liệu khi crash (một phát biểu duy nhất, áp dụng mọi mục):** nếu dirty flush (debounce) thành công đều, mất tối đa cửa sổ debounce 250–1000ms op đã broadcast nhưng chưa flush; nếu debounce flush đang lỗi nhưng temp snapshot 5 giây thành công, mất tối đa 5 giây. Không tuyên bố mất bằng không.

## 7.8. Debounce Flush vs Temp Snapshot vs Final Flush vs Version Snapshot

| Cơ chế | Kích hoạt | Ghi | Tạo `DiagramVersion`? |
|---|---|---|---|
| Dirty flush (debounce) | 250–1000ms sau thay đổi cuối | `Diagram.content` + `lastFlushedSeq`/`flushedAt` | Không |
| Temp snapshot | Mỗi 5s khi dirty | `DiagramSession.tempSnapshot` @ `lastSnapshotSeq` | Không |
| Final flush | 0 participant quá 2 phút (§12.4) | `Diagram.content` + tối đa một `DiagramVersion(source=FINAL_FLUSH)` + xoá temp snapshot + session `ENDED` | Có, tối đa một/phiên |
| Manual/policy | User action / policy (§8.3) | `DiagramVersion(source=MANUAL)` | Có |
| Restore | Owner restore (§8.4) | Nội dung hiện tại + `DiagramVersion(source=RESTORE)` | Có, tạo mới, không ghi đè lịch sử |

Final flush **bỏ qua** tạo version nếu nội dung không đổi so với đầu phiên (`serverSeq` == mốc đầu phiên / content hash không đổi) — không tạo version rỗng cho phiên join-rồi-leave không sửa. Tính idempotent: `UNIQUE` trên generated column `finalFlushSessionId = CASE WHEN source='FINAL_FLUSH' THEN sessionId END` (§12.5); sweeper chạy lại sau crash giữa chừng không tạo trùng. `createdBy` của FINAL_FLUSH = last editor trước khi leave, không có thì session creator.

## 7.9. DiagramSession Grace Period vs ENDED

`ACTIVE` gồm cả lúc còn participant và 2 phút grace sau participant cuối rời. Trong grace: session vẫn `ACTIVE` (unique-ACTIVE §12.5 giữ nguyên), LiveDocument vẫn trên RAM, rejoin dùng lại cùng session, không tạo row mới, không final flush, không version. `ENDED` chỉ do sweeper sau khi grace hết với 0 participant, hoặc Owner end-session chủ động (force-flush trước, §12.4). Không bao giờ đóng session ngay khi participant cuối disconnect.




---



# 8. VERSION MANAGEMENT RULES

Version Management is one of the most important aspects of this project.

The system must distinguish between:

1. Current Diagram State.
2. Auto Save.
3. Version Snapshot.
4. Version Restoration.

## 8.1. Current Diagram State

Hai lớp trạng thái:

1. **LiveDocument (RAM):** trạng thái đang chỉnh sửa, nguồn đồng bộ realtime; op áp vào RAM rồi broadcast.
2. **Persisted current state (`Diagram.content`):** checkpoint bền gần nhất qua flush phía server (§8.2).

Khi không có phiên mở, persisted state là toàn bộ sự thật bền. Khi phiên mở, LiveDocument mới nhất và persisted có thể chậm hơn tối đa cửa sổ flush — giới hạn crash chung tại §7.7. Mọi đường ghi persisted đều qua `FlushScheduler` có kiểm tra `@Version` (§12.2). Client không ghi-toàn-bộ `Diagram.content` trong luồng realtime; endpoint lưu thủ công ngoài realtime (nếu giữ) bắt buộc kiểm tra version, đi qua `FlushScheduler`, và không chạy khi diagram đang có LiveDocument ACTIVE. `Diagram.content`, temp snapshot và `DiagramVersion` là ba khái niệm khác nhau (§8.3).

## 8.2. Auto Save

Auto Save là dirty flush không đồng bộ từ LiveDocument xuống DB, tách khỏi đường broadcast. Ba tầng, **một writer** (`FlushScheduler`, §12.3) — các timer chỉ đánh dấu việc đến hạn, một lần thực thi serialized theo diagram thực hiện các ghi đến hạn dưới per-diagram lock rồi tiến các mốc seq atomically:

### Tầng 1 — Dirty flush debounce 250–1000ms
Mặc định 500ms sau thay đổi cuối của diagram dirty: serialize toàn bộ RAM state và ghi `Diagram.content` kèm `@Version objectVersion` + bounded retry (§9.3); thành công mới tiến `Diagram.lastFlushedSeq`/`flushedAt` và `DiagramSession.flushedSeq`. Bắt đầu flush mới chỉ sau flush trước hoàn tất (single-flight). Flush chậm/lỗi không chặn broadcast, phải retry và có metric (§11.2). v1.2 không dùng persisted op-log: dirty flush ghi whole-content đã serialize (quyết định §12.3, giới hạn 6 thực thể §14.19); replay reconnect lấy từ RAM ring-buffer hoặc `RESYNC_FULL_STATE` (§9.4).

### Tầng 2 — Temp snapshot 5 giây (lưu DB)
Mỗi 5 giây nếu dirty kể từ snapshot gần nhất: ghi serialize RAM state vào `DiagramSession.tempSnapshot` + `lastSnapshotSeq`/`lastSnapshotAt`. Temp snapshot chỉ phục hồi crash/rút ngắn đoạn phải nạp lại; không phải `DiagramVersion` (§8.3). Snapshot ghi cùng nội dung vừa flush thành công thì chỉ ghi metadata mốc, không ghi đè trùng lặp (coalescing, §12.3). RAM-only snapshot bị cấm.

### Tầng 3 — Final flush (cuối + grace 2 phút)
Participant cuối rời: không đóng ngay, bắt đầu grace 2 phút từ `lastActiveAt`. Rejoin/hoạt động trong grace đặt lại bộ đếm, tiếp tục cùng LiveDocument/session. Hết grace với 0 participant: chạy dirty flush còn sót, ghi `Diagram.content`, tạo tối đa một `DiagramVersion(source=FINAL_FLUSH)` nếu nội dung đổi (§7.8), xoá temp snapshot, `ENDED`, rồi mới evict LiveDocument. Evict cấm trên tài liệu dirty chưa flush (§12.3).

Cả ba tầng không tạo version sau từng thao tác. Các nhịp 250–1000ms / 5s / 2 phút là hợp đồng hành vi mặc định, cấu hình được trong phạm vi đó.

## 8.3. Version Snapshot

Phân biệt nghiêm ngặt hai loại snapshot:

**Temp snapshot phục hồi (không phải phiên bản):** tự động 5 giây khi dirty (§8.2 Tầng 2); chỉ để phục hồi crash; không `versionNumber`, không lịch sử, không hiển thị, không restore được, bị ghi đè, bị xoá khi final flush hoàn tất; không làm đổi `Diagram.content`, không tính là lần chỉnh sửa.

**Version Snapshot (`DiagramVersion`, bất biến):** tạo khi user có quyền tạo thủ công (`MANUAL`); tại final flush nếu nội dung đổi so với đầu phiên (`FINAL_FLUSH`, tối đa một/phiên, skip nếu không đổi — §7.8); theo policy cấu hình; khi đạt milestone; và khi restore (§8.4, tạo `RESTORE` mới). `source` ∈ {`MANUAL`, `FINAL_FLUSH`, `RESTORE`} ở mọi nơi. Không flush debounce/temp nào được chạm vào `DiagramVersion` ngoài final flush. `Version != Session != Autosave` (BR-17, BR-18 giữ nguyên).

## 8.4. Version Restoration

When restoring Version N:

1. Retrieve the selected version snapshot.
2. Verify the user's restoration permission.
3. Create a new version based on the selected snapshot.
4. Update the current Diagram content.
5. Preserve all previous versions.
6. Synchronize the restored state with active collaboration participants.

For example:

Version 1 → Version 2 → Version 3 → Version 4

If Version 2 is restored, the history becomes:

Version 1 → Version 2 → Version 3 → Version 4 → Version 5

Version 5 contains the restored content of Version 2.

Version 3 and Version 4 must remain accessible.



---



# 9. REAL-TIME COLLABORATION RULES

Real-time collaboration is a core feature, not an optional extension. The system must support multiple participants, real-time synchronization, presence, cursor visualization, permission validation, connection tracking, reconnection/state recovery and conflict resolution. Every editing operation must be validated against permission; Viewers must not modify content; lost updates under concurrency must be avoided.

## 9.1. Yjs placement (chốt một phương án) + LiveDocument trên RAM

**Quyết định:** Yjs chạy trong **Node.js collaboration sidecar** (Hocuspocus/y-websocket style) co-deploy cùng Spring Boot ở v1; cấm viết "Spring Boot/JVM chạy Yjs" (JVM không có port Yjs trưởng thành). Sidecar giữ `Y.Doc` trên RAM, áp/merge update đồng thời và broadcast. Spring Boot giữ xác thực, phân quyền Owner→Editor→Viewer→User, REST, sáu thực thể miền và điều phối flush/snapshot/final flush qua internal persist callback kèm mốc `serverSeq` + trạng thái đã serialize. Sidecar không tự quyết quyền: mỗi transaction muốn áp phải qua authz callback tới Spring (membership cache §9.6) trước khi được chấp nhận.

Transport chốt: client↔sidecar dùng WebSocket binary của Hocuspocus/y-websocket cho Yjs sync + Awareness; client↔Spring dùng **STOMP** cho presence/flush-notifications và làm sẵn cho broker relay (§12.6). Không còn Socket.IO, không còn "STOMP-or-Socket.IO".

Lớp lưu trữ: broadcast ngay từ RAM / dirty flush debounce→`Diagram.content` / temp snapshot 5s→cột DB trên `DiagramSession` / final flush sau grace 2 phút→`Diagram.content` + tối đa một `FINAL_FLUSH` version (§7.8). DB không phải nguồn sự thật tức thời của phiên.

## 9.2. Serialize theo diagram: lock bảo vệ seq/broadcast/flush, Yjs merge theo trường

Mỗi `diagramId` có một per-diagram lock (ở instance sở hữu LiveDocument, §12.6). Trong lock, một Yjs transaction từ client đi đúng thứ tự: (1) authz qua Spring callback, (2) áp vào `Y.Doc`, (3) gán `serverSeq` — **một transaction được chấp nhận = một `serverSeq`**, không gắn seq cho awareness/ephemeral, (4) ghi transaction vào RAM replay ring-buffer, (5) **broadcast kèm `{serverSeq, clientId}` trước khi release lock. Op kế tiếp chỉ gán seq/broadcast sau bước 5, nên thứ tự broadcast luôn bằng thứ tự `serverSeq`. Lock không merge nội dung: hai transaction chạm field khác nhau cùng object được giữ cả hai bởi Yjs; cùng field thì Yjs CRDT quyết định thắng, còn `serverSeq` chỉ cho tổng thứ tự chấp nhận/gap/replay — không dùng seq quyết field thắng. Transaction bị từ chối không áp, không seq, không broadcast, không đốt số.

## 9.3. Chống mất dữ liệu

**Broadcast afterCommit (định nghĩa duy nhất):** commit point = áp RAM thành công + đã gán seq **trong lock**; broadcast diễn ra trong lock ngay sau commit point đó, trước release. DB transaction (flush) không bao giờ broadcast op; `afterCommit` của DB-tx chỉ dùng cho thông báo phía flush (đã flush xong), không dùng cho op broadcast. `Diagram.objectVersion` (`@Version`, tách khỏi `versionNumber`) bảo vệ mọi ghi DB; `OptimisticLockException` retry có giới hạn (3–5 lần, backoff) trong lock ở tầng persist, hết retry giữ dirty trên RAM để chu kỳ sau — không rollback op đã broadcast, không ghi đè bằng dữ liệu cũ.

**Cấm whole-document autosave khỏi realtime:** không endpoint nào nhận toàn bộ `Diagram.content` từ client khi session `ACTIVE`. Nguồn ghi duy nhất khi ACTIVE là `FlushScheduler` (§12.3) và restore có kiểm soát. Checkpoint whole-document còn lại (ngoài realtime) bắt buộc `expectedVersion` + `expectedServerSeq`, lệch → 409, bên gửi nạp lại trạng thái mới nhất.

## 9.4. Op thu nhỏ phía editor, `serverSeq`, gap, replay handshake

Wire của Yjs là binary update opaque nên server **không** validate/từ chối field theo bảng op thủ công (quy định cũ bị bãi bỏ để tương thích Yjs). Thu nhỏ nằm ở editor: mỗi object là một `Y.Map` theo trường (`x`,`y`,`width`,`height`,`text`, style…); editor chỉ set các field thay đổi trong một transaction — `MOVE` chỉ set `x`/`y`, text/style/size là các field-set riêng, không gửi lại whole object/whole document trong transaction sửa field (ngoại lệ `CREATE` set toàn bộ object mới).

`serverSeq` đơn điệu theo diagram, bắt đầu 1, tăng 1/transaction chấp nhận, xuyên phiên, persist tại `Diagram.serverSeq` (§5.x), re-seed khi nạp. RAM ring-buffer giữ transaction gần nhất (cấu hình theo số op/thời gian, ví dụ 1000 op hoặc 10 phút). Trước scale-out phải có shared/leased sequencing (§12.6).

Handshake: client gửi `JOIN {clientId, lastSeq}` (`lastSeq`=lớn nhất đã áp). Server trả `REPLAY {transactions có serverSeq>lastSeq, tăng dần}` nếu còn trong ring-buffer và LiveDocument chưa evict; ngược lại `RESYNC_FULL_STATE {snapshot, serverSeq}`. Client duy trì ordered buffer: chỉ áp khi `seq==lastAppliedSeq+1`; lớn hơn → giữ buffer, quá ngưỡng (ví dụ 1s) gửi `REQUEST_REPLAY {lastSeq}`; trùng `seq`/`transactionId` → bỏ qua kể cả op của mình. Mất kết nối: tự reconnect backoff, gửi `JOIN` kèm `lastSeq` hiện tại, transaction phát lúc mất kết nối xếp hàng cục bộ, chỉ gửi sau handshake xong.

## 9.5. Nhận theo trường, rebase drag, xoá từ xa

Hợp nhất do Yjs theo field (không thay whole object). Đang kéo: vị trí hiển thị = `origin` + delta cục bộ; nhận transaction từ xa chạm cùng object → rebase `origin` theo toạ độ xa mới nhất, giữ delta, áp field còn lại bình thường. Object đang kéo bị xoá từ xa → huỷ kéo, không gửi transaction `x`/`y` khi thả, không hồi sinh. ObjectId không tái sử dụng trong phiên (điều kiện cho undo-resurrect, §9.7).

## 9.6. Presence, cursor và drag ephemeral (kênh riêng, một nguồn sự thật cho online-list)

Ba kênh: (a) Yjs sync (ops có seq, reliable) qua sidecar WS; (b) presence bán bền trên STOMP topic `/presence`; (c) ephemeral cursor/drag lossy, **không DB, không seq, không ring-buffer/replay, không kích hoạt flush/snapshot/version**, server drop/coalesce latest-wins 30–60/s/user, nghẽn drop ephemeral trước.

Nguồn sự thật presence chốt: **Yjs Awareness (sidecar) là truth cho danh sách online hiển thị** (userId/màu/role/connected); **Spring RAM membership cache là truth authz** — kiểm tra một lần lúc subscribe/join, cache `(diagramId,userId)→{role,connected,checkedAt}`, cursor/ephemeral và authz callback chỉ tra RAM (miss mới 1 lần DB); evict + ngắt subscription khi hạ role Viewer/thu hồi access/leave/close, lan truyền evict qua broker khi scale-out (§12.6). `SessionParticipant` DB chỉ audit `joinedAt`/`leftAt`/`role` lúc join. Không duy trì hai online-list.

Payload ephemeral: cursor `{userId,clientId,x,y,ts}` qua Awareness; drag `{userId,clientId,objectId,x,y,ts}` qua Awareness — remote render ghost, không ghi `Y.Doc`. Thả chuột mới apply một transaction set `{x,y}` qua Yjs sync (có seq) — ephemeral cuối không thay commit này.

Client: `CursorStore` ngoài React (Map/ref), không setState/rerender/SVG khi cursor move; rAF flush xuống overlay DOM `pointer-events:none` bằng `transform: translate3d(...)` qua hàm pan/zoom dùng chung; gửi cũng coalesce theo rAF; cursor quá hạn ~4s tự gỡ. Presence vào React state được (thay đổi thưa) để cấp màu/nhãn.

## 9.7. Undo/redo = inverse transaction, client sở hữu stack

Undo stack do **client của tác giả op** sở hữu (một lựa chọn duy nhất): mỗi transaction cục bộ lưu inverse field-set (MOVE→set `{x0,y0}` cũ; PATCH→set field cũ trong đúng các field đã đổi; CREATE→delete key; DELETE→restore `Y.Map` object trước xoá). Undo = gửi inverse như transaction mới qua §9.2 (authz, seq mới, broadcast) — không snapshot mảng, không hoàn nguyên op người khác, stack xoá khi leave, vào lại rỗng, objectId không tái sử dụng trong phiên.



---



# 10. BUSINESS RULES

BR-01: Every Diagram must have exactly one Owner.

BR-02: A User may own multiple Diagrams.

BR-03: A Diagram may be shared with multiple Users.

BR-04: Only authorized users can access private Diagrams.

BR-05: The role hierarchy is Owner → Editor → Viewer → User.

BR-06: Each higher role inherits all Use Cases and permissions of the role immediately below it.

BR-07: User is the base system-level role; Viewer, Editor, and Owner are contextual roles assigned per Diagram.

BR-08: Only Owners and Editors can modify Diagram content.

BR-09: Viewers have read-only permissions.

BR-10: A Diagram can have multiple historical versions.

BR-11: Historical versions must not be overwritten during restoration.

BR-12: Every collaboration session belongs to one Diagram.

BR-13: Every SessionParticipant belongs to one User and one DiagramSession.

BR-14: Participant join and leave timestamps should be recorded.

BR-15: Leaving a collaboration session must not automatically revoke diagram access.

BR-16: Changes made by participants must be synchronized to authorized connected users.

BR-17: Auto Save and Version Snapshot are separate mechanisms.

BR-18: A restoration operation creates a new historical version.

BR-19: Access permissions must be checked on the server, not only in the frontend.


BR-20: LiveDocument nằm trên RAM của server (sidecar Yjs, §9.1); DB chỉ nhận dữ liệu qua `FlushScheduler`. Dirty flush debounce 250–1000ms, temp snapshot 5s (cột DB trên `DiagramSession`) và final flush sau grace 2 phút là ba lớp riêng có một writer (§12.3).

BR-21: Mọi transaction ghi vào một diagram được serialize theo `diagramId`; trong lock đi qua authz → áp `Y.Doc` → gán `serverSeq` → ring-buffer → broadcast **trước khi release lock**. Diagram khác chạy song song.

BR-22: Server chỉ broadcast transaction đã chấp nhận và đã có `serverSeq` (commit point RAM §9.3). Transaction bị từ chối/rollback không được gán seq, không broadcast. DB-tx `afterCommit` chỉ cho thông báo flush.

BR-23: Mọi ghi DB vào `Diagram` kiểm tra `@Version objectVersion` (tách khỏi `versionNumber`) với bounded retry; hết retry giữ dirty trên RAM, không ghi đè dữ liệu cũ, không rollback op đã broadcast.

BR-24: Cấm whole-document autosave không kiểm tra version trong luồng realtime; ghi `Diagram.content` khi ACTIVE chỉ qua `FlushScheduler`/restore; checkpoint whole-document còn lại bắt buộc `expectedVersion`+`expectedServerSeq`, lệch → 409.

BR-25: Editor thu nhỏ thay đổi theo trường trong Yjs transaction (MOVE chỉ set `x`,`y`; text/style/size set đúng field đổi; CREATE mới được set whole object). Server không validate field trên binary Yjs update; authz kiểm tra ở persist callback trước khi áp.

BR-26: Phía nhận merge theo trường qua Yjs; op từ xa chạm object đang kéo → rebase delta lên origin mới nhất; object bị xoá từ xa khi đang kéo → huỷ kéo, không gửi commit, không hồi sinh. ObjectId không tái sử dụng trong phiên.

BR-27: Undo/redo là inverse transaction theo object/field do client của tác giả sở hữu, gửi như transaction mới có `serverSeq`; chỉ undo op của mình; không snapshot mảng; stack xoá khi leave.

BR-28: `serverSeq` đơn điệu theo diagram, một seq cho một Yjs transaction được chấp nhận, persist tại `Diagram.serverSeq`, xuyên phiên; trước scale-out phải dùng shared/leased sequencing (§12.6).

BR-29: Client áp transaction theo ordered buffer theo `serverSeq`, dedupe theo seq/transactionId; gap phải `REQUEST_REPLAY`, không áp thẳng op đến muộn.

BR-30: Reconnect handshake `JOIN {lastSeq}` → `REPLAY` (còn ring-buffer) hoặc `RESYNC_FULL_STATE`; không gửi transaction mới trước khi handshake xong; transaction lúc mất kết nối xếp hàng cục bộ.

BR-31: Cursor/drag ephemeral đi kênh riêng (Awareness), không DB/seq/replay/flush, drop/coalesce latest-wins; chỉ transaction thả chuột mới có seq và bền vững.

BR-32: Dirty flush/temp snapshot không tạo/chạm `DiagramVersion`; final flush tạo tối đa một `FINAL_FLUSH` nếu nội dung đổi, skip nếu không đổi (§7.8). BR-17/BR-18 giữ nguyên.

BR-33: Membership kiểm tra một lần lúc subscribe vào RAM cache authz, evict khi hạ role/thu hồi/leave/close (lan truyền qua broker khi scale-out); handler cursor/ephemeral không query DB. `SessionParticipant` chỉ audit join/leave.

BR-34: Presence online-list lấy từ Yjs Awareness (một nguồn sự thật hiển thị); Spring RAM cache chỉ là authz truth. Payload presence chỉ đổi khi join/leave/đổi role.

BR-35: Trong lúc kéo, client stream drag ephemeral 30–60/s coalesce theo rAF, remote hiện ghost; thả chuột gửi đúng một transaction set `{x,y}`.

BR-36: Remote cursor/ghost nằm ngoài React state và ngoài SVG: store ngoài React + overlay DOM transform qua rAF; cấm setState/rerender toàn canvas vì cursor move.

BR-37: Temp snapshot phải lưu DB qua `FlushScheduler`; RAM-only snapshot không được mô tả là phục hồi crash. Giới hạn mất dữ liệu áp dụng phát biểu §7.7.




---



# 11. NON-FUNCTIONAL REQUIREMENTS

## 11.1. Requirements

NFR-01: Responsive interaction. NFR-02: Real-time updates target <500ms under normal stable network — **verifiable budget §11.3**. NFR-03: Multiple concurrent participants — **load §11.3: 100 WS clients**. NFR-04: Authorized access only. NFR-05: Preserve historical versions. NFR-06: Recover from temporary network interruptions — `serverSeq` gap + `JOIN{lastSeq}` replay/resync (§9.4), verified §11.4. NFR-07: Modern browsers. NFR-08: Extensible diagram types. NFR-09: Structured editable storage. NFR-10: Consistency under concurrency — lock+seq+broadcast-trước-release, Yjs field merge/rebase (§9.2–9.5), verified §11.4. Mục tiêu không có phép đo đi kèm không được tính là đạt.

## 11.2. Observability (bắt buộc từ v1, Micrometer→Prometheus)

Broadcast latency p50/p95/p99 (chấp nhận→gửi); end-to-end latency (load test); sequence gaps + replay/resync count; flush lag (`serverSeq−lastFlushedSeq`, tuổi dirty lâu nhất) + flush duration/failures theo từng loại; lock wait + `@Version` retry count; RAM residency (số/size LiveDocument, participants/diagram); cursor drop/coalesce count + DB-query count từ handler cursor (mục tiêu 0); membership evict count theo nguyên nhân; reconnect outcome replay-vs-resync.

## 11.3. Load test + ma trận kiểm chứng số

100 WS client đồng thời: nhiều diagram vài người + ít nhất một diagram nhiều editor sửa cùng object; traffic hỗn hợp transaction thật (create/move/patch/delete qua Yjs), cursor liên tục, drag streaming, và ít nhất một reconnect; client dùng ordered-buffer/gap logic thật. Môi trường (instance, mạng, số object) ghi cùng báo cáo.

| Con số | Kiểm chứng | Tiêu chí pass |
|---|---|---|
| <500ms (NFR-02) | E2E send→apply các client khác | p95 <500ms, công bố p50/p95/p99 |
| Debounce 250–1000ms | Metric flush lag §11.2 | p95 lag ≤~1s khi flush khoẻ |
| 5s temp snapshot | Fault test crash-trước-flush §11.4.2 | Đo mất thực tế ≤ giới hạn §7.7 (≤~1s thường, ≤5s nếu debounce lỗi) |
| 2 phút grace | Fault test §11.4.4 | Rejoin@1 phút dùng lại session, không version; hết 2 phút tối đa một FINAL_FLUSH + ENDED, sweeper chạy lại không trùng |
| 100 WS clients | Load test này | 0 unrecovered gaps, 0 lost transaction (checksum/object-set hội tụ client↔DB), cursor DB-query=0, drop ephemeral đếm riêng |

## 11.4. Fault & correctness tests

1. Kill/reconnect: replay đúng thứ tự hoặc resync, không skip gap thầm lặng. 2. Crash-before-flush: kill server ngay sau broadcast trước flush/snapshot → restart từ DB, assert lượng mất đã đo trong giới hạn §7.7, không giả định 0. 3. Concurrent same-object: field merge hội tụ, drag rebase/huỷ sạch, undo inverse không revert op người khác. 4. Grace 2 phút như bảng §11.3. 5. Whole-document writer cũ mang `@Version` cũ bị reject/retry, không đè state đã broadcast. 6. Cursor/ephemeral: không query DB, không React rerender/SVG render (profiler), overlay mượt theo rAF; sau thu hồi quyền, ephemeral bị chặn theo mốc evict không theo TTL.


---



# 12. TECHNICAL ARCHITECTURE

## 12.1. Overall shape + Yjs placement (chốt)

Modular Monolith cho v1 (Spring Boot + React + MySQL) **cộng Node.js collaboration sidecar** co-deploy, giữ `Y.Doc`/LiveDocument trên RAM và làm chủ thứ tự chấp nhận (§9.1). Transport: client↔sidecar WebSocket binary Hocuspocus/y-websocket (Yjs sync + Awareness); client↔Spring STOMP cho presence/flush-notifications. Bãi bỏ Socket.IO và mọi wording "Spring Boot runs Yjs"/
transport-chưa-chốt ở bản cũ.

RAM là live truth trong phiên; DB là flushed truth. **Một writer duy nhất**: `FlushScheduler` (§12.3). Không đường nào khác ghi `Diagram.content`/`tempSnapshot` trực tiếp.

## 12.2. Op path: serialize, commit point RAM, broadcast trong lock

Per-diagram lock: authz callback → áp `Y.Doc` → gán `serverSeq` (1 transaction = 1 seq, persist `Diagram.serverSeq`, re-seed khi nạp) → ring-buffer → **broadcast trước release lock**. Không broadcast trong DB-tx; `afterCommit` chỉ cho thông báo flush. `@Version objectVersion` + bounded retry bảo vệ ghi DB. Whole-document autosave bị loại khỏi realtime; `PUT /content` nếu giữ phải có expected version/seq và qua `FlushScheduler` (§9.3). Yjs quyết field thắng, lock+seq quyết tổng thứ tự broadcast/gap/replay.

## 12.3. Persistence: ba timer, một writer, không op-log ở v1.2

`FlushScheduler` giữ dirty-set/đang-dirty theo diagram; debounce (250–1000ms) và snapshot timer (5s) chỉ **đánh dấu việc đến hạn**; một lần thực thi serialized dưới per-diagram lock làm các ghi đến hạn rồi tiến mốc seq atomically (snapshot trùng nội dung vừa flush chỉ ghi metadata). Layer B ghi serialize→`Diagram.content`; Layer C ghi serialize→`DiagramSession.tempSnapshot` (DB); Layer D final flush (§12.4). Đây là **batched whole-content flush** — lựa chọn duy nhất của v1.2, giữ 6 thực thể. Persisted op-log/per-object rows là phương án thay thế phải đề xuất thực thể thứ bảy qua §14.20 trước khi dùng; khi chưa duyệt, reconnect replay từ RAM ring-buffer hoặc full reload. Evict LiveDocument chỉ khi clean và session grace/ended; cấm evict dirty chưa flush.

## 12.4. Session end: grace 2 phút → final flush tối đa một version

Join/activity/heartbeat cập nhật `lastActiveAt`; participant về 0 vẫn `ACTIVE` trong grace (§7.9). `SessionGraceSweeper` (index `(status,lastActiveAt)`) tìm session 0 participant và `now−lastActiveAt>2min`, lần lượt: flush còn sót → nếu nội dung đổi so đầu phiên tạo đúng tối đa một `DiagramVersion(source=FINAL_FLUSH, sessionId, serverSeq, createdBy=last editor↔session creator)` → `currentVersionId` → xoá temp snapshot → `ENDED`/`endedAt`. Crash giữa chừng: sweeper chạy lại đối chiếu seq + unique guard (§7.8) không tạo trùng. Owner end-session force-flush ngay. Rejoin trong grace huỷ đóng, không version.

## 12.5. Schema, index, unique-ACTIVE (MySQL + Flyway)

Thêm cột theo §5.x; `DiagramVersion.snapshot` không đổi. Index: `DiagramSession(diagramId,status)`, `(status,lastActiveAt)`; `SessionParticipant(sessionId,userId)`, `(sessionId,leftAt)`, `(userId,joinedAt)`; `DiagramAccess(userId,diagramId)` (giữ `UNIQUE(diagramId,userId)`); `Diagram(ownerId,updatedAt)`; `DiagramVersion` giữ `UNIQUE(diagramId,versionNumber)`.

Đúng một ACTIVE/diagram bằng DB: generated STORED column `activeDiagramId=CASE WHEN status='ACTIVE' THEN diagramId ELSE NULL END` + `UNIQUE(activeDiagramId)` (MySQL; Postgres equivalent: partial unique index); thua race bắt duplicate-key → đọc lại ACTIVE hiện có. Tương tự `finalFlushSessionId` generated + UNIQUE cho FINAL_FLUSH (§7.8). Bắt buộc Flyway/explicit DDL, bỏ phụ thuộc `ddl-auto=update`; migration gồm bước dedupe các ACTIVE trùng sẵn có trước khi tạo UNIQUE.

## 12.6. Scale-out gate (single-instance trước)

V1 single-instance được tuyên bố rõ: LiveDocumentStore/lock/membership-cache/sequence counters cục bộ chỉ đúng khi một tiến trình sở hữu. **Chạy đa instance bị cấm** cho đến khi đủ cả bốn: (1) broker relay Redis/RabbitMQ cho STOMP topics + relay transaction/giữ thứ tự phân kênh ops/presence/ephemeral theo độ ưu tiên drop; (2) shared/leased `serverSeq`; (3) LiveDocument ownership một owner/diagram (sticky routing hoặc lease registry), owner duy nhất áp/seq/flush; (4) membership/evict dùng chung qua broker để thu hồi quyền có hiệu lực mọi instance. Metrics §11.2 là bằng chứng quyết định mở gate.



---



# 13. UML DESIGN REQUIREMENTS

All UML models must be consistent with this project context.

The recommended diagrams are:

## 13.1. Context Modeling

Show:

- User.
- Diagram Interaction & Collaboration System.
- Diagram Editing.
- Diagram Storage.
- Diagram Sharing.
- Real-time Collaboration.
- Version Management.

## 13.2. Use Case Diagram

Model four actors using actor generalization:

**Owner —|> Editor —|> Viewer —|> User**

The hollow-triangle generalization arrow points from each specialized actor toward its parent/general actor.

Use Case inheritance must be cumulative:

- User: common application access, view/search accessible diagrams, create a diagram, and basic account/session actions.
- Viewer: inherits User Use Cases; adds read-only diagram viewing and following real-time updates.
- Editor: inherits Viewer Use Cases; adds diagram editing, collaborative editing, and saving changes.
- Owner: inherits Editor Use Cases; adds sharing, access/permission administration, diagram deletion, version management/restoration, and collaboration-session administration.

Do not duplicate inherited Use Cases under every actor. Associate each Use Case with the lowest role that is authorized to perform it; specialized actors inherit access through generalization.

Show the following functional groups:

- Diagram Editing.
- Diagram Sharing.
- Real-time Collaboration.
- Version Management.
- Diagram Storage.
- Basic User/Application Access.

Use Case authorization must remain consistent with the role hierarchy and server-side permission checks.

## 13.3. Entity Class Diagram

Use the six core entities:

- User.
- Diagram.
- DiagramVersion.
- DiagramSession.
- SessionParticipant.
- DiagramAccess.

Show relationships and cardinalities clearly.

Do not place foreign keys inside entity boxes if creating a conceptual Entity Class Diagram.

## 13.4. Design Class Diagram

May include additional implementation classes when needed:

- DiagramEditor.
- Canvas.
- DiagramObject.
- Shape.
- Connector.
- DiagramTypeRegistry.
- CollaborationService.
- VersionService.
- AccessService.
- SynchronizationService.

Keep domain entities separate from application services and UI components.

Runtime classes bổ sung (không phải thực thể, không vào ERD §13.7) — dùng thống nhất một bộ tên trong toàn văn:

- `LiveDocumentStore` (sidecar/Spring callback boundary): registry LiveDocument theo `diagramId`, per-diagram lock, RAM membership authz cache, nạp/evict theo §12.3.
- `LiveDocument`: wrapper quanh `Y.Doc` + `serverSeq` hiện tại + dirty flag + tập participant. Không phải JPA entity.
- `SequenceService`: cấp seq dưới lock (v1 cục bộ re-seeded từ `Diagram.serverSeq`; sau §12.6 gate là shared/leased) + giữ replay ring-buffer.
- `FlushScheduler`: **writer duy nhất** persisted state; giữ dirty-set, thực thi coalesced debounce+snapshot, `@Version` write, tiến `lastFlushedSeq`/`flushedSeq`/`lastSnapshotSeq`.
- `SnapshotScheduler`: timer 5s đánh dấu-due, uỷ ghi cho `FlushScheduler`; không tạo version.
- `SessionGraceSweeper`: quét hết grace → final flush + tối đa một FINAL_FLUSH + ENDED, idempotent.
- `CollaborationService` (mở rộng): join/leave qua authz cache + audit rows; rejoin-grace dùng lại session.
- `SynchronizationService` (làm lại): authz→lock→áp RAM→seq→broadcast-trong-lock; không load/save whole content theo op.
- Metrics emission trong các service trên theo §11.2.

Quy tắc phụ thuộc: chỉ `FlushScheduler` ghi `Diagram.content`/`tempSnapshot`; `VersionService` chỉ tạo version cho manual/policy/restore/final-flush; `DiagramStorageService`/autosave cũ (nếu giữ ngoài realtime) phải uỷ quyền qua `FlushScheduler`.


## 13.5. Sequence Diagrams

Ưu tiên: 1 Create/Edit, 2 Share, 3 Join, 4 Real-time Collaborative Editing, 5 Leave Collaboration Session, 6 Auto Save (dirty flush), 7 Create Version, 8 View History, 9 Restore.

**13.5.1 Real-time editing:** `Client→Sidecar: Yjs update transaction (field-set thu nhỏ)` → `Sidecar→Spring: authz callback` → `Sidecar: acquire per-diagram lock` → kiểm tra (fail: reject, không seq/broadcast) → `áp Y.Doc` → `gán serverSeq + ring-buffer` → **`broadcast kèm seq` TRƯỚC `release lock`** → nhánh phụ bất đồng bộ ngoài luồng: `FlushScheduler: dirty flush debounce (sau commit điểm RAM, không trong DB-tx)`. Không vẽ client-ghi-thẳng-DB.

**13.5.2 Join/reconnect:** `JOIN{clientId,lastSeq}` → authz cache check → còn replay: `REPLAY tăng dần`; hết: `RESYNC_FULL_STATE{snapshot,serverSeq}`; gap giữa phiên: `REQUEST_REPLAY{lastSeq}`. Chỉ gửi op mới sau handshake.

**13.5.3 Auto Save / Leave:** Auto Save = dirty flush phía server (`@Version`+retry); mũi tên client gửi whole content khi ACTIVE bị cấm, checkpoint còn lại mang `expectedVersion/expectedServerSeq` + nhánh 409. Leave/grace/final-flush vẽ riêng: last-leave → grace 2 phút → (rejoin: tiếp tục | hết: final flush→tối đa một FINAL_FLUSH→ENDED→evict).

## 13.6. Activity Diagrams

Ưu tiên: Diagram Creation, Joining, Collaborative Editing, Version Restoration.

**Collaborative Editing:** quyết định 1 "op xa chạm object đang kéo?" → Có: rebase `origin` giữ delta (object đã xoá: huỷ kéo, không commit); Không: field-merge. Song song vòng lặp drag ephemeral (Awareness, rAF coalesce) — chỉ khi thả mới nhánh "transaction set {x,y} → lock→seq→broadcast-trong-lock". Quyết định 2 "seq == lastApplied+1?" → lớn hơn: buffer+gap→`REQUEST_REPLAY`; trùng: bỏ; bằng: áp và xả buffer liên tiếp. Undo: nhánh "gửi inverse transaction" quay về luồng op bền, không vẽ khôi phục snapshot mảng.

**Joining:** `JOIN{lastSeq}` → rẽ "còn replay" / "RESYNC_FULL_STATE" → xong mới được gửi op; mất kết nối quay vòng về JOIN với `lastSeq` hiện tại (backoff tự động), không kết thúc ở tải-lại-trang-thủ-công.

**Creation/Restoration:** giữ luồng cũ; restore vẫn tạo version `RESTORE` mới (§8.3).

## 13.7. ERD

Sáu thực thể cốt lõi; FK/constraint thể hiện ở DB model dù lược ở conceptual diagram. Bổ sung (chi tiết §12.5): `Diagram(serverSeq,lastFlushedSeq,flushedAt,objectVersion @Version)`; `DiagramSession(lastActiveAt,tempSnapshot,lastSnapshotAt,lastSnapshotSeq,flushedSeq,flushedAt,generated activeDiagramId)`; `DiagramVersion(sessionId,serverSeq,source∈{MANUAL,FINAL_FLUSH,RESTORE})`, `snapshot` không đổi.

Annotation phải vẽ: `DiagramSession INDEX(diagramId,status)`, `INDEX(status,lastActiveAt)`, `UNIQUE(activeDiagramId)` (generated `CASE WHEN ACTIVE`); generated `finalFlushSessionId` UNIQUE cho FINAL_FLUSH; `SessionParticipant INDEX(sessionId,userId),(sessionId,leftAt),(userId,joinedAt)`; `DiagramAccess INDEX(userId,diagramId)` + UNIQUE cũ; `Diagram INDEX(ownerId,updatedAt)`; `DiagramVersion UNIQUE(diagramId,versionNumber)` giữ nguyên; `User.email`/`shareToken` unique giữ nguyên.

Không nằm trong ERD: LiveDocument/`Y.Doc`, lock, membership cache, ring-buffer, các Scheduler/Sweeper, metrics. Op-log/per-object table không có trong ERD này; chỉ xuất hiện nếu được duyệt qua §14.20 kèm sửa §5/§6/§13.7 cùng lúc. Migration bằng Flyway; không dựa `ddl-auto=update` cho generated column/constraint.


---



# 14. STRICT PROJECT CONSTRAINTS

These constraints are mandatory for all future analysis and development.

1. The system is a Diagram Interaction & Collaboration System, not a Classroom Management System.
2. Diagram is the central entity and primary business object.
3. The system focuses on creating, editing, sharing, storing, and collaborating on diagrams.
4. Real-time collaboration is a core requirement.
5. Version management is a core requirement.
6. User participation in collaboration sessions must be explicitly modeled.
7. The role hierarchy is Owner → Editor → Viewer → User, with cumulative Use Case inheritance.
8. User is the base system-level role; Owner, Editor, and Viewer are diagram-level roles.
9. A user may have different diagram-level roles on different Diagrams.
10. The system must support both individual editing and collaborative editing.
11. The architecture must support multiple extensible diagram types.
12. Avoid unnecessary business modules and entities.
13. Do not introduce classroom, course, assignment, submission, grading, attendance, or notification-management modules.
14. Do not introduce Teacher or Student actors.
15. Do not introduce enterprise management features unless explicitly requested.
16. Do not merge Diagram, DiagramVersion, DiagramSession, and SessionParticipant into one entity.
17. Do not treat Auto Save as equivalent to creating a historical version.
18. Restoring a version must preserve historical records.
19. All UML diagrams, database models, and implementation designs must remain consistent with the six core domain entities.
20. If an additional entity or module is proposed, explain why it is necessary before adding it to the core model.


**20a. Ràng buộc thực thể ở v1.2:** v1.2 giữ đúng sáu thực thể cốt lõi (§14.19). Replay ring-buffer là RAM runtime state, không phải bảng; dirty flush là whole-content qua `FlushScheduler` (§12.3). Persisted op-log hay per-object rows — nếu đề xuất sau này — là thực thể thứ bảy và phải trình bày như một đề xuất §14.20 đầy đủ (định nghĩa thực thể, quan hệ §5/§6, ERD §13.7, retention/pruning, replay từ log) được phê duyệt trước khi triển khai; không được ngầm đưa vào với nhãn "cơ chế kỹ thuật".




---



# 15. INSTRUCTIONS FOR AI ASSISTANTS

When assisting with this project:

- Always use this document as the primary system context.
- Understand the system as a diagram-centric collaborative application.
- Keep all designs within the defined scope.
- Prefer simple, maintainable, modular designs.
- Maintain consistency across SRS, Use Case Diagrams, Class Diagrams, ERD, Sequence Diagrams, and implementation architecture.
- Do not invent new requirements without identifying them as proposals.
- Distinguish confirmed requirements from optional recommendations.
- Use standard UML notation and correct relationship semantics.
- Explain entity relationships and cardinalities accurately.
- Use English naming conventions for technical entities, classes, attributes, methods, and identifiers.
- Use Vietnamese for explanations unless another language is requested.
- When generating diagrams, prioritize readability, correct relationships, and consistent naming over unnecessary complexity.
- When modifying an existing model, preserve previously established design decisions unless a change is explicitly requested.

## Final Product Definition

DICS is a web-based, diagram-centric interaction platform that enables users to create, edit, store, share, and collaboratively modify diagrams in real time.

Its core domain revolves around Diagram, with User ownership and access permissions, DiagramVersion for historical state management, DiagramSession for collaborative working sessions, and SessionParticipant for tracking user participation.

The ultimate goal is to provide a lightweight, extensible, and reliable collaborative diagram editor inspired by draw\.io, with particular emphasis on real-time interaction, sharing, and version management.

**Core principle: The system manages diagrams and interactions around diagrams, not classrooms, projects, or organizational workflows.**


**Milestone v1.2 (thứ tự cổng):** (1) Flyway + cột/index/unique §12.5 gồm dedupe ACTIVE trùng; (2) sidecar Yjs + authz callback + `serverSeq`/ring-buffer/handshake §9.4; (3) `FlushScheduler` một-writer + temp snapshot DB + grace sweeper §12.3–12.4; (4) bỏ whole-document autosave khỏi realtime, editor field-set/undo-inverse/rebase + cursor overlay ngoài React §9.5–9.7; (5) metrics §11.2 + load/fault tests §11.3–11.4 đạt tiêu chí mới tuyên bố NFR-02. Scale-out §12.6 là cổng riêng sau v1. Nếu dữ liệu đo được cho thấy whole-content flush quá đắt theo ngưỡng đã đo (flush duration §11.2), mở đề xuất §14.20 cho op-log/per-object thay thế — không tự ý đổi representation trong lúc triển khai.
