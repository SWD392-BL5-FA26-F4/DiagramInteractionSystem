# Diagram Interaction System: Software Requirements Specification

## 1. Introduction

### 1.1 Mục đích và phạm vi

Tài liệu này đặc tả yêu cầu phần mềm cho Diagram Interaction System (DIS), một ứng dụng web cho phép nhiều người dùng tạo, chỉnh sửa, chia sẻ và cộng tác trên sơ đồ theo thời gian thực. SRS chuyển các mục tiêu nghiệp vụ trong [Business Requirements](01-business-requirements.md) thành 16 use case, luật nghiệp vụ, giao diện ngoài và yêu cầu phi chức năng có thể kiểm chứng.

Phạm vi bao gồm năm module: Diagram Editing, Diagram Storage, Diagram Sharing & Access Control, Real-time Collaboration và Version Management. Hệ thống được thiết kế quanh sáu thực thể miền `User`, `Diagram`, `DiagramVersion`, `DiagramSession`, `SessionParticipant`, `DiagramAccess`.

### 1.2 Định nghĩa và từ viết tắt

| Thuật ngữ | Định nghĩa |
|---|---|
| Active session | `DiagramSession` đang ở trạng thái ACTIVE; tối đa một session ACTIVE cho mỗi Diagram |
| Awareness / ephemeral channel | Kênh presence, cursor, ghost và drag tạm thời; không DB, không `serverSeq`, không replay |
| Boundary class | Lớp giao diện giữa actor và hệ thống, ví dụ `WorkspaceUI`, `CanvasUI` |
| Control class | Lớp điều phối hành vi, ví dụ `SynchronizationController`, `FlushScheduler` |
| Entity class | Lớp miền bền vững, ví dụ `Diagram`, `DiagramVersion` |
| LiveDocument | Wrapper RAM quanh `Y.Doc`, giữ `serverSeq`, dirty flag và participant set; không phải JPA entity |
| `serverSeq` | Số thứ tự đơn điệu theo Diagram, cấp cho mỗi Yjs transaction được chấp nhận |
| Dirty flush | Ghi toàn bộ nội dung đã serialize từ LiveDocument xuống `Diagram.content`, debounce 250–1000 ms |
| Temp snapshot | Ảnh chụp tạm 5 giây lưu vào `DiagramSession.tempSnapshot`; không phải `DiagramVersion` |
| Final flush | Flush cuối sau grace 2 phút; có thể tạo tối đa một `DiagramVersion(source=FINAL_FLUSH)` |
| Grace period | Khoảng 2 phút session không còn participant nhưng chưa bị kết thúc |
| CRDT | Conflict-free Replicated Data Type; DIS dùng Yjs |
| STOMP | Giao thức messaging cho presence/flush notification giữa client và Spring |
| `@Version` | Khóa lạc quan JPA trên `Diagram.objectVersion`, khác `DiagramVersion.versionNumber` |
| PIM / PSM | Platform-Independent Model / Platform-Specific Model |

## 2. Overall description

### 2.1 Product perspective

DIS là một hệ thống web độc lập gồm React SPA, Spring Boot API, Node.js collaboration sidecar và MySQL. Client mở Diagram qua REST, nhận cập nhật realtime qua WebSocket binary tới sidecar, và nhận presence/thông báo flush qua STOMP từ Spring. Sidecar giữ Y.Doc/LiveDocument trên RAM và gọi authz callback về Spring trước khi áp transaction.

Kiến trúc v1 là modular monolith cộng sidecar, chạy một instance. Scale-out chỉ được mở khi có shared sequence, broker relay, LiveDocument ownership và membership/evict dùng chung. Op-log bền và bảng per-object không thuộc v1.2.

### 2.2 User classes and permissions

Thứ bậc actor: **Owner → Editor → Viewer → User**. Mũi tên generalization trỏ từ actor chuyên biệt về actor tổng quát; quyền là tích lũy.

| Actor | Phạm vi | Quyền bắt buộc |
|---|---|---|
| User | Cấp hệ thống | Đăng nhập, xem workspace, tìm Diagram được phép, tạo Diagram |
| Viewer | Từng Diagram | Kế thừa User; mở/xem Diagram được chia sẻ, theo dõi cập nhật và presence |
| Editor | Từng Diagram | Kế thừa Viewer; sửa nội dung, cộng tác realtime, undo/redo, join/leave session |
| Owner | Từng Diagram | Kế thừa Editor; chia sẻ, cấp/thu hồi quyền, xóa Diagram, quản lý version và session |

#### Role inheritance and actors

Quyền hiệu lực của một người trên một Diagram là vai trò cao nhất trong số: Owner (`Diagram.ownerId`), quyền trong `DiagramAccess`, hoặc quyền công khai nếu chính sách cho phép. Một người có thể có vai trò khác nhau trên các Diagram khác nhau. Server phải kiểm tra quyền cho mọi thao tác ghi, kể cả khi frontend đã ẩn nút.

### 2.3 Operating environment and constraints

- Browser hiện đại hỗ trợ WebSocket, Canvas/SVG và React SPA.
- Spring Boot trên JVM cho REST, STOMP, xác thực, phân quyền, sáu thực thể và điều phối flush/snapshot/final flush.
- Node.js sidecar cho Yjs/Hocuspocus hoặc y-websocket; JVM không chạy Yjs.
- MySQL cho dữ liệu bền; Flyway quản lý DDL, không dùng `ddl-auto=update` cho generated column/unique index.
- Một `FlushScheduler` là writer duy nhất của `Diagram.content` và `DiagramSession.tempSnapshot`.
- Broadcast xảy ra trong per-diagram lock, trước khi release; không broadcast trong DB transaction.
- `Diagram.objectVersion` chống ghi đè; `Diagram.serverSeq` là nguồn sequence duy nhất.

### 2.4 Assumptions and limitations

- Hệ thống giả định mạng có thể đứt tạm thời; client phải buffer transaction cục bộ và handshake lại trước khi gửi op mới.
- Yjs update là binary opaque; server không validate từng field. Editor chịu trách nhiệm gửi field-set thu nhỏ.
- LiveDocument có thể mất tối đa cửa sổ flush khi crash trước khi flush/snapshot; tài liệu không giả định mất 0 dữ liệu.
- Presence hiển thị lấy từ Yjs Awareness; cache RAM của Spring chỉ là nguồn sự thật cho authz.
- Undo/redo chỉ hoàn tác thao tác của chính người dùng trên client sở hữu stack.
- Không hỗ trợ đa instance trước khi qua scale-out gate.

## 3. Specific requirements

### 3.1 Use case diagram và owner

![Bốn actor và mười sáu use case của DIS](../diagrams/requirements/use-case.png)

Hình 1. Actor tham gia hệ thống DIS. [Open image](../diagrams/requirements/use-case.png).

Mỗi use case được gắn với vai trò thấp nhất có quyền thực hiện; vai trò cao hơn kế thừa qua generalization. Cột Owner là trách nhiệm tài liệu, không phải quyền phần mềm.

| ID | Use case | Actor chính | Owner |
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

### 3.2 Đặc tả use case

Actor đã đăng nhập mới thực hiện được UC; quyền được kiểm tra ở server. Từ viết tắt: `Pre` là điều kiện trước, `Post` là hậu điều kiện. Rejected command không được thay đổi dữ liệu chính thức.

#### UC-01 Access Workspace and Search Diagrams

| Field | Specification |
|---|---|
| **Owner** | M1 |
| **Primary actor** | User |
| **Secondary actors** | None |
| **Description** | User mở workspace, tải danh sách Diagram được phép truy cập và tìm kiếm theo tên/mô tả. |
| **Trigger** | User đăng nhập hoặc mở workspace. |
| **Preconditions** | Phiên đăng nhập hợp lệ. |
| **Postconditions** | Danh sách/kết quả chỉ chứa Diagram người dùng sở hữu hoặc được cấp quyền; không lộ Diagram riêng tư. |
| **Normal flow** | 1. User mở workspace.<br>2. Server xác định các Diagram sở hữu và được cấp quyền.<br>3. Client hiển thị danh sách.<br>4. User nhập từ khóa.<br>5. Server lọc trong cùng tập được phép.<br>6. Client hiển thị kết quả. |
| **Alternative flows** | Không có kết quả: hiển thị empty state và giữ từ khóa. |
| **Exceptions** | Phiên hết hạn: chuyển về đăng nhập. Lỗi truy vấn: hiển thị lỗi, không hiển thị danh sách cũ của người khác. |
| **Priority** | High |
| **Business rules** | BR-04, BR-07, NFR-04. |

#### UC-02 Create Diagram

| Field | Specification |
|---|---|
| **Owner** | M1 |
| **Primary actor** | User |
| **Secondary actors** | Diagram Type Registry |
| **Description** | User tạo Diagram mới với tên và loại sơ đồ, sau đó mở editor. |
| **Trigger** | User chọn New Diagram. |
| **Preconditions** | User đã đăng nhập. |
| **Postconditions** | `Diagram` được lưu với `ownerId` là người tạo; LiveDocument rỗng được tạo; actor trở thành Owner. |
| **Normal flow** | 1. User nhập tên, chọn loại.<br>2. `DiagramEditorController.createDiagram` được gọi.<br>3. Server xác thực phiên.<br>4. Tạo Diagram với Owner và loại sơ đồ.<br>5. Persist Diagram.<br>6. Tạo LiveDocument rỗng.<br>7. Mở editor với canvas trống. |
| **Alternative flows** | Loại sơ đồ không hợp lệ: báo lỗi tại bước 1 và giữ dữ liệu đã nhập. |
| **Exceptions** | Ghi DB thất bại: rollback, không mở editor và không để session mồ côi. |
| **Priority** | High |
| **Business rules** | BR-01, BR-02, BR-19. |

#### UC-03 Open and View Diagram

| Field | Specification |
|---|---|
| **Owner** | M1 |
| **Primary actor** | Viewer |
| **Secondary actors** | None |
| **Description** | Viewer mở Diagram được chia sẻ và xem nội dung; Editor/Owner nhận thêm khả năng chỉnh sửa. |
| **Trigger** | Người dùng chọn một Diagram trong workspace. |
| **Preconditions** | Người dùng có ít nhất quyền Viewer trên Diagram, hoặc Diagram công khai theo chính sách. |
| **Postconditions** | Nội dung được hiển thị read-only hoặc editable theo vai trò hiệu lực. |
| **Normal flow** | 1. Client gửi yêu cầu mở.<br>2. `AccessController` xác định vai trò hiệu lực.<br>3. Nếu có quyền, tải nội dung và metadata.<br>4. Render canvas.<br>5. Viewer theo dõi cập nhật; Editor/Owner có thể sửa. |
| **Alternative flows** | Không có quyền: hiển thị Access Denied và không tải nội dung. |
| **Exceptions** | Diagram đã bị xóa: thông báo not found và xóa khỏi workspace. |
| **Priority** | High |
| **Business rules** | BR-04, BR-05, BR-09, BR-19. |

#### UC-04 Follow Live Updates and Presence

| Field | Specification |
|---|---|
| **Owner** | M2 |
| **Primary actor** | Viewer |
| **Secondary actors** | Yjs Sidecar, Awareness Channel |
| **Description** | Viewer đang mở Diagram nhận cập nhật có thứ tự và danh sách participant/cursor được phép hiển thị. |
| **Trigger** | Viewer mở Diagram chia sẻ. |
| **Preconditions** | Đã qua kiểm tra quyền; kết nối WebSocket khả dụng. |
| **Postconditions** | Client ở trạng thái ready sau replay/resync; presence được hiển thị từ Awareness. |
| **Normal flow** | 1. Client subscribe với `lastSeq`.<br>2. Sidecar nhận JOIN.<br>3. Nếu ring-buffer còn dữ liệu, REPLAY.<br>4. Nếu không, RESYNC_FULL_STATE.<br>5. Client áp trạng thái.<br>6. Awareness cập nhật participant/cursor.<br>7. Presence render. |
| **Alternative flows** | Không có participant khác: danh sách rỗng nhưng vẫn hiển thị Diagram. |
| **Exceptions** | Mất kết nối: chuyển sang UC-10; không áp update mới khi chưa handshake xong. |
| **Priority** | High |
| **Business rules** | BR-16, BR-29, BR-30, BR-34. |

#### UC-05 Edit Diagram Content

| Field | Specification |
|---|---|
| **Owner** | M2 |
| **Primary actor** | Editor |
| **Secondary actors** | None |
| **Description** | Editor thay đổi object trên canvas; thay đổi được gửi dưới dạng Yjs transaction field-set. |
| **Trigger** | Editor thao tác add, move, resize, text, style hoặc connect. |
| **Preconditions** | Vai trò hiệu lực là Editor hoặc Owner. |
| **Postconditions** | Transaction hợp lệ được ghi nhận; không có đường client ghi trực tiếp `Diagram.content` khi session ACTIVE. |
| **Normal flow** | 1. Editor sửa object.<br>2. Client tạo field-set.<br>3. Server xác thực quyền sửa.<br>4. Validate object/field.<br>5. Gửi Yjs transaction.<br>6. Nhận ack và cập nhật canvas. |
| **Alternative flows** | Editor chỉ chỉnh style: transaction chỉ chứa field style, không gửi lại toàn object. |
| **Exceptions** | Không có quyền hoặc object không tồn tại: reject, không áp, không cấp seq. |
| **Priority** | High |
| **Business rules** | BR-08, BR-19, BR-25, BR-26. |
#### UC-06 Join Collaboration Session

| Field | Specification |
|---|---|
| **Owner** | M2 |
| **Primary actor** | Editor |
| **Secondary actors** | Collaboration Sidecar |
| **Description** | Editor tham gia phiên cộng tác của Diagram, tái sử dụng ACTIVE session nếu có hoặc tạo session mới. |
| **Trigger** | Editor chọn Join Collaboration. |
| **Preconditions** | Diagram đã mở; vai trò hiệu lực ít nhất là Editor. |
| **Postconditions** | `SessionParticipant` được ghi nhận với `joinedAt`, role snapshot và trạng thái kết nối; client hoàn tất handshake. |
| **Normal flow** | 1. Client gửi join.<br>2. Server kiểm tra membership trong RAM cache.<br>3. Lấy hoặc tạo DiagramSession ACTIVE.<br>4. Tạo SessionParticipant.<br>5. Attach participant vào synchronization.<br>6. JOIN `lastSeq`.<br>7. Replay/resync.<br>8. Hiển thị participant list. |
| **Alternative flows** | ACTIVE session đang trong grace: dùng lại session và hủy việc đóng. Không có session: tạo mới trạng thái ACTIVE. |
| **Exceptions** | Không có quyền: Access Denied. Race tạo hai ACTIVE: unique index từ chối, đọc lại session hiện có. Sidecar lỗi: báo lỗi và cho retry. |
| **Priority** | High |
| **Business rules** | BR-12, BR-13, BR-14, BR-19, BR-33. |

#### UC-07 Collaborate in Real Time

| Field | Specification |
|---|---|
| **Owner** | M3 |
| **Primary actor** | Editor |
| **Secondary actors** | Yjs Sidecar, Viewer clients |
| **Description** | Editor gửi transaction; sidecar serialize theo Diagram, áp vào Y.Doc, cấp `serverSeq`, broadcast và đánh dấu dirty để flush bất đồng bộ. |
| **Trigger** | Editor thực hiện một thay đổi trên canvas trong session ACTIVE. |
| **Preconditions** | Đã join và handshake xong; LiveDocument tồn tại. |
| **Postconditions** | Transaction được chấp nhận có đúng một `serverSeq`, được broadcast cho participant; transaction bị từ chối không có seq và không broadcast. |
| **Normal flow** | 1. Client gửi Yjs update binary.<br>2. Sidecar gọi authz callback.<br>3. Kiểm tra quyền sửa.<br>4. Acquire per-diagram lock.<br>5. Áp update vào Y.Doc.<br>6. Cấp `serverSeq`.<br>7. Append ring-buffer.<br>8. Broadcast `serverSeq, clientId, update`.<br>9. Release lock.<br>10. Mark dirty; FlushScheduler debounce ghi DB.<br>11. Client nhận cập nhật và render. |
| **Alternative flows** | Cùng object khác field: Yjs giữ cả hai. Cùng field: Yjs quyết định giá trị thắng; `serverSeq` chỉ quyết thứ tự. Client nhận seq lớn hơn `lastApplied+1`: buffer và REQUEST_REPLAY. |
| **Exceptions** | Không có quyền: reject, không cấp seq. Optimistic-lock khi flush: retry giới hạn; hết retry giữ dirty, không rollback op đã broadcast. Sidecar mất kết nối: client buffer op cục bộ. |
| **Priority** | High |
| **Business rules** | BR-16, BR-21, BR-22, BR-26, BR-28, BR-29. |

#### UC-08 Undo and Redo Edit

| Field | Specification |
|---|---|
| **Owner** | M3 |
| **Primary actor** | Editor |
| **Secondary actors** | None |
| **Description** | Editor hoàn tác hoặc làm lại thao tác của chính mình bằng inverse transaction gửi như một op mới. |
| **Trigger** | Editor chọn Undo/Redo. |
| **Preconditions** | Undo/redo stack của client có thao tác tương ứng. |
| **Postconditions** | Inverse transaction được xử lý như op bền vững với `serverSeq` mới. |
| **Normal flow** | 1. Chọn inverse transaction gần nhất.<br>2. Gửi Yjs transaction.<br>3. Authz, cấp seq, broadcast.<br>4. Áp inverse và render trạng thái trước. |
| **Alternative flows** | Stack rỗng: nút bị disabled. Redo sau khi có op mới: stack redo bị xóa theo chính sách client. |
| **Exceptions** | Không bao giờ hoàn tác op của người khác; nếu object đã bị xóa từ xa, inverse được tạo theo object hiện tại hoặc bị hủy an toàn. |
| **Priority** | Medium |
| **Business rules** | BR-27, BR-28. |

#### UC-09 Leave Collaboration Session

| Field | Specification |
|---|---|
| **Owner** | M3 |
| **Primary actor** | Editor |
| **Secondary actors** | SessionGraceSweeper |
| **Description** | Participant rời phiên; hệ thống ghi `leftAt`, detach awareness và bắt đầu grace nếu không còn ai. |
| **Trigger** | Editor chọn Leave hoặc đóng editor. |
| **Preconditions** | Participant đang thuộc một session. |
| **Postconditions** | Participant có `leftAt`; DiagramAccess không bị thu hồi. Nếu còn người, session vẫn ACTIVE. Nếu không, session chờ grace rồi final flush/ENDED. |
| **Normal flow** | 1. Gửi leave.<br>2. Ghi leftAt.<br>3. Detach awareness.<br>4. Nếu còn participant: giữ ACTIVE.<br>5. Nếu participant cuối: cập nhật lastActiveAt và schedule grace 120 giây.<br>6. Hết grace: final flush.<br>7. Tạo tối đa một FINAL_FLUSH nếu đổi.<br>8. Xóa tempSnapshot, ENDED.<br>9. Evict LiveDocument sạch. |
| **Alternative flows** | Rejoin trong grace: hủy đóng, dùng lại session, không tạo version. Owner force end: final flush ngay. |
| **Exceptions** | Final flush lỗi: retry, giữ session ACTIVE và không evict LiveDocument dirty. |
| **Priority** | High |
| **Business rules** | BR-14, BR-15, BR-20, BR-32. |

#### UC-10 Reconnect and Resynchronize

| Field | Specification |
|---|---|
| **Owner** | M4 |
| **Primary actor** | Editor |
| **Secondary actors** | Yjs Sidecar |
| **Description** | Client mất kết nối handshake lại với `lastSeq`, nhận replay hoặc full state rồi mới gửi transaction đã xếp hàng. |
| **Trigger** | WebSocket đóng hoặc timeout. |
| **Preconditions** | Đã từng tham gia session; có `lastSeq` cục bộ. |
| **Postconditions** | Ordered buffer được reset đúng mốc; op xếp hàng được gửi sau handshake; không bỏ qua gap. |
| **Normal flow** | 1. Phát hiện mất kết nối.<br>2. Backoff lũy thừa.<br>3. Gửi JOIN `clientId,lastSeq`.<br>4. Nếu ring-buffer còn: REPLAY.<br>5. Nếu không: RESYNC_FULL_STATE.<br>6. Áp trạng thái.<br>7. Gửi transaction xếp hàng.<br>8. Báo connected. |
| **Alternative flows** | Gap giữa phiên: client gửi REQUEST_REPLAY với `lastSeq`. |
| **Exceptions** | Kết nối lặp lại thất bại: tiếp tục backoff, hiển thị banner, không chuyển sang tải lại trang thủ công. |
| **Priority** | High |
| **Business rules** | BR-29, BR-30, NFR-06. |

#### UC-11 Share Diagram and Manage Access

| Field | Specification |
|---|---|
| **Owner** | M4 |
| **Primary actor** | Owner |
| **Secondary actors** | None |
| **Description** | Owner mời người dùng, cấp/đổi/thu hồi quyền trên Diagram. |
| **Trigger** | Owner mở Share. |
| **Preconditions** | Actor là Owner của Diagram. |
| **Postconditions** | `DiagramAccess` được tạo/cập nhật/xóa; membership cache được làm mới hoặc evict. |
| **Normal flow** | 1. Owner nhập người dùng và quyền.<br>2. Server kiểm tra Owner.<br>3. Tạo/cập nhật grant.<br>4. Ghi DB.<br>5. Refresh membership cache.<br>6. Trả danh sách quyền mới. |
| **Alternative flows** | Đổi quyền Editor xuống Viewer hoặc thu hồi: evict membership, chặn ephemeral theo mốc evict. |
| **Exceptions** | User không tồn tại hoặc permission không hợp lệ: reject. Tự thu hồi quyền Owner qua DiagramAccess: không cho phép. |
| **Priority** | High |
| **Business rules** | BR-03, BR-04, BR-05, BR-19. |
#### UC-12 Delete Diagram

| Field | Specification |
|---|---|
| **Owner** | M4 |
| **Primary actor** | Owner |
| **Secondary actors** | None |
| **Description** | Owner xóa Diagram cùng dữ liệu phụ thuộc sau khi kết thúc session và evict LiveDocument an toàn. |
| **Trigger** | Owner chọn Delete trên Diagram. |
| **Preconditions** | Actor là Owner; Diagram tồn tại. |
| **Postconditions** | Diagram và dữ liệu liên quan bị xóa; không còn session/LiveDocument hoạt động. |
| **Normal flow** | 1. Owner xác nhận xóa.<br>2. Server kiểm tra Owner.<br>3. Force end session đang hoạt động.<br>4. Final flush nếu cần.<br>5. Evict LiveDocument.<br>6. Xóa access, version, participant, session, Diagram.<br>7. Cập nhật workspace. |
| **Alternative flows** | Không có session: bỏ qua bước kết thúc. |
| **Exceptions** | Final flush thất bại: không xóa dữ liệu, trả lỗi và cho retry. Xóa một phần phải rollback transaction. |
| **Priority** | High |
| **Business rules** | BR-01, BR-19. |

#### UC-13 Create Version Snapshot

| Field | Specification |
|---|---|
| **Owner** | M5 |
| **Primary actor** | Owner |
| **Secondary actors** | None |
| **Description** | Owner tạo một `DiagramVersion` bất biến từ trạng thái hiện tại của Diagram. |
| **Trigger** | Owner chọn Create Snapshot. |
| **Preconditions** | Actor là Owner; Diagram tồn tại và nội dung hiện tại đọc được. |
| **Postconditions** | Version mới `source=MANUAL` được lưu; `currentVersionId` trỏ tới version mới; version cũ không đổi. |
| **Normal flow** | 1. Nhập mô tả.<br>2. Server kiểm tra Owner.<br>3. Serialize LiveDocument hoặc đọc DB nếu không có session.<br>4. Lấy `serverSeq` hiện tại.<br>5. Tạo version MANUAL.<br>6. Insert DB.<br>7. Cập nhật Diagram.currentVersionId. |
| **Alternative flows** | Không có LiveDocument: dùng `Diagram.content` và `serverSeq` đã flush. |
| **Exceptions** | Lock/version conflict: retry giới hạn; không tạo hai version cho cùng một yêu cầu. |
| **Priority** | High |
| **Business rules** | BR-10, BR-17. |

#### UC-14 View Version History

| Field | Specification |
|---|---|
| **Owner** | M5 |
| **Primary actor** | Owner |
| **Secondary actors** | None |
| **Description** | Owner xem danh sách và chi tiết metadata các version của Diagram. |
| **Trigger** | Owner mở History. |
| **Preconditions** | Actor là Owner. |
| **Postconditions** | Chỉ thao tác đọc; không thay đổi dữ liệu. |
| **Normal flow** | 1. Mở history.<br>2. Server kiểm tra Owner.<br>3. Truy vấn version theo thứ tự.<br>4. Hiển thị danh sách.<br>5. Chọn một version để xem metadata/chi tiết. |
| **Alternative flows** | Chưa có version: hiển thị thông báo lịch sử trống. |
| **Exceptions** | Version đã bị xóa hoặc không thuộc Diagram: not found. |
| **Priority** | Medium |
| **Business rules** | BR-10, BR-19. |

#### UC-15 Restore Diagram Version

| Field | Specification |
|---|---|
| **Owner** | M5 |
| **Primary actor** | Owner |
| **Secondary actors** | Active participants |
| **Description** | Owner khôi phục nội dung từ một version cũ; hệ thống tạo version RESTORE mới và đồng bộ trạng thái cho participant. |
| **Trigger** | Owner chọn Restore trên một version. |
| **Preconditions** | Actor là Owner; version thuộc đúng Diagram. |
| **Postconditions** | Diagram.content phản ánh snapshot được chọn; một version RESTORE mới được tạo; currentVersionId trỏ version mới; version cũ vẫn còn. |
| **Normal flow** | 1. Chọn version.<br>2. Server kiểm tra Owner.<br>3. Đọc snapshot.<br>4. Acquire diagram lock.<br>5. Tạo version RESTORE và cập nhật Diagram content/currentVersionId với `@Version` trong DB transaction.<br>6. DB commit thành công.<br>7. Thay authoritative LiveDocument state.<br>8. Cấp `serverSeq` restore.<br>9. Broadcast cho participant.<br>10. Release lock. |
| **Alternative flows** | Diagram không có participant: bỏ qua broadcast nhưng vẫn tạo RESTORE version. |
| **Exceptions** | Snapshot thiếu/hỏng, lock timeout hoặc optimistic conflict: hủy restore, không để trạng thái nửa vời. |
| **Priority** | High |
| **Business rules** | BR-11, BR-18, BR-24. |

#### UC-16 Manage Collaboration Session

| Field | Specification |
|---|---|
| **Owner** | M5 |
| **Primary actor** | Owner |
| **Secondary actors** | Active participants |
| **Description** | Owner xem participant của session ACTIVE và có thể buộc kết thúc session. |
| **Trigger** | Owner mở Session Administration. |
| **Preconditions** | Actor là Owner; Diagram có session ACTIVE hoặc lịch sử session. |
| **Postconditions** | Thông tin session được hiển thị; force end chạy final flush, ENDED và evict an toàn. |
| **Normal flow** | 1. Xem session.<br>2. Server trả participant/status.<br>3. Owner chọn Force End.<br>4. Kiểm tra Owner.<br>5. Final flush.<br>6. Tạo FINAL_FLUSH nếu đổi.<br>7. ENDED, `endedAt`.<br>8. Disconnect participant.<br>9. Evict LiveDocument. |
| **Alternative flows** | Chỉ xem: không có thay đổi trạng thái. |
| **Exceptions** | Final flush lỗi: session vẫn ACTIVE, không evict, cho retry. Sweeper chạy lại không được tạo version trùng. |
| **Priority** | Medium |
| **Business rules** | BR-12, BR-14, BR-19, BR-32. |
### 3.3 Business rules

| ID | Luật |
|---|---|
| BR-01 | Mỗi Diagram có đúng một Owner. |
| BR-02 | Một User có thể sở hữu nhiều Diagram. |
| BR-03 | Một Diagram có thể được chia sẻ cho nhiều User. |
| BR-04 | Chỉ người được cấp quyền mới truy cập Diagram riêng tư. |
| BR-05 | Thứ bậc vai trò là Owner → Editor → Viewer → User. |
| BR-06 | Vai trò cao kế thừa toàn bộ use case và quyền của vai trò ngay dưới. |
| BR-07 | User là vai trò nền cấp hệ thống; Viewer, Editor, Owner gắn theo từng Diagram. |
| BR-08 | Chỉ Owner và Editor được sửa nội dung Diagram. |
| BR-09 | Viewer chỉ đọc. |
| BR-10 | Một Diagram có thể có nhiều version lịch sử. |
| BR-11 | Không được ghi đè version lịch sử khi restore. |
| BR-12 | Mỗi collaboration session thuộc đúng một Diagram. |
| BR-13 | Mỗi SessionParticipant thuộc đúng một User và một DiagramSession. |
| BR-14 | Phải ghi nhận thời điểm participant join và leave. |
| BR-15 | Rời session không tự động thu hồi DiagramAccess. |
| BR-16 | Thay đổi của participant phải được đồng bộ cho connected user được phép. |
| BR-17 | Auto Save và Version Snapshot là hai cơ chế tách biệt. |
| BR-18 | Restore tạo một version lịch sử mới. |
| BR-19 | Quyền phải được kiểm tra ở server, không chỉ frontend. |
| BR-20 | LiveDocument nằm trên RAM server; DB chỉ nhận dữ liệu qua FlushScheduler với ba tầng: dirty flush 250–1000 ms, temp snapshot 5 giây, final flush sau grace 2 phút. |
| BR-21 | Mọi transaction ghi vào một Diagram được serialize theo `diagramId`; trong lock đi theo authz → áp Y.Doc → gán `serverSeq` → ring-buffer → broadcast trước khi release. |
| BR-22 | Server chỉ broadcast transaction đã chấp nhận và có `serverSeq`; transaction bị từ chối/rollback không có seq, không broadcast. DB `afterCommit` chỉ dùng cho thông báo flush. |
| BR-23 | Mọi ghi DB vào Diagram kiểm tra `@Version objectVersion` với retry giới hạn; hết retry giữ dirty trên RAM, không ghi đè dữ liệu cũ, không rollback op đã broadcast. |
| BR-24 | Cấm whole-document autosave không kiểm tra version trong luồng realtime; ghi `Diagram.content` khi ACTIVE chỉ qua FlushScheduler/restore. Checkpoint khác phải có `expectedVersion` và `expectedServerSeq`, lệch thì trả 409. |
| BR-25 | Editor gửi field-set thu nhỏ: MOVE chỉ set `x`,`y`; text/style/size set đúng field; CREATE mới được set whole object. Server không validate field trên binary Yjs update. |
| BR-26 | Phía nhận merge theo field qua Yjs; remote op chạm object đang kéo thì rebase delta; object bị xóa từ xa thì hủy kéo, không commit, không hồi sinh; objectId không tái sử dụng trong phiên. |
| BR-27 | Undo/redo là inverse transaction theo object/field, thuộc client của tác giả, gửi như transaction mới có `serverSeq`; chỉ undo op của mình; stack xóa khi leave. |
| BR-28 | `serverSeq` đơn điệu theo Diagram, một seq cho một transaction được chấp nhận, persist tại `Diagram.serverSeq`, xuyên phiên; scale-out phải dùng shared/leased sequencing. |
| BR-29 | Client áp transaction theo ordered buffer, dedupe theo seq/transactionId; gap phải REQUEST_REPLAY, không áp op đến muộn. |
| BR-30 | Reconnect dùng `JOIN {lastSeq}` → REPLAY nếu còn ring-buffer, ngược lại RESYNC_FULL_STATE; không gửi transaction mới trước khi handshake xong; op lúc mất kết nối xếp hàng cục bộ. |
| BR-31 | Cursor/drag là ephemeral trên Awareness: không DB, seq, replay hay flush; drop/coalesce latest-wins; chỉ transaction thả chuột mới bền vững. |
| BR-32 | Dirty flush/temp snapshot không tạo hay chạm DiagramVersion; final flush tạo tối đa một FINAL_FLUSH nếu nội dung đổi, bỏ qua nếu không đổi. |
| BR-33 | Membership được kiểm tra một lần lúc subscribe vào RAM cache authz, evict khi hạ quyền/thu hồi/leave/close; handler cursor/ephemeral không query DB. SessionParticipant chỉ audit join/leave. |
| BR-34 | Presence online-list lấy từ Yjs Awareness; cache RAM của Spring chỉ là authz truth. Payload presence chỉ đổi khi join/leave/đổi vai trò. |
| BR-35 | Trong lúc kéo, client stream drag ephemeral 30–60 lần/giây, coalesce theo rAF; remote hiện ghost; thả chuột gửi đúng một transaction set `{x,y}`. |
| BR-36 | Remote cursor/ghost nằm ngoài React state và ngoài SVG: store ngoài React + overlay DOM transform qua rAF; cấm setState/rerender toàn canvas vì cursor move. |
| BR-37 | Temp snapshot phải lưu DB qua FlushScheduler; RAM-only snapshot không được mô tả là phục hồi crash. |

### 3.4 Giao diện hệ thống

**Giao diện người dùng**

| ID | Giao diện | Yêu cầu |
|---|---|---|
| UI-01 | Workspace | Danh sách Diagram, tìm kiếm, nút tạo, trạng thái empty/error |
| UI-02 | Diagram editor | Canvas, shape palette, property panel, zoom, undo/redo |
| UI-03 | Sharing | Mời người dùng, chọn quyền, đổi/thu hồi quyền |
| UI-04 | Version history | Danh sách version, metadata, tạo snapshot, restore có xác nhận |
| UI-05 | Presence | Participant list, cursor/ghost, trạng thái kết nối |
| UI-06 | Session administration | Participant, trạng thái session, force end |
| UI-07 | Reconnect banner | Reconnecting, backoff, resynced, lỗi không thể kết nối |
| UI-08 | Access denied / not found | Không lộ nội dung Diagram không được phép |

**Giao diện phần mềm**

| ID | Giao diện | Mô tả |
|---|---|---|
| SW-01 | Spring REST/STOMP API | Diagram, access, version, session, presence notification |
| SW-02 | Node.js Yjs sidecar | WebSocket binary cho Yjs sync và Awareness |
| SW-03 | MySQL | Sáu thực thể, generated columns, unique/index, Flyway |
| SW-04 | Prometheus | Metrics broadcast, flush, lock, gap, reconnect, membership |

**Giao diện phần cứng:** HW-01 thiết bị chạy browser; HW-02 máy chủ triển khai ứng dụng/sidecar/DB.

**Giao diện truyền thông:** COM-01 HTTPS cho REST; COM-02 WebSocket binary cho Yjs/Awareness; COM-03 STOMP cho presence/flush notification; COM-04 JDBC nội bộ và metrics scrape.

### 3.5 Yêu cầu phi chức năng

| ID | Yêu cầu | Tiêu chí kiểm chứng |
|---|---|---|
| NFR-01 | Tương tác nhạy | Thao tác UI phản hồi trong ngân sách hiệu năng của team; không block bởi cursor stream |
| NFR-02 | Realtime dưới 500 ms trong mạng ổn định | Load test đo E2E send→apply: p95 < 500 ms, công bố p50/p95/p99 |
| NFR-03 | Nhiều participant đồng thời | 100 WebSocket client; ít nhất một Diagram nhiều editor sửa cùng object |
| NFR-04 | Chỉ người được phép truy cập | Authz server-side cho mọi read/write; test IDOR và thu hồi quyền |
| NFR-05 | Bảo toàn version lịch sử | Restore tạo version mới; version cũ vẫn đọc được |
| NFR-06 | Phục hồi gián đoạn mạng | Gap/reconnect test: không skip gap, REPLAY hoặc RESYNC đúng |
| NFR-07 | Browser hiện đại | Chrome/Edge/Firefox/Safari bản còn hỗ trợ |
| NFR-08 | Mở rộng loại Diagram | Thêm loại qua registry không sửa luồng lõi |
| NFR-09 | Lưu trữ có cấu trúc, chỉnh sửa được | Nội dung JSON/Yjs được serialize và khôi phục |
| NFR-10 | Nhất quán khi đồng thời | Lock + seq + broadcast trước release; Yjs field merge/rebase; fault test hội tụ |

**Observability bắt buộc:** broadcast latency p50/p95/p99; end-to-end latency; sequence gaps/replay/resync; flush lag, duration, failures; lock wait; `@Version` retry; RAM residency; cursor drop/coalesce; số DB query từ cursor handler (mục tiêu 0); membership evict; reconnect outcome.

**Ma trận nghiệm thu số**

| Con số | Cách kiểm chứng | Tiêu chí pass |
|---|---|---|
| < 500 ms | E2E send→apply | p95 < 500 ms |
| Debounce 250–1000 ms | Flush lag metric | p95 lag ≤ ~1 s khi flush khỏe |
| Temp snapshot 5 s | Fault test crash trước flush | Mất thực tế ≤ giới hạn cửa sổ flush |
| Grace 2 phút | Rejoin tại phút 1; hết 2 phút | Rejoin dùng lại session, không version; hết grace tối đa một FINAL_FLUSH + ENDED |
| 100 WS client | Load test hỗn hợp | 0 unrecovered gap, 0 lost transaction, cursor DB query = 0 |

**Fault test bắt buộc:** kill/reconnect; crash trước flush; concurrent same-object; grace; writer cũ mang `@Version` cũ; cursor/ephemeral không query DB và không rerender canvas.

### 3.6 Tóm tắt yêu cầu dữ liệu

| Thực thể | Vai trò | Thuộc tính chính |
|---|---|---|
| User | Định danh người dùng và participant | userId, fullName, email, passwordHash, createdAt |
| Diagram | Thực thể trung tâm | diagramId, ownerId, name, description, diagramType, content, currentVersionId, serverSeq, lastFlushedSeq, flushedAt, objectVersion |
| DiagramVersion | Snapshot bất biến | versionId, diagramId, versionNumber, snapshot, createdBy, sessionId, serverSeq, source, createdAt |
| DiagramSession | Phiên cộng tác | sessionId, diagramId, status, startedAt, endedAt, lastActiveAt, tempSnapshot, lastSnapshotAt, lastSnapshotSeq, flushedSeq, flushedAt |
| SessionParticipant | Lịch sử tham gia | participantId, sessionId, userId, role, joinedAt, leftAt, connectionStatus |
| DiagramAccess | Grant quyền | accessId, diagramId, userId, permission, grantedAt |

Trạng thái runtime không nằm trong ERD: `LiveDocument`, per-diagram lock, replay ring-buffer, membership cache, undo stack, Yjs awareness. Không có op-log table trong v1.2.

## References

- [DIS Master Project Context](../DIS_Master_Project_Context.md)
- [Business Requirements](01-business-requirements.md)
- [Analysis Model](03-analysis-model.md)
- [Architecture and Detailed Design](04-architecture-design.md)
- ISO/IEC/IEEE 29148, Systems and software engineering — Life cycle processes — Requirements engineering.