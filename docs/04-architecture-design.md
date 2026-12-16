# Architecture and detailed design

Tài liệu này chuyển mô hình phân tích COMET sang kiến trúc và thiết kế chi tiết theo ISO/IEC/IEEE 42010. Nó giữ nguyên các quyết định bắt buộc của DIS: sáu thực thể miền, sidecar Yjs, per-diagram lock, `serverSeq`, một writer flush, grace 2 phút, version bất biến và phân quyền tích lũy.

## 1. Từ communication diagram đến kiến trúc

Communication diagram cho thấy các object phân tích giao tiếp với nhau. Gom chúng theo trách nhiệm ta được bốn subsystem:

| Subsystem | Object tiêu biểu | Trách nhiệm |
|---|---|---|
| Client Subsystem | `WorkspaceUI`, `EditorUI`, `CanvasUI`, `PresenceUI`, `ShareUI`, `VersionUI`, `SessionUI` | Tương tác người dùng, canvas, presence, ordered buffer, undo client |
| Spring Application Subsystem | `AccessController`, `DiagramEditorController`, `CollaborationController`, `VersionController`, `SessionController`, `FlushScheduler`, `SessionGraceSweeper`, `MembershipCache` | Authz, REST/STOMP, điều phối session/version/flush |
| Collaboration Sidecar Subsystem | `YjsSidecar`, `SynchronizationController`, `SequenceService`, `LiveDocument`, `ReplayBuffer` | Yjs session, per-diagram lock, sequence, broadcast, replay |
| Persistence Subsystem | MySQL | Sáu thực thể, generated columns, unique/index, version history |

![Integrated communication across DIS subsystems](../diagrams/design/integrated-communication.png)

Hình 1. Liên kết giữa các subsystem và use case tương ứng. [Open image](../diagrams/design/integrated-communication.png).

Từ các liên kết đó, preliminary architecture tổ chức hệ thống theo layer và tách rõ realtime khỏi persistence:

![Preliminary DIS architecture](../diagrams/design/preliminary-architecture.png)

Hình 2. Kiến trúc sơ bộ suy ra từ các participant dùng chung. [Open image](../diagrams/design/preliminary-architecture.png).

## 2. Quyết định thiết kế và chuyển đổi

| ID | Quyết định | Lý do | Ảnh hưởng |
|---|---|---|---|
| DD-01 | Chia Presentation / Application / Realtime / Domain / Infrastructure | Tách UI, điều phối, đồng bộ, mô hình miền và lưu trữ | Packages, components |
| DD-02 | Yjs chạy trong Node sidecar, không trong JVM | JVM không có port Yjs trưởng thành; sidecar giữ Y.Doc RAM | Deployment, task architecture |
| DD-03 | Per-diagram lock + `serverSeq` | Bảo đảm tổng thứ tự op và thứ tự broadcast theo Diagram | `SynchronizationController`, `SequenceService` |
| DD-04 | Broadcast trong lock trước release; DB `afterCommit` chỉ thông báo flush | Client không thấy op sau khi DB tx quyết định rollback | Realtime sequence |
| DD-05 | Một `FlushScheduler` với ba timer | Tránh nhiều writer tranh chấp `Diagram.content`/`tempSnapshot` | Flush statechart, final flush sequence |
| DD-06 | LiveDocument RAM là live truth; DB là flushed truth | Realtime không chờ DB; giới hạn mất dữ liệu được công bố | `LiveDocumentStore` |
| DD-07 | `@Version objectVersion` + retry giới hạn | Không ghi đè state đã broadcast; hết retry giữ dirty | Diagram repository |
| DD-08 | Ordered buffer, dedupe, `JOIN{lastSeq}` | Không áp op lệch thứ tự; phục hồi sau mất kết nối | Client sync, reconnect |
| DD-09 | Membership cache theo session + evict khi quyền đổi | Cursor handler không query DB; thu hồi quyền có hiệu lực ngay | `AccessController` |
| DD-10 | Một ACTIVE session bằng generated column UNIQUE | Ngăn race tạo hai session ACTIVE | DiagramSession schema |
| DD-11 | Version bất biến; restore tạo RESTORE mới; FINAL_FLUSH có unique guard | Bảo toàn lịch sử và idempotent sau crash | Version service, schema |
| DD-12 | Awareness/ephemeral tách khỏi React state và SVG | Cursor move không rerender toàn canvas | Presence overlay |
| DD-13 | Modular monolith + scale-out gate | Đơn giản cho v1 nhưng không giả vờ chạy đa instance khi chưa đủ điều kiện | Deployment, ADR |

Các lớp thiết kế chính gồm domain entity, application controller, runtime control và infrastructure contract:

![Design class diagram](../diagrams/design/design-classes.png)

Hình 3. Design classes: domain, application, runtime, infrastructure và client. [Open image](../diagrams/design/design-classes.png).
## 3. Đánh giá thiết kế và kiến trúc cải tiến

Kiến trúc sơ bộ đúng về trách nhiệm nhưng còn thiếu các guard cho đồng thời, phục hồi và vận hành. Bảng dưới ghi finding, bằng chứng và thay đổi thiết kế.

| ID | Finding | Bằng chứng | Cải tiến |
|---|---|---|---|
| EV-01 | Race tạo hai ACTIVE session | Hai Editor join cùng lúc khi chưa có session | Generated `activeDiagramId` + UNIQUE; duplicate-key thì đọc lại session |
| EV-02 | Lost update khi flush | Writer cũ có `objectVersion` lỗi thời | `@Version` + bounded retry; hết retry giữ dirty |
| EV-03 | Broadcast lệch thứ tự seq | Release lock trước broadcast | Broadcast bắt buộc trước release |
| EV-04 | Gap sau reconnect | Client áp op đến muộn | Ordered buffer, dedupe, REQUEST_REPLAY, JOIN handshake |
| EV-05 | Quyền thu hồi vẫn còn hiệu lực | Membership cache TTL | Evict ngay khi hạ quyền/thu hồi/leave/close |
| EV-06 | Temp snapshot bị nhầm là version | Cùng ghi vào bảng lịch sử | Temp snapshot là cột `DiagramSession`; không tạo `DiagramVersion` |
| EV-07 | Cursor làm rerender canvas | Cursor trong React/SVG state | Store ngoài React + overlay DOM/rAF |
| EV-08 | Đa instance không nhất quán | Lock/sequence/cache là RAM cục bộ | Scale-out gate với broker, shared seq, ownership, shared membership |

![Improved DIS architecture](../diagrams/design/improved-architecture.png)

Hình 4. Kiến trúc cải tiến với guard đồng thời, flush và phân quyền. [Open image](../diagrams/design/improved-architecture.png).

### Concurrent tasks

Task architecture thể hiện các tác vụ chạy đồng thời trên browser, Spring Boot, sidecar và MySQL, cùng dữ liệu chia sẻ. UI Event Task không bị block bởi Awareness Task; Flush Writer Task chạy tách khỏi đường broadcast; WebSocket Session Task là nơi giữ per-diagram serialization.

![Concurrent task architecture](../diagrams/design/task-architecture.png)

Hình 5. Các tác vụ đồng thời, thông điệp và dữ liệu chia sẻ. [Open image](../diagrams/design/task-architecture.png).

## 4. Architecture views

### 4.1 Logical and structural view

Component view mô tả các thành phần cung cấp chức năng và phụ thuộc giữa client, backend, sidecar và hạ tầng:

![Logical component dependencies](../diagrams/design/components.png)

Hình 6. Phụ thuộc logic giữa các component. [Open image](../diagrams/design/components.png).

Package view nhóm code theo boundary và trách nhiệm triển khai. Frontend phụ thuộc API; API phụ thuộc domain/runtime; runtime phụ thuộc infrastructure; sidecar phụ thuộc runtime và API contract.

![DIS package diagram](../diagrams/design/packages.png)

Hình 7. Package diagram của DIS. [Open image](../diagrams/design/packages.png).

### 4.2 Dynamic view

Bốn design sequence dưới đây mô tả các kịch bản có rủi ro cao nhất. Chúng dùng tên lớp thiết kế, không thay thế sequence phân tích của từng use case.

![Design sequence: realtime transaction](../diagrams/design/design-sequence-UC-07-realtime.png)

Hình 8. Realtime transaction: authz → lock → apply → seq → broadcast → release → flush. [Open image](../diagrams/design/design-sequence-UC-07-realtime.png).

![Design sequence: reconnect](../diagrams/design/design-sequence-UC-10-reconnect.png)

Hình 9. Reconnect: JOIN, REPLAY/RESYNC, ordered buffer và xả queue. [Open image](../diagrams/design/design-sequence-UC-10-reconnect.png).

![Design sequence: restore version](../diagrams/design/design-sequence-UC-15-restore.png)

Hình 10. Restore: lock, thay LiveDocument, broadcast, tạo version RESTORE. [Open image](../diagrams/design/design-sequence-UC-15-restore.png).

![Design sequence: final flush](../diagrams/design/design-sequence-final-flush.png)

Hình 11. Final flush sau grace: flush còn sót, tối đa một FINAL_FLUSH, ENDED và evict. [Open image](../diagrams/design/design-sequence-final-flush.png).

### 4.3 Deployment view

V1 triển khai trên một application host: Spring Boot JVM và Node sidecar co-deploy, MySQL trên database host, browser trên thiết bị người dùng, Prometheus thu metrics. Client dùng HTTPS/STOMP tới Spring và WebSocket binary tới sidecar.

![DIS deployment](../diagrams/design/deployment.png)

Hình 12. Deployment: browser, application host, database host và observability. [Open image](../diagrams/design/deployment.png).

Các ràng buộc triển khai:

- Sidecar giữ LiveDocument/lock/sequence cục bộ; chỉ một instance sở hữu mỗi Diagram.
- Spring và sidecar giao tiếp qua authz/persist callback nội bộ.
- MySQL là nguồn bền; Flyway chạy migration trước khi ứng dụng khởi động.
- Prometheus scrape metrics từ cả Spring và sidecar.
- Scale-out bị cấm cho đến khi đủ bốn điều kiện ở DD-13 và §12.6 của context.
## 5. Đặc tả lớp chi tiết

### 5.1 Use-case coordinators

| Class | Operations chính | Cộng tác | Bất biến |
|---|---|---|---|
| `AccessController` | `resolveEffectiveRole`, `authorize`, `grantAccess`, `revokeAccess`, `evictMembership` | `MembershipCache`, `DiagramAccess`, `Diagram` | Quyền server-side; không cho thu hồi Owner qua grant; quyền là tích lũy theo thứ bậc |
| `DiagramEditorController` | `createDiagram`, `loadDiagram`, `deleteDiagram` | `AccessController`, `Diagram`, `LiveDocumentStore` | Mỗi Diagram có đúng một Owner; không mở editor khi persist thất bại |
| `CollaborationController` | `join`, `leave`, `reuseOrCreateSession`, `createParticipant` | `AccessController`, `DiagramSession`, `SessionParticipant`, `SynchronizationController` | Tối đa một ACTIVE session/Diagram; rejoin grace không tạo version |
| `VersionController` | `createManual`, `listVersions`, `getVersion`, `restore` | `AccessController`, `DiagramVersion`, `LiveDocumentStore`, `SequenceService` | Version bất biến; restore tạo RESTORE mới; chỉ Owner |
| `SessionController` | `getActiveSession`, `forceEnd` | `AccessController`, `FlushScheduler`, `DiagramSession` | Force end dùng final flush idempotent; lỗi flush thì không ENDED |

### 5.2 Lifecycle controls

| Class | Operations chính | Cộng tác | Bất biến |
|---|---|---|---|
| `SynchronizationController` | `authorize`, `acquire`, `apply`, `assignSeq`, `broadcast`, `release` | `AccessController`, `LiveDocumentStore`, `SequenceService`, `YjsGateway` | Authz → lock → apply → seq → broadcast → release; reject không seq |
| `SequenceService` | `next`, `append`, `covers`, `since` | `ReplayBuffer`, `Diagram.serverSeq` | Một transaction chấp nhận = một seq; đơn điệu xuyên phiên |
| `FlushScheduler` | `markDirty`, `flushDue`, `finalFlush`, `retryLater` | `LiveDocumentStore`, `DiagramRepository`, `DiagramSession`, `MetricRegistry` | Writer duy nhất; single-flight; không evict dirty; temp snapshot != version |
| `SnapshotScheduler` | `markSnapshotDue` | `FlushScheduler` | Chỉ đánh dấu due, không ghi DB trực tiếp |
| `SessionGraceSweeper` | `sweep`, `closeExpired` | `DiagramSession`, `FlushScheduler`, `LiveDocumentStore` | Idempotent; index `(status,lastActiveAt)`; rejoin trong grace hủy đóng |

### 5.3 Domain classes

| Entity | Trách nhiệm | Bất biến chính |
|---|---|---|
| `User` | Tài khoản và participant | Email unique; mật khẩu chỉ lưu hash |
| `Diagram` | Thực thể trung tâm | `ownerId` bắt buộc; `serverSeq` authority; `objectVersion` cho optimistic lock |
| `DiagramVersion` | Snapshot lịch sử | Bất biến; `UNIQUE(diagramId,versionNumber)`; `source` thuộc tập đã định |
| `DiagramSession` | Phiên cộng tác | `status ∈ {ACTIVE,ENDED}`; tối đa một ACTIVE; temp snapshot là cột DB |
| `SessionParticipant` | Lịch sử tham gia | Thuộc đúng một session và một User; `joinedAt` bắt buộc, `leftAt` nullable |
| `DiagramAccess` | Grant quyền | `UNIQUE(diagramId,userId)`; permission thuộc tập hợp lệ |

### 5.4 Runtime classes

| Class | Trách nhiệm | Bất biến |
|---|---|---|
| `LiveDocumentStore` | Registry theo `diagramId`, nạp/evict, giữ lock | Mỗi Diagram một owner instance; không evict khi dirty |
| `LiveDocument` | Bọc `Y.Doc`, `serverSeq`, dirty flag, participants | Không phải JPA entity; mọi mutation dưới lock |
| `ReplayBuffer` | Ring-buffer transaction gần nhất | `covers(lastSeq)` chỉ đúng khi còn liên tục từ lastSeq |
| `MembershipCache` | Cache authz RAM | Evict theo thế hệ; cursor handler không query DB |
| `PerDiagramLock` | Tuần tự hóa theo Diagram | Diagram khác chạy song song; release trong `finally` |

### 5.5 Infrastructure contracts

| Contract | Trách nhiệm |
|---|---|
| `DiagramRepository` | Load/save Diagram, `@Version`, `serverSeq`, `lastFlushedSeq` |
| `VersionRepository` | Insert/list/load snapshot bất biến |
| `AccessRepository` | Grant, revoke, query quyền hiệu lực |
| `SessionRepository` | ACTIVE session, grace sweep, generated unique |
| `ParticipantRepository` | Audit join/leave, participant list |
| `YjsGateway` | WebSocket binary, broadcast, awareness |
| `MetricRegistry` | Broadcast/flush/lock/gap/reconnect/membership metrics |
## 6. Thiết kế cơ sở dữ liệu

ERD dưới đây giữ đúng sáu thực thể miền và bổ sung các cột v1.2 cho LiveDocument/flush/sequence. LiveDocument, lock, ring-buffer, membership cache, scheduler và undo stack không phải bảng.

![DIS database schema](../diagrams/design/database-schema.png)

Hình 13. Sáu bảng, khóa và ràng buộc chính của DIS. [Open image](../diagrams/design/database-schema.png).

**Ràng buộc và index bắt buộc**

| Bảng | Ràng buộc |
|---|---|
| `Diagram` | `INDEX(ownerId,updatedAt)`; `serverSeq`, `lastFlushedSeq`, `flushedAt`, `objectVersion` |
| `DiagramVersion` | `UNIQUE(diagramId,versionNumber)`; `source ∈ {MANUAL,FINAL_FLUSH,RESTORE}`; `sessionId` nullable; `serverSeq` |
| `DiagramSession` | `INDEX(diagramId,status)`, `INDEX(status,lastActiveAt)`; generated `activeDiagramId = CASE WHEN status='ACTIVE' THEN diagramId ELSE NULL END` + `UNIQUE`; generated `finalFlushSessionId` + `UNIQUE` |
| `SessionParticipant` | `INDEX(sessionId,userId)`, `INDEX(sessionId,leftAt)`, `INDEX(userId,joinedAt)` |
| `DiagramAccess` | `UNIQUE(diagramId,userId)`, `INDEX(userId,diagramId)` |
| `User` | `UNIQUE(email)`; nếu schema hiện hữu có `shareToken`, giữ `UNIQUE` theo context §13.7 |

Migration dùng Flyway/explicit DDL. Trước khi tạo unique trên `activeDiagramId`, migration phải dedupe các session ACTIVE trùng đã có. Không dựa vào `ddl-auto=update` cho generated column hay unique index. `DiagramVersion.snapshot` giữ nguyên format.

## 7. Phân nhóm PIM và PSM

| PIM (phân tích, nền tảng độc lập) | PSM (thiết kế, nền tảng cụ thể) | Chuyển đổi |
|---|---|---|
| Context diagram, boundary classes | Components, packages, deployment | Actor/module → component; giao diện ngoài → protocol |
| Entity class diagram | Domain classes, ERD MySQL | Entity → bảng/cột/FK/index |
| Control hierarchy | Application/runtime class specs | Control → service/controller/scheduler |
| Communication diagrams | Integrated communication, components | Object link → dependency/interface |
| Statecharts | Task architecture, scheduler states | Lifecycle → task/queue/guard |
| Activity diagrams | Design sequences | Activity → transaction/handshake/flush |
| Use case model | API components, UI boundaries | UC → coordinator + boundary |

**PIM:** các artifact phân tích không phụ thuộc Spring, Node, MySQL hay draw.io: context, entity, control, communication, state, activity.

**PSM:** các artifact gắn nền tảng: React SPA, Spring Boot, Node/Yjs sidecar, MySQL, Flyway, Prometheus, Draw.io/Mermaid. Quyết định PSM không được mâu thuẫn PIM; nếu mâu thuẫn, context DIS là nguồn ưu tiên.

## References

- [DIS Master Project Context](../DIS_Master_Project_Context.md)
- [Software Requirements Specification](02-software-requirements.md)
- [Analysis Model](03-analysis-model.md)
- [Project brief](brief/project-brief.md)
- ISO/IEC/IEEE 42010, Software, systems and enterprise — Architecture description.