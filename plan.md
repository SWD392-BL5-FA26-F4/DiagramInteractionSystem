# Kế hoạch thực hiện đồ án SWD392 — Hệ thống tương tác và cộng tác biểu đồ (DICS)

## Thông tin kiểm soát tài liệu

| Mục | Nội dung |
|---|---|
| Tên tài liệu | `plan.md` — Kế hoạch phân tích và thiết kế bằng phương pháp COMET/UML cho Diagram Interaction & Collaboration System (DICS) |
| Nhóm thực hiện | 4–5 sinh viên SWD392 |

| Phiên bản kế hoạch | 1.1 — đồng bộ Master Context v1.2 (chỉ các plan sơ đồ technical/architecture và workflow bị ảnh hưởng; danh sách 25 UC tại Mục 5.3 và 6 entity lõi tại Mục 3.1 giữ nguyên định nghĩa/cardinality, xem ghi chú phạm vi tại §2.2) |
| Nguồn chuẩn mực (source of truth) | `DIS_Master_Project_Context.md` — Master Context v1.2 (file trên đĩa: `DIS_Master_Project_Context.md`; tên hệ thống trong tài liệu: **DICS**); phạm vi truy vết nghiệp vụ mở rộng **BR-01..37** (v1.2 bổ sung BR-20..37), NFR-01..10 giữ nguyên văn |
| Nguồn phương pháp | `topic.md` — Đề bài SWD392 COMET, 13 nhiệm vụ (Items 1–13), 3 nhóm nhiệm vụ |
| Mẫu báo cáo | `Template_ProjectAss` trong `templates/` (nếu có) — chỉ dùng cho khung trình bày báo cáo cuối, không ghi đè nội dung Master Context |
| Phạm vi của tài liệu này | **Chỉ là kế hoạch** — liệt kê toàn bộ deliverable phải tạo, thứ tự thực hiện, phụ thuộc, tiêu chí hoàn thành. Tài liệu này **chưa chứa** bản vẽ/đồ thị thật; mọi biểu đồ (Use-Case, BPMN, Class, Communication, State…) sẽ được tạo ở các phase sau theo đúng inventory tại Mục 4 |
| Quy ước ngôn ngữ | Identifier kỹ thuật bằng **tiếng Anh** (`Diagram`, `UC-12`, `AccessService`…); diễn giải, chú thích, báo cáo bằng **tiếng Việt** (Master Context §15) |
| Quy ước nhãn | `CONFIRMED` = yêu cầu đã xác nhận trong Master Context; `PROPOSAL` = đề xuất chưa chốt, phải ghi nhãn rõ và không trình bày như yêu cầu xác nhận; `DECISION` = quyết định đã đóng băng trong kế hoạch này (bắt buộc áp dụng nhất quán) |

> **Lưu ý phạm vi quan trọng:** `topic.md` đặt tên topic là “hệ thống tương tác trong lớp học”, nhưng Master Context §1 và §14.1 xác định rõ sản phẩm **không phải** hệ thống quản lý lớp học. Kế hoạch này tuân theo Master Context (xem Mục 2). Mọi thuật ngữ Classroom/Teacher/Student đều bị cấm trong toàn bộ deliverable.

---

## 1. Mục tiêu và ranh giới phạm vi

### 1.1. Định nghĩa hệ thống (2–3 câu)

DICS là nền tảng web **lấy Diagram làm thực thể trung tâm (diagram-centric)**, cho phép người dùng tạo, chỉnh sửa, lưu trữ, chia sẻ và cộng tác trên cùng một biểu đồ theo thời gian thực, với quản lý phiên bản có thể khôi phục mà không mất lịch sử. Hệ thống gồm đúng 5 module nghiệp vụ (Editing, Storage, Sharing & Access Control, Real-time Collaboration, Version Management) xoay quanh 6 thực thể lõi `User`, `Diagram`, `DiagramVersion`, `DiagramSession`, `SessionParticipant`, `DiagramAccess`. Hệ thống **không** quản lý lớp học, khóa học, bài tập hay tổ chức/doanh nghiệp — các tính năng đó nằm ngoài phạm vi tuyệt đối (§14.1, §14.13–14.15).

### 1.2. Mục tiêu của đồ án

1. Hoàn thành đủ 13 nhiệm vụ COMET trong `topic.md`, chia 3 phase: **Phase A — Requirement Modeling (Items 1–6)**, **Phase B — Analysis Modeling (Item 7, gồm 7.a tĩnh và 7.b động)**, **Phase C — Design Modeling (Items 8–13)**.

2. Mọi deliverable nhất quán một chiều: `BR-01..37 → FR (theo module) → BP → UC → UI/Interface → Boundary/Control/Entity → Communication/State → Design → Class Spec → PIM/PSM`. Việc mở rộng BR-01..19 thành BR-01..37 chỉ là bổ sung cơ chế kỹ thuật (live document trên RAM/`serverSeq`/flush/grace) bên trong các UC hiện có — không phát sinh UC, entity hay module mới.
3. Đạt các tiêu chí kiểm tra “khó” của COMET: Communication Diagram là **bắt buộc** cho mọi interaction actor–use-case (Sequence Diagram chỉ là bản đi kèm, không thay thế); State Diagram bắt buộc cho mọi control object phụ thuộc trạng thái; kiến trúc thiết kế trình bày tối thiểu **3 viewpoint** thực sự khác nhau; tách bạch **PIM/PSM**.

### 1.3. Trong phạm vi (In-scope — CONFIRMED, Master §2.1)

| Module | Năng lực phải mô hình hóa |
|---|---|
| **M1 — Diagram Editing** | Tạo biểu đồ, chọn `diagramType` từ registry, thêm/di chuyển/resize/rotate/xóa shape, sửa text/properties, nối connector, tùy chỉnh màu/viền/font/style, zoom/navigate, undo/redo, import/export |
| **M2 — Diagram Storage** | Save, **AutoSave ở phía server** (cơ chế 3 lớp tại §3.4: dirty flush từ live document trên RAM ghi xuống `Diagram.content` bởi đúng một writer ở phía server, `@Version` + bounded retry; temp snapshot 5 giây ghi vào cột `DiagramSession.tempSnapshot` — **không phải** `DiagramVersion`), load (khi mở: nạp `Diagram.content`, phủ overlay temp snapshot iff `lastSnapshotSeq > lastFlushedSeq`, seed `serverSeq` từ `Diagram.serverSeq`), update, xem danh sách diagram của mình, search, delete, lưu nội dung dạng có cấu trúc (JSON). Client **không** ghi toàn bộ content trong lúc session đang ACTIVE |
| **M3 — Sharing & Access Control** | Share, invite, cấp quyền Viewer/Editor qua `DiagramAccess`, đổi/thu hồi quyền, mở diagram được chia sẻ, link chia sẻ (đã chốt semantics tại DEC-04) |
| **M4 — Real-time Collaboration** | Join/leave, tạo/tham gia `DiagramSession` (đúng một session ACTIVE kể cả grace 2 phút, DEC-06), presence/cursor từ xa qua kênh ephemeral, đồng bộ thao tác realtime có `serverSeq`, theo dõi `connectionStatus`, handshake reconnect `JOIN{lastSeq}` → REPLAY/RESYNC, xử lý xung đột/gap; hỗ trợ cả Individual Editing lẫn Collaborative Editing |
| **M5 — Version Management** | AutoSave phía server (không tạo version), tạo `DiagramVersion` snapshot qua 4 đường DEC-07 (thủ công/policy `source=MANUAL`, restore `source=RESTORE`, final flush `source=FINAL_FLUSH`), xem lịch sử/chi tiết, biết người tạo & thời điểm, compare 2 version, restore (tạo version mới) |

### 1.4. Ngoài phạm vi (Out-of-scope — bị cấm, Master §14.1, §14.13–14.15)

- Mọi module/actor của lớp học: `Classroom`, `Course`, `Teacher`, `Student`, `Assignment`, `Submission`, `Grading`, `Attendance`, `Notification`.
- Quản lý dự án/doanh nghiệp/nhân sự; thông báo (notification) dưới mọi hình thức tính năng quản trị.
- Chuyển quyền sở hữu (ownership transfer) — Editor bị cấm (§4.3) và không có use-case riêng.
- Microservices cho phiên bản đầu (§12: modular monolith là đủ).
- Bất kỳ entity/module thứ 7 nào không có justification theo §14.20 (ngoại lệ duy nhất đã được §13.4 cho phép ở tầng design: `DiagramEditor`, `Canvas`, `DiagramObject`, `Shape`, `Connector` — xem Mục 8.4).

### 1.5. Tóm tắt các ràng buộc nghiêm ngặt (Master §14, ràng buộc 1–20)

1. Sản phẩm là DICS, **không phải** Classroom Management System. 2. `Diagram` là thực thể trung tâm. 3. Trọng tâm: tạo/sửa/chia sẻ/lưu/cộng tác biểu đồ. 4–5. Real-time collaboration và version management là yêu cầu lõi, không phải tính năng phụ. 6. Việc tham gia phiên cộng tác phải được mô hình hóa tường minh (`SessionParticipant`). 7. Role hierarchy `Owner → Editor → Viewer → User` với kế thừa tích lũy. 8–9. `User` là role cấp hệ thống; `Owner/Editor/Viewer` là role cấp từng Diagram — một người có thể là Owner của diagram này, Viewer của diagram khác. 10. Hỗ trợ cả Individual và Collaborative Editing. 11. Hỗ trợ nhiều loại biểu đồ extensible. 12. Tránh module/entity không cần thiết. 13–14. Cấm module lớp học và actor Teacher/Student. 15. Cấm tính năng quản trị doanh nghiệp ngoài yêu cầu. **16. Cấm hợp nhất `Diagram`/`DiagramVersion`/`DiagramSession`/`SessionParticipant` thành một entity.** **17. Cấm coi AutoSave là tạo version.** **18. Restore phải bảo toàn lịch sử.** 19. Mọi UML/DB/design phải nhất quán với 6 entity lõi. 20. Thêm entity/module mới phải có justification văn bản trước.

> **Ghi chú đồng bộ v1.2 (ngay dưới danh sách 1–20, không phát sinh ràng buộc đánh số mới):** các ràng buộc cứng giữ nguyên — đúng **6 entity lõi** (ràng buộc 16, 19, 20), role hierarchy, cấm classroom/Teacher/Student, AutoSave ≠ Version (17), restore tạo version mới bảo toàn lịch sử (18). Master v1.2 bổ sung cơ chế thực thi cho các ràng buộc này qua **BR-20..37**: `Diagram.content` là nội dung đã flush (có thể trễ hơn live document trên RAM trong cửa sổ flush), đúng một session ACTIVE mỗi Diagram kể cả grace, đúng một writer phía server ghi `Diagram.content`/`tempSnapshot`, và scale-out đa instance bị cấm cho tới khi đủ 4 điều kiện tại Master §12.6 (broker relay + `serverSeq` dùng chung/được thuê + ownership + membership dùng chung). Các cơ chế này không nới lỏng bất kỳ ràng buộc 1–20 nào.

---

## 2. Đầu vào và thứ tự ưu tiên nguồn chuẩn

### 2.1. Thứ tự ưu tiên khi xung đột

| Ưu tiên | Nguồn | Vai trò |
|---|---|---|

| **1 (cao nhất)** | `DIS_Master_Project_Context.md` (Master Context v1.2) | Chuẩn mực về **phạm vi sản phẩm**: vision, 5 module, 6 entity, role hierarchy, BR-01..37, NFR-01..10, §13–14 constraints, và các chốt kỹ thuật-khái niệm v1.2 (§7.6–7.9, §9, §12: live document trên RAM phía server, `serverSeq`, một writer flush phía server, grace 2 phút). Khi xung đột với `topic.md`, Master Context thắng |
| **2** | `topic.md` (SWD392 COMET) | Chuẩn mực về **phương pháp & cấu trúc deliverable**: 13 nhiệm vụ, định dạng biểu đồ bắt buộc của COMET (Communication Diagrams bắt buộc ở 7.b.1, State Diagrams ở 7.b.2, ≥3 viewpoint ở Item 11, PIM/PSM ở Item 13). Topic 1 trong `topic.md` có cụm “interactive classroom system” — cụm này **bị Master Context §14.1 ghi đè**; BRD phải có footnote ghi rõ sự khác biệt này, tuyệt đối không “âm thầm” đưa khái niệm lớp học vào |
| **3** | `Template_ProjectAss` (`templates/`) | Chỉ là khung trình bày/đóng gói báo cáo cuối (mục lục, định dạng chương). Không được dùng để suy ra yêu cầu nghiệp vụ mới |

**Quy tắc giải quyết xung đột:** (a) Xung đột phạm vi/tên khái niệm → theo Master Context. (b) Xung đột về *loại biểu đồ bắt buộc trong COMET* → theo `topic.md`, nhưng nội dung vẽ vẫn phải dùng thuật ngữ Master Context. (c) Mọi xung đột phát hiện được phải ghi vào bảng Open Issues trong BRD (Mục 5.1), không tự ý chọn âm thầm. (d) Ở Phase A/B, tên sản phẩm/thư viện cụ thể trong Master v1.2 (ví dụ thư viện Yjs sidecar Hocuspocus hay y-websocket, STOMP, Spring Boot, MySQL/Flyway) vẫn là **PROPOSAL/PSM**: biểu đồ PIM chỉ dùng tên trung lập (“Collaboration Sidecar”, “Concurrent-State Synchronization Service”, “LiveDocument Store”, “Persistence Store”). Chốt kỹ thuật ở tầng khái niệm do v1.2 xác nhận (đặt Yjs ở Node.js sidecar do Spring giữ authz/REST/DB/flush, khóa theo từng Diagram + `serverSeq`, broadcast trước khi nhả khóa) được ghi nhãn **CONFIRMED/DECISION**; việc chọn sản phẩm/thư viện cụ thể chỉ đóng băng tại Phase C (Item 9/kickoff implement) qua ADR, không được viết thành yêu cầu Phase A. Nghiêm cấm wording “Socket.IO for transport” và “Spring Boot/JVM tự chạy Yjs”.

### 2.2. Các quyết định nền đã đóng băng trong kế hoạch này (DECISION)

Các điểm Master Context để ngỏ được chốt một lần tại đây và áp dụng **đồng nhất** cho UC Diagram, UC Descriptions, Communication Diagrams, State Diagrams và class specs. Không deliverable nào được tự ý thay đổi các quyết định này; muốn đổi phải sửa cả bảng này + chạy lại gates ở Mục 10.

| ID | Vấn đề để ngỏ trong Master Context | Quyết định đóng băng (áp dụng toàn đồ án) |
|---|---|---|
| DEC-01 | Mở/vũm diagram của role nào (§4.1 liệt kê “Open” dưới User; §4.2 liệt kê “open a shared diagram” dưới Viewer) | `UC-05 Open Diagram` gắn actor thấp nhất là **User** (kế thừa lên Viewer/Editor/Owner). `UC-06 View Shared Diagram Read-Only` (Viewer) là chuyên biệt hóa ngữ nghĩa read-only cho người được grant Viewer, **không** tạo bubble “Open” thứ hai. Sổ tay BRD ghi interpretation này tại mục Assumptions |
| DEC-02 | Editor có được xem version history/compare không (§4.2 cấm Viewer tạo/sửa/xóa version nhưng không cấm xem; §4.4 ghi Owner “view and manage version history”) | `UC-23 View Version History & Details` và `UC-24 Compare Two Versions` gắn actor thấp nhất là **Editor** (xem read-only). Viewer không thấy version history. Restore vẫn là Owner (DEC-03) |
| DEC-03 | Quyền snapshot/restore của Editor (§4.3: snapshot “nếu policy cho phép”, restore “chỉ khi Owner bật tường minh”) | Mặc định cấu hình: **snapshot cho phép Editor** (`UC-17` actor thấp nhất = Editor, có guard `policyAllowsEditorSnapshot` mặc định bật, Owner tắt được); **restore mặc định Owner-only** (`UC-25` actor thấp nhất = Owner; Editor chỉ restore khi Owner bật cờ `allowEditorRestore` — ghi trong UC-25 như precondition thay thế, actor chính vẫn là Owner). Hai cờ này là thuộc tính cấu hình của Diagram, ghi tại BRD và `Diagram` class spec, không phát sinh entity mới |
| DEC-04 | Shareable link (§2.1 có “generate shareable links”; BR-04 cấm truy cập trái phép diagram riêng) | Link mã hóa `diagramId` + invitation token do Owner tạo, kèm permission mặc định (Viewer/Editor) do Owner chọn. Redemption **bắt buộc đăng nhập** và tạo `DiagramAccess` đúng như invite trực tiếp; **không bao giờ** cấp truy cập ẩn danh. Link hết hạn/thu hồi → redemption bị từ chối server-side. Nếu nhóm muốn bỏ link thì phải ghi out-of-scope tường minh thay cho DEC-04 này |
| DEC-05 | Truy cập “public/discoverable” (§4.5 cho phép truy cập không có `DiagramAccess` nếu public; §5.2 không có thuộc tính visibility) | **Phương án B (policy-only): không có public access ở v1.** Search/list chỉ gồm diagram do mình sở hữu + diagram được grant. Không thêm thuộc tính `visibility` (tránh vi phạm §14.20). UC-03/`CD-02` viết đúng ngữ nghĩa này; cụm “public-discoverable” bị cấm trong mọi biểu đồ cho tới khi có quyết định thay thế kèm justification |

| DEC-06 | Chính sách session đồng thời (§5.4: nhiều session chỉ khi sync duy trì được nhất quán) | **Đúng một `DiagramSession` ở trạng thái Active tại một thời điểm cho mỗi Diagram — kể cả trong grace 2 phút khi đã 0 participant.** Participant cuối rời *không* kết thúc session: session vẫn `Active`, live document vẫn nằm trên RAM, join/rejoin trong grace dùng lại đúng session và đúng bản ghi `DiagramSession` (không tạo row/version mới). Session chỉ chuyển `Ended` khi hết grace (kèm final flush, DEC-07) **hoặc** Owner ép đóng qua UC-22 kèm force-flush trước khi đóng **hoặc** Diagram bị xóa qua UC-20. Guard nằm trong UC-09/CD-07/STD-01; thủ tục thi hành (điều kiện duy nhất trên cột generated `activeDiagramId` UNIQUE kèm bước dedupe ACTIVE trước khi thêm unique) chỉ ghi ở tầng thiết kế (§8.2/ERD-01), **không** đổi tập 6 entity. UC-09 đọc đúng guard này: “join vào session Active sẵn có (grace vẫn tính là Active)”. |

| DEC-07 | Trigger snapshot tự động (§8.3: interval, milestone, restoration) | Tạo `DiagramVersion` qua **4 đường**: (i) thủ công bởi người có quyền (UC-17, `source=MANUAL`, guard DEC-03); (ii) theo chính sách hệ thống (timer/milestone → `VersionService.createPolicySnapshot()`, interval/milestone là PROPOSAL cấu hình được, `source=MANUAL`; `createdBy` = user-context kích hoạt, timer không có user-context thì `createdBy`=Owner chịu trách nhiệm — PROPOSAL chốt ở spec §8.5, không bịa system-user); (iii) snapshot tự động sinh ra bởi restore (BR-18, `source=RESTORE`, thuộc CD-15); (iv) **final flush khi grace hết → tối đa một** `DiagramVersion` (`source=FINAL_FLUSH`, kèm `sessionId`/`serverSeq`, `createdBy`=last editor trước khi leave, không có thì session creator) **nếu và chỉ nếu nội dung đã đổi** — đổi nghĩa là `serverSeq` hiện tại khác mốc `serverSeq` đầu phiên (hoặc hash khác nội dung flushed đầu phiên) — ngược lại bỏ qua, không tạo version rỗng; chống trùng bằng `finalFlushSessionId` UNIQUE (cột có mặt đồng nhất tại §3.1 footnote, §6.1 footnote, CD-12, ERD-01). Cả 4 đường **không** kích hoạt theo từng AutoSave. Tách bạch bắt buộc: dirty flush (250–1000ms) và temp snapshot (5 giây → cột `DiagramSession.tempSnapshot`) là cơ chế persist tạm, **tuyệt đối không** tạo `DiagramVersion`, không chạm `Diagram.currentVersionId`. Đường (iv) là bước system-triggered trong flow grace/leave, **không** phát sinh UC mới và không gắn thêm actor/bubble nào vào UC-17. Phạm vi CD-12 (AutoSave & Snapshot) loại trừ đường (iii) — đường restore thuộc CD-15. |
| DEC-08 | Import/Export và tài khoản (§2.1 có import/export nhưng không định dạng/role; `User` có `passwordHash` nhưng không có flow đăng ký) | V1 tối thiểu: đăng nhập/đăng xuất bằng email + mật khẩu (UC-01 là PROPOSAL, xem Mục 5.4); **Import** = Editor+ nhập nội dung JSON đúng Diagram Content Schema (Mục 8.5); **Export** = Editor+ xuất JSON và một định dạng hình ảnh (PNG) — nhãn PROPOSAL về định dạng hình ảnh. Không OAuth, không social login, không email-verify trong phạm vi đồ án trừ khi nhóm chốt bổ sung bằng paper trail |
| DEC-09 | Thu hồi quyền Editor đang trong session (hệ quả của BR-19 + CD-06) | Khi Owner thu hồi/giảm quyền, `AccessService` qua `PermissionChecker` buộc `CollaborationService` ngắt tham gia của participant bị ảnh hưởng (guard trong CD-08 kiểm tra lại quyền ở **mọi** thao tác sửa), ghi transition tương ứng trong STD-02. `SessionParticipant.role` là **snapshot quyền hiệu lực tại thời điểm join** (do `PermissionChecker.resolveEffectiveRole()` suy ra), không phải dữ liệu sửa độc lập — tránh trùng lặp với `DiagramAccess.permission` |
| DEC-10 | Quy ước Entity Class Diagram (§13.3 cấm FK trong box khái niệm; §5 vẫn liệt kê `ownerId`, `currentVersionId`, `diagramId`…) | Box khái niệm chỉ hiện thuộc own-attributes theo §5; quan hệ FK mang bởi đường association. Riêng `ownerId`/`currentVersionId` của `Diagram` được vẽ **nghiêng/đứt nét (italic/dashed)** kèm footnote quy chiếu — đây là ngoại lệ hiển thị duy nhất. Danh mục đầy đủ §5 (gồm mọi FK) nằm ở Class Inventory (Mục 6.4) và ERD `ERD-01` (Mục 8) |

---

## 3. Ảnh chụp hệ thống (System snapshot)

### 3.1. Sáu entity lõi (Master §5–7) — `Diagram` ở trung tâm

| Entity | Thuộc tính (đầy đủ theo §5; FK ghi tại đây, hiển thị trên biểu đồ khái niệm theo DEC-10) | Trách nhiệm cốt lõi | Phân biệt bắt buộc (§7) |
|---|---|---|---|
| `User` | `userId`, `fullName`, `email`, `passwordHash`, `createdAt` | Định danh người dùng; role nền; sở hữu diagram; tham gia session; nhận grant; tạo version | Người thật sở hữu Diagram; khác `SessionParticipant` (lần tham gia cụ thể) |
| `Diagram` (trung tâm) | `diagramId`, `ownerId`→User, `name`, `description`, `diagramType`, `content` (JSON), `currentVersionId`→DiagramVersion, `createdAt`, `updatedAt` | Nội dung **hiện tại** đang sửa được; nối version/session/access | Là “bản đang sống”, **không phải** một snapshot lịch sử |
| `DiagramVersion` | `versionId`, `diagramId`→Diagram, `versionNumber`, `snapshot`, `createdBy`→User, `description`, `createdAt` | Checkpoint lịch sử bất biến; hỗ trợ history/compare/restore; đúng một Diagram sở hữu | Version ≠ Session; AutoSave không tạo Version (BR-17) |
| `DiagramSession` | `sessionId`, `diagramId`→Diagram, `status`, `startedAt`, `endedAt` | Một đợt làm việc cộng tác trên một Diagram; vòng đời session | Session ≠ Version |
| `SessionParticipant` | `participantId`, `sessionId`→DiagramSession, `userId`→User, `role` (snapshot, DEC-09), `joinedAt`, `leftAt`, `connectionStatus` | Lịch sử tham gia + trạng thái kết nối; thuộc đúng 1 User + 1 Session (BR-13/14) | Ghi lần tham gia, **không** phải quyền sở hữu; rời session không thu hồi quyền (BR-15) |
| `DiagramAccess` | `accessId`, `diagramId`→Diagram, `userId`→User, `permission` (Viewer/Editor), `grantedAt` | Ủy quyền bền vững (persistent permission) | Khác `SessionParticipant`: có quyền ≠ đang online; Owner dùng `ownerId`, **không có** dòng `DiagramAccess` thừa (§5.6) |

Quan hệ (Master §6, giữ nguyên cardinalities): `User 1—owns 0..* Diagram` (mỗi Diagram đúng một Owner, BR-01) · `Diagram 1—has 0..* DiagramVersion` · `Diagram 1—has 0..* DiagramSession` · `DiagramSession 1—contains 0..* SessionParticipant` · `User 1—participates-in 0..* SessionParticipant` · `Diagram 1—grants 0..* DiagramAccess` · `User 1—receives 0..* DiagramAccess` · `User 1—creates 0..* DiagramVersion`.


> **Ghi chú đồng bộ thuộc tính v1.2 (chỉ cột/index — không đổi định nghĩa entity, cardinality hay quan hệ tại bảng trên):** `Diagram{serverSeq, lastFlushedSeq, flushedAt, objectVersion (@Version)}` · `DiagramSession{lastActiveAt, tempSnapshot, lastSnapshotAt, lastSnapshotSeq, flushedSeq, flushedAt, activeDiagramId (generated, UNIQUE khi ACTIVE), finalFlushSessionId (UNIQUE, chỉ cho FINAL_FLUSH)}` · `DiagramVersion{sessionId, serverSeq, source ∈ {MANUAL, FINAL_FLUSH, RESTORE}}`. Chi tiết thi hành + dedupe-ACTIVE-trước-UNIQUE nằm ở ERD-01 (§8.2).

### 3.2. Role hierarchy (Master §4, BR-05..07)

`Owner —▷ Editor —▷ Viewer —▷ User` (mũi tên generalization rỗng hướng actor chuyên biệt → tổng quát). Kế thừa **tích lũy**: role cao kế thừa toàn bộ UC/quyền của role ngay dưới rồi cộng thêm (BR-06). Quy tắc cổng (§13.2): mỗi UC chỉ gắn với **role thấp nhất được phép**; tuyệt đối không nhân bản UC kế thừa lên actor cao hơn.

- **User** (cấp hệ thống, mọi tài khoản đã xác thực): truy cập ứng dụng, xem/search diagram được phép khám phá, tạo diagram mới (người tạo thành Owner, BR-01), mở diagram có quyền, quản lý tài khoản/session cơ bản.
- **Viewer** (cấp Diagram, qua `DiagramAccess.permission=Viewer`): kế thừa User; thêm mở/xem diagram được chia sẻ, xem người tham gia (khi visibility cho phép), theo dõi realtime read-only. Cấm sửa nội dung, cấm tạo/sửa/xóa version, cấm đổi sharing (BR-08/09).
- **Editor** (cấp Diagram): kế thừa Viewer; thêm sửa nội dung, undo/redo, tham gia realtime collaborative editing, save, import/export (DEC-08), snapshot theo policy (DEC-03), xem history/compare (DEC-02). Cấm chuyển ownership, cấp/thu hồi quyền người khác, xóa Diagram, restore mặc định (BR-08).
- **Owner** (cấp Diagram, qua `Diagram.ownerId`): kế thừa Editor; thêm xóa Diagram, share/invite/grant/revoke, quản lý permission, quản lý version & restore, quản lý session/participant access, cấu hình diagram.

Mọi kiểm tra quyền thực thi **phía server ở mọi thao tác** (BR-19); chế độ read-only trên UI chỉ là trình bày.

### 3.3. Năm module và diagram types (Master §2.1, §3)

Năm module M1–M5 như Mục 1.3; mỗi module sở hữu một cây control con tại Mục 6.3. Tám loại khởi điểm — UML Use Case, UML Class, UML Activity, UML Sequence, ERD, Flowchart, Mind Map, Network Diagram — được phục vụ qua **`DiagramTypeRegistry`** (hỗ trợ shapes/connectors/rules/render/import-export behavior theo type), tuyệt đối không hardcode “chỉ 8 loại” vào Model layer hay Editor (NFR-08). Thêm loại mới = đăng ký cấu hình mới, không redesign editor (§3).


### 3.4. Ba quy tắc sống còn: AutoSave ≠ Snapshot ≠ Restore (đồng bộ cơ chế v1.2)

- **AutoSave (BR-17, §8.2, §9.3) — nay là cơ chế flush 3 lớp ở phía server, một writer duy nhất (ở Phase A gọi trung lập “server-side flush”; tên thiết kế Phase C xem §8.2):** (1) **Dirty flush** — editor gửi field-set nhỏ (MOVE chỉ gửi `x,y`; xem §8.5 Content Schema), server áp vào live document trên RAM rồi gán `serverSeq`; sau debounce 250–1000ms, flush ghi `Diagram.content` đã serialize kèm `Diagram.objectVersion` (`@Version`) + bounded retry. (2) **Temp snapshot** — mỗi 5 giây ghi cột `DiagramSession.tempSnapshot` (+ `lastSnapshotSeq`) để cold-load gần nhất; đây là **cột DB, không phải entity, không phải `DiagramVersion`**. (3) **Final flush** — khi grace 2 phút hết hạn, ghi lần cuối và tạo tối đa một version `FINAL_FLUSH` nếu nội dung đổi (DEC-07 đường iv, changed = `serverSeq` khác mốc đầu phiên). Cả 3 lớp **không** tạo version (trừ đúng trường hợp FINAL_FLUSH ở lớp 3). **Cấm** client ghi toàn bộ `Diagram.content` trong lúc session ACTIVE; mọi checkpoint ngoài realtime (import/manual save khi không ACTIVE, CD-17) phải qua cùng đường flush có khóa/`expectedVersion`+`expectedServerSeq`, sai lệch → xung đột 409 (BR-24). `Diagram.content` do đó là “nội dung đã flush”, có thể trễ hơn RAM live document tối đa một cửa sổ flush — không đồng nhất nó với trạng thái đang sống trên RAM. Mọi BP/UC/UI/CD phải dùng đúng câu chữ này và giữ nguyên nguyên tắc BR-17: AutoSave ≠ Snapshot.
- **Version Snapshot (BR-10/17, §8.3):** checkpoint nhất quán tạo `DiagramVersion(versionNumber, createdBy, createdAt, snapshot)` (+ `sessionId`, `serverSeq`, `source ∈ {MANUAL, FINAL_FLUSH, RESTORE}` ở tầng thiết kế) qua 4 đường tại DEC-07 (thủ công UC-17 và policy timer/milestone cùng `source=MANUAL`, hệ quả của restore `source=RESTORE`, và final flush khi grace hết). Nhãn `source` là thuộc tính cột của đúng 6 entity hiện có, không phải entity mới.
- **Restoration (BR-11/18, §8.4):** khôi phục Version N theo 6 bước chuẩn: lấy snapshot → kiểm tra quyền restore → **tạo version MỚI** chứa nội dung của N (`source=RESTORE`) → áp nội dung như một transaction có kiểm soát vào live document đang sống (qua khóa theo Diagram + server-side flush, **không** ghi thẳng `Diagram.content` ngoài `serverSeq`) → cập nhật `Diagram.content`/`currentVersionId` qua flush → giữ nguyên toàn bộ lịch sử (VD: V1→V2→V3→V4, restore V2 thành V5; V3/V4 vẫn truy cập được) → broadcast trạng thái đã khôi phục tới participant đang active. Cấm ghi đè/xóa version cũ dưới mọi hình thức.

---

## 4. Lộ trình COMET tổng thể và danh mục deliverable chủ (Master Inventory)

### 4.1. Ba phase và luồng phụ thuộc

```
Phase A — Requirement Modeling (Items 1–6)          [Mục 5]
  T1.1-BRD → T1.2-BPMN (BP-1..5) → T1.3-UCD (25 UC) → T1.4-UCDESC (25 mô tả)
           → T1.5-IFACE (UI/SW/HW/COM) → T1.6-NFR (Q1..Q6) → [GATE-A: T1.7-TRACE]
Phase B — Analysis Modeling (Item 7)                  [Mục 6–7]
  7.a Tĩnh:  D2a-03 Entity → D2a-01 Context → D2a-02 Boundary/External
             → D2a-04 Control Tree → D2a-05 Inventory  → [GATE-B1]
  7.b Động:  CD-01..21 (v1) → STD-01..05 → CD-01..21 (v2, cập nhật theo state)
             → UC→CD coverage matrix                    → [GATE-B2]
Phase C — Design Modeling (Items 8–13)                [Mục 8]
  Item 8 tích hợp kiến trúc sơ bộ → Item 9 quyết định + DCD-01/ERD-01/ACT → Item 10 đánh giá + Bản thiết kế cải tiến
  → Item 11 ≥3 viewpoint → Item 12 đặc tả lớp chi tiết → Item 13 PIM/PSM → [GATE-C: Mục 14]
```

Ba vòng lặp (iteration loops) bắt buộc ghi nhận trong nhật ký làm việc: **(L1)** CRUD bất一致 phát hiện ở UC Descriptions quay lại sửa UC Diagram/BRD assumptions trước khi khóa Phase A. **(L2)** State diagrams (7.b.2) bắt buộc cập nhật ngược Communication Diagrams thành v2 kèm change-list từng CD. **(L3)** Đánh giá thiết kế (Item 10) sinh ra bản thiết kế cải tiến (version-tag “Design v2”) làm đầu vào cuối cho Items 11–13; mọi biểu đồ pre-evaluation được giữ làm bằng chứng cải tiến.

Ba cổng (gates): **GATE-A** không qua thì không bắt đầu bất kỳ biểu đồ phân tích nào (vì lớp boundary/control suy ra từ UC). **GATE-B1** (inventory đóng băng, tên class chuẩn duy nhất) không qua thì không vẽ CD — đây là biện pháp trực tiếp ngăn lỗi lệch tên `AccessController` vs `AccessService` từng xảy ra giữa các phân tích. **GATE-B2** (mọi UC có CD tương ứng + STD đã truyền ngược vào CD) không qua thì không sang Design.

### 4.2. Danh mục chủ — mọi deliverable của đủ 13 nhiệm vụ COMET

Priority: **M** = Mandatory (COMET bắt buộc hoặc Master §13 ghi mandatory); **R** = Recommended theo Master §13 nhưng được kế hoạch này nâng thành bắt buộc nộp vì `topic.md`/Item tương ứng yêu cầu. Mọi hàng đều có đầu vào và phụ thuộc cụ thể; “—” nghĩa là đầu vào trống có chủ đích.

| ID | Tên deliverable | COMET | Loại | Pri | Đầu vào | Phụ thuộc vào |
|---|---|---|---|---|---|---|
| T1.1-BRD | Business Requirement Document | Item 1 | Tài liệu | M | Master §1–2, §10, §14; `topic.md` Item 1 | — |
| T1.2-BPMN | Business Process models BP-1..BP-5 (§13.6 Activity xem ACT-01..04) | Item 2 | BPMN | M | T1.1-BRD §§M1–M5, Master §8–9 | T1.1-BRD |
| T1.3-UCD | Use-Case Diagram (4 actor generalization, 25 UC) | Item 3 | UML Use Case | M | T1.1, T1.2; Master §4, §13.2 | T1.1-BRD, T1.2-BPMN |
| T1.4-UCDESC | UC Descriptions UC-01..UC-25 (12 full-detail, 13 standard) | Item 4 | Tài liệu | M | T1.3 bubbles, T1.2 flows, Master §4–5, §8–10 | T1.3-UCD, T1.2-BPMN |
| T1.5-IFACE | Interface Descriptions UI-01..08, SW-01..04, HW-01..02, COM-01..04 | Item 5 | Tài liệu + wireframe | M | T1.4; Master §2.1, §12 (nhãn PROPOSAL) | T1.4-UCDESC |
| T1.6-NFR | NFR & Critical Quality Attributes (NFR-01..10, Q1..Q6) | Item 6 | Tài liệu | M | Master §11; T1.2–T1.4 attach points | T1.1-BRD (draft), T1.4-UCDESC (final) |
| T1.7-TRACE | Traceability Matrix & Consistency Checklist Phase A | Item 1–6 gate | Tài liệu | M | T1.1..T1.6; BR-01..19 | T1.1-BRD…T1.6-NFR |
| D2a-03 | Entity Class Diagram (khái niệm, 6 entity, Diagram trung tâm) | 7.a.2 | UML Class `<<entity>>` | M | Master §5–7; T1.1-BRD | T1.1-BRD |
| D2a-01 | Context Diagram (User+gdt bên ngoài, DICS, 5 subsystem) | 7.a.1 | UML Context | M | T1.1-BRD, T1.3-UCD, Master §13.1 | T1.1-BRD, T1.3-UCD |
| D2a-02 | External & Boundary Class Diagram (13 boundary `<<boundary>>`) | 7.a.1 | UML Class | M | D2a-01, T1.4, T1.5 UI-01..08 | D2a-01, T1.4-UCDESC, T1.5-IFACE |
| D2a-04 | Control Classes Hierarchy Tree (~14 control `<<control>>`) | 7.a.3 | Tree diagram | M | D2a-02 operations, D2a-03 entities, T1.4 flows | D2a-02, D2a-03 |
| D2a-05 | Static Analysis Class Inventory + traceability UC→B→C→E | Item 7 | Bảng danh mục | M | D2a-01..04 đóng băng, Master §5–6, §13.4 | D2a-01, D2a-02, D2a-03, D2a-04 |
| D2a-06 | Consistency Checklist 7.a (§14 traps tĩnh) | Item 7 gate | Checklist | M | D2a-01..05; Master §7, §8, §14 | D2a-05 |
| CD-01 | Create Diagram | 7.b.1 (UC-04) | Communication (+SEQ-01) | M | T1.4 UC-04; D2a-05 | D2a-05 |
| CD-02 | View Accessible List & Search Diagrams | 7.b.1 (UC-02/03) | Communication (+SEQ-02) | M | UC-02/03; DEC-05 | D2a-05 |
| CD-03 | Open Diagram & View Read-Only | 7.b.1 (UC-05/06) | Communication (+SEQ-03) | M | UC-05/06; DEC-01 | D2a-05 |
| CD-04 | Edit Diagram Content (add/move/resize/connect/style/undo-redo) | 7.b.1 (UC-12) | Communication (+SEQ-04) | M | UC-12 | D2a-05 |
| CD-05 | Share Diagram — Invite, Grant & Redeem Share Link | 7.b.1 (UC-18) | Communication (+SEQ-05) | M | UC-18; DEC-04 | D2a-05 |
| CD-06 | Change/Revoke Access (+đá participant đang online, DEC-09) | 7.b.1 (UC-19) | Communication (+SEQ-06) | M | UC-19 | D2a-05 |
| CD-07 | Join Collaboration Session | 7.b.1 (UC-09, UC-08) | Communication (+SEQ-07) | M | UC-09/08; DEC-06 | D2a-05 |
| CD-08 | Real-time Collaborative Editing & Sync (gồm kiểm quyền từng op, BR-19) | 7.b.1 (UC-13) | Communication (+SEQ-08) | M | UC-13; Master §9 | D2a-05 |
| CD-09 | Presence & Remote Cursor | 7.b.1 (UC-08/07) | Communication (+SEQ-09) | M | UC-07/08 | D2a-05 |
| CD-10 | Leave Collaboration Session | 7.b.1 (UC-10) | Communication (+SEQ-10) | M | UC-10; BR-14/15 | D2a-05 |
| CD-11 | Reconnect & State Resynchronization | 7.b.1 (UC-11) | Communication (+SEQ-11) | M | UC-11; NFR-06 | D2a-05 |
| CD-12 | AutoSave + Create Version Snapshot (thủ công & policy, DEC-07) | 7.b.1 (UC-14/17) | Communication (+SEQ-12) | M | UC-14/17; BR-17; DEC-07 | D2a-05 |
| CD-13 | View Version History & Details | 7.b.1 (UC-23) | Communication (+SEQ-13) | M | UC-23; DEC-02 | D2a-05 |
| CD-14 | Compare Two Versions | 7.b.1 (UC-24) | Communication (+SEQ-14) | M | UC-24; Content Schema (§8.5) | D2a-05 |
| CD-15 | Restore Version (tạo version mới + broadcast) | 7.b.1 (UC-25) | Communication (+SEQ-15) | M | UC-25; DEC-03; BR-11/18 | D2a-05 |
| CD-16 | Delete Diagram (Owner-only; xử lý version/session/access liên quan) | 7.b.1 (UC-20) | Communication (+SEQ-16) | M | UC-20 | D2a-05 |
| CD-17 | Import Diagram | 7.b.1 (UC-15) | Communication (+SEQ-17) | M | UC-15; DEC-08 | D2a-05 |
| CD-18 | Export Diagram | 7.b.1 (UC-16) | Communication (+SEQ-18) | M | UC-16; DEC-08 | D2a-05 |
| CD-19 | Manage Diagram Settings & Manage Sessions/Participant Access | 7.b.1 (UC-21/22) | Communication (+SEQ-19) | M | UC-21/22 | D2a-05 |
| CD-20 | Basic Account & Application Session (login/logout) | 7.b.1 (UC-01) | Communication (+SEQ-20) | M | UC-01; DEC-08 (PROPOSAL) | D2a-05 |
| CD-21 | Follow Real-Time Updates (Viewer) | 7.b.1 (UC-07) | Communication | M | UC-07; CD-08 là nguồn phát | D2a-05 |
| STD-01 | State of `DiagramSession` (qua `CollaborationService`) | 7.b.2 | UML State | M | D2a-03, CD-07/10/11; DEC-06 | CD-01..21 v1 |
| STD-02 | State of `SessionParticipant` (qua `SessionParticipantService`) | 7.b.2 | UML State | M | D2a-03, CD-07/10/11/06; DEC-09 | CD v1 |
| STD-03 | State of Synchronization (qua `SynchronizationService`) | 7.b.2 | UML State | M | CD-08/11; Master §9 | CD v1 |
| STD-04 | State of AutoSave (qua `AutoSaveService`) | 7.b.2 | UML State | M | CD-12; BR-17 | CD v1 |
| STD-05 | State of Version/Restore (qua `VersionService`) | 7.b.2 | UML State | M | CD-12/13/14/15; DEC-07 | CD v1 |
| ACT-01 | Activity: Diagram Creation | §13.6 (Phase B refinement của BP-1) | UML Activity | M | BP-1 | T1.2-BPMN |
| ACT-02 | Activity: Joining a Collaboration Session | §13.6 (từ BP-3) | UML Activity | M | BP-3, CD-07 | T1.2-BPMN |
| ACT-03 | Activity: Collaborative Editing | §13.6 (từ BP-3/CD-08) | UML Activity | M | BP-3 | T1.2-BPMN |
| CD-(v2) | Toàn bộ CD-01..21 bản v2 + change-list theo STD-01..05 | 7.b.2 update rule | Communication v2 | M | STD-01..05 | STD-01..05 |

| T3-08-ARCH | Preliminary Architecture (tích hợp CD v2; Spring modular monolith + Node.js Yjs sidecar cùng triển khai) | Item 8 | Component/Architecture diagram | M | CD-01..21 v2; Master v1.2 §9.1, §12 | GATE-B2 |
| DCD-01 | Design Class Diagram (6 entity lõi + runtime class §13.4 ở tầng design, không phải entity) | Item 9 (§13.4) | UML Class (design) | M | D2a-05 classes + ADR-01..10 | T3-08-ARCH |
| ERD-01 | ERD vật lý (đủ FK, cột v1.2, index, generated UNIQUE, Flyway + dedupe ACTIVE trước unique) | Item 9 (§13.7) | ERD | M | D2a-03 + DEC-10 FK mapping; Master v1.2 §12.5 | D2a-03 |
| T3-10-EVAL | Design Evaluation Matrix + 6 walkthrough gốc (mở rộng) + walkthrough (7)(8) crash/grace/replay + findings log + bằng chứng metrics/load/fault test | Item 10 | Tài liệu đánh giá | M | T3-08/DCD-01; Q1..Q6; Master v1.2 §11.2–11.4 | Item 9 outputs |
| T3-10-V2 | Improved Design (Design v2 + change list) | Item 10 | Bộ biểu đồ v2 | M | T3-10-EVAL findings | T3-10-EVAL |
| VP1-LOG | Logical Viewpoint (DCD-01 v2 + T3-08-ARCH v2; gồm sidecar & boundary callback Spring↔sidecar) | Item 11 | Viewpoint pack | M | Item 10 output | T3-10-V2 |
| VP2-PROC | Process/Concurrency Viewpoint (per-diagram lock→serverSeq→ring-buffer→broadcast; JOIN replay/resync; kênh ephemeral Awareness vs kênh durable) | Item 11 | Viewpoint pack | M | CD v2, STD | T3-10-V2 |
| VP3-DEP | Deployment/Physical Viewpoint (client↔sidecar WebSocket nhị phân; client↔Spring REST/STOMP; sidecar↔Spring callback; Spring↔MySQL+Flyway; topology single-instance) | Item 11 | Deployment diagram | M | ADR-07 tại Item 9 | T3-10-V2 |
| VP4-DATA | Data/Persistence Viewpoint (ERD-01 v1.2 + `tempSnapshot` + `source` + generated UNIQUE + index; single-writer flush phía server) | Item 11 (§13.7) | Viewpoint pack | R→M* | ERD-01; ADR-03/08 | T3-10-V2 |
| T3-12-SPEC | Detailed Class Specifications (6 entity + control/boundary + §13.4 design class + runtime class ở tầng design + Diagram Content Schema có mô hình field-set Y.Map) | Item 12 | Tài liệu đặc tả | M | D2a-05, DCD-01 v2, VP packs | Item 11 |
| T3-13-PIMPSM | PIM/PSM Grouping Register (phân loại mọi biểu đồ cuối; tên sản phẩm Hocuspocus/y-websocket/Spring Boot/MySQL/Flyway chỉ ở PSM) | Item 13 | Bảng phân loại | M | Toàn bộ biểu đồ final | T3-12-SPEC |

**Đồng bộ Master v1.2 — các deliverable Phase B bị ảnh hưởng (ID, COMET Item, priority, phụ thuộc giữ nguyên; chỉ nội dung kỹ thuật đổi. Tên runtime ở Phase C (§8.2/§8.5) cố ý không liệt kê tại đây):** D2a-01 Context (external “Collaboration Sidecar” tên PIM trung lập tách khỏi Persistence Store) · D2a-03 footnote cột v1.2 (xem §3.1/§6.1) · CD-03 cold-load overlay iff `lastSnapshotSeq > lastFlushedSeq` · CD-04 op field-set · CD-06 revoke → evict membership cache + force-disconnect · CD-07 `JOIN{lastSeq}` tái dùng ACTIVE kể cả grace · CD-08 lock→seq→broadcast-trong-lock · CD-09 kênh ephemeral Awareness · CD-10 leave cuối → grace (không Ended) · CD-11 REPLAY/RESYNC + gap → `REQUEST_REPLAY` · CD-12 ba lớp flush một writer (loại trừ restore thuộc CD-15) · CD-15 restore qua lock/flush · CD-16 delete → force final flush → Ended + evict · CD-17 checkpoint `expectedVersion+expectedServerSeq` → 409 · CD-21 Viewer nhận stream theo seq (cursor ephemeral tách riêng) · STD-01 ACTIVE gồm grace · STD-02 Left trong grace (session vẫn ACTIVE) · STD-03 ordered-buffer/gap/replay · STD-04 (giữ title Phase B “State of AutoSave”, chủ thể đổi tên tại §8.2) · STD-05 thêm nguồn FINAL_FLUSH · ACT-02 nhánh handshake/grace-rejoin · ACT-03 nhánh lock/seq/broadcast + ephemeral. SEQ-08/11/15 cập nhật tương ứng (xem ghi chú §7.1).

\*VP4-DATA được nâng từ Recommended lên Mandatory-nộp trong kế hoạch này vì Master §13.7 yêu cầu ERD tường minh; nộp thiếu ERD là lỗi đã được adversarial verification chỉ ra.

**Quyết định về §13.6 Activity:** BPMN BP-1..BP-5 (Item 2, `topic.md` cho phép BPMN **hoặc** Activity) là deliverable chính của Phase A. ACT-01..03 là bản tinh chế UML Activity ở Phase B từ đúng các flow đó (không phát sinh quy trình mới). Nhóm chọn BPMN một cách nhất quán cho Item 2 và ghi quyết định này trong BRD — không trộn hai notation trong cùng một deliverable Phase A.

**Sequence companions SEQ-01..20:** mỗi SEQ là bản trình-time của CD tương ứng, dùng để kiểm tra thứ tự thông điệp cho Item 8/Item 11 Process viewpoint. SEQ tồn tại **cùng** CD, không bao giờ thay thế CD (7.b.1).

---

## 5. Phase A — Requirement Modeling chi tiết (Items 1–6)

### 5.1. T1.1-BRD (Item 1) — Business Requirement Document

- **Mục tiêu:** đóng băng phạm vi, thuật ngữ và ma trận quyền trước khi vẽ bất kỳ UC nào — biện pháp rẻ nhất để chặn lỗi hợp nhất entity và scope-creep lớp học.

- **Đầu vào:** Master §1–2, §3, §4, §5–7, **§7.6–7.9** (khái niệm live document, `serverSeq`, flush 3 lớp, vòng đời session+grace), §8–**10 (BR-01..37)**, §11.2–11.4 (metrics/load/fault test), §12 (chốt khái niệm sidecar/lock/scale-out gate), §14; `topic.md` Item 1.
- **Các bước:** (1) Document control + nguồn chuẩn mực/thứ tự ưu tiên (Mục 2) + footnote cụm “classroom” trong `topic.md`. (2) Mục đích/mục tiêu/hướng sản phẩm (§1.1–1.2) + tuyên bố “không phải classroom/project/enterprise management”. (3) Scope in/out (Mục 1.3–1.4) + danh sách cấm §14. (4) Stakeholders/actors: chỉ 4 actor role tổng quát (§4) + DEC-01..10 (bản đã đồng bộ DEC-06/07) tại **Assumptions & Decisions**. (5) Glossary bắt buộc: phân biệt `Diagram` vs `DiagramVersion` vs `DiagramSession` vs `SessionParticipant` vs `DiagramAccess` — viết **trước** UC Diagram (§14.16) — **và** thuật ngữ cơ chế v1.2: live document ≠ `Diagram.content` (RAM đang sống ≠ nội dung đã flush), `serverSeq` (1 số thứ tự cho mỗi Yjs transaction được chấp nhận, lưu bền tại `Diagram.serverSeq`), dirty flush/temp snapshot/final flush, kênh ephemeral (cursor/drag, không seq/DB/flush), `source=MANUAL/FINAL_FLUSH/RESTORE`, session ACTIVE-kể-cả-grace. Các runtime object của Master §13.4 chỉ được nhắc trong glossary như **cơ chế thiết kế Phase C, không phải entity, không phải deliverable Phase A/B** và không xuất hiện trong danh mục class Phase A/B. (6) FR theo M1–M5 truy vết BR-01..37; 8 diagram types qua Registry (§3). (7) Role–permission matrix (BR-05..09, BR-19). (8) Tóm tắt BP (T1.2), giao diện (T1.5), NFR (T1.6). (9) Ma trận `BR→FR→UC→Interface→NFR` (khung, điền tại T1.7) — BR-20..37 truy vết vào đúng UC hiện có (UC-09/10/11/13/14/17/25) qua bước hệ thống nội bộ, không thêm bubble. (10) Tiêu chí nghiệm thu theo module. (11) **Open Issues đóng băng:** auth flow (DEC-08), policy Editor snapshot/restore (DEC-03), semantic link (DEC-04), public access (DEC-05), format import/export (DEC-08), browser matrix, các chỉ tiêu số ngoài NFR-02. Ba vấn đề v1.2 đã chốt nên **không còn là Open Issue**: vị trí Yjs (Node.js sidecar + Spring callback — chỉ còn chọn thư viện cụ thể ở kickoff, PROPOSAL), thực thi đúng-một-ACTIVE (DEC-06 + cột generated unique ở Phase C), trigger tạo version (DEC-07 gồm FINAL_FLUSH).
- **Đầu ra:** BRD hoàn chỉnh, mọi yêu cầu gắn nhãn CONFIRMED/PROPOSAL/DECISION.
- **Phân công gợi ý:** 1 người viết chính (Lead), 1 người phản biện ràng buộc §14, cả nhóm duyệt glossary + role matrix tại buổi plenary.
- **Done-criteria:** glossary §5–7 hoàn tất; role matrix khớp §4 từng dòng; Open Issues có chủ sở hữu và DEC tương ứng; không xuất hiện từ cấm (Classroom/Teacher/Student/Assignment/Grading/Notification).

### 5.2. T1.2-BPMN (Item 2) — Business Process Workflow

- **Mục tiêu:** mô hình hóa 5 quy trình nghiệp vụ bằng **BPMN** (chọn một notation duy nhất, ghi trong BRD); các gateway (có quyền? Viewer hay Editor? policy snapshot?) trở thành precondition/alt-flow của UC Descriptions.
- **Đầu vào:** T1.1-BRD (M1–M5, §8–9, DEC-03/06/07).
- **Đầu ra — 5 process, mỗi process gồm sơ đồ + narrative (trigger, actors, pre/post-conditions, BR trace, alt/exception flows):**

  - **BP-1 Create–Edit–AutoSave (Individual):** tạo Diagram chọn type từ registry → người tạo thành Owner (BR-01) → sửa (thêm/di chuyển/resize/rotate/xóa, text/properties, connector, style, zoom/navigate, undo/redo) → **AutoSave phía server: thay đổi đi vào live document (Individual = live document một participant, dùng chung pipeline với cộng tác), được gán `serverSeq` và dirty-flush xuống `Diagram.content` bởi đúng một writer `@Version`+retry — không tạo version (BR-17), client không ghi toàn bộ content** → undo = transaction nghịch đảo của chính client, mang `serverSeq` mới → manual save/load/search. BPMN cấm mũi tên client→DB ghi trực tiếp ở đường sửa realtime.
  - **BP-2 Share & Access Control:** Owner share/invite (gồm link DEC-04) → grant Viewer/Editor qua `DiagramAccess` → người được grant mở diagram (BR-04) → Owner đổi/thu hồi → server kiểm quyền ở mọi truy cập (BR-19). Rời session ≠ thu hồi quyền (BR-15) ghi rõ tại process. *Ghi chú v1.2:* thu hồi/hạ quyền đồng thời evict participant khỏi RAM membership cache và buộc ngắt kết nối (DEC-09, Phase B/C).
  - **BP-3 Join–Collaborate–Leave/Reconnect:** xác thực + ủy quyền → join (tái dùng đúng một session Active theo DEC-06 kể cả grace; kiểm membership một lần lúc subscribe; **handshake `JOIN{lastSeq}` → REPLAY từ ring-buffer hoặc RESYNC_FULL_STATE**; transaction local xếp hàng chỉ gửi sau handshake; ghi `SessionParticipant.joinedAt/role`, BR-13/14) → presence/cursor/drag kênh **ephemeral** (không `serverSeq`/DB/flush; drag hoàn tất mới sinh transaction bền khi thả) → đồng bộ realtime bền tới user được ủy quyền đang kết nối (BR-16), Viewer bị chặn sửa phía server (BR-08/09) → disconnect/reconnect (ordered-buffer, gap → `REQUEST_REPLAY`, dedupe theo `serverSeq`, NFR-06) → leave ghi `leftAt`, giữ lịch sử và quyền (BR-14/15); **participant cuối leave chỉ bắt đầu grace 2 phút (session vẫn Active) — rejoin trong grace hủy đóng cửa; grace hết → final flush → Ended**.
  - **BP-4 Version Snapshot & Restore:** snapshot thủ công **hoặc theo chính sách timer/milestone (DEC-07)** → xem history → compare → restore đúng 6 bước §8.4 (BR-11/18) gồm áp vào live document qua khóa/flush có `serverSeq` và broadcast tới participant đang active. **Nhánh hệ thống tách bạch:** grace hết → final flush tạo **tối đa một** `DiagramVersion(source=FINAL_FLUSH)` nếu nội dung đổi, ngược lại bỏ qua; temp snapshot (5 giây, cột DB) không bao giờ xuất hiện trong danh sách version.
  - **BP-5 Discover/Open/Delete (hỗ trợ):** search trong phạm vi owned+granted (DEC-05) → open → xóa **Owner-only**.
  - Alt-flow bắt buộc mỗi BP: truy cập trái phép, Viewer cố sửa, mất kết nối giữa chừng, sửa đồng thời xung đột.
- **Phân công:** 2 người chia BP-1/BP-4 (Editing+Version) và BP-2/BP-3/BP-5 (Sharing+Collaboration).
- **Done-criteria:** mọi BR liên quan xuất hiện ≥1 lần; chữ “AutoSave ≠ Snapshot” và “restore tạo version mới” xuất hiện nguyên văn đúng ngữ nghĩa §8; mỗi gateway tương ứng một precondition sẽ dùng ở T1.4.

### 5.3. T1.3-UCD (Item 3) — Use-Case Diagram

- **Mục tiêu:** xác định phạm vi hệ thống bằng đúng 4 actor với generalization `Owner —▷ Editor —▷ Viewer —▷ User` trong một system boundary “Diagram Interaction & Collaboration System (DICS)”.
- **Đầu vào:** T1.1 §roles, T1.2 BP flows, Master §13.2 (6 functional groups).
- **Đầu ra — danh sách dùng cuối, gắn với role thấp nhất được phép, không nhân bản lên actor cao:**

| ID | Use Case | Actor thấp nhất | Ghi chú |
|---|---|---|---|
| UC-01 | Manage Basic Account & Session (đăng nhập/đăng xuất) | User | PROPOSAL theo DEC-08; không có UC riêng cho register/OAuth |
| UC-02 | View Accessible Diagram Workspace/List | User | Chỉ owned+granted (DEC-05) |
| UC-03 | Search Diagrams | User | Phạm vi authorized-discoverable theo DEC-05 |
| UC-04 | Create New Diagram | User | Người tạo thành Owner (BR-01) |
| UC-05 | Open Diagram | User | DEC-01; là UC mà Viewer/Editor/Owner kế thừa |
| UC-06 | View Shared Diagram Read-Only | Viewer | Chuyên biệt hóa read-only (BR-09) |
| UC-07 | Follow Real-Time Diagram Updates | Viewer | Nhận update realtime, không sửa |
| UC-08 | View Participants, Presence & Cursors | Viewer | Khi visibility cho phép |
| UC-09 | Join Collaboration Session | Viewer | Precondition: có quyền truy cập hợp lệ (BR-04); DEC-06 |
| UC-10 | Leave Collaboration Session | Viewer | Không thu hồi quyền (BR-15) |
| UC-11 | Reconnect & Resynchronize State | Viewer | NFR-06 |
| UC-12 | Edit Diagram Content | Editor | Gồm toàn bộ micro-operations + undo/redo bên trong — **cấm** tách bubble cho từng thao tác nhỏ (§4.3) |
| UC-13 | Participate in Real-Time Collaborative Editing | Editor | Extend UC-09 cho Editor |
| UC-14 | Save Diagram Changes | Editor | Manual save; AutoSave là bước system `include` nội bộ, không phải UC của actor, không tạo version (BR-17) |
| UC-15 | Import Diagram | Editor | DEC-08; format JSON theo Content Schema |
| UC-16 | Export Diagram | Editor | DEC-08; PROPOSAL định dạng hình ảnh |
| UC-17 | Create Version Snapshot | Editor | Guard `policyAllowsEditorSnapshot` (DEC-03); gồm cả đường kích hoạt policy DEC-07 |
| UC-18 | Share Diagram — Invite & Grant Access | Owner | Kèm generate/redeem link DEC-04 trong alt-flow |
| UC-19 | Change or Revoke Access Permissions | Owner | Kèm đá participant bị hạ quyền (DEC-09) |
| UC-20 | Delete Diagram | Owner | Owner-only; xử lý cascade liên quan ghi trong mô tả |
| UC-21 | Manage Diagram Settings | Owner | Cờ policy DEC-03 nằm tại đây |
| UC-22 | Manage Collaboration Sessions & Participant Access | Owner | Admin session phía Owner |
| UC-23 | View Version History & Details | Editor | DEC-02 (xem read-only) |
| UC-24 | Compare Two Versions | Editor | DEC-02 |
| UC-25 | Restore Previous Version | Owner | Actor chính Owner; Editor chỉ qua cờ `allowEditorRestore` (DEC-03). Luôn tạo **version mới** (BR-18) |

  Actor ngoài 4 role trên: **không tồn tại**. AutoSave và “tạo version khi restore” là bước system-triggered bên trong UC-14/UC-25, không phải UC độc lập.
- **Phân công:** 1 người vẽ chính, 1 người audit lowest-role (đếm bubble = 25, mỗi UC đúng 1 association actor).
- **Done-criteria:** đúng 4 actor + generalization đúng chiều; đủ 25 bubble đúng bảng trên; mỗi BP main-flow có ít nhất 1 UC tương ứng; không bubble nào thuộc loại bị cấm.

### 5.4. T1.4-UCDESC (Item 4) — Mô tả toàn bộ 25 use-case

- **Mục tiêu:** đặc tả từng UC bằng một template thống nhất để Phase B sao chép flow gần như nguyên văn sang Communication Diagrams.
- **Template mỗi UC:** ID/Name · Actor chính (thấp nhất) + actor kế thừa · Goal · Trigger · Preconditions (đặc biệt permission) · Main flow đánh số · Alt/exception flows · Postconditions (nêu entity bị chạm bằng **đúng tên 6 entity lõi**) · BR trace · Include/Extend · Priority/nhãn CONFIRMED-PRO­POSAL-DECISION.
- **Mức chi tiết:** **Full-detail (12 UC, ưu tiên cao nhất):** UC-04, UC-05, UC-09, UC-12, UC-13, UC-14, UC-17, UC-18, UC-19, UC-23+UC-24 (viết như cặp chi tiết), UC-25, UC-20. **Standard-detail (13 UC còn lại):** UC-01\*, UC-02, UC-03, UC-06, UC-07, UC-08, UC-10, UC-11, UC-15, UC-16†, UC-21, UC-22. “Standard-detail” không bao giờ nghĩa là bỏ qua — COMET Item 4 yêu cầu mô tả cho **mọi** UC đã phân tích ở Item 3; bỏ UC-10 (Leave) hay UC-11 (Reconnect) là lỗi chấm điểm đã biết vì chúng mang BR-14/15 và NFR-06.
- **Alt-flows bắt buộc xuất hiện đúng chỗ:** truy cập trái phép/private (BR-04/19) · Viewer cố sửa bị server từ chối (BR-08/09) · non-Owner cố xóa/thu hồi quyền · disconnect giữa chừng + reconnect (NFR-06) · sửa đồng thời xung đột (NFR-10) · restore giữ nguyên lịch sử (BR-11) · link hết hạn/bị thu hồi (DEC-04) · Editor snapshot bị policy tắt (DEC-03).
- **Postconditions mẫu phải chuẩn:** UC-04 tạo `Diagram` (+Owner qua `ownerId`, không tạo dòng `DiagramAccess` cho Owner — §5.6) · UC-09 tạo/tái dùng `DiagramSession` + tạo `SessionParticipant` · UC-17 tạo `DiagramVersion` mới · UC-25 tạo `DiagramVersion` **mới** + cập nhật `Diagram.content` · UC-19 có thể buộc participant rời session nhưng không xóa `SessionParticipant` lịch sử.
- \*UC-01 là PROPOSAL (DEC-08). †UC-16 role/format là PROPOSAL (DEC-08 đã đóng băng mặc định; nếu đổi quyết định phải sửa DEC-08).

- **Ràng buộc đồng bộ v1.2 (chỉ wording, không đổi UC/Mục 5.3):** khi biên tập mô tả, các alt-flow/postcondition đang viện dẫn DEC-06/DEC-07 (UC-09 tái dùng session qua grace; UC-10 không kết thúc session ngay khi participant cuối rời; UC-11 handshake REPLAY/RESYNC sau gap; UC-25 áp nội dung qua khóa/flush) được diễn đạt lại đúng ngữ nghĩa grace/handshake/flush vừa nêu. Cấm đổi actor thấp nhất, precondition cốt lõi hay thêm bubble/actor hệ thống từ các diễn đạt này; phạm vi 12 full-detail + 13 standard-detail giữ nguyên.
- **Phân công theo module:** Editing (UC-04/12/14/15/16) · Collaboration (UC-07/08/09/10/11/13) · Sharing (UC-18/19/21/22) · Version (UC-17/20/23/24/25) · Basic (UC-01/02/03/05/06) — một biên tập viên duy nhất giữ template + luật lowest-role.
- **Done-criteria:** 25/25 mô tả tồn tại; mỗi precondition quyền khớp role matrix của BRD; mọi gateway của BP-1..5 xuất hiện dưới dạng precondition/alt-flow.

### 5.5. T1.5-IFACE (Item 5) — Mô tả giao diện

- **Mục tiêu:** mô tả giao diện người dùng, phần mềm ngoài, phần cứng và giao tiếp liên hệ thống; đồng thời là đầu vào trực tiếp của Boundary classes (§6.2). Tên công nghệ (React/Spring Boot/WebSocket/Yjs/MySQL) tại Phase A luôn mang nhãn **PROPOSAL** (Master §12 “Recommended”) để bảo toàn tách PIM/PSM cho tới Item 9.
- **Đầu ra A — User Interfaces (mỗi UI: mục đích, role nhìn thấy, UC trace, phần tử chính, ràng buộc):**
  - UI-01 Authentication/Account (UC-01\*, DEC-08) · UI-02 Dashboard/Workspace list + Search gồm badge role theo từng diagram (UC-02/03, §4.5) · UI-03 Create-Diagram dialog: tên/mô tả + chọn `diagramType` từ registry 8 loại khởi điểm, extensible (UC-04) · UI-04 Diagram Editor: canvas, palette theo type, thao tác object, vẽ connector với connection rules, panel properties/style, zoom/navigate, undo/redo; **remote cursor/drag ghost vẽ bằng lớp phủ DOM transform chạy bằng rAF, ngoài React state và ngoài SVG canvas** (tránh re-render toàn cây khi nhận stream ephemeral 30–60/s); **Viewer thấy toolbar sửa bị disable** (UC-06/12 — nhấn mạnh disable UI không thay thế server check BR-19) · UI-05 Presence/Collaboration panel: danh sách participant + `connectionStatus` — **nguồn sự thật duy nhất của danh sách online là kênh Awareness phía client**; payload presence chỉ đổi khi join/leave/đổi role, cursor/drag không đi qua danh sách này (UC-08/09/10) · UI-06 Sharing & Access panel **Owner-only**: invite, grant Viewer/Editor, đổi/thu hồi, tạo link (UC-18/19; Editor/Viewer không thấy control cấp quyền) · UI-07 Version History panel: list (`versionNumber`/creator/timestamp/description §5.3), preview, compare-two, restore kèm cảnh báo “restore tạo version mới” (UC-23/24/25) · UI-08 Import/Export dialogs (UC-15/16, DEC-08).
- **Đầu ra B — External Software:** SW-01 trình duyệt web hiện đại (NFR-07; browser matrix PROPOSAL) · SW-02 Persistence Store (MySQL là PROPOSAL Phase A/B; PIM chỉ gọi “Persistence Store”) — **ghi chú v1.2, không thêm ID SW mới:** “Collaboration Sidecar” (Node.js giữ live document, áp/merge `Y.Doc`, gán thứ tự dưới khóa theo Diagram) ghi **trong cùng SW-02/COM-02 như external software chỉ xuất hiện ở PSM**; Phase A chỉ nêu khái niệm, thư viện (Hocuspocus/y-websocket) PROPOSAL chọn tại kickoff, Spring giữ authz/REST/DB và vị trí writer duy nhất qua callback · SW-03 File/Object Storage cho snapshot/export (hoãn Item 9) — **lưu ý:** temp snapshot 5 giây là **cột `DiagramSession.tempSnapshot` trong Persistence Store, không phải object storage**, không phải `DiagramVersion`; object storage (nếu có) chỉ cho snapshot/export theo ADR-03 Item 9 · SW-04 Diagram Type Registry/plugin interface (NFR-08).
- **Đầu ra C — Hardware:** HW-01 máy trạm client chuẩn (browser + bàn phím/chuột; touch/pen chỉ là PROPOSAL nếu nhóm khẳng định) · HW-02 hạ tầng hosting/mạng (không phát minh phần cứng cụ thể). Cấm bịa kiosk/máy in/máy quét.
- **Đầu ra D — Inter-system Communication (kênh canonical duy nhất, dùng nguyên văn tại §6.1/ADR-02):** COM-01 REST HTTPS browser↔Spring cho CRUD/sharing/version (PIM: “Request/Response API”) · COM-02 tách ba đường: **(i)** binary WebSocket browser↔Collaboration Sidecar chở Yjs sync + `serverSeq` + handshake REPLAY/RESYNC, **kèm Awareness cùng đường cho presence/cursor/drag ephemeral** (không DB/`serverSeq`/flush/replay; online-list single source = Awareness); **(ii)** REST như COM-01; **(iii)** STOMP browser↔Spring **chỉ cho flush/status notifications** — không chở operation sửa bền, không chở presence. *(NFR-02/NFR-06 áp cho đường bền; cấm mô tả một kênh realtime gộp.)* · COM-03 đồng bộ trạng thái đồng thời: **đã chốt ở tầng khái niệm (CONFIRMED v1.2)** — Yjs merge theo từng field tại Collaboration Sidecar + thứ tự tổng thể/gap/replay do `serverSeq` bảo đảm; không còn là lựa chọn mở ở Phase A, chỉ ghi nhận hybrid vào ADR-01 và chọn thư viện cụ thể tại Item 9/kickoff (PROPOSAL) · COM-04 email-invite/auth-provider PROPOSAL duy nhất có thể bị loại — Master cấm module notification (§14.13); link/token DEC-04 là đường chính thức.
- **Phân công:** vẽ UI-04/UI-07 (phức tạp nhất) cho 1 người mạnh UX, các UI còn lại chia đều; một người giữ cột CONFIRMED/PROPOSAL.
- **Done-criteria:** mỗi UC-01..25 ánh xạ ≥1 UI; mỗi interface có trace `UC+BR+NFR` và nhãn nguồn; không interface nào bịa module cấm.

### 5.6. T1.6-NFR (Item 6) — NFR và Critical Quality Attributes

- **Mục tiêu:** mang NFR-01..10 của Master §11 **nguyên văn** vào đồ án rồi vận hành hóa thành kịch bản kiểm chứng được; không bịa số liệu trình bày như xác nhận (cảnh báo §11: đây là mục tiêu khởi điểm cần kiểm chứng bằng test).
- **Đầu ra — catalogue dạng bảng** `ID | Yêu cầu (nguyên văn Master) | Cách đo/kịch bản vận hành | Trace UC/BR | Ý tưởng kiểm chứng`:

| ID | Yêu cầu | Vận hành hóa tại đồ án |
|---|---|---|
| NFR-01 | Editor phản hồi tương tác mượt | Ngưỡng đo cụ thể = PROPOSAL chốt khi đánh giá Item 10; kịch bản sửa shape/cursor không giật lag. Hook v1.2: bộ đếm cursor-stream bị drop/coalesce và **số DB query trên đường xử lý cursor = 0** |
| NFR-02 | Độ trễ realtime **< 500ms** trong mạng ổn định (số cứng duy nhất được phép trích dẫn như CONFIRMED) | Editor sửa → mọi Viewer/Editor online nhận update; dẫn chứng CD-08/SEQ-08, Item 10. Hook v1.2 (Master §11.2–11.3): metrics broadcast/end-to-end latency **p95 < 500ms — ngưỡng <500ms chỉ bind p95; p99 và mọi threshold khác là PROPOSAL/observation** + load test **100 WS client đồng thời** (trộn nhiều diagram, một diagram nhiều editor, cursor/drag, ≥1 reconnect), môi trường ghi rõ instance/mạng/số object — 100 là tải kiểm chứng, xem NFR-03 |
| NFR-03 | Hỗ trợ nhiều người sửa đồng thời | Master v1.2 **không hứa số người dùng** — cấm nhập “100 người” như cam kết sản phẩm. Mục tiêu số người dùng cụ thể (nếu đặt) là PROPOSAL riêng; load test 100 WS client chỉ là bằng chứng cho NFR-02 |
| NFR-04 | Bảo vệ dữ liệu khỏi truy cập trái phép | Mọi thao tác qua `PermissionChecker` server-side (BR-04/19); test: Viewer-write và non-Owner-share đều bị từ chối ở server, không chỉ ẩn UI |
| NFR-05 | Bảo toàn version lịch sử | Test restore-không-ghi-đè (BR-11/18): restore V2 giữa V1..V4 sinh V5, V3/V4 còn nguyên |
| NFR-06 | Phục hồi sau gián đoạn mạng tạm thời | UC-11/CD-11 reconnect + resync không mất update đã xác nhận. Hook v1.2: fault test `JOIN{lastSeq}` đếm REPLAY vs RESYNC_FULL_STATE, gap→`REQUEST_REPLAY`, mất dữ liệu crash-trước-flush bị chặn trong cửa sổ hữu hạn (temp snapshot DB chỉ thu hẹp), grace rejoin/final-flush idempotent (sweeper chạy lại không tạo version trùng nhờ `finalFlushSessionId` UNIQUE) |
| NFR-07 | Hỗ trợ trình duyệt web hiện đại | Ma trận browser cụ thể là PROPOSAL chốt ở Phase C |
| NFR-08 | Thêm loại biểu đồ mới được | Kịch bản đăng ký type mới qua Registry mà không sửa Editor core; bằng chứng tại DCD-01/spec `DiagramTypeRegistry` |
| NFR-09 | Lưu trữ cấu trúc, sửa được | Content JSON (§5.2) round-trip load/edit/save; là nền của Content Schema (§8.5) |
| NFR-10 | Nhất quán khi sửa đồng thời | Cơ chế chốt ở tầng khái niệm: khóa theo Diagram + `serverSeq` + broadcast-trong-khóa (thứ tự gửi = thứ tự gán seq), Yjs merge/rebase theo field phía client; guards CD-08/STD-03. Hook: test đồng thời không gap-seq chưa phục hồi/không mất transaction đã chấp nhận; lock-wait và số lần `@Version` retry trong metrics §11.2 |
Mọi số ngoài NFR-02 (kể cả p99) gắn nhãn PROPOSAL tới khi đo ở Item 10; riêng thiết kế load/fault test (100 WS client, fault case trên) là kế hoạch kiểm chứng đã được Master v1.2 xác nhận. v1 là **single-instance** — cấm scale-out đa instance trước đủ broker relay + `serverSeq` dùng chung/được thuê + ownership + membership dùng chung (Master §12.6). Mục 5.6 này là kế hoạch kiểm chứng NFR-02 duy nhất ở Phase A/B — các mục Phase B/C viện dẫn nó, không tự đặt ngưỡng mới.

- **Critical Quality Attributes xếp hạng, mỗi cái kèm kịch bản stimulus→response:** **Q1** Real-time Performance (NFR-01/02/03) · **Q2** Security/Authorization Correctness (NFR-04, BR-08/09/19) · **Q3** Consistency & Data Integrity (NFR-05/09/10, BR-11/17/18) · **Q4** Availability/Recoverability (NFR-06) · **Q5** Extensibility (NFR-08) · **Q6** Usability/Portability (NFR-01/07). Modifiability của cấu trúc modular monolith (§12) ghi nhận là architectural driver cho Item 9.
- **Phân công:** 1 người soạn catalogue, cả nhóm chấm ranking Q1..Q6 tại plenary.
- **Done-criteria:** NFR-01..10 đủ 10/10 nguyên văn; mọi số vượt quá NFR-02 đều gắn nhãn PROPOSAL; Q1..Q6 có kịch bản cụ thể trỏ tới UC/CD.

### 5.7. T1.7-TRACE — Exit gate của Phase A


Ma trận `UC-01..25 × Module | Actor thấp nhất | BR | BP | UI/SW/COM | NFR | Entity bị chạm (chỉ 6 entity lõi)`. Checklist qua cổng: mọi BR-01..37 phủ ≥1 UC (BR-20..37 phủ qua bước hệ thống trong UC-09/10/11/13/14/17/25 hiện có — không đếm thêm bubble); mọi năng lực §2.1 được phủ hoặc gắn nhãn PROPOSAL/DECISION có chủ; tìm kiếm từ cấm cho kết quả rỗng; không chỗ nào đồng nhất AutoSave với Snapshot, kèm câu chuẩn: “dirty flush và temp snapshot không tạo version; FINAL_FLUSH tạo tối đa 1 version khi grace hết và nội dung đổi”; mọi restore đều “tạo version mới”; mỗi UC đúng một actor thấp nhất; DEC-01..10 (bản DEC-06/07 đã đồng bộ v1.2) phản ánh đồng nhất. **Biên bản qua GATE-A là điều kiện tiên quyết để bắt đầu Mục 6** — không vẽ class khi UC chưa ổn định.

---

## 6. Phase B tĩnh — Static Analysis (Item 7.a)

Thứ tự thực thi của Mục 6 là **tuần tự có cổng phụ thuộc cứng**, không forward-reference tên class: D2a-03 → D2a-01 → D2a-02 → D2a-04 → D2a-05 → GATE-B1. Làm song song chỉ được áp dụng trên artefact đã đóng băng. (Đây là sửa chữa trực tiếp cho lỗi lệch danh mục `AccessController`/`AccessService` giữa các phân tích rời rạc: kế hoạch này chốt **một danh mục chuẩn duy nhất** tại D2a-05, mọi CD/STD/design chỉ được dùng tên trong danh mục đó.)

### 6.1. D2a-03 — Entity Class Diagram (7.a.2) và D2a-01 — Context Diagram (7.a.1)

- **D2a-03 (làm trước, độc lập, đóng băng tên entity):** đúng 6 box `<<entity>>`, `Diagram` đặt trung tâm; hiển thị thuộc tính theo DEC-10 (không FK trong box khái niệm, trừ ngoại lệ hiển thị `ownerId`/`currentVersionId` nghiêng-đứt nét kèm footnote); 8 association với multiplicities và nhãn đúng §6 (kể cả ràng buộc `{exactly one owner}` tại đầu Diagram của `owns`, BR-01); ghi chú “Owner không có dòng `DiagramAccess`” (§5.6), “AutoSave ≠ Snapshot (BR-17)”, “restore tạo version mới (BR-18)”. `diagramType` là giá trị thuộc tính/enum-registry-key, **không** là entity thứ 7. Footnote ánh xạ FK đầy đủ (để dành cho ERD-01): `Diagram.ownerId→User`, `Diagram.currentVersionId→DiagramVersion`, `DiagramVersion.diagramId/createdBy→Diagram/User`, `DiagramSession.diagramId→Diagram`, `SessionParticipant.sessionId/userId`, `DiagramAccess.diagramId/userId`.
- **Footnote đồng bộ cột Master v1.2 (chỉ footnote/inventory/ERD-01 — không thêm box, không đổi định nghĩa entity/cardinality; column set đồng nhất với §3.1/CD-12/ERD-01):** `Diagram{serverSeq, lastFlushedSeq, flushedAt, objectVersion (@Version)}` · `DiagramSession{lastActiveAt, tempSnapshot, lastSnapshotAt, lastSnapshotSeq, flushedSeq, flushedAt, activeDiagramId (generated, UNIQUE khi ACTIVE), finalFlushSessionId (UNIQUE cho FINAL_FLUSH)}` · `DiagramVersion{sessionId, serverSeq, source ∈ {MANUAL, FINAL_FLUSH, RESTORE}}`. `Diagram.content` là giá trị **đã flushed** (trễ hơn live document trên RAM tối đa một cửa sổ flush). **Migration note bắt buộc:** dedupe mọi `diagramId` có >1 session ACTIVE (giữ một dòng chuẩn theo tiêu chí ghi trong migration) **trước** khi thêm `activeDiagramId` generated + UNIQUE — cấm thêm unique trước dedupe; tuyên bố `ddl-auto` độc lập. Live document/ring-buffer/scheduler là trạng thái runtime Phase C, **không** phải entity, không xuất hiện trong footnote FK Phase B.
- **D2a-01 (làm sau khi có ngữ liệu từ D2a-03 + T1.3):** actor `User` với chuyên biệt hóa `Viewer/Editor/Owner` nối tới box bao “DICS”, bên trong chỉ phân rã ở mức context thành 5 subsystem (§13.1/2.1) kèm flow dữ liệu có nhãn theo từng subsystem (Editing=create/edit nội dung; Storage=save/load/search/delete; Sharing=grant/revoke `DiagramAccess`; Collaboration=join/leave session/presence/cursor/sync; Version=snapshot/history/compare/restore). External system chỉ vẽ nét đứt khi có luận chứng và dùng tên PIM: “Web Browser Client”, “Persistence Store”, “Collaboration Sidecar”, “File/Object Storage (nếu có)” — **cấm** ghi tên sản phẩm (MySQL/Socket.IO) trên biểu đồ PIM này (xem quy tắc PIM tại Mục 8.6). Collaboration Sidecar ở PIM chỉ là external giữ live document và trao đổi với Spring qua authz/flush callback (Spring giữ authz/REST/DB/flush); chi tiết transport/sản phẩm sidecar là PSM tại Phase C (§8.2/ADR-02), không ghi ở Phase B. Không nội dung lớp học ở bất kỳ đâu.
- **Done-criteria:** đếm entity = 6/6; cardinalities đối chiếu từng dòng §6; không thuật ngữ bị cấm.

### 6.2. D2a-02 — External & Boundary Class Diagram (7.a.1)

Partition hai vùng: **`<<external>>`** gồm actor `User` (cùng Viewer/Editor/Owner dưới dạng actor generalization — không phải boundary class), Web Browser Client, Persistence Store, Real-time Transport Channel, File/Object Storage (khi snapshot cần); và **`<<boundary>>`** gồm 13 boundary class, mỗi class gắn UC nó phục vụ:

`LoginSessionPage[UC-01*]` · `DiagramListWorkspacePage[UC-02/03]` · `DiagramEditorPage[UC-04/05/06/12/14]` · `DiagramTypeSelectorUI[UC-04]` · `ShareAccessSettingsUI[UC-18]` · `GrantAccessDialog[UC-18/19]` · `CollaborationSessionUI[UC-09/10/22]` · `PresencePanelUI[UC-08]` · `ParticipantCursorLayer[UC-07/08]` · `AutoSaveStatusIndicator[UC-14]` · `VersionHistoryUI[UC-23]` · `VersionCompareUI[UC-24]` · `RestoreVersionDialog[UC-25]`.

Phụ bảng ánh xạ bắt buộc (chặn lệch tên UI): UI-01→`LoginSessionPage`; UI-02→`DiagramListWorkspacePage`; UI-03→`DiagramTypeSelectorUI`; UI-04→`DiagramEditorPage`+`ParticipantCursorLayer`; UI-05→`CollaborationSessionUI`+`PresencePanelUI`; UI-06→`ShareAccessSettingsUI`+`GrantAccessDialog`; UI-07→`VersionHistoryUI`+`VersionCompareUI`+`RestoreVersionDialog`; UI-08→`DiagramEditorPage` (import/export action trên editor). Association: actor→boundary (“uses”), boundary→control (“invokes”, chiều điều hướng boundary→control). Boundary chỉ chứa thao tác hiển thị/nhập liệu, **không** logic nghiệp vụ.


**Ghi chú vận hành bắt buộc cho `ParticipantCursorLayer`:** lớp cursor từ xa render bằng DOM transform + requestAnimationFrame **bên ngoài React state/SVG** (overlay, latest-wins) để sửa shape không giật lag (NFR-01, BR-36); cursor là nội dung ephemeral — handler phía server tra cứu DB = 0 lần, không qua `serverSeq`/flush/replay/op-log; trong lúc kéo chỉ stream ephemeral, **commit transaction (`serverSeq`) chỉ khi thả chuột**. Phân biệt ghi DB: DB write chỉ xảy ra ở session-events (join/leave/reconnect → `SessionParticipant` audit), **không** xảy ra trong cursor handler. `AutoSaveStatusIndicator` phản ánh trạng thái server-side flush qua `AutoSaveService` (Clean/Dirty/Flushing/Failed — xem STD-04 Phase B), không phản ánh ghi toàn bộ content từ client.

### 6.3. D2a-04 — Control Classes Hierarchy Tree (7.a.3)

Cây bắt đầu gốc `DICS Control Layer`, 5 cây con theo module + 2 nút cắt ngang. Mọi nút là `<<control>>`; nút trong = coordinator/facade, nút lá = service/controller cụ thể. Giai đoạn phân tích chỉ ghi **tên + trách nhiệm một dòng** (operation chi tiết thuộc D2a-05):


- **[M1 Editing]** `DiagramEditorController` (create/open/edit/save ở tầng điều khiển) · `CanvasController` (thao tác object/connect/style/undo-redo; op gửi đi là field-set, MOVE chỉ `x,y`) · `DiagramTypeRegistry` (`typeId→shapes/connectors/rules`, extensibility NFR-08) · `DiagramObjectController` (sửa thuộc tính shape/connector theo từng field)
- **[M2 Storage]** `DiagramStorageService` (save/load/update/search/delete; **không** còn là nơi AutoSave ghi — ghi dirty/temp/final do `AutoSaveService` của M5 delegate cho server-side flush single-writer, tên thiết kế Phase C xem §8.2) · `PersistenceGateway` (tên PIM của tầng truy cập Persistence Store/file storage)
- **[M3 Sharing/Access]** `AccessService` (share/invite/grant/change/revoke, tạo + redeem link DEC-04; khi revoke/downgrade phải evict membership cache và force-disconnect participant bị ảnh hưởng) · `PermissionChecker` (phân giải effective role Owner/Editor/Viewer/User tích lũy, dùng bởi **mọi** module, BR-19; với realtime, quyền kiểm **một lần tại subscribe** rồi nạp RAM membership cache, không tra DB từng op) · `DiagramAccessController`
- **[M4 Collaboration]** `CollaborationService` (tái dùng đúng một session ACTIVE theo DEC-06 v1.2 kể cả grace 2 phút) · `SessionParticipantService` (lịch sử `joinedAt/leftAt/connectionStatus`) · `SynchronizationService` (PIM: *concurrent-state synchronization* — authz callback → per-diagram lock → apply field-set → cấp `serverSeq` → ring-buffer → broadcast trước khi nhả lock; `PresenceService` không nằm trên đường op bền vững) · `PresenceService` (presence/cursor/drag ephemeral; membership RAM cache là authz truth phía server)
- **[M5 Version]** `VersionService` (snapshot thủ công + policy DEC-07 + final flush khi grace hết do hệ thống kích hoạt, history, compare, restore-tạo-version-mới qua live document) · `AutoSaveService` (tên canonical Phase B giữ nguyên; **delegate toàn bộ việc ghi xuống server-side flush single-writer**, chính nó không ghi trực tiếp `Diagram.content`/`tempSnapshot`, không tạo version, BR-17; tên runtime Phase C chỉ xuất hiện tại §8.2)
- **[Cắt ngang]** `AuthenticationController` (tài khoản/session cơ bản, UC-01\*) · `DiagramControllerFacade` (điểm vào duy nhất từ boundary; **luôn gọi `PermissionChecker` trước** khi chuyển tới control con)

Đánh dấu sao các control phụ thuộc trạng thái để bàn giao sang 7.b.2: `CollaborationService`, `SessionParticipantService`, `SynchronizationService`, `AutoSaveService`, `VersionService`.

**Danh mục chuẩn duy nhất (canonical catalogue):** các tên trong cây trên là tên chính thức của Phase B. Mọi tên kiểu `AccessController`, `CollaborationController`, `SynchronizationController`, `VersionController`, `AutoSaveController` là **tên bị bãi bỏ**, ánh xạ thành `AccessService`, `CollaborationService`, `SynchronizationService`, `VersionService`, `AutoSaveService`. **Quy tắc ánh xạ AutoSave (v1.2):** `AutoSaveService` (canonical Phase B) → delegate một chiều → server-side flush single-writer; không tồn tại hai writer cùng ghi `Diagram.content`/`tempSnapshot`. **Không có ngoại lệ GATE-B1 cho runtime class ở Phase B:** các runtime object của Master §13.4 chỉ được giới thiệu tại Phase C (§8.2 bảng chuyển đổi + DCD-01) và không xuất hiện trong cây/inventory này; mọi tên lạ ngoài catalogue vẫn bị từ chối tại GATE-B1.

### 6.4. D2a-05 — Static Analysis Class Inventory (bản hợp nhất duy nhất) + cổng GATE-B1

Bảng danh mục cột: `# | Class | Kind | Module | UC phục vụ | Trách nhiệm | Key attributes | Key operations (mức phân tích, chưa signature)`. Các hàng entity lấy đủ thuộc tính §5 (gồm cả FK trong cột attributes tại đây, dù trên biểu đồ khái niệm tuân DEC-10) và chỉ liệt kê operation bất biến miền; hàng boundary chỉ có operation hiển thị/nhập; hàng control gồm operations ứng viên, ví dụ:


- `AccessService{shareDiagram(), inviteUser(), grantAccess(), changePermission(), revokeAccess(), redeemShareLink(), resolveEffectiveRole(user,diagram), evictMembership(user,diagram), forceDisconnectParticipant() /*DEC-09 + v1.2 cache evict*/}`
- `PermissionChecker{canEdit(), canShare(), canRestore(), assertAuthorized(), isOwner/isEditor/isViewer, checkMembershipAtSubscribe() /*nạp RAM cache một lần, BR-33*/}`
- `VersionService{createSnapshot(), createPolicySnapshot() /*DEC-07, source=MANUAL*/, createFinalFlushVersionIfChanged() /*grace hết, tối đa 1, source=FINAL_FLUSH, changed=serverSeq khác mốc đầu phiên*/, listHistory(), getVersionDetail(), compare(v1,v2), restoreAsNewVersion(v) /*BR-18, qua live document lock/flush*/}`
- `AutoSaveService{delegateToServerSideFlush() /*canonical Phase B; ghi thật bởi single-writer phía server, tên Phase C tại §8.2*/}` — **không** còn `autoSave(content)` ghi trực tiếp
- `CollaborationService{getOrCreateActiveSession() /*DEC-06 v1.2: ACTIVE gồm grace*/, joinSession(), leaveSession() /*leave cuối -> bắt đầu grace, không Ended*/, onGraceExpired()}`
- `SynchronizationService{authorizeOnceAtSubscribe(), applyFieldSetUnderLock(), assignServerSeq() /*1/tx được chấp nhận*/, appendToRingBuffer(), broadcastInLock() /*trước khi nhả lock*/, handleJoinHandshake(lastSeq) /*REPLAY | RESYNC_FULL_STATE*/, handleGap() /*REQUEST_REPLAY*/, resolveConflict() /*merge theo field + rebase*/}`
- `PresenceService{updatePresence(), updateCursor(), streamDragGhost() /*ephemeral coalesce, commit chỉ khi drop; 0 DB query*/}`
- `DiagramTypeRegistry{getType(id), listTypes(), validateAgainstRules()}`
- `DiagramStorageService{save(), load() /*cold-load: content + overlay tempSnapshot iff lastSnapshotSeq>lastFlushedSeq + seed serverSeq*/, searchOwnedAndGranted() /*DEC-05*/, deleteDiagram() /*Owner qua PermissionChecker*/}`

**Footnote cột v1.2 cho inventory (đồng nhất §3.1/§6.1/ERD-01):** entity rows bổ sung `Diagram{serverSeq,lastFlushedSeq,flushedAt,objectVersion}`, `DiagramSession{lastActiveAt,tempSnapshot,lastSnapshotAt,lastSnapshotSeq,flushedSeq,flushedAt,activeDiagramId,finalFlushSessionId}`, `DiagramVersion{sessionId,serverSeq,source}` — kèm migration note dedupe-ACTIVE-trước-UNIQUE. Không có hàng runtime trong inventory Phase B; op-log/per-object persistence không nằm ở đây (chỉ qua đề xuất thực thể thứ bảy §14.20 tại Phase C).

Kèm ma trận truy vết “mỗi UC-01..25 → ≥1 boundary + ≥1 control + ≥1 entity; mỗi BR-01..19 → ≥1 thuộc tính/association hoặc control operation; **0 orphan**”. **GATE-B1:** trước khi vẽ bất kỳ CD nào, chạy kiểm tra tên: mọi lifeline/message trong bản nháp CD phải thuộc danh mục này; tên lạ duy nhất bị từ chối. D2a-06 checklist (Mục 10) ký duyệt tại cổng này.

---

## 7. Phase B động — Dynamic Analysis (Item 7.b)

Bước 1: vẽ CD-01..21 ở bản **v1** chỉ từ UC Descriptions + inventory đóng băng. Bước 2: vẽ STD-01..05. Bước 3: **cập nhật ngược** mọi CD liên quan thành **v2** kèm change-list theo từng CD (guard trạng thái, thông điệp bị cấm khi ở state không hợp lệ, transition bị kích hoạt). CD v2 là đầu vào *duy nhất* được phép cho Item 8. Cấm vòng lặp ngược (vẽ STD trước khi có CD nháp) và cấm forward-reference tên class.

Quy tắc vẽ mọi CD: actor ở role thấp nhất (theo bảng UC tại 5.3); chỉ dùng class trong D2a-05; arrow chính là message có nhãn nhất quán với operation trong inventory; mọi alt-flow mang BR/NFR liên quan; cuối mỗi CD ghi “State impact: STD-xx transition …” (hoặc “không đổi trạng thái” tường minh). Thực thi tuần tự: CD-01..06 (Editing/Sharing) → CD-07..11 + CD-21 (Collaboration) → CD-12..15 (Version) → CD-16..20 (Delete/Import/Export/Admin/Account) → coverage matrix.

### 7.1. Danh sách Communication Diagrams bắt buộc (7.b.1)

Mỗi mục ghi: UC nguồn · actor · chuỗi participant chính (boundary→control→entity) · thông điệp cốt lõi · alt-flow phải có · SEQ đi kèm · STD liên quan. (Tên control dưới đây là canonical catalogue tại 6.3.)

| CD | UC · Actor thấp nhất | Chuỗi chính (rút gọn) | Thông điệp cốt lõi | Alt-flow/phải có | State liên quan |
|---|---|---|---|---|---|
| CD-01 Create Diagram | UC-04 · User | `DiagramTypeSelectorUI→DiagramEditorController→PermissionChecker→DiagramStorageService→Diagram→PersistenceGateway` | chọn type từ `DiagramTypeRegistry`, tạo Diagram với `ownerId`=người tạo (BR-01) | type không hợp lệ bị registry từ chối | — |
| CD-02 List & Search | UC-02/03 · User | `DiagramListWorkspacePage→DiagramStorageService→Diagram` | trả danh sách/search trong phạm vi owned+granted kèm badge role (§4.5) | **không** có kết quả public (DEC-05) | — |

| CD-03 Open & View | UC-05/06 · User (UC-06 read-only cho Viewer) | `DiagramEditorPage→DiagramControllerFacade→PermissionChecker→DiagramAccess/Diagram.ownerId` | kiểm quyền mở BR-04/19 → cold-load `Diagram.content`, **overlay `DiagramSession.tempSnapshot` iff `DiagramSession.lastSnapshotSeq > Diagram.lastFlushedSeq`**, seed `serverSeq` từ `Diagram.serverSeq`; Viewer read-only nhưng vẫn bị chặn sửa phía server. Open/view chưa join (UC-05/06) **không** tạo live document — live document chỉ tạo tại join kích hoạt session (UC-09/CD-07, hoặc tạo session individual ở UC-04/12); chưa join thì chỉ đọc flushed content + overlay | không quyền → từ chối server-side | STD-03 (seed seq) |

| CD-04 Edit Content | UC-12 · Editor | `DiagramEditorPage→CanvasController/DiagramObjectController→PermissionChecker→SynchronizationService` | op thu nhỏ thành **field-set** trước khi gửi (MOVE chỉ `x,y`; CREATE nguyên object; text/style chỉ field đổi) sau `canEdit()`; áp qua đường lock/seq của CD-08 khi session ACTIVE; undo = inverse transaction client-owned với `serverSeq` mới; ghi bền qua server-side flush single-writer (không ghi toàn bộ từ client) | Viewer tới được op này → từ chối (BR-08/09); op xung đột → STD-03 (merge theo field, rebase drag-origin, huỷ drag khi object bị xoá từ xa) | STD-03, STD-04 |
| CD-05 Share & Grant (+Redeem Link) | UC-18 · Owner | `ShareAccessSettingsUI/GrantAccessDialog→AccessService→PermissionChecker→DiagramAccess→User` | `grantAccess(permission)`, đổi quyền; tạo link(token, defaultPermission) (DEC-04) và nhánh redeem-link của User đã đăng nhập tạo `DiagramAccess` | non-Owner gọi → từ chối; link hết hạn/thu hồi/ẩn danh → từ chối | STD-02 (khi có participant bị ảnh hưởng) |

| CD-06 Change/Revoke | UC-19 · Owner | `GrantAccessDialog→AccessService→PermissionChecker→DiagramAccess` (+`CollaborationService` nếu participant đang online bị hạ quyền) | `changePermission/revokeAccess` → **evict membership của user bị ảnh hưởng khỏi RAM cache + force-disconnect participant** (kênh durable đóng; cursor ephemeral của participant đó cũng bị gỡ) | đúng DEC-09: buộc rời session, giữ lịch sử `SessionParticipant`; revoke không xoá lịch sử | STD-02 forced-disconnect |

| CD-07 Join Session | UC-09 (+UC-08) · Viewer | `CollaborationSessionUI→CollaborationService→PermissionChecker→DiagramSession→SessionParticipant→SessionParticipantService→SynchronizationService` | tái dùng session ACTIVE duy nhất **kể cả grace 2 phút** (DEC-06 v1.2), tạo `SessionParticipant(joinedAt, role=snapshot DEC-09, connectionStatus)`; tại đây tạo/tái dùng live document; handshake `JOIN{clientId,lastSeq}`: kiểm membership một lần → RAM cache, rồi `REPLAY{lastSeq+1..}` từ ring-buffer **hoặc** `RESYNC_FULL_STATE`; chưa gửi op mới trước khi handshake xong | không quyền với diagram riêng → từ chối (BR-04); race tạo session ACTIVE thứ hai → duplicate-key, xử lý bằng tái dùng session hiện có | STD-01, STD-02, STD-03 |

| CD-08 Realtime Collaborative Editing | UC-13 · Editor | `DiagramEditorPage→CanvasController→SynchronizationService→(authz callback/cache)PermissionChecker→(broadcast)` | chuỗi canonical v1.2 dùng nguyên văn: **authz (callback/cache) → per-diagram lock → apply `Y.Doc` → assign `serverSeq` → ring-buffer → broadcast BEFORE lock release**; `serverSeq` 1/tx được chấp nhận, persist `Diagram.serverSeq`; `afterCommit` chỉ cho thông báo flush DB; diagram khác song song (BR-16/21/22) | bị từ chối quyền → không cấp seq, không broadcast, không đốt số; xung đột → Yjs merge theo field + tổng thứ tự bằng `serverSeq` (NFR-10/STD-03); receiver gap → `REQUEST_REPLAY` | STD-03 |

| CD-09 Presence & Cursor | UC-08/07 · Viewer | `PresencePanelUI/ParticipantCursorLayer↔PresenceService` (kênh ephemeral Awareness client↔sidecar) | publish/nhận presence + cursor qua kênh **ephemeral**: handler phía server tra DB = 0 lần (DB write chỉ ở session-events join/leave/reconnect → `SessionParticipant`, xem CD-07/CD-10), không `serverSeq`/flush/replay; drag stream ephemeral đã coalesce (30–60/s), commit transaction bền duy nhất khi thả chuột; **online-list lấy từ Awareness (nguồn duy nhất)**, RAM membership cache chỉ là authz truth | participant rời → cursor/presence bị gỡ nhưng lịch sử giữ; rớt gói ephemeral chấp nhận (latest-wins), không bù bằng replay | STD-02 |

| CD-10 Leave Session | UC-10 · Viewer | `CollaborationSessionUI→CollaborationService→SessionParticipantService→SessionParticipant` | ghi `leftAt`, cập nhật `connectionStatus`, cập nhật `DiagramSession.lastActiveAt`; **không** đụng `DiagramAccess` (BR-15); participant cuối rời **chỉ bắt đầu grace 2 phút** — session vẫn `Active`, live document còn trên RAM, không flush-to-version lúc này | leave hai lần → idempotent/no-op; rejoin trong grace → huỷ đóng phiên, dùng lại session + live document | STD-01, STD-02 |

| CD-11 Reconnect & Resync | UC-11 · Viewer | `CollaborationSessionUI→SynchronizationService→SessionParticipantService→Diagram` | reconnect gửi `JOIN{clientId,lastSeq}` → `REPLAY` tăng dần nếu `lastSeq` còn trong ring-buffer bound (sizing PROPOSAL chốt tại ADR-01/08: vd 1000 op hoặc 10 phút) và live document chưa evict, ngược lại `RESYNC_FULL_STATE`; ordered-buffer/dedupe theo `serverSeq`, gap → `REQUEST_REPLAY`; transaction local xếp hàng chỉ gửi **sau** handshake; đánh dấu reconnected (NFR-06) | grace đã hết/session đã `Ended` → join lại theo DEC-06 (session mới + cold-load overlay); không mất update đã được cấp `serverSeq` | STD-01, STD-02, STD-03 |

| CD-12 AutoSave & Snapshot | UC-14/17 · Editor | nhánh ghi bền: `AutoSaveStatusIndicator→AutoSaveService→(server-side flush single-writer)→DiagramStorageService→Diagram/DiagramSession.tempSnapshot`; nhánh version: `VersionService→DiagramVersion` (thủ công/policy DEC-07 + FINAL_FLUSH) | **ba đường tách bạch, một writer duy nhất phía server** (đường restore `source=RESTORE` thuộc CD-15, CD-12 loại trừ tường minh): (A) dirty flush debounce 250–1000ms ghi `Diagram.content` với `@Version`+bounded retry — không version (BR-17); (B) temp snapshot 5s ghi cột DB `DiagramSession.tempSnapshot` — **không** là `DiagramVersion`, không hiện trong history, không chạm `currentVersionId`; (C) final flush khi grace hết → tối đa 1 `DiagramVersion(source=FINAL_FLUSH, sessionId, serverSeq, createdBy=last editor/session creator)` nếu đổi (changed = `serverSeq` khác mốc đầu phiên) và `finalFlushSessionId` UNIQUE chưa có, nếu không đổi/chưa có thì bỏ qua idempotent; (D) snapshot thủ công/policy `source=MANUAL` như cũ. Checkpoint toàn bộ ngoài realtime xem CD-17 | flush thất bại → STD-04 `Failed` + retry có giới hạn, hết retry giữ dirty; Editor snapshot khi policy tắt → từ chối (DEC-03) | STD-04, STD-05 |
| CD-13 Version History | UC-23 · Editor | `VersionHistoryUI→VersionService→DiagramVersion` | liệt kê (`versionNumber/createdBy/createdAt/description`) + xem detail snapshot | Viewer truy cập UI này → server từ chối (DEC-02) | STD-05 (Idle→Viewing) |
| CD-14 Compare Versions | UC-24 · Editor | `VersionCompareUI→VersionService→DiagramVersion×2` | `compare(v1,v2)` theo Diagram Content Schema (§8.5) | hai version khác schema version → diff theo rule tương ứng | STD-05 |

| CD-15 Restore Version | UC-25 · Owner | `RestoreVersionDialog→VersionService→PermissionChecker→DiagramVersion→SynchronizationService→(server-side flush)→PresenceService` | đúng 6 bước §8.4: verify quyền → **tạo version mới** (`source=RESTORE`) từ snapshot → áp nội dung như transaction có kiểm soát vào live document dưới per-diagram lock (cấp `serverSeq`, broadcast in-lock cho participant ACTIVE) → flush ghi `Diagram.content/currentVersionId`; giữ nguyên toàn bộ lịch sử | Editor restore khi cờ tắt → từ chối (DEC-03); cấm ghi đè V cũ kiểm chứng bằng postcondition; cấm ghi trực tiếp `Diagram.content` ngoài luồng seq | STD-05, STD-03, STD-04 |

| CD-16 Delete Diagram | UC-20 · Owner | `DiagramListWorkspacePage→DiagramStorageService→PermissionChecker→Diagram(+Version/Session/Access liên quan)` | xác nhận Owner → **force final flush** (nếu session ACTIVE/grace còn live document dirty: flush lần cuối, không tạo thêm version ngoài quy tắc DEC-07(iv) nếu đã hết grace) → session `Ended` + evict live document/membership → xoá Diagram và xử lý tường minh bản ghi con theo quyết định cascade trong UC-20, không vẽ ngầm | non-Owner → từ chối; đang ACTIVE → xử lý/đóng session theo STD-01 như trên | STD-01 |

| CD-17 Import | UC-15 · Editor | `DiagramEditorPage→DiagramEditorController/CanvasController→DiagramTypeRegistry→Diagram` | nạp nội dung theo schema + validate theo type rules; ghi checkpoint toàn bộ ngoài realtime bắt buộc kèm `expectedVersion`+`expectedServerSeq` qua đường flush có khóa, lệch → **409** (BR-24), không ghi đè; file sai schema/rule → từ chối có thông báo | import khi đang ACTIVE phải qua cùng lock/seq, không có đường ghi thẳng `Diagram.content` | STD-04 (Dirty→Flushing) |
| CD-18 Export | UC-16 · Editor | `DiagramEditorPage→DiagramStorageService→Diagram` | xuất nội dung hiện tại (JSON; hình ảnh là PROPOSAL DEC-08) | Viewer export khi chưa được phép theo policy → theo DEC-08 mặc định bị chặn (Editor+) | — |
| CD-19 Settings & Session Admin | UC-21/22 · Owner | `ShareAccessSettingsUI/CollaborationSessionUI→AccessService/CollaborationService→Diagram/SessionParticipant` | đổi cờ policy DEC-03, quản lý session/participant access | non-Owner → từ chối | STD-01, STD-02 |
| CD-20 Account/Session | UC-01 · User | `LoginSessionPage→AuthenticationController→User` | login/logout với email+`passwordHash` (PROPOSAL DEC-08) | đăng nhập sai → từ chối; không OAuth/social trong phạm vi | — |

| CD-21 Follow Realtime (Viewer) | UC-07 · Viewer | `DiagramEditorPage(read-only)←SynchronizationService` (durable stream); cursor từ xa đi kênh ephemeral riêng qua `PresenceService`/Awareness, không nằm trên chuỗi durable này | nhận broadcast của CD-08 và áp chỉ-đọc theo thứ tự `serverSeq` với ordered-buffer/dedupe (gap → `REQUEST_REPLAY`); cursor/ghost nhận qua ephemeral (latest-wins) | Viewer không có uplink sửa; gửi op sửa → chặn phía server (BR-08/09/19) | STD-03 |



**Cập nhật SEQ đi kèm (SEQ-08/11/15, cùng CD tương ứng, không thay thế CD):** SEQ-08 (của CD-08) vẽ đúng chuỗi canonical authz→lock→apply→assign seq→ring-buffer→broadcast-trước-release-lock, nhánh reject không seq/broadcast, và nhánh phụ bất đồng bộ flush ngoài DB-tx; SEQ-11 (của CD-11) vẽ `JOIN{lastSeq}` → REPLAY (còn ring-buffer bound) hoặc RESYNC_FULL_STATE, gap giữa phiên → `REQUEST_REPLAY`, chỉ gửi op mới sau handshake; SEQ-15 (của CD-15) vẽ restore dưới cùng lock: tạo version `RESTORE` → áp transaction có seq → broadcast in-lock → flush ghi content/currentVersionId. Các SEQ khác giữ nguyên.

**Coverage gate GATE-B2:** ma trận `UC-01..25 → CD` phải kín 25/25 (UC-14 được phủ bởi nhánh A của CD-12; UC-08 bởi CD-07/CD-09; UC-07 bởi CD-21; UC-21/22 bởi CD-19). Thiếu một ô = chưa được sang Phase C.

### 7.2. State Diagrams cho state-dependent control objects (7.b.2)

Mọi enum dưới đây được định nghĩa **một lần** tại BRD glossary + inventory và dùng nguyên văn trong CD v2, class spec và code (khi làm sản phẩm). Không tự đặt thêm giá trị trạng thái ở deliverable khác.

| STD | Đối tượng điều khiển | States | Transitions chính (kèm guard/event) |
|---|---|---|---|

| STD-01 | `DiagramSession` qua `CollaborationService` | `Created`, `Active` (gồm substate `GraceWaiting`), `Ended` | Created→Active khi participant đầu tiên join hợp lệ (guard DEC-06: chưa có session ACTIVE khác của cùng Diagram) · Active→GraceWaiting khi participant cuối rời: session **vẫn ACTIVE** trong grace 2 phút từ `lastActiveAt`, live document giữ trên RAM · GraceWaiting→Active khi rejoin/activity trong grace (huỷ đóng phiên) · GraceWaiting→Ended **duy nhất** khi grace hết: final flush trước (tối đa 1 `FINAL_FLUSH` nếu đổi) rồi evict live document, ghi `endedAt` · Active→Ended khi Owner force-end qua UC-22 (force-flush trước) **hoặc** Diagram bị xóa (CD-16). Không có Active→Created hay Ended→Active. **Dòng cũ “Active→Ended khi participant cuối rời” bị bãi bỏ.** |

| STD-02 | `SessionParticipant` qua `SessionParticipantService` | `Joined`(connecting), `Connected`, `Disconnected`, `Left` | Joined→Connected khi handshake realtime (`JOIN{lastSeq}`) thành công · Connected→Disconnected khi mất kết nối · Disconnected→Connected khi reconnect trong cùng session còn ACTIVE (CD-11), kể cả khi session đang `GraceWaiting` (0 participant Connected vẫn ACTIVE) · Connected/Disconnected→Left khi leave chủ động (CD-10), khi Owner đóng session, **hoặc bị buộc rời do thu hồi/hạ quyền (CD-06, DEC-09)**. `Left` giữ `leftAt` + `role` snapshot; participant cuối chuyển `Left` **không** kết thúc session (xem STD-01 GraceWaiting); tham gia lại tạo bản ghi participant mới, không tái sử dụng bản ghi `Left`. DB write của STD-02 chỉ ở các transition này (session-events), không ở cursor handler (CD-09) |

| STD-03 | Synchronization qua `SynchronizationService` | `Synchronized`, `Syncing`, `Buffering`, `GapDetected`, `Replaying`, `Resyncing`, `ConflictResolving` | Synchronized→Syncing khi có field-set mới · Syncing→Synchronized khi broadcast in-lock hoàn tất và receiver áp theo `serverSeq` · Syncing→Buffering khi message lệch thứ tự (ordered-buffer, dedupe theo `serverSeq`) · Buffering→GapDetected khi thiếu seq liền trước → `REQUEST_REPLAY` → `Replaying` (áp replay còn trong ring-buffer bound theo thứ tự tăng) → Synchronized · Syncing→ConflictResolving khi hai Editor sửa cùng field đồng thời (Yjs merge per-field, rebase drag-origin; `serverSeq` chỉ cho tổng thứ tự) rồi về Synchronized · Synchronized→Resyncing khi JOIN không replay được (`RESYNC_FULL_STATE`) hoặc →Replaying khi replay được (CD-11). Ring-buffer bound (vd 1000 op hoặc 10 phút) là PROPOSAL sizing chốt tại ADR-01/08 — bound này định nghĩa ranh giới REPLAY vs RESYNC. Mọi op bền vững qua authz callback/cache (BR-19); kênh ephemeral không đi qua các state này |

| STD-04 | AutoSave qua `AutoSaveService` (giữ nguyên ID và title Phase B “State of AutoSave”; chủ thể trở thành FlushScheduler tại bảng chuyển đổi thiết kế §8.2, single writer, không đổi ID) | `Clean`, `Dirty`, `Flushing`, `SnapshotDue`, `FinalFlushing`, `Failed` | Clean→Dirty khi live document có field-set đã broadcast nhưng chưa flushed · Dirty→Flushing khi debounce 250–1000ms bắn: ghi `Diagram.content` với `@Version`+bounded retry → Clean kèm `lastFlushedSeq/flushedAt` (**không** tạo version) · **Clean→SnapshotDue và Dirty→SnapshotDue** khi timer 5s bắn (đánh dấu due; dirty flush ngoài realtime cũng đi qua SnapshotDue này được, để temp snapshot vẫn tới được khi đang Clean) → Flushing ghi `DiagramSession.tempSnapshot/lastSnapshotAt/lastSnapshotSeq` (cột DB, **không** tạo `DiagramVersion`) → Clean/Dirty tuỳ còn dirty · GraceWaiting→FinalFlushing khi grace hết: flush lần cuối, **duy nhất** transition này (kèm thủ công/policy/restore ở STD-05) được tạo tối đa 1 `DiagramVersion(source=FINAL_FLUSH)` nếu đổi → Clean→STD-01 Ended · Flushing→Failed khi lỗi/hết retry: giữ dirty, retry hoặc op mới → Dirty→Flushing. Ngoài `FinalFlushing`, không transition nào sinh `DiagramVersion`; dirty/temp tuyệt đối không đụng `DiagramVersion/currentVersionId` (BR-17) |

| STD-05 | Version/Restore qua `VersionService` | `Idle`, `CreatingSnapshot`, `ViewingHistory`, `Comparing`, `Restoring`, `RestoreCompleted` | Idle→CreatingSnapshot theo UC-17 manual (`source=MANUAL`), policy timer/milestone (`source=MANUAL`, createdBy theo DEC-07), hoặc final flush khi grace hết (`source=FINAL_FLUSH`, `createdBy`=last editor/session creator, tối đa 1/session nhờ `finalFlushSessionId` UNIQUE) → Idle khi `DiagramVersion` mới ghi + `currentVersionId` cập nhật (riêng FINAL_FLUSH chỉ cập nhật currentVersionId nếu version được tạo) · Idle→ViewingHistory (UC-23), →Comparing (UC-24) → Idle · Idle→Restoring (UC-25, guard DEC-03, `source=RESTORE`) → RestoreCompleted khi version mới đã tạo, content đã cập nhật qua flush, broadcast đã gửi → Idle. Cấm transition ghi đè version đã tồn tại; dirty flush/temp snapshot không đi qua STD-05 |

**Quy tắc cập nhật ngược bắt buộc:** sau khi vẽ STD-01..05, rà từng CD-01..21 và phát hành v2 với change-list (thêm guard state vào message nào, thêm/bớt message nào, đổi alt-flow nào). CD v1 được giữ làm bằng chứng vòng lặp L2 nhưng không dùng cho Item 8. Mọi giá trị enum (`DiagramSession.status`, `SessionParticipant.connectionStatus`, và các state nội bộ trên) trích dẫn nguyên văn từ bảng này.

---

## 8. Phase C — Design Modeling (Items 8–13)


### 8.1. Item 8 — Tích hợp Communication Diagrams thành kiến trúc sơ bộ (`T3-08-ARCH`)

**Phần PIM (Item 8):** hợp nhất CD-01..21 **v2** thành sơ đồ kiến trúc sơ bộ (component/package) và bảng “class nào xuất hiện ở đâu trong kiến trúc”, chỉ dùng tên trung lập: *Collaboration Sidecar*, *Concurrent-State Synchronization Service*, *LiveDocument Store*, *Persistence Store*. Boundary trở thành màn hình/component UI, entity trở thành domain model, `PermissionChecker` + `DiagramTypeRegistry` là hai thành phần cắt ngang ở phía Spring (ở PIM: phía giữ authz/REST/DB/flush). Topology v1 là **single-instance**; multi-instance bị cấm tới khi đủ cổng scale-out tại ADR-09 (§8.2).

**Phần PSM-note (chỉ sau ADR Item 9, không vẽ lên bản PIM đầu):** kiến trúc vật lý gồm **Spring Boot modular monolith** (giữ authz, REST, DB và flush) **co-deployed với Node.js Yjs sidecar** (giữ live document/`Y.Doc` trên RAM, áp/merge field-set và phát sóng). Hai thành phần giao tiếp qua callback authz/flush; client nối tới sidecar bằng WebSocket nhị phân cho Yjs sync + Awareness, và tới Spring bằng REST (CRUD) + STOMP (flush/status notifications only). Việc chọn thư viện sidecar cụ thể (Hocuspocus hay y-websocket) là `PROPOSAL` chốt ở ADR-07 tại kickoff implement (xem §8.2). Cấm mô hình “Spring Boot/JVM chạy Yjs” và cấm từ “Socket.IO” trong artefact (gọi một lần tại đây làm chuẩn sửa lỗi, không lặp lại trong biểu đồ). Đầu ra kèm danh sách xung đột tích hợp phát hiện được (nếu có) và cách giải quyết — đầu vào của bảng quyết định Item 9, không được bỏ qua.


### 8.2. Item 9 — Quyết định thiết kế (ADR) và chuyển đổi analysis→design

Mỗi quyết định ghi một dòng ADR: `ID | Quyết định | Các lựa chọn đã cân nhắc | Lý do chọn | Hệ quả lên biểu đồ (biểu đồ nào phải vẽ lại/vẽ mới) | Trạng thái CONFIRMED/PROPOSAL`. Các ADR bắt buộc tối thiểu:

| ADR | Nội dung phải chốt | Trạng thái |
|---|---|---|
| ADR-01 | Chiến lược đồng bộ: **hybrid đã chốt bởi Master v1.2 §9.1** — Yjs (CRDT) merge theo trường + `serverSeq` cấp thứ tự toàn phần bởi server dưới per-diagram lock. Kế hoạch này **ghi nhận** quyết định dưới dạng ADR, không mở lại lựa chọn “CRDT hay server-ordered”. Liệt kê lựa chọn đã cân nhắc (thuần CRDT không serverSeq; server-ordered không CRDT; hybrid) và lý do chọn hybrid (hội tụ theo trường + dedupe/gap/replay theo seq). Hệ quả: CD-08/STD-03 ở tầng design viết lại theo chuỗi canonical: **authz (callback/cache) → per-diagram lock → apply `Y.Doc` → assign `serverSeq` → ring-buffer → broadcast BEFORE lock release**; rejected transaction không seq/không broadcast. Gồm chốt ring-buffer retention bound (vd 1000 op hoặc 10 phút — PROPOSAL, owner ADR này) quyết định REPLAY vs RESYNC_FULL_STATE | `CONFIRMED` (Master v1.2 §9.1/§12.1); sizing PROPOSAL |
| ADR-02 | Kênh giao tiếp tách ba (canonical §5.5): (i) REST cho CRUD/sharing/version; (ii) WebSocket nhị phân client↔sidecar cho Yjs sync + Awareness (presence ephemeral, online-list single source); (iii) STOMP client↔Spring cho flush/status notifications ONLY. Tên sản phẩm chỉ xuất hiện trong PSM sau ADR này | `CONFIRMED` phân tách kênh (Master v1.2 §12.1) |
| ADR-03 | Lưu snapshot/export/import ở tầng lưu trữ chính hay object storage phụ thuộc kích thước snapshot — hệ quả lên VP4-DATA và `PersistenceGateway`. Lưu ý: `tempSnapshot` 5s là **cột DB** trên `DiagramSession`, không phải object storage, không phải `DiagramVersion`. Gồm chốt `createdBy` cho policy snapshot (`source=MANUAL`) khi timer không có user-context (fallback Owner — xem DEC-07) | `CONFIRMED` phần tempSnapshot; `PROPOSAL` object storage + createdBy-policy |
| ADR-04 | Cơ chế Registry cho diagram types: đăng ký cấu hình (shapes/connectors/rules/render) dạng dữ liệu hay plugin code — giữ tuyên bố “thêm type không redesign editor” (NFR-08) | Như hiện tại |
| ADR-05 | Khung frontend/canvas và backend framework (ứng viên React+TypeScript / React Flow hoặc Konva / Spring Boot trong §12 chỉ là PROPOSAL tới ADR này) | `PROPOSAL` tới khi chốt |
| ADR-06 | Chính sách session v1 (DEC-06: đúng một session ACTIVE/Diagram kể cả grace 2 phút khi 0 participant) và cờ policy snapshot/restore (DEC-03) thực thi ở tầng design ra sao, gồm sweeper hết grace chạy final flush và Owner force-end kèm force-flush | `CONFIRMED` cơ chế grace/final-flush; `PROPOSAL` lịch chạy sweeper |
| ADR-07 | Chọn thư viện sidecar cụ thể: **Hocuspocus hay y-websocket** — cân nhắc license, cơ chế authz-callback vào Spring, khả năng Awareness/presence, đường phát hành. Chốt tại kickoff implement Phase C, không chốt ngầm bằng tên sản phẩm trên PIM. Hệ quả: VP3-DEP và PSM spec sidecar được mang tên sản phẩm sau ADR này | `PROPOSAL` (chờ chốt) |
| ADR-08 | Single-writer persistence + schema vật lý: `FlushScheduler` là writer duy nhất ghi `Diagram.content`/`tempSnapshot` (`@Version objectVersion` + bounded retry); migration **Flyway**; `activeDiagramId` generated UNIQUE thi hành đúng-một-ACTIVE (kèm dedupe ACTIVE trùng lặp **trước** unique); `finalFlushSessionId` UNIQUE chống trùng `FINAL_FLUSH`; tuyên bố độc lập `ddl-auto` | `CONFIRMED` cơ chế (Master §12.3/§12.5); `PROPOSAL` chi tiết lịch migration |
| ADR-09 | Cổng scale-out: v1 **single-instance**. Multi-instance chỉ sau đủ 4 điều kiện — broker relay (Redis/RabbitMQ), shared/leased `serverSeq`, ownership theo diagram, membership cache dùng chung. Mọi deployment trước khi đủ 4 điều kiện vẽ topology một instance, gắn nhãn cổng này | `CONFIRMED` cổng (Master §12.6) |
| ADR-10 | Biểu diễn flush mặc định: whole-content đã serialize ghi bởi `FlushScheduler`. Op-log/per-object rows **không** thuộc mặc định v1.2; chỉ qua đề xuất thực thể thứ bảy §14.20 khi metrics §11.2 vượt ngưỡng đã ghi. Ghi ngưỡng quan sát (flush lag, chi phí flush theo kích thước diagram) làm căn cứ mở cổng §14.20 | `CONFIRMED` mặc định whole-content; op-log `PROPOSAL` bị cổng §14.20 chặn |

**Biểu đồ design phải sinh ra tại Item 9**

- `DCD-01` Design Class Diagram (§13.4): tách bạch 6 domain entity khỏi service/UI class; class ứng viên §13.4 gồm `DiagramEditor`, `Canvas`, `DiagramObject`, `Shape`, `Connector`, `DiagramTypeRegistry`, `CollaborationService`, `VersionService`, `AccessService`, `SynchronizationService` — 5 class đầu là **bổ sung được phép** theo §13.4/Item 12, justification riêng, không thay thế 6 entity lõi. Đồng thời DCD-01 đưa **runtime class** Master §13.4 vào tầng design/PSM: `LiveDocumentStore`, `LiveDocument`, `SequenceService`, `FlushScheduler`, `SnapshotScheduler`, `SessionGraceSweeper` — ghi chú bắt buộc “đối tượng trạng thái RAM/coordinator lúc chạy, **không phải entity**, không xuất hiện trong ERD-01 và không thuộc danh mục Phase B”. Đây là ngoại lệ tên duy nhất ngoài canonical catalogue §6.3, hiệu lực từ Phase C; trước Phase C các tên này không xuất hiện trên biểu đồ phân tích.
- `ERD-01` (đủ FK theo DEC-10 + constraint): đúng một Owner mỗi Diagram; `versionNumber` duy nhất trong phạm vi một Diagram; `DiagramVersion`/`DiagramSession`/`SessionParticipant`/`DiagramAccess` mỗi bản ghi thuộc đúng một cha — **cộng** cột/index/unique v1.2 (column set đồng nhất §3.1/DEC-07/CD-12): `Diagram(serverSeq, lastFlushedSeq, flushedAt, objectVersion @Version)`; `DiagramSession(lastActiveAt, tempSnapshot, lastSnapshotAt, lastSnapshotSeq, flushedSeq, flushedAt, activeDiagramId generated UNIQUE, finalFlushSessionId UNIQUE)`; `DiagramVersion(sessionId, serverSeq, source ∈ {MANUAL, FINAL_FLUSH, RESTORE})`; index `session(diagramId,status)`, `session(status,lastActiveAt)`, `participant(sessionId,userId)`, `participant(sessionId,leftAt)`, `participant(userId,joinedAt)`, `access(userId,diagramId)`. Migration Flyway có bước **dedupe trước**: tìm `diagramId` có >1 session ACTIVE, giữ đúng một dòng chuẩn (ghi tiêu chí chọn), kết thúc/gộp còn lại theo quy tắc trong migration, **rồi mới** thêm `activeDiagramId` generated + UNIQUE; ghi rõ `ddl-auto` không tự sinh/không sửa các cột generated/unique này.
- Bản design của CD/STD quan trọng đã đổi tên participant theo ADR (CD-08, CD-11, CD-12 và STD-01, STD-03, STD-04 là nhóm bắt buộc đổi nội dung theo Master v1.2).

Bảng chuyển đổi analysis→design liệt kê từng biểu đồ Phase B: giữ nguyên / đổi tên class / tách lớp / thay bằng biểu đồ design nào. Riêng `AutoSaveService` ghi chuyển đổi tường minh: canonical Phase B (STD-04 title “State of AutoSave”) → ở tầng design chủ thể thành `FlushScheduler` (single writer), `AutoSaveService` chỉ delegate — không tồn tại hai writer cùng ghi `Diagram.content`/`tempSnapshot`. Đây là nơi duy nhất đổi tên chủ thể STD-04.


### 8.3. Item 10 — Đánh giá thiết kế và thiết kế cải tiến

- **Ma trận đánh giá:** hàng = yếu tố thiết kế (service/component/biểu đồ), cột = Q1..Q6 + NFR-01..10 + BR then chốt (BR-08/09/17/18/19, BR-11 và BR-20..37), ô = Pass/Risk/Fail + bằng chứng (biểu đồ cụ thể hoặc kết quả đo §11.2 của Master).
- **Sáu kịch bản walkthrough bắt buộc (giữ nguyên số/khung gốc để §9/cổng cũ truy vết được):** (1) độ trễ realtime <500ms của NFR-02 — đo bằng metrics broadcast/end-to-end latency **p95 <500ms (ngưỡng chỉ bind p95; p99 là observation PROPOSAL)** và load test 100 WS client, không chỉ đọc SEQ-08 · (2) Viewer cố sửa bị server chặn BR-08/09/19 · (3) hai Editor sửa cùng vùng hội tụ, không mất update (NFR-10) — thêm ordered-buffer/dedupe theo `serverSeq`, rebase khi object đang bị kéo, hủy kéo khi object bị xóa từ xa (BR-26/29) · (4) restore không ghi đè lịch sử BR-11/18 · (5) reconnect không mất dữ liệu NFR-06 — phân biệt `REPLAY` vs `RESYNC_FULL_STATE` và đếm gap/replay (§11.2) theo handshake `JOIN{lastSeq}` · (6) thêm diagram type mới qua Registry không sửa Editor core (NFR-08).
- **Walkthrough bổ sung (7)(8) — bắt buộc từ v1.2, cùng deliverable `T3-10-EVAL`, không tăng Item:** (7) crash-trước-flush + grace: tiến trình chết trước dirty flush → mất dữ liệu giới hạn bởi cửa sổ flush (không khẳng định 0); temp snapshot DB chỉ thu hẹp cửa sổ; rejoin trong grace 2 phút dùng lại session/live document, grace hết → final flush tối đa một `FINAL_FLUSH` nếu đổi (`serverSeq` khác mốc đầu phiên), sweeper chạy lại không tạo trùng (idempotent nhờ `finalFlushSessionId` UNIQUE) · (8) gap/replay + ephemeral: thiếu seq → `REQUEST_REPLAY`; cursor/drag Awareness không chạm DB/seq/flush (đếm DB query cursor handler = 0, đếm drop/coalesce).
- **Bằng chứng đo kèm (cùng hồ sơ `T3-10-EVAL`):** catalogue metrics Master §11.2 (broadcast/flush lag p95, số gap, REPLAY-vs-RESYNC, lock wait, retry `@Version`, cursor drop, DB-query cursor), load test 100 WS client, fault test crash/grace/replay, mỗi kết quả ghi môi trường (số instance, mạng, số object/diagram). “100” là **quy mô load test theo kết nối WebSocket**, không phải cam kết số người dùng NFR-03 (xem R-09/R-18, §5.6).
- **Findings log + Improved Design (`T3-10-V2`):** mỗi finding có mức độ, biểu đồ ảnh hưởng, thay đổi đã áp; biểu đồ đổi phát hành lại nhãn v2 kèm bảng delta tiền/hậu, không viết lại lặng lẽ.

### 8.4. Item 11 — Kiến trúc theo tối thiểu 3 viewpoint (đã tiền cam kết)

| Viewpoint | Tên gói | Biểu đồ trong gói | Câu hỏi viewpoint trả lời |
|---|---|---|---|
| **VP1 — Logical** | `VP1-LOG` | `DCD-01` v2 + `T3-08-ARCH` v2 (component) | Hệ thống gồm những thành phần/lớp nào, quan hệ cấu trúc ra sao? |

| **VP2 — Process/Concurrency** | `VP2-PROC` | CD-08/CD-11/CD-15 v2 + SEQ-08/SEQ-11/SEQ-15 + STD-01..05 | Luồng realtime/presence/sync/reconnect/restore-broadcast diễn tiến và đồng thời ra sao? Phải trình bày tách bạch: chuỗi durable canonical dưới lock (**authz → apply `Y.Doc` → gán `serverSeq` → ring-buffer → broadcast trước release lock**; rejected tx không seq/không broadcast; `afterCommit` chỉ cho thông báo flush DB) ngõ một cho mỗi diagram, handshake `JOIN{lastSeq}` (`REPLAY`/`RESYNC_FULL_STATE` theo ring-buffer bound ADR-01, `REQUEST_REPLAY` khi gap), ba lớp flush phía server (dirty 250–1000ms / temp snapshot 5s / final flush sau grace), `SnapshotScheduler` chỉ đánh dấu tới hạn, `SessionGraceSweeper`, kênh ephemeral Awareness (cursor/drag: không DB/seq/flush/replay, coalesce 30–60/s, chỉ commit khi thả chuột) |
| **VP3 — Deployment/Physical** | `VP3-DEP` | Deployment diagram (PSM): browser ↔ sidecar (WebSocket nhị phân) và ↔ Spring (REST/STOMP); sidecar ↔ Spring qua callback (authz trước khi áp, flush sau khi nhận); Spring ↔ MySQL + Flyway; sidecar và Spring **co-deployed** trên cùng topology single-instance (broker relay Redis/RabbitMQ chỉ khi qua cổng ADR-09) | Phần mềm chạy ở đâu, qua mạng nào, thành phần nào phía client/server? |
| **VP4 — Data/Persistence** (nộp bắt buộc theo §13.7) | `VP4-DATA` | `ERD-01` v1.2 + ADR-03/ADR-08/ADR-10 về nơi lưu snapshot và single-writer flush | Dữ liệu/bản ghi lịch sử lưu và ràng buộc nhất quán bằng cấu trúc nào? Phải hiện đủ: cột `DiagramSession.tempSnapshot` (cột DB, không phải version), enum `DiagramVersion.source ∈ {MANUAL, FINAL_FLUSH, RESTORE}` kèm `sessionId`/`serverSeq`, cột generated `activeDiagramId` UNIQUE và `finalFlushSessionId` UNIQUE, index tại §8.2, ghi chú live document/ring-buffer/membership-cache là trạng thái RAM không có bảng riêng |

Mỗi biểu đồ final được gán **đúng một** viewpoint trong register Item 13 — cấm 3 viewpoint là 3 bản copy của class diagram.

### 8.5. Item 12 — Đặc tả lớp chi tiết + Diagram Content Schema


- **Template mỗi class:** tên · stereotype/kind · viewpoint · module · attributes (kiểu/khóa/giá trị mặc định nếu có) · operations (chữ ký mức design + pre/postconditions) · associations & multiplicities · trace `UC+BR+NFR` · nhãn PIM/PSM. Đặc tả bao phủ: 6 entity (đủ thuộc tính §5 cộng cột kỹ thuật v1.2 tại §8.2 — chỉ bổ sung cột, không đổi 6 entity/cardinality), toàn bộ control trong D2a-05 Phase B, 13 boundary, 5 design class bổ sung §13.4 (`DiagramEditor`, `Canvas`, `DiagramObject`, `Shape`, `Connector`) — mỗi class bổ sung kèm justification §14.20 — **và** nhóm runtime class §13.4 dưới đây, mỗi runtime class một spec riêng ghi “không phải entity, không có bảng trong ERD-01”. (Tên runtime chỉ xuất hiện từ mục này/§8.2 Phase C trở đi.)
- **Runtime class specs bắt buộc kèm theo:** `LiveDocumentStore` (tạo/tái dùng/evict live document theo `diagramId`; tạo tại join kích hoạt session UC-09/individual, evict chỉ khi clean + grace ended) · `LiveDocument` (renderer-state đã serialize + `serverSeq` hiện tại + ring-buffer; cold-load nạp `Diagram.content` rồi phủ `tempSnapshot` **iff `lastSnapshotSeq > lastFlushedSeq`**, seed `serverSeq` từ `Diagram.serverSeq`) · `SequenceService` (`acquireLock(diagramId)`, `assignSeq()` đúng 1 seq/transaction được chấp nhận, persist `Diagram.serverSeq`) · kênh phát trong lock (`appendRingBuffer`, `broadcastInLock` — broadcast trước release lock; rejected không seq/không broadcast) · `FlushScheduler` (`scheduleFlush` debounce dirty 250–1000ms ghi `Diagram.content` `@Version`+bounded retry, giữ dirty khi hết retry, `writeTempSnapshot` mỗi 5s vào `DiagramSession.tempSnapshot` kể cả từ Clean qua SnapshotDue, `runFinalFlush` sau grace) · `SnapshotScheduler` (chỉ đánh dấu tới hạn, không phải writer thứ hai) · `SessionGraceSweeper` (`runGraceSweep`: hết grace 2 phút từ `lastActiveAt` → final flush tối đa một `FINAL_FLUSH` nếu đổi theo DEC-07 → `Ended`+evict; rejoin/activity trong grace reset đồng hồ) · membership RAM cache (kiểm một lần lúc subscribe; **evict** khi hạ quyền/thu hồi/rời session/đóng session; cursor handler không query DB) · ghi rõ `createdBy` cho policy/`FINAL_FLUSH` theo DEC-07.
- **Diagram Content Schema (subsection bắt buộc, hợp đồng cho sync/compare/import-export):** cấu trúc JSON của `Diagram.content` và `DiagramVersion.snapshot` (shape/connector theo type từ `DiagramTypeRegistry`, connector gồm hai đầu nối + connection rules, quy cách text/properties/style) · schema version ghi ra sao và hai schema version khác nhau so sánh/không so sánh thế nào (nền cho CD-14) · bất biến round-trip load/edit/save (NFR-09). Không có subsection này thì ADR-01/CD-14 không lập luận hợp lệ.
- **Schema bổ sung theo Master v1.2 (cùng subsection):** mô hình field-set trong `Y.Map` — MOVE chỉ set `x`,`y`; text/style/size chỉ set field đổi; CREATE mới được set whole object (ngoại lệ duy nhất); server không validate field trên binary Yjs (authz ở persist callback trước khi áp). **serverSeq contract note:** `serverSeq` không nằm trong JSON content mà là cột persist riêng (`Diagram.serverSeq` đơn điệu xuyên phiên, `DiagramVersion.serverSeq/sessionId` ghi lúc tạo version); `ObjectId` không tái sử dụng trong phiên; undo = inverse transaction của client tác giả, transaction mới có seq mới; kéo object bị op từ xa chạm → rebase lên origin mới nhất, object bị xóa từ xa khi đang kéo → hủy kéo, không commit, không hồi sinh.

### 8.6. Item 13 — Phân nhóm PIM/PSM


Quy tắc PIM/PSM áp dụng ngược lên Phase B: biểu đồ Context, Entity, Boundary, CD, STD ở Phase B phải dùng tên trung lập theo nền tảng (“Persistence Store”, “Real-time Transport Channel”, “Concurrent-State Synchronization”) — tên sản phẩm cụ thể chỉ xuất hiện từ ADR của Item 9 trở đi. Register cuối `T3-13-PIMPSM`: cột `Biểu đồ final | Viewpoint | Nhóm PIM/PSM | Lý do phân loại | Được phép chứa tên sản phẩm?` cho **mọi** biểu đồ đã nộp. Định nghĩa: PIM = mô hình độc lập nền tảng (nghiệp vụ/luồng/class khái niệm); PSM = mô hình đã buộc vào công nghệ cụ thể sau ADR (deployment với sản phẩm thật, class design chứa signature/framework type, ERD vật lý…). Một biểu đồ không xuất hiện ở cả hai nhóm.

Áp dụng cho kiến trúc v1.2 (đã dọn mâu thuẫn nội bộ): toàn bộ tên sản phẩm — thư viện sidecar (Hocuspocus/y-websocket theo ADR-07), Spring Boot, MySQL, Flyway, STOMP/WebSocket, broker relay (Redis/RabbitMQ nếu qua cổng ADR-09) — **chỉ** xuất hiện trong artefact PSM: `VP3-DEP`, ERD vật lý `ERD-01`, PSM class spec của sidecar/runtime class và báo cáo metrics/load-test. Ở tầng PIM (kể cả `T3-08-ARCH` bản đầu Item 8, và mọi biểu đồ Phase A/B) chỉ dùng tên trung lập: *Collaboration Sidecar*, *Concurrent-State Synchronization Service*, *LiveDocument Store*, *Persistence Store*, *Real-time Transport Channel*. **Khái niệm** live document trên RAM, single-writer flush, `serverSeq`, khóa theo Diagram được phép xuất hiện ở PIM như cơ chế trung lập (nói rõ một writer, thứ tự có seq); nhưng **tên class runtime gắn framework/signature** (`FlushScheduler`, `SequenceService`, `SessionGraceSweeper`…) là tên Phase C/PSM — chỉ nằm trong DCD-01/PSM spec (§8.2/§8.5), không xuất hiện trên biểu đồ phân tích Phase A/B. Register phân loại tường minh từng artefact này, không để sót sidecar ngoài register.

---

## 9. Ma trận truy vết BR-01..37 và NFR-01..10 → deliverable

| BR | Quy tắc (rút gọn) | Deliverable chính chứng minh |
|---|---|---|
| BR-01 | Mỗi Diagram đúng một Owner | T1.3 actor/UC-04; D2a-03 `{exactly one owner}`; CD-01; ERD-01 constraint; T3-12 `Diagram.ownerId` |
| BR-02 | Một User sở hữu nhiều Diagram | D2a-03 cardinality `1—0..*`; CD-02 |
| BR-03 | Một Diagram chia sẻ được nhiều User | UC-18; CD-05; `DiagramAccess` 0..* |
| BR-04 | Chỉ người được ủy quyền vào được diagram riêng | CD-03/CD-07 precondition; DEC-04/05; Q2 |
| BR-05 | Hierarchy Owner→Editor→Viewer→User | T1.3 generalization; `PermissionChecker.resolveEffectiveRole` |
| BR-06 | Kế thừa tích lũy, không nhân bản UC | T1.3 lowest-role rule; audit tại T1.7 |
| BR-07 | User cấp hệ thống; Viewer/Editor/Owner cấp Diagram | BRD role matrix; D2a-05 derivation rule DEC-09 |
| BR-08 | Chỉ Owner/Editor sửa nội dung | UC-12; CD-04/CD-08 guard `canEdit()` |
| BR-09 | Viewer read-only | UC-06; CD-03/CD-21; UI-04 disabled mode |
| BR-10 | Nhiều version lịch sử | D2a-03; CD-12 nhánh B/CD-13 |
| BR-11 | Restore không ghi đè lịch sử | CD-15 postcondition; STD-05; walkthrough (4) Item 10 |
| BR-12 | Mỗi session thuộc một Diagram | D2a-03 `DiagramSession.diagramId`; CD-07 |
| BR-13 | Mỗi participant thuộc 1 User + 1 Session | `SessionParticipant` FKs; CD-07 |
| BR-14 | Ghi `joinedAt/leftAt` | CD-07/CD-10; STD-02 |
| BR-15 | Rời session không thu hồi quyền | UC-10 postcondition; CD-10; BP-3 |
| BR-16 | Thay đổi đồng bộ tới user được ủy quyền đang kết nối | CD-08/CD-21 broadcast |
| BR-17 | AutoSave ≠ Snapshot | BP-1/BP-4; UC-14 vs UC-17; CD-12 ba đường tách bạch (dirty flush/temp snapshot không version, FINAL_FLUSH tối đa 1); STD-04 |
| BR-18 | Restore tạo version mới | UC-25; CD-15; STD-05; ADR tại Item 9 |
| BR-19 | Kiểm quyền phía server mọi thao tác | `PermissionChecker`; guard trong CD-03/04/06/08/15; walkthrough (2) |
| BR-20 | Live document trên RAM của sidecar; DB chỉ nhận qua server-side flush single-writer (dirty 250–1000ms / temp 5s / final sau grace) | ADR-01/08/10; CD-12 v2; STD-04; flush spec §8.5; walkthrough (7) |
| BR-21 | Serialize theo `diagramId`; trong lock: authz → áp `Y.Doc` → gán `serverSeq` → ring-buffer → broadcast trước release lock; diagram khác song song | CD-08 v2; SEQ-08; VP2-PROC |
| BR-22 | Chỉ broadcast transaction đã chấp nhận và đã có `serverSeq`; bị từ chối/rollback không seq/broadcast (`afterCommit` chỉ cho thông báo flush) | CD-08 v2; VP2-PROC; walkthrough (2)(3) |
| BR-23 | Ghi DB kiểm `@Version objectVersion` + bounded retry; hết retry giữ dirty trên RAM, không ghi đè, không rollback op đã broadcast | ADR-08; CD-12 v2; ERD-01; metrics retry tại T3-10-EVAL |
| BR-24 | Cấm whole-document autosave không kiểm version trong realtime; checkpoint còn lại bắt buộc `expectedVersion`+`expectedServerSeq` → lệch 409 | CD-12/CD-17 v2; ADR-08/10; GATE-C grep |
| BR-25 | Editor thu nhỏ theo trường (MOVE chỉ `x`,`y`; CREATE set whole object); server không validate field trên binary Yjs, authz ở persist callback | Content Schema §8.5; CD-04/CD-08 v2; ADR-01 |
| BR-26 | Merge theo trường phía nhận; op từ xa chạm object đang kéo → rebase; object bị xóa từ xa khi đang kéo → hủy kéo, không hồi sinh; `ObjectId` không tái sử dụng trong phiên | CD-08 v2; STD-03; walkthrough (3) |
| BR-27 | Undo/redo = inverse transaction của client tác giả, transaction mới có `serverSeq` mới; chỉ undo op của mình; stack xóa khi leave | CD-04 v2; Content Schema §8.5 |
| BR-28 | `serverSeq` đơn điệu theo diagram, 1 seq/transaction được chấp nhận, persist `Diagram.serverSeq` xuyên phiên; scale-out phải shared/leased sequencing | ERD-01; ADR-01/09 |
| BR-29 | Client ordered-buffer theo `serverSeq`, dedupe theo seq/transactionId; gap → `REQUEST_REPLAY`, không áp op đến muộn | CD-08/CD-11 v2; STD-03; walkthrough (8) |
| BR-30 | Handshake `JOIN{lastSeq}` → `REPLAY` (còn ring-buffer bound ADR-01) hoặc `RESYNC_FULL_STATE`; không gửi transaction mới trước handshake xong | CD-07/CD-11 v2; STD-03; VP2-PROC; walkthrough (5) |
| BR-31 | Cursor/drag ephemeral (Awareness): không DB/seq/replay/flush; chỉ transaction thả chuột mới có seq và bền vững | CD-09 v2; VP2-PROC; metrics cursor-drop/query=0 |
| BR-32 | Dirty flush/temp snapshot không tạo/chạm `DiagramVersion`; final flush tạo tối đa một `FINAL_FLUSH` nếu nội dung đổi, skip nếu không đổi | CD-12 v2; STD-01/04/05; ADR-06; ERD-01 (`source`, `finalFlushSessionId`) |
| BR-33 | Membership kiểm một lần lúc subscribe vào RAM cache, evict khi hạ quyền/thu hồi/leave/close; cursor handler không query DB; `SessionParticipant` chỉ audit | CD-06/CD-07/CD-08 v2; DEC-09; walkthrough (8) |
| BR-34 | Presence online-list lấy từ Awareness (một nguồn hiển thị); Spring RAM cache chỉ là authz truth; payload presence chỉ đổi khi join/leave/đổi role | CD-09 v2; UI-05; VP2-PROC |
| BR-35 | Drag stream ephemeral 30–60/s coalesce theo rAF, remote hiện ghost; thả chuột gửi đúng một transaction set `{x,y}` | CD-08/CD-09 v2; Content Schema field-set |
| BR-36 | Remote cursor/ghost ngoài React state và ngoài SVG: store ngoài React + overlay DOM transform qua rAF | UI-04; `ParticipantCursorLayer` (§6.2) |
| BR-37 | Temp snapshot lưu DB qua server-side flush; không mô tả RAM-only snapshot là phục hồi crash; giới hạn mất dữ liệu nêu hữu hạn | CD-03/CD-12 v2; ERD-01 (`tempSnapshot`); walkthrough (7) |

| NFR | Deliverable chứng minh chính | NFR | Deliverable chứng minh chính |
|---|---|---|---|
| NFR-01 | T1.6 scenario; VP2-PROC; đánh giá Item 10 | NFR-06 | UC-11; CD-11; STD-02/03; walkthrough (5) |
| NFR-02 | CD-08/SEQ-08; Item 10 kịch bản (1) | NFR-07 | T1.5 SW-01; VP3-DEP ghi browser ở client |
| NFR-03 | CD-07/CD-08 (không số cứng ngoài PROPOSAL) | NFR-08 | `DiagramTypeRegistry`; DCD-01; kịch bản (6) |
| NFR-04 | Q2; BR-04/19 guards khắp CD | NFR-09 | Content Schema §8.5; ERD-01 |
| NFR-05 | BR-10/11/18; CD-13/15 | NFR-10 | ADR-01; CD-08; STD-03; kịch bản (3) |
| NFR | Bằng chứng kiểm chứng v1.2 bổ sung (giữ cột chứng minh cũ) |
|---|---|
| NFR-01 | + metrics cursor drop/coalesce và DB-query cursor handler = 0 |
| NFR-02 | Metrics broadcast/end-to-end latency — **<500ms binds p95 only; p99/thresholds khác PROPOSAL** — + load test 100 WS client (ghi môi trường); 100 là load-test clients, không phải số người NFR-03 |
| NFR-03 | Giữ “Master không cho số người”; 100 chỉ gắn nhãn load-test |
| NFR-06 | + fault test replay-vs-resync, gap recovery, mất kết nối giữa chừng (walkthrough (5)(7)(8)) |
| NFR-10 | + concurrent test ordered-buffer/dedupe và field-merge/rebase (walkthrough (3)) |

Hook đo chung: flush lag (`serverSeq − lastFlushedSeq`), lock wait, retry `@Version`, số gap, số `REPLAY` vs `RESYNC_FULL_STATE`. Mọi mục tiêu số ngoài NFR-02 p95 gắn `PROPOSAL`. Mỗi BR-20..37 phải có ≥1 deliverable chứng minh trước GATE-C. Điều kiện áp dụng: các hàng trên giả định stream Phase A/B đồng thời áp DEC-06/07 (§2.2), §3.4, §5.5 COM-02 canonical, §6.3/6.4 canonical Phase B và CD/STD v2 — nếu sót, GATE-B1/B2 sẽ tham chiếu nội dung chưa tồn tại.

---

## 10. Checklist nhất quán và cổng chất lượng (bẫy §14 theo phase)

Chạy nguyên văn tại từng cổng; bất kỳ ô “Fail” nào cũng đóng băng phase sau cho tới khi sửa. Dòng checklist viết dạng kiểm được (đếm/tìm chuỗi/ký duyệt), không dùng mỹ từ.


**GATE-A (sau Mục 5):** ☐ Tìm chuỗi cấm (`Classroom/Teacher/Student/Assignment/Grading/Attendance/Notification/Course`) trong deliverable Phase A = 0 (trừ footnote BRD về `topic.md`) ☐ Đếm actor = 4, UC = 25 (§5.3 nguyên văn), mỗi UC đúng 1 actor thấp nhất ☐ Mỗi BR-01..37 ≥1 UC (BR-20..37 qua bước hệ thống trong UC hiện có) ☐ Cụm “dirty flush và temp snapshot không tạo version; FINAL_FLUSH tạo tối đa 1 version khi grace hết và nội dung đổi” và “restore tạo version mới” có mặt tại BRD/BP/UC-14/UC-17/UC-25/UI-07 ☐ Không entity thứ 7 ☐ Mọi con số ngoài “<500ms p95” gắn nhãn PROPOSAL, “100” chỉ gắn load-test WS clients ☐ DEC-01..10 (DEC-06/07 bản v1.2) phản ánh đồng nhất.

**GATE-B1 (sau Mục 6):** ☐ Đếm entity = 6, cardinalities khớp §6 từng dòng ☐ `ownerId` không có dòng `DiagramAccess` cho Owner ☐ Boundary chỉ hiển thị, control không rỗng UC, mọi control mutating qua `PermissionChecker` (BR-19) ☐ Tên đúng canonical catalogue **Phase B** §6.3, grep tên bãi bỏ = 0, **không runtime class Phase C nào trong inventory/ERD Phase B** (không exception) ☐ Không hardcode 8 diagram types ngoài Registry ☐ Tên sản phẩm (React/Spring Boot/Yjs/MySQL/Socket.IO) trong PIM = 0 ☐ Cột v1.2 (`serverSeq`, `tempSnapshot`, `activeDiagramId`, `finalFlushSessionId`…) chỉ là footnote/inventory note §3.1/§6.1/§6.4 kèm dedupe-trước-unique — không box/entity mới.

**GATE-B2 (sau Mục 7):** ☐ UC→CD kín 25/25 ☐ Mỗi CD đủ actor thấp nhất, alt-flow BR/NFR, nhãn “State impact” ☐ STD-01..05 tồn tại, enum nguyên văn §7.2, CD v2+change-list cho CD bị STD chạm ☐ Guard DEC-06 (một ACTIVE kể cả grace) và DEC-09 (evict+force-disconnect khi revoke) tại CD-06/07/08 và STD-01/02 ☐ CD-12 tách đường ghi bền/version + FINAL_FLUSH, snapshot policy DEC-07 xuất hiện, restore thuộc CD-15 ☐ CD-05 redeem-link DEC-04, không đường ẩn danh ☐ **(v1.2)** STD-01 không còn “participant cuối rời → Ended”: ACTIVE gồm grace 2 phút khi 0 participant, Ended chỉ qua sweeper sau grace (final flush trước) / Owner force-end kèm force-flush / Diagram bị xóa (CD-16) ☐ CD-11 handshake `JOIN{lastSeq}` → REPLAY/RESYNC, gap → `REQUEST_REPLAY`, không gửi op mới trước handshake ☐ CD-03 overlay iff `lastSnapshotSeq>lastFlushedSeq`, CD-09/CD-21 tách ephemeral (Awareness, 0 DB query) khỏi durable, CD-21 chuỗi durable chỉ `SynchronizationService` ☐ CD-17 checkpoint `expectedVersion+expectedServerSeq` → 409 ☐ Không CD nào mô tả client whole-document autosave khi ACTIVE; SEQ-08/11/15 khớp CD-08/11/15 v2.

**GATE-C (sau Mục 8, trước Mục 14):** ☐ ADR-01..10 có mặt, mỗi ADR nêu biểu đồ ảnh hưởng (ADR-01 ghi quyết định đã chốt bởi Master v1.2 + lựa chọn đã cân nhắc + chốt ring-buffer bound; ADR-07 sidecar PROPOSAL tới kickoff) ☐ ERD-01 đủ FK + 3 constraint §8.2 + cột/index/generated-UNIQUE v1.2 + Flyway dedupe ACTIVE trước unique + độc lập `ddl-auto` ☐ Item 10 đủ ma trận + 6 walkthrough gốc + (7)(8) + findings; biểu đồ v2 có delta; catalogue metrics §11.2 + load test 100 WS client + fault test crash/grace/replay kèm môi trường đo ☐ ≥3 viewpoint khác bản chất + VP4-DATA; VP2 trình lock/seq/broadcast-trong-lock + ephemeral; VP3 sidecar co-deployed single-instance ☐ Item 12 phủ 6 entity + controls + boundaries + 5 design class justification + spec runtime class (ghi “không phải entity”) + `createdBy` policy/FINAL_FLUSH ☐ Content Schema (field-set `Y.Map`, `ObjectId` không tái sử dụng, `serverSeq` contract) được CD-14/ADR-01 trích dẫn ☐ Register PIM/PSM phủ 100% final, không trùng hai nhóm; grep tên sản phẩm trong PIM = 0 ☐ Grep Phase C cấm = 0: “Socket.IO”, “Spring Boot/JVM runs Yjs”, whole-document autosave từ client khi ACTIVE, writer thứ hai ngoài single-writer flush ghi `Diagram.content`/`tempSnapshot`, tuyên bố multi-instance trước đủ 4 điều kiện ADR-09 ☐ “100” chỉ gắn load-test WS clients.

---

## 11. Kế hoạch thực thi cho nhóm 4–5 người

Không ấn định ngày tháng cố định; tiến độ đo bằng **tuần/sprint tương đối** và cổng deliverable. Giả định nhịp 1 tuần/sprint với 1 buổi review plenary cuối mỗi sprint.

### 11.1. Các luồng công việc (workstreams)

| Workstream | Nội dung | Thành viên gợi ý |
|---|---|---|
| WS-A Yêu cầu nền | T1.1-BRD, T1.2-BPMN, T1.7-TRACE | 1 Lead + 1 phản biện §14 |
| WS-B Editing/Storage | UC-04/12/14/15/16, BP-1, CD-01/04/17/18 | 1–2 người |
| WS-C Collaboration | UC-07..11/13, BP-3, CD-07..11/21, STD-01..03; nội dung v1.2: handshake `JOIN{lastSeq}`, grace/rejoin, kênh ephemeral Awareness, lock/seq/broadcast của `SynchronizationService` | 1–2 người |
| WS-D Sharing/Version | UC-17..25 (trừ 15/16), BP-2/BP-4, CD-05/06/12..15/16/19, STD-04/05 | 1–2 người |
| WS-E Tích hợp/Design | T1.5/T1.6 nhập từ các WS, D2a-05 catalogue owner, Phase C (Items 8–13), assembly báo cáo; **chủ sở hữu thêm từ v1.2:** quyết định thư viện sidecar (ADR-07), callback contract Spring↔sidecar, migration Flyway + index/UNIQUE + dedupe, instrumentation metrics §11.2, harness load/fault test | 1 integrator (có quyền reject tên class lạ) |

### 11.2. Chuỗi tuần tương đối (sprint)

- **Tuần 1:** WS-A viết khung BRD (glossary, role matrix, DEC register) + BP-1..5 nháp. Plenary chốt DEC-01..10. *Không* vẽ UC trước khi glossary qua.
- **Tuần 2:** T1.3-UCD + audit lowest-role; WS-B/C/D viết UC Descriptions theo module (song song, integrator giữ template). Cuối tuần: T1.5-IFACE bản nháp (UI-04/UI-07 trước).
- **Tuần 3:** hoàn tất T1.4 (25/25), T1.5, T1.6; chạy GATE-A. Nửa cuối tuần bắt đầu D2a-03 + D2a-01 trên nền UC đã ổn định.
- **Tuần 4:** D2a-02 (13 boundary + bảng ánh xạ UI) → D2a-04 (cây control) → D2a-05 đóng băng danh mục → GATE-B1. Đây là tuần “đóng băng tên” — integrator có quyền khóa catalogue.
- **Tuần 5:** CD-01..21 v1 theo workstream; coverage matrix 25/25.
- **Tuần 6:** STD-01..05 → CD v2 + change-list → GATE-B2.

- **Tuần 7:** Item 8 tích hợp kiến trúc (Spring + sidecar co-deployed, PIM trước/PSM note sau); soạn ADR-01..10 (ADR-01 ghi nhận quyết định Master v1.2 + chốt ring-buffer bound, ADR-07 chốt thư viện sidecar tại kickoff implement); vẽ DCD-01/ERD-01 kèm Flyway migration (baseline + dedupe ACTIVE + generated UNIQUE + index) và Content Schema. **Phụ thuộc:** chưa vẽ VP3-DEP trước khi ADR-07 chốt tên sản phẩm sidecar.
- **Tuần 8:** Item 10 đánh giá (ma trận + 6 gốc + (7)(8)) → thiết kế cải tiến v2; chạy instrumentation metrics + load test 100 WS client + fault test (crash-trước-flush, grace/final-flush idempotent, replay-after-gap) làm bằng chứng `T3-10-EVAL`; phát hành VP1..VP4. **Phụ thuộc:** kết quả đo tuần này là đầu vào bắt buộc của ma trận, không để Tuần 9 mới đo lần đầu.
- **Tuần 9:** Item 12 đặc tả (gồm spec runtime class); Item 13 register PIM/PSM; assembly báo cáo theo `Template_ProjectAss`; chạy toàn bộ Mục 14 và Mục 10 lần cuối. Nếu metrics vượt ngưỡng ADR-10, chỉ lập đề xuất cổng §14.20 kèm bằng chứng — không tự thêm op-log/per-object rows trong tuần này.

Các mốc trên là cột mốc phụ thuộc, không phải hạn nộp: nếu GATE-A/B chưa qua, ưu tiên sửa cổng hơn chạy theo tuần — kéo dài một tuần để catalogue nhất quán rẻ hơn vẽ lại toàn bộ CD.

### 11.3. Nhịp review

Mỗi sprint: 1 plenary review (soát checklist Mục 10 cho phase đang chạy) + peer review chéo hol deliverable của người khác + chạy grep từ cấm/tên bị bãi bỏ trước khi merge. Mọi thay đổi vào DEC-01..10 hoặc canonical catalogue phải có entry trong nhật ký thay đổi và thông báo toàn nhóm trong cùng ngày.

---

## 12. Quy ước repository và công cụ

### 12.1. Cấu trúc thư mục đề xuất

```
DiagramInteractionSystem/
  plan.md                     # tài liệu này
  DIS_Master_Project_Context.md
  topic.md
  docs/
    phase-a-requirements/     # T1.1-BRD, T1.2-BPMN, T1.4-UCDESC, T1.5-IFACE, T1.6-NFR, T1.7-TRACE
    phase-b-analysis/
      static/                 # D2a-01..06
      dynamic/                # CD-01..21 (v1,v2), SEQ-01..20, STD-01..05, ACT-01..03

    phase-c-design/           # T3-08-ARCH, DCD-01, ERD-01, T3-10-EVAL/V2, VP1..VP4, T3-12-SPEC, T3-13-PIMPSM
      flyway/                 # migration ERD-01 (baseline, dedupe ACTIVE, generated UNIQUE, index) — ADR-08
      eval-evidence/          # catalogue metrics §11.2, báo cáo load test 100 WS client + fault test kèm môi trường đo (gắn vào T3-10-EVAL)
      sidecar-contract/       # callback Spring↔sidecar (authz trước khi áp, flush) và quyết định ADR-07
    report/                   # báo cáo cuối lắp từ Template_ProjectAss
  diagrams/
    source/                   # file nguồn vẽ được (PlantUML .puml / draw.io .drawio) theo phase tương ứng
    export/                   # PNG/SVG xuất để chèn báo cáo (tên trùng nguồn, khác đuôi)
  templates/                  # Template_ProjectAss giữ nguyên, không sửa tại chỗ
```

### 12.2. Quy ước đặt tên và công cụ

- Tên file biểu đồ: `DICS-<phase>-<type>-<n>[_v<k>].<ext>` — ví dụ `DICS-B-CD-08_v2.puml`, `DICS-A-UC-01.puml`, `DICS-C-ERD-01.drawio`. Phase dùng `A|B|C`; type dùng mã tại Mục 4. Nguồn (.puml/.drawio) và bản xuất (.png/.svg) phải cùng tên gốc; cấm sửa trực tiếp file xuất.
- Công cụ: PlantUML cho UC/Class/State/Sequence/Communication khi cần tính lặp lại và diff trên git; draw.io (diagrams.net) cho BPMN/Context/Deployment/ERD khi cần tự do bố cục. Một loại biểu đồ dùng **một** công cụ nhất quán trong toàn đồ án; quyết định ghi tại ADR vận hành của nhóm ở Tuần 1.
- Mỗi biểu đồ nộp kèm một bản export đọc được khi in đen trắng (tránh mượn ý nghĩa duy nhất bằng màu).
- Lắp báo cáo: copy cấu trúc từ `Template_ProjectAss` vào `docs/report/`, chèn deliverable theo thứ tự Item 1→13; mọi biểu đồ chèn vào báo cáo phải trỏ ngược về file nguồn trong `diagrams/source/` qua caption ghi ID (`DICS-B-CD-08 v2`…).

---

## 13. Rủi ro và biện pháp giảm thiểu

| # | Rủi ro | Mức độ | Giảm thiểu (đã gắn vào kế hoạch tại đâu) |
|---|---|---|---|
| R-01 | Scope-creep sang “lớp học” từ tiêu đề topic | Cao | Thứ tự ưu tiên Mục 2; footnote BRD; GATE-A grep từ cấm |
| R-02 | Hợp nhất Diagram/Version/Session/Participant | Cao | Glossary BRD viết trước UC; D2a-03 Diagram trung tâm; checklist Mục 10 mọi cổng |
| R-03 | Nhầm AutoSave = Snapshot, restore ghi đè | Cao | Quy tắc §3.4 nguyên văn tại BP/UC/CD/UI; CD-12 ba đường tách bạch; STD-04/05; walkthrough (4) |
| R-04 | Lệch tên class giữa các workstream (`…Controller` vs `…Service`) | Cao | Canonical catalogue §6.3 + GATE-B1 cấm tên lạ + integrator khóa danh mục Tuần 4 |
| R-05 | Thiếu CD cho UC “nhỏ” (Leave/Reconnect/Account/Import/Export/Delete) | Cao | CD-01..21 liệt kê tường minh + coverage matrix 25/25 tại GATE-B2 |
| R-06 | STD vẽ xong không truyền ngược vào CD | Trung bình–Cao | Vòng lặp L2 bắt buộc; CD v2 là đầu vào duy nhất của Item 8 (§7) |
| R-07 | Rò công nghệ cụ thể vào PIM (MySQL/Yjs…) | Trung bình | Quy tắc tên trung lập §8.6; grep tên sản phẩm tại GATE-B1; ADR giữ quyết định tại Phase C |
| R-08 | Ba viewpoint là một nội dung photocopy | Trung bình | Tiền cam kết VP1..VP4 khác câu hỏi (§8.4); register gán đúng một viewpoint/biểu đồ |
| R-09 | Bịa số NFR (kích thước người dùng, độ trễ) ngoài căn cứ | Trung bình | Chỉ NFR-02 được trích số; còn lại PROPOSAL (§5.6); cấm số 100-người của topic đấu giá |
| R-10 | UC chưa chốt (auth/link/import-export) bị đóng băng giả tạo | Trung bình | DEC-04/08 đóng băng mặc định tối thiểu có thể kiểm chứng; nhãn PROPOSAL rõ ràng; phương án loại trừ được ghi |
| R-11 | Khối lượng 25 UC + 21 CD + 5 STD vượt sức nhóm | Trung bình | Phân tầng full/standard ở T1.4 (không bỏ UC nào); workstream theo module Tuần 2/5; integrator tránh làm lại việc của các WS |
| R-12 | Template báo cáo ghi đè nội dung chuẩn | Thấp | `templates/` là ưu tiên 3, chỉ khung trình bày (Mục 2.1); không sửa template tại chỗ |

| R-13 | Cửa sổ mất dữ liệu khi crash trước flush hữu hạn nhưng **khác 0**; mô tả sai thành “mất 0 dữ liệu” / “temp snapshot cứu mọi crash” | Cao | Phát biểu đúng Master §7.7/BR-37 tại BRD/CD-12; walkthrough (7) nêu tường minh; `T3-10-EVAL` ghi fault test crash-trước-flush thay khẳng định bằng lời |
| R-14 | Chi phí whole-content flush tăng theo kích thước diagram, chưa ngưỡng số; tự thêm op-log/per-object rows phá ràng buộc 6 entity | Trung bình–Cao | Mặc định whole-content theo ADR-10; theo dõi flush lag/chi phí bằng metrics §11.2; vượt ngưỡng đã ghi mới lập đề xuất thực thể thứ bảy §14.20 kèm bằng chứng đo |
| R-15 | Scale-out sớm (nhiều instance) vỡ `serverSeq` đơn điệu, ring-buffer/replay, membership chung → split-brain im lặng | Cao | Cổng ADR-09: single-instance tới đủ broker relay + shared/leased seq + ownership + shared membership; VP3-DEP vẽ một instance; GATE-C grep multi-instance |
| R-16 | Trùng `FINAL_FLUSH` khi sweeper chạy lại sau crash, hoặc race tạo hai session ACTIVE | Trung bình–Cao | `finalFlushSessionId` UNIQUE + kiểm changed (`serverSeq` khác mốc đầu phiên) trước tạo version; `activeDiagramId` generated UNIQUE + xử lý duplicate-key tại guard join; walkthrough (7) kiểm idempotent |
| R-17 | Khóa cứng thư viện sidecar (license/authz-callback Hocuspocus vs y-websocket khác nhau) hoặc ghi tên sản phẩm sớm lên PIM | Trung bình | ADR-07 chốt tường minh tại kickoff Phase C (license/callback); tên sản phẩm chỉ PSM theo §8.6/R-07; giữ callback contract ở `sidecar-contract/` tách khỏi lựa chọn thư viện |
| R-18 | Đọc sai 100 load test thành cam kết “100 người dùng” cho NFR-03 | Trung bình | Mọi chỗ nhắc 100 gắn nhãn “WS clients trong load test”; NFR-03/R-09 giữ cấm số người dùng ngoài PROPOSAL (§5.6, §9) |

---

## 14. Checklist nghiệm thu cuối — ánh xạ 1:1 với Items 1–13 của `topic.md`

Chỉ được nộp bài khi **từng** dòng dưới đây có deliverable tồn tại trên đĩa, mở được và khớp ID tại Mục 4.2. “Có nhắc trong plan” không tính là đạt — phải có artefact thật.

| Item (`topic.md`) | Nội dung yêu cầu | Artefact nghiệm thu (ID) | Trạng thái nộp |
|---|---|---|---|
| 1 | Business Requirement Document | `T1.1-BRD` | ☐ |
| 2 | Business Process Workflow bằng BPMN hoặc Activity | `T1.2-BPMN` BP-1..BP-5 (BPMN) + ACT-01..03 tinh chế Phase B | ☐ |
| 3 | Use-Case Diagram (Requirement Modeling) | `T1.3-UCD` — 4 actor generalization, 25 UC lowest-role | ☐ |
| 4 | Mô tả toàn bộ use-case đã phân tích | `T1.4-UCDESC` — 25/25 (12 full + 13 standard) | ☐ |
| 5 | Mô tả giao diện: UI + phần mềm ngoài + phần cứng + giao tiếp liên hệ thống | `T1.5-IFACE` UI-01..08, SW-01..04, HW-01..02, COM-01..04 | ☐ |
| 6 | Danh sách NFR + các đặc điểm chất lượng quyết định | `T1.6-NFR` NFR-01..10 nguyên văn + Q1..Q6 kịch bản | ☐ |
| 7.a.1 | Contextual Diagram + External & Boundary Class Diagram | `D2a-01`, `D2a-02` (13 boundary) | ☐ |
| 7.a.2 | Entity Class Diagram cho quan hệ thực thể lưu trữ | `D2a-03` (6 entity, Diagram trung tâm, DEC-10) | ☐ |
| 7.a.3 | Cây phân cấp lớp điều khiển | `D2a-04` + inventory hợp nhất `D2a-05` | ☐ |
| 7.b.1 | Communication Diagrams cho mọi tương tác actor→UC (Sequence chỉ đi kèm) | `CD-01..21` bản v2 + `SEQ-01..20` + coverage matrix 25/25 | ☐ |
| 7.b.2 | State Diagrams cho control object phụ thuộc trạng thái + cập nhật CD liên quan | `STD-01..05` + CD v2 change-list theo từng CD | ☐ |

| 8 | Tích hợp Communication Diagrams thành kiến trúc sơ bộ | `T3-08-ARCH` (Spring modular monolith + Node.js Yjs sidecar co-deployed; tên trung lập ở PIM, PSM-note sau ADR; topology single-instance) | ☐ |
| 9 | Quyết định thiết kế + biến đổi biểu đồ analysis→design | ADR-01..10 (ADR-01 quyết định đã chốt bởi Master v1.2 + ring-buffer bound; ADR-07 sidecar PROPOSAL tới kickoff; ADR-09 cổng scale-out; ADR-10 cổng §14.20 op-log), `DCD-01` (gồm runtime class §13.4 đánh dấu không-phải-entity), `ERD-01` (cột/index/generated-UNIQUE v1.2 + Flyway dedupe trước unique), bảng chuyển đổi (gồm AutoSaveService→FlushScheduler) | ☐ |
| 10 | Đánh giá thiết kế + đưa ra thiết kế cải thiện sau đánh giá | `T3-10-EVAL` (ma trận + 6 walkthrough gốc mở rộng + (7) crash/grace + (8) gap/replay-ephemeral + metrics §11.2 + load/fault evidence) → `T3-10-V2` | ☐ |
| 11 | Tổng kết kiến trúc với ít nhất 3 góc nhìn kèm biểu đồ theo từng góc nhìn | `VP1-LOG`, `VP2-PROC` (lock/seq/ephemeral), `VP3-DEP` (sidecar node, single-instance), `VP4-DATA` (`tempSnapshot`, `source`, generated UNIQUE, index) | ☐ |
| 12 | Đặc tả chi tiết các lớp đối tượng (được bổ sung lớp mới) | `T3-12-SPEC` — 6 entity, controls Phase B, boundaries, 5 design class + runtime class specs (Phase C) + Content Schema (field-set `Y.Map`, `ObjectId` không tái sử dụng, `serverSeq` contract, createdBy policy/FINAL_FLUSH) | ☐ |
| 13 | Phân nhóm biểu đồ hoàn thiện thành PIM và PSM | `T3-13-PIMPSM` register phủ 100% biểu đồ final | ☐ |

**Cổng nộp bài cuối:** toàn bộ 17 dòng trên đạt ☐→☑, ba cổng GATE-A/B1/B2 và GATE-C (Mục 10) đều ký qua, và báo cáo cuối trong `docs/report/` được lắp nguyên vẹn từ các artefact này theo cấu trúc của `Template_ProjectAss` — không chứa nội dung nghiệp vụ nào ngoài những gì các artefact trên định nghĩa.