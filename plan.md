# Kế hoạch thực hiện đồ án SWD392 — Hệ thống tương tác và cộng tác biểu đồ (DICS)

## Thông tin kiểm soát tài liệu

| Mục | Nội dung |
|---|---|
| Tên tài liệu | `plan.md` — Kế hoạch phân tích và thiết kế bằng phương pháp COMET/UML cho Diagram Interaction & Collaboration System (DICS) |
| Nhóm thực hiện | 4–5 sinh viên SWD392 |
| Phiên bản kế hoạch | 1.0 — bản đóng băng để triển khai |
| Nguồn chuẩn mực (source of truth) | `DICS_Master_Project_Context.md` — Master Context v1.1 (file trên đĩa: `DICS_Master_Project_Context.md`; tên hệ thống trong tài liệu: **DICS**) |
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
2. Mọi deliverable nhất quán một chiều: `BR-01..19 → FR (theo module) → BP → UC → UI/Interface → Boundary/Control/Entity → Communication/State → Design → Class Spec → PIM/PSM`.
3. Đạt các tiêu chí kiểm tra “khó” của COMET: Communication Diagram là **bắt buộc** cho mọi interaction actor–use-case (Sequence Diagram chỉ là bản đi kèm, không thay thế); State Diagram bắt buộc cho mọi control object phụ thuộc trạng thái; kiến trúc thiết kế trình bày tối thiểu **3 viewpoint** thực sự khác nhau; tách bạch **PIM/PSM**.

### 1.3. Trong phạm vi (In-scope — CONFIRMED, Master §2.1)

| Module | Năng lực phải mô hình hóa |
|---|---|
| **M1 — Diagram Editing** | Tạo biểu đồ, chọn `diagramType` từ registry, thêm/di chuyển/resize/rotate/xóa shape, sửa text/properties, nối connector, tùy chỉnh màu/viền/font/style, zoom/navigate, undo/redo, import/export |
| **M2 — Diagram Storage** | Save, **AutoSave** (lưu trạng thái hiện tại), load, update, xem danh sách diagram của mình, search, delete, lưu nội dung dạng có cấu trúc (JSON) |
| **M3 — Sharing & Access Control** | Share, invite, cấp quyền Viewer/Editor qua `DiagramAccess`, đổi/thu hồi quyền, mở diagram được chia sẻ, link chia sẻ (đã chốt semantics tại DEC-04) |
| **M4 — Real-time Collaboration** | Join/leave, tạo/tham gia `DiagramSession`, presence, cursor từ xa, đồng bộ thao tác realtime, theo dõi `connectionStatus`, reconnect & resync, xử lý xung đột; hỗ trợ cả Individual Editing lẫn Collaborative Editing |
| **M5 — Version Management** | AutoSave, tạo `DiagramVersion` snapshot (thủ công + theo chính sách §8.3), xem lịch sử/chi tiết, biết người tạo & thời điểm, compare 2 version, restore (tạo version mới) |

### 1.4. Ngoài phạm vi (Out-of-scope — bị cấm, Master §14.1, §14.13–14.15)

- Mọi module/actor của lớp học: `Classroom`, `Course`, `Teacher`, `Student`, `Assignment`, `Submission`, `Grading`, `Attendance`, `Notification`.
- Quản lý dự án/doanh nghiệp/nhân sự; thông báo (notification) dưới mọi hình thức tính năng quản trị.
- Chuyển quyền sở hữu (ownership transfer) — Editor bị cấm (§4.3) và không có use-case riêng.
- Microservices cho phiên bản đầu (§12: modular monolith là đủ).
- Bất kỳ entity/module thứ 7 nào không có justification theo §14.20 (ngoại lệ duy nhất đã được §13.4 cho phép ở tầng design: `DiagramEditor`, `Canvas`, `DiagramObject`, `Shape`, `Connector` — xem Mục 8.4).

### 1.5. Tóm tắt các ràng buộc nghiêm ngặt (Master §14, ràng buộc 1–20)

1. Sản phẩm là DICS, **không phải** Classroom Management System. 2. `Diagram` là thực thể trung tâm. 3. Trọng tâm: tạo/sửa/chia sẻ/lưu/cộng tác biểu đồ. 4–5. Real-time collaboration và version management là yêu cầu lõi, không phải tính năng phụ. 6. Việc tham gia phiên cộng tác phải được mô hình hóa tường minh (`SessionParticipant`). 7. Role hierarchy `Owner → Editor → Viewer → User` với kế thừa tích lũy. 8–9. `User` là role cấp hệ thống; `Owner/Editor/Viewer` là role cấp từng Diagram — một người có thể là Owner của diagram này, Viewer của diagram khác. 10. Hỗ trợ cả Individual và Collaborative Editing. 11. Hỗ trợ nhiều loại biểu đồ extensible. 12. Tránh module/entity không cần thiết. 13–14. Cấm module lớp học và actor Teacher/Student. 15. Cấm tính năng quản trị doanh nghiệp ngoài yêu cầu. **16. Cấm hợp nhất `Diagram`/`DiagramVersion`/`DiagramSession`/`SessionParticipant` thành một entity.** **17. Cấm coi AutoSave là tạo version.** **18. Restore phải bảo toàn lịch sử.** 19. Mọi UML/DB/design phải nhất quán với 6 entity lõi. 20. Thêm entity/module mới phải có justification văn bản trước.

---

## 2. Đầu vào và thứ tự ưu tiên nguồn chuẩn

### 2.1. Thứ tự ưu tiên khi xung đột

| Ưu tiên | Nguồn | Vai trò |
|---|---|---|
| **1 (cao nhất)** | `DICS_Master_Project_Context.md` (Master Context v1.1) | Chuẩn mực về **phạm vi sản phẩm**: vision, 5 module, 6 entity, role hierarchy, BR-01..19, NFR-01..10, §13–14 constraints. Khi xung đột với `topic.md`, Master Context thắng |
| **2** | `topic.md` (SWD392 COMET) | Chuẩn mực về **phương pháp & cấu trúc deliverable**: 13 nhiệm vụ, định dạng biểu đồ bắt buộc của COMET (Communication Diagrams bắt buộc ở 7.b.1, State Diagrams ở 7.b.2, ≥3 viewpoint ở Item 11, PIM/PSM ở Item 13). Topic 1 trong `topic.md` có cụm “interactive classroom system” — cụm này **bị Master Context §14.1 ghi đè**; BRD phải có footnote ghi rõ sự khác biệt này, tuyệt đối không “âm thầm” đưa khái niệm lớp học vào |
| **3** | `Template_ProjectAss` (`templates/`) | Chỉ là khung trình bày/đóng gói báo cáo cuối (mục lục, định dạng chương). Không được dùng để suy ra yêu cầu nghiệp vụ mới |

**Quy tắc giải quyết xung đột:** (a) Xung đột phạm vi/tên khái niệm → theo Master Context. (b) Xung đột về *loại biểu đồ bắt buộc trong COMET* → theo `topic.md`, nhưng nội dung vẽ vẫn phải dùng thuật ngữ Master Context. (c) Mọi xung đột phát hiện được phải ghi vào bảng Open Issues trong BRD (Mục 5.1), không tự ý chọn âm thầm. (d) Thứ nguyên kỹ thuật trong Master §12 mang nhãn “Recommended” — là **PROPOSAL**, chỉ được “đóng băng” thành quyết định tại Phase C (Item 9), không được viết thành yêu cầu xác nhận ở Phase A/B.

### 2.2. Các quyết định nền đã đóng băng trong kế hoạch này (DECISION)

Các điểm Master Context để ngỏ được chốt một lần tại đây và áp dụng **đồng nhất** cho UC Diagram, UC Descriptions, Communication Diagrams, State Diagrams và class specs. Không deliverable nào được tự ý thay đổi các quyết định này; muốn đổi phải sửa cả bảng này + chạy lại gates ở Mục 10.

| ID | Vấn đề để ngỏ trong Master Context | Quyết định đóng băng (áp dụng toàn đồ án) |
|---|---|---|
| DEC-01 | Mở/vũm diagram của role nào (§4.1 liệt kê “Open” dưới User; §4.2 liệt kê “open a shared diagram” dưới Viewer) | `UC-05 Open Diagram` gắn actor thấp nhất là **User** (kế thừa lên Viewer/Editor/Owner). `UC-06 View Shared Diagram Read-Only` (Viewer) là chuyên biệt hóa ngữ nghĩa read-only cho người được grant Viewer, **không** tạo bubble “Open” thứ hai. Sổ tay BRD ghi interpretation này tại mục Assumptions |
| DEC-02 | Editor có được xem version history/compare không (§4.2 cấm Viewer tạo/sửa/xóa version nhưng không cấm xem; §4.4 ghi Owner “view and manage version history”) | `UC-23 View Version History & Details` và `UC-24 Compare Two Versions` gắn actor thấp nhất là **Editor** (xem read-only). Viewer không thấy version history. Restore vẫn là Owner (DEC-03) |
| DEC-03 | Quyền snapshot/restore của Editor (§4.3: snapshot “nếu policy cho phép”, restore “chỉ khi Owner bật tường minh”) | Mặc định cấu hình: **snapshot cho phép Editor** (`UC-17` actor thấp nhất = Editor, có guard `policyAllowsEditorSnapshot` mặc định bật, Owner tắt được); **restore mặc định Owner-only** (`UC-25` actor thấp nhất = Owner; Editor chỉ restore khi Owner bật cờ `allowEditorRestore` — ghi trong UC-25 như precondition thay thế, actor chính vẫn là Owner). Hai cờ này là thuộc tính cấu hình của Diagram, ghi tại BRD và `Diagram` class spec, không phát sinh entity mới |
| DEC-04 | Shareable link (§2.1 có “generate shareable links”; BR-04 cấm truy cập trái phép diagram riêng) | Link mã hóa `diagramId` + invitation token do Owner tạo, kèm permission mặc định (Viewer/Editor) do Owner chọn. Redemption **bắt buộc đăng nhập** và tạo `DiagramAccess` đúng như invite trực tiếp; **không bao giờ** cấp truy cập ẩn danh. Link hết hạn/thu hồi → redemption bị từ chối server-side. Nếu nhóm muốn bỏ link thì phải ghi out-of-scope tường minh thay cho DEC-04 này |
| DEC-05 | Truy cập “public/discoverable” (§4.5 cho phép truy cập không có `DiagramAccess` nếu public; §5.2 không có thuộc tính visibility) | **Phương án B (policy-only): không có public access ở v1.** Search/list chỉ gồm diagram do mình sở hữu + diagram được grant. Không thêm thuộc tính `visibility` (tránh vi phạm §14.20). UC-03/`CD-02` viết đúng ngữ nghĩa này; cụm “public-discoverable” bị cấm trong mọi biểu đồ cho tới khi có quyết định thay thế kèm justification |
| DEC-06 | Chính sách session đồng thời (§5.4: nhiều session chỉ khi sync duy trì được nhất quán) | **Đúng một `DiagramSession` ở trạng thái Active tại một thời điểm cho mỗi Diagram.** Join tái sử dụng session Active sẵn có; chỉ tạo session mới sau khi session cũ `Ended`. Đây là guard trong UC-09, CD-07 và STD-01 |
| DEC-07 | Trigger snapshot tự động (§8.3: interval, milestone, restoration) | Snapshot gồm 3 đường: (i) thủ công bởi người có quyền (UC-17), (ii) theo chính sách hệ thống (timer/milestone → `VersionService.createPolicySnapshot()`, interval/milestone là thông số PROPOSAL cấu hình được), (iii) snapshot tự động sinh ra bởi restore (BR-18). Cả 3 đường **không** kích hoạt theo từng AutoSave |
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

### 3.2. Role hierarchy (Master §4, BR-05..07)

`Owner —▷ Editor —▷ Viewer —▷ User` (mũi tên generalization rỗng hướng actor chuyên biệt → tổng quát). Kế thừa **tích lũy**: role cao kế thừa toàn bộ UC/quyền của role ngay dưới rồi cộng thêm (BR-06). Quy tắc cổng (§13.2): mỗi UC chỉ gắn với **role thấp nhất được phép**; tuyệt đối không nhân bản UC kế thừa lên actor cao hơn.

- **User** (cấp hệ thống, mọi tài khoản đã xác thực): truy cập ứng dụng, xem/search diagram được phép khám phá, tạo diagram mới (người tạo thành Owner, BR-01), mở diagram có quyền, quản lý tài khoản/session cơ bản.
- **Viewer** (cấp Diagram, qua `DiagramAccess.permission=Viewer`): kế thừa User; thêm mở/xem diagram được chia sẻ, xem người tham gia (khi visibility cho phép), theo dõi realtime read-only. Cấm sửa nội dung, cấm tạo/sửa/xóa version, cấm đổi sharing (BR-08/09).
- **Editor** (cấp Diagram): kế thừa Viewer; thêm sửa nội dung, undo/redo, tham gia realtime collaborative editing, save, import/export (DEC-08), snapshot theo policy (DEC-03), xem history/compare (DEC-02). Cấm chuyển ownership, cấp/thu hồi quyền người khác, xóa Diagram, restore mặc định (BR-08).
- **Owner** (cấp Diagram, qua `Diagram.ownerId`): kế thừa Editor; thêm xóa Diagram, share/invite/grant/revoke, quản lý permission, quản lý version & restore, quản lý session/participant access, cấu hình diagram.

Mọi kiểm tra quyền thực thi **phía server ở mọi thao tác** (BR-19); chế độ read-only trên UI chỉ là trình bày.

### 3.3. Năm module và diagram types (Master §2.1, §3)

Năm module M1–M5 như Mục 1.3; mỗi module sở hữu một cây control con tại Mục 6.3. Tám loại khởi điểm — UML Use Case, UML Class, UML Activity, UML Sequence, ERD, Flowchart, Mind Map, Network Diagram — được phục vụ qua **`DiagramTypeRegistry`** (hỗ trợ shapes/connectors/rules/render/import-export behavior theo type), tuyệt đối không hardcode “chỉ 8 loại” vào Model layer hay Editor (NFR-08). Thêm loại mới = đăng ký cấu hình mới, không redesign editor (§3).

### 3.4. Ba quy tắc sống còn: AutoSave ≠ Snapshot ≠ Restore

- **AutoSave (BR-17, §8.2):** hệ thống tự động persist nội dung hiện tại (`Diagram.content`) liên tục khi sửa; **không** tạo `DiagramVersion`. Mọi BP/UC/UI/CD phải dùng đúng câu chữ này.
- **Version Snapshot (BR-10/17, §8.3):** checkpoint nhất quán tạo `DiagramVersion(versionNumber, createdBy, createdAt, snapshot)` qua 3 đường kích hoạt tại DEC-07 (thủ công UC-17, chính sách timer/milestone, và hệ quả của restore).
- **Restoration (BR-11/18, §8.4):** khôi phục Version N theo 6 bước chuẩn: lấy snapshot → kiểm tra quyền restore → **tạo version MỚI** chứa nội dung của N → cập nhật `Diagram.content` → giữ nguyên toàn bộ lịch sử (VD: V1→V2→V3→V4, restore V2 thành V5; V3/V4 vẫn truy cập được) → broadcast trạng thái đã khôi phục tới participant đang active. Cấm ghi đè/xóa version cũ dưới mọi hình thức.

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
| T3-08-ARCH | Preliminary Architecture (tích hợp CD v2) | Item 8 | Component/Architecture diagram | M | CD-01..21 v2 | GATE-B2 |
| DCD-01 | Design Class Diagram | Item 9 (§13.4) | UML Class (design) | M | D2a-05 classes + ADR | T3-08-ARCH |
| ERD-01 | Entity-Relationship Diagram (đủ FK + constraint) | Item 9 (§13.7) | ERD | M | D2a-03 + DEC-10 FK mapping | D2a-03 |
| T3-10-EVAL | Design Evaluation Matrix + 6 scenario walkthrough + findings log | Item 10 | Tài liệu đánh giá | M | T3-08/DCD-01; Q1..Q6 | Item 9 outputs |
| T3-10-V2 | Improved Design (Design v2 + change list) | Item 10 | Bộ biểu đồ v2 | M | T3-10-EVAL findings | T3-10-EVAL |
| VP1-LOG | Logical Viewpoint (DCD-01 v2 + T3-08-ARCH v2) | Item 11 | Viewpoint pack | M | Item 10 output | T3-10-V2 |
| VP2-PROC | Process/Concurrency Viewpoint (CD/SEQ realtime + STD-01..05) | Item 11 | Viewpoint pack | M | CD v2, STD | T3-10-V2 |
| VP3-DEP | Deployment/Physical Viewpoint (client ↔ backend ↔ persistence, kênh realtime) | Item 11 | Deployment diagram | M | ADR tại Item 9 | T3-10-V2 |
| VP4-DATA | Data/Persistence Viewpoint (ERD-01 + quyết định snapshot storage) | Item 11 (§13.7) | Viewpoint pack | R→M* | ERD-01 | T3-10-V2 |
| T3-12-SPEC | Detailed Class Specifications (toàn bộ class + Diagram Content Schema) | Item 12 | Tài liệu đặc tả | M | D2a-05, DCD-01 v2, VP packs | Item 11 |
| T3-13-PIMPSM | PIM/PSM Grouping Register (phân loại mọi biểu đồ cuối) | Item 13 | Bảng phân loại | M | Toàn bộ biểu đồ final | T3-12-SPEC |

\*VP4-DATA được nâng từ Recommended lên Mandatory-nộp trong kế hoạch này vì Master §13.7 yêu cầu ERD tường minh; nộp thiếu ERD là lỗi đã được adversarial verification chỉ ra.

**Quyết định về §13.6 Activity:** BPMN BP-1..BP-5 (Item 2, `topic.md` cho phép BPMN **hoặc** Activity) là deliverable chính của Phase A. ACT-01..03 là bản tinh chế UML Activity ở Phase B từ đúng các flow đó (không phát sinh quy trình mới). Nhóm chọn BPMN một cách nhất quán cho Item 2 và ghi quyết định này trong BRD — không trộn hai notation trong cùng một deliverable Phase A.

**Sequence companions SEQ-01..20:** mỗi SEQ là bản trình-time của CD tương ứng, dùng để kiểm tra thứ tự thông điệp cho Item 8/Item 11 Process viewpoint. SEQ tồn tại **cùng** CD, không bao giờ thay thế CD (7.b.1).

---

## 5. Phase A — Requirement Modeling chi tiết (Items 1–6)

### 5.1. T1.1-BRD (Item 1) — Business Requirement Document

- **Mục tiêu:** đóng băng phạm vi, thuật ngữ và ma trận quyền trước khi vẽ bất kỳ UC nào — biện pháp rẻ nhất để chặn lỗi hợp nhất entity và scope-creep lớp học.
- **Đầu vào:** Master §1–2, §3, §4, §5–7, §8–11, §14; `topic.md` Item 1.
- **Các bước:** (1) Document control + liệt kê nguồn chuẩn mực và thứ tự ưu tiên (Mục 2 của kế hoạch này) + footnote về cụm “classroom” trong `topic.md`. (2) Mục đích/mục tiêu/hướng sản phẩm (§1.1–1.2) và tuyên bố “không phải classroom/project/enterprise management”. (3) Scope in/out (bảng Mục 1.3–1.4) + danh sách cấm §14. (4) Stakeholders/actors: chỉ 4 actor role tổng quát (§4) + ghi DEC-01..10 vào mục **Assumptions & Decisions**. (5) Glossary bắt buộc: phân biệt `Diagram` vs `DiagramVersion` vs `DiagramSession` vs `SessionParticipant` vs `DiagramAccess` (§5–7) — viết **trước** UC Diagram (§14.16). (6) FR nhóm theo M1–M5, mỗi FR truy vết BR-01..19; 8 diagram types khởi điểm dẫn qua Registry (§3). (7) Role–permission matrix (§4, BR-05..09, BR-19). (8) Tóm tắt quy trình nghiệp vụ (trỏ T1.2), giao diện (trỏ T1.5), NFR (trỏ T1.6). (9) Ma trận truy vết `BR→FR→UC→Interface→NFR` (khung, điền đầy đủ ở T1.7). (10) Tiêu chí nghiệm thu theo module. (11) **Open Issues register** đóng băng: auth flow (DEC-08), policy Editor snapshot/restore (DEC-03), semantic của link (DEC-04), public access (DEC-05), format import/export (DEC-08), session concurrency (DEC-06), browser matrix, các chỉ tiêu số ngoài NFR-02.
- **Đầu ra:** BRD hoàn chỉnh, mọi yêu cầu gắn nhãn CONFIRMED/PROPOSAL/DECISION.
- **Phân công gợi ý:** 1 người viết chính (Lead), 1 người phản biện ràng buộc §14, cả nhóm duyệt glossary + role matrix tại buổi plenary.
- **Done-criteria:** glossary §5–7 hoàn tất; role matrix khớp §4 từng dòng; Open Issues có chủ sở hữu và DEC tương ứng; không xuất hiện từ cấm (Classroom/Teacher/Student/Assignment/Grading/Notification).

### 5.2. T1.2-BPMN (Item 2) — Business Process Workflow

- **Mục tiêu:** mô hình hóa 5 quy trình nghiệp vụ bằng **BPMN** (chọn một notation duy nhất, ghi trong BRD); các gateway (có quyền? Viewer hay Editor? policy snapshot?) trở thành precondition/alt-flow của UC Descriptions.
- **Đầu vào:** T1.1-BRD (M1–M5, §8–9, DEC-03/06/07).
- **Đầu ra — 5 process, mỗi process gồm sơ đồ + narrative (trigger, actors, pre/post-conditions, BR trace, alt/exception flows):**
  - **BP-1 Create–Edit–AutoSave (Individual):** tạo Diagram chọn type từ registry → người tạo thành Owner (BR-01) → sửa (thêm/di chuyển/resize/rotate/xóa, text/properties, connector, style, zoom/navigate, undo/redo) → **AutoSave lưu `Diagram.content` mà không tạo version (BR-17)** → manual save/load/search.
  - **BP-2 Share & Access Control:** Owner share/invite (gồm tạo link DEC-04) → grant Viewer/Editor qua `DiagramAccess` → người được grant mở diagram (BR-04) → Owner đổi/thu hồi → server kiểm quyền ở mọi truy cập (BR-19). Rời session ≠ thu hồi quyền (BR-15) ghi rõ tại process này.
  - **BP-3 Join–Collaborate–Leave/Reconnect:** xác thực + ủy quyền → join (tạo/tái dùng đúng một session Active theo DEC-06; ghi `SessionParticipant.joinedAt/role`, BR-13/14) → presence/cursor broadcast → đồng bộ realtime tới user được ủy quyền đang kết nối (BR-16), Viewer bị chặn sửa phía server (BR-08/09) → disconnect/reconnect + khôi phục trạng thái (NFR-06) → leave ghi `leftAt`, giữ lịch sử tham gia và giữ quyền truy cập (BR-14/15).
  - **BP-4 Version Snapshot & Restore:** snapshot thủ công **hoặc theo chính sách timer/milestone (DEC-07)** tạo `DiagramVersion` → xem history/chi tiết → compare → restore theo đúng 6 bước §8.4 (BR-11/18) gồm broadcast tới participant đang active.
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
- **Phân công theo module:** Editing (UC-04/12/14/15/16) · Collaboration (UC-07/08/09/10/11/13) · Sharing (UC-18/19/21/22) · Version (UC-17/20/23/24/25) · Basic (UC-01/02/03/05/06) — một biên tập viên duy nhất giữ template + luật lowest-role.
- **Done-criteria:** 25/25 mô tả tồn tại; mỗi precondition quyền khớp role matrix của BRD; mọi gateway của BP-1..5 xuất hiện dưới dạng precondition/alt-flow.

### 5.5. T1.5-IFACE (Item 5) — Mô tả giao diện

- **Mục tiêu:** mô tả giao diện người dùng, phần mềm ngoài, phần cứng và giao tiếp liên hệ thống; đồng thời là đầu vào trực tiếp của Boundary classes (§6.2). Tên công nghệ (React/Spring Boot/WebSocket/Yjs/MySQL) tại Phase A luôn mang nhãn **PROPOSAL** (Master §12 “Recommended”) để bảo toàn tách PIM/PSM cho tới Item 9.
- **Đầu ra A — User Interfaces (mỗi UI: mục đích, role nhìn thấy, UC trace, phần tử chính, ràng buộc):**
  - UI-01 Authentication/Account (UC-01\*, DEC-08) · UI-02 Dashboard/Workspace list + Search gồm badge role theo từng diagram (UC-02/03, §4.5) · UI-03 Create-Diagram dialog: tên/mô tả + chọn `diagramType` từ registry 8 loại khởi điểm, extensible (UC-04) · UI-04 Diagram Editor: canvas, palette theo type, thao tác object, vẽ connector với connection rules, panel properties/style, zoom/navigate, undo/redo; **Viewer thấy toolbar sửa bị disable** (UC-06/12 — nhấn mạnh disable UI không thay thế server check BR-19) · UI-05 Presence/Collaboration panel: danh sách participant + `connectionStatus`, cursor từ xa, join/leave (UC-08/09/10) · UI-06 Sharing & Access panel **Owner-only**: invite, grant Viewer/Editor, đổi/thu hồi, tạo link (UC-18/19; Editor/Viewer không thấy control cấp quyền) · UI-07 Version History panel: list (`versionNumber`/creator/timestamp/description §5.3), preview, compare-two, restore kèm cảnh báo “restore tạo version mới” (UC-23/24/25) · UI-08 Import/Export dialogs (UC-15/16, DEC-08).
- **Đầu ra B — External Software:** SW-01 trình duyệt web hiện đại (NFR-07; ma trận browser cụ thể là PROPOSAL) · SW-02 Persistence Store (tên sản phẩm MySQL là PROPOSAL ở Phase A/B; ở PIM chỉ gọi “Persistence Store”) · SW-03 File/Object Storage cho snapshot/export (quyết định DB-hay-object-storage hoãn tới Item 9) · SW-04 Diagram Type Registry/plugin interface (thêm type không redesign editor, NFR-08).
- **Đầu ra C — Hardware:** HW-01 máy trạm client chuẩn (browser + bàn phím/chuột; touch/pen chỉ là PROPOSAL nếu nhóm khẳng định) · HW-02 hạ tầng hosting/mạng (không phát minh phần cứng cụ thể). Cấm bịa kiosk/máy in/máy quét.
- **Đầu ra D — Inter-system Communication:** COM-01 kênh REST HTTPS browser↔backend cho CRUD/sharing/version (PROPOSAL ở Phase A; ở PIM gọi “Request/Response API”) · COM-02 kênh realtime hai chiều cho sync/presence/cursor/join-leave/reconnect/restore-broadcast (NFR-02 <500ms, NFR-06) · COM-03 đồng bộ trạng thái đồng thời (CRDT/Yjs là PROPOSAL, “nếu phù hợp” §9 — quyết định cuối theo data model tại Item 9) · COM-04 email-invite/auth-provider là **PROPOSAL duy nhất, có thể bị loại** — Master cấm module notification (§14.13); invite bằng link/token theo DEC-04 là đường chính thức, email (nếu có) không được mô hình thành module thông báo.
- **Phân công:** vẽ UI-04/UI-07 (phức tạp nhất) cho 1 người mạnh UX, các UI còn lại chia đều; một người giữ cột CONFIRMED/PROPOSAL.
- **Done-criteria:** mỗi UC-01..25 ánh xạ ≥1 UI; mỗi interface có trace `UC+BR+NFR` và nhãn nguồn; không interface nào bịa module cấm.

### 5.6. T1.6-NFR (Item 6) — NFR và Critical Quality Attributes

- **Mục tiêu:** mang NFR-01..10 của Master §11 **nguyên văn** vào đồ án rồi vận hành hóa thành kịch bản kiểm chứng được; không bịa số liệu trình bày như xác nhận (cảnh báo §11: đây là mục tiêu khởi điểm cần kiểm chứng bằng test).
- **Đầu ra — catalogue dạng bảng** `ID | Yêu cầu (nguyên văn Master) | Cách đo/kịch bản vận hành | Trace UC/BR | Ý tưởng kiểm chứng`:

| ID | Yêu cầu | Vận hành hóa tại đồ án |
|---|---|---|
| NFR-01 | Editor phản hồi tương tác mượt | Ngưỡng đo cụ thể = PROPOSAL phải chốt khi đánh giá Item 10; kịch bản: sửa shape/cursor không giật lag trên client thường |
| NFR-02 | Độ trễ realtime **< 500ms** trong mạng ổn định (số cứng duy nhất được phép trích dẫn như CONFIRMED) | Editor sửa → mọi Viewer/Editor online nhận update; dẫn chứng tại CD-08/SEQ-08 và đánh giá Item 10 |
| NFR-03 | Hỗ trợ nhiều người sửa đồng thời | Master **không cho số** — cấm nhập số “100 người” vốn thuộc topic đấu giá trong `topic.md`. Mục tiêu số lượng cụ thể (nếu nhóm đặt) là PROPOSAL ghi riêng |
| NFR-04 | Bảo vệ dữ liệu khỏi truy cập trái phép | Mọi thao tác qua `PermissionChecker` server-side (BR-04/19); test: Viewer-write và non-Owner-share đều bị từ chối ở server, không chỉ ẩn UI |
| NFR-05 | Bảo toàn version lịch sử | Test restore-không-ghi-đè (BR-11/18): restore V2 giữa V1..V4 sinh V5, V3/V4 còn nguyên |
| NFR-06 | Phục hồi sau gián đoạn mạng tạm thời | UC-11/CD-11 reconnect + resync không mất update đã được xác nhận (kết hợp NFR-10) |
| NFR-07 | Hỗ trợ trình duyệt web hiện đại | Ma trận browser cụ thể là PROPOSAL chốt ở Phase C |
| NFR-08 | Thêm loại biểu đồ mới được | Kịch bản đăng ký type mới qua Registry mà không sửa Editor core; bằng chứng tại DCD-01/spec `DiagramTypeRegistry` |
| NFR-09 | Lưu trữ cấu trúc, sửa được | Content JSON (§5.2) round-trip load/edit/save; là nền của Content Schema (§8.5) |
| NFR-10 | Nhất quán khi sửa đồng thời | Chiến lược đồng bộ ở Item 9 (PROPOSAL CRDT hay server-ordered theo data model) + guards ở CD-08/STD-03 |

- **Critical Quality Attributes xếp hạng, mỗi cái kèm kịch bản stimulus→response:** **Q1** Real-time Performance (NFR-01/02/03) · **Q2** Security/Authorization Correctness (NFR-04, BR-08/09/19) · **Q3** Consistency & Data Integrity (NFR-05/09/10, BR-11/17/18) · **Q4** Availability/Recoverability (NFR-06) · **Q5** Extensibility (NFR-08) · **Q6** Usability/Portability (NFR-01/07). Modifiability của cấu trúc modular monolith (§12) ghi nhận là architectural driver cho Item 9.
- **Phân công:** 1 người soạn catalogue, cả nhóm chấm ranking Q1..Q6 tại plenary.
- **Done-criteria:** NFR-01..10 đủ 10/10 nguyên văn; mọi số vượt quá NFR-02 đều gắn nhãn PROPOSAL; Q1..Q6 có kịch bản cụ thể trỏ tới UC/CD.

### 5.7. T1.7-TRACE — Exit gate của Phase A

Ma trận `UC-01..25 × Module | Actor thấp nhất | BR | BP | UI/SW/COM | NFR | Entity bị chạm (chỉ 6 entity lõi)`. Checklist qua cổng: mọi BR-01..19 phủ ≥1 UC; mọi năng lực §2.1 được phủ hoặc gắn nhãn PROPOSAL/DECISION có chủ; tìm kiếm từ cấm cho kết quả rỗng; không chỗ nào đồng nhất AutoSave với Snapshot; mọi restore đều “tạo version mới”; mỗi UC đúng một actor thấp nhất. **Biên bản qua GATE-A là điều kiện tiên quyết để bắt đầu Mục 6** — không vẽ class khi UC chưa ổn định.

---

## 6. Phase B tĩnh — Static Analysis (Item 7.a)

Thứ tự thực thi của Mục 6 là **tuần tự có cổng phụ thuộc cứng**, không forward-reference tên class: D2a-03 → D2a-01 → D2a-02 → D2a-04 → D2a-05 → GATE-B1. Làm song song chỉ được áp dụng trên artefact đã đóng băng. (Đây là sửa chữa trực tiếp cho lỗi lệch danh mục `AccessController`/`AccessService` giữa các phân tích rời rạc: kế hoạch này chốt **một danh mục chuẩn duy nhất** tại D2a-05, mọi CD/STD/design chỉ được dùng tên trong danh mục đó.)

### 6.1. D2a-03 — Entity Class Diagram (7.a.2) và D2a-01 — Context Diagram (7.a.1)

- **D2a-03 (làm trước, độc lập, đóng băng tên entity):** đúng 6 box `<<entity>>`, `Diagram` đặt trung tâm; hiển thị thuộc tính theo DEC-10 (không FK trong box khái niệm, trừ ngoại lệ hiển thị `ownerId`/`currentVersionId` nghiêng-đứt nét kèm footnote); 8 association với multiplicities và nhãn đúng §6 (kể cả ràng buộc `{exactly one owner}` tại đầu Diagram của `owns`, BR-01); ghi chú “Owner không có dòng `DiagramAccess`” (§5.6), “AutoSave ≠ Snapshot (BR-17)”, “restore tạo version mới (BR-18)”. `diagramType` là giá trị thuộc tính/enum-registry-key, **không** là entity thứ 7. Footnote ánh xạ FK đầy đủ (để dành cho ERD-01): `Diagram.ownerId→User`, `Diagram.currentVersionId→DiagramVersion`, `DiagramVersion.diagramId/createdBy→Diagram/User`, `DiagramSession.diagramId→Diagram`, `SessionParticipant.sessionId/userId`, `DiagramAccess.diagramId/userId`.
- **D2a-01 (làm sau khi có ngữ liệu từ D2a-03 + T1.3):** actor `User` với chuyên biệt hóa `Viewer/Editor/Owner` nối tới box bao “DICS”, bên trong chỉ phân rã ở mức context thành 5 subsystem (§13.1/2.1) kèm flow dữ liệu có nhãn theo từng subsystem (Editing=create/edit nội dung; Storage=save/load/search/delete; Sharing=grant/revoke `DiagramAccess`; Collaboration=join/leave session/presence/cursor/sync; Version=snapshot/history/compare/restore). External system chỉ vẽ nét đứt khi có luận chứng và dùng tên PIM: “Web Browser Client”, “Persistence Store”, “Real-time Transport Channel”, “File/Object Storage (nếu có)” — **cấm** ghi tên sản phẩm (MySQL/Socket.IO) trên biểu đồ PIM này (xem quy tắc PIM tại Mục 8.6). Không nội dung lớp học ở bất kỳ đâu.
- **Done-criteria:** đếm entity = 6/6; cardinalities đối chiếu từng dòng §6; không thuật ngữ bị cấm.

### 6.2. D2a-02 — External & Boundary Class Diagram (7.a.1)

Partition hai vùng: **`<<external>>`** gồm actor `User` (cùng Viewer/Editor/Owner dưới dạng actor generalization — không phải boundary class), Web Browser Client, Persistence Store, Real-time Transport Channel, File/Object Storage (khi snapshot cần); và **`<<boundary>>`** gồm 13 boundary class, mỗi class gắn UC nó phục vụ:

`LoginSessionPage[UC-01*]` · `DiagramListWorkspacePage[UC-02/03]` · `DiagramEditorPage[UC-04/05/06/12/14]` · `DiagramTypeSelectorUI[UC-04]` · `ShareAccessSettingsUI[UC-18]` · `GrantAccessDialog[UC-18/19]` · `CollaborationSessionUI[UC-09/10/22]` · `PresencePanelUI[UC-08]` · `ParticipantCursorLayer[UC-07/08]` · `AutoSaveStatusIndicator[UC-14]` · `VersionHistoryUI[UC-23]` · `VersionCompareUI[UC-24]` · `RestoreVersionDialog[UC-25]`.

Phụ bảng ánh xạ bắt buộc (chặn lệch tên UI): UI-01→`LoginSessionPage`; UI-02→`DiagramListWorkspacePage`; UI-03→`DiagramTypeSelectorUI`; UI-04→`DiagramEditorPage`+`ParticipantCursorLayer`; UI-05→`CollaborationSessionUI`+`PresencePanelUI`; UI-06→`ShareAccessSettingsUI`+`GrantAccessDialog`; UI-07→`VersionHistoryUI`+`VersionCompareUI`+`RestoreVersionDialog`; UI-08→`DiagramEditorPage` (import/export action trên editor). Association: actor→boundary (“uses”), boundary→control (“invokes”, chiều điều hướng boundary→control). Boundary chỉ chứa thao tác hiển thị/nhập liệu, **không** logic nghiệp vụ.

### 6.3. D2a-04 — Control Classes Hierarchy Tree (7.a.3)

Cây bắt đầu gốc `DICS Control Layer`, 5 cây con theo module + 2 nút cắt ngang. Mọi nút là `<<control>>`; nút trong = coordinator/facade, nút lá = service/controller cụ thể. Giai đoạn phân tích chỉ ghi **tên + trách nhiệm một dòng** (operation chi tiết thuộc D2a-05):

- **[M1 Editing]** `DiagramEditorController` (create/open/edit/save ở tầng điều khiển) · `CanvasController` (thao tác object/connect/style/undo-redo) · `DiagramTypeRegistry` (`typeId→shapes/connectors/rules`, extensibility NFR-08) · `DiagramObjectController` (sửa thuộc tính shape/connector)
- **[M2 Storage]** `DiagramStorageService` (save/load/update/search/delete; **AutoSave persistence nằm tại `AutoSaveService` của M5 chứ không bị trùng ở đây**) · `PersistenceGateway` (tên PIM của tầng truy cập Persistence Store/file storage)
- **[M3 Sharing/Access]** `AccessService` (share/invite/grant/change/revoke, tạo + redeem link DEC-04) · `PermissionChecker` (phân giải effective role Owner/Editor/Viewer/User tích lũy, dùng bởi **mọi** module, BR-19) · `DiagramAccessController`
- **[M4 Collaboration]** `CollaborationService` (tạo?—thực tế tái dùng theo DEC-06—/join/leave `DiagramSession`) · `SessionParticipantService` (lịch sử `joinedAt/leftAt/connectionStatus`) · `SynchronizationService` (ở PIM gọi là *concurrent-state synchronization*: áp dụng + phát operation, xử lý xung đột, khôi phục khi reconnect) · `PresenceService` (danh sách participant + vị trí cursor)
- **[M5 Version]** `VersionService` (snapshot thủ công + policy DEC-07, history, compare, restore-tạo-version-mới) · `AutoSaveService` (persist trạng thái hiện tại có debounce, **không** tạo version, BR-17)
- **[Cắt ngang]** `AuthenticationController` (tài khoản/session cơ bản, UC-01\*) · `DiagramControllerFacade` (điểm vào duy nhất từ boundary; **luôn gọi `PermissionChecker` trước** khi chuyển tới control con)

Đánh dấu sao (star) các control phụ thuộc trạng thái để bàn giao sang 7.b.2: `CollaborationService`, `SessionParticipantService`, `SynchronizationService`, `AutoSaveService`, `VersionService`.

**Danh mục chuẩn duy nhất (canonical catalogue):** các tên trong cây trên là tên chính thức cho toàn bộ đồ án. Mọi tên kiểu `AccessController`, `CollaborationController`, `SynchronizationController`, `VersionController`, `AutoSaveController` xuất hiện trong nháp rời là **tên bị bãi bỏ** — không được tái sử dụng trong CD/STD/design; chúng được ánh xạ tương ứng thành `AccessService`, `CollaborationService`, `SynchronizationService`, `VersionService`, `AutoSaveService` khi hợp nhất.

### 6.4. D2a-05 — Static Analysis Class Inventory (bản hợp nhất duy nhất) + cổng GATE-B1

Bảng danh mục cột: `# | Class | Kind | Module | UC phục vụ | Trách nhiệm | Key attributes | Key operations (mức phân tích, chưa signature)`. Các hàng entity lấy đủ thuộc tính §5 (gồm cả FK trong cột attributes tại đây, dù trên biểu đồ khái niệm tuân DEC-10) và chỉ liệt kê operation bất biến miền; hàng boundary chỉ có operation hiển thị/nhập; hàng control gồm operations ứng viên, ví dụ:

- `AccessService{shareDiagram(), inviteUser(), grantAccess(), changePermission(), revokeAccess(), redeemShareLink(), resolveEffectiveRole(user,diagram)}`
- `PermissionChecker{canEdit(), canShare(), canRestore(), assertAuthorized(), isOwner/isEditor/isViewer}`
- `VersionService{createSnapshot(), createPolicySnapshot() /*DEC-07*/, listHistory(), getVersionDetail(), compare(v1,v2), restoreAsNewVersion(v) /*BR-18*/}`
- `AutoSaveService{autoSave(content) /*không tạo version, BR-17*/}`
- `CollaborationService{getOrCreateActiveSession() /*DEC-06 guard*/, joinSession(), leaveSession()}`
- `SynchronizationService{applyOperation(), broadcastOperation(), recoverStateOnReconnect(), resolveConflict()}`
- `PresenceService{updatePresence(), updateCursor()}`
- `DiagramTypeRegistry{getType(id), listTypes(), validateAgainstRules()}`
- `DiagramStorageService{save(), load(), searchOwnedAndGranted() /*DEC-05*/, deleteDiagram() /*Owner qua PermissionChecker*/}`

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
| CD-03 Open & View | UC-05/06 · User (UC-06 read-only cho Viewer) | `DiagramEditorPage→DiagramControllerFacade→PermissionChecker→DiagramAccess/Diagram.ownerId` | kiểm quyền mở theo BR-04/19 → tải `Diagram.content`; Viewer vào chế độ read-only | không quyền → từ chối server-side; private cần grant hợp lệ | — |
| CD-04 Edit Content | UC-12 · Editor | `DiagramEditorPage→CanvasController/DiagramObjectController→PermissionChecker→Diagram→SynchronizationService` | áp dụng op (add/move/resize/rotate/connect/style/undo-redo) sau khi `canEdit()` | Viewer tới được op này → bị từ chối (BR-08/09); op xung đột → STD-03 | STD-03 |
| CD-05 Share & Grant (+Redeem Link) | UC-18 · Owner | `ShareAccessSettingsUI/GrantAccessDialog→AccessService→PermissionChecker→DiagramAccess→User` | `grantAccess(permission)`, đổi quyền; tạo link(token, defaultPermission) (DEC-04) và nhánh redeem-link của User đã đăng nhập tạo `DiagramAccess` | non-Owner gọi → từ chối; link hết hạn/thu hồi/ẩn danh → từ chối | STD-02 (khi có participant bị ảnh hưởng) |
| CD-06 Change/Revoke | UC-19 · Owner | `GrantAccessDialog→AccessService→PermissionChecker→DiagramAccess` (+`CollaborationService` nếu participant đang online bị hạ quyền) | `changePermission/revokeAccess` | đúng DEC-09: buộc rời session, giữ lịch sử participant | STD-02 forced-disconnect |
| CD-07 Join Session | UC-09 (+UC-08) · Viewer | `CollaborationSessionUI→CollaborationService→PermissionChecker→DiagramSession→SessionParticipant→SessionParticipantService` | tái dùng session Active duy nhất (DEC-06), tạo `SessionParticipant(joinedAt, role=snapshot theo DEC-09, connectionStatus)` | không có quyền với diagram riêng → từ chối (BR-04) | STD-01, STD-02 |
| CD-08 Realtime Collaborative Editing | UC-13 · Editor | `DiagramEditorPage→CanvasController→SynchronizationService→PermissionChecker→PresenceService→(broadcast)` | gửi operation, kiểm quyền **từng op** (BR-19), áp dụng + broadcast tới người được ủy quyền đang kết nối (BR-16) | Viewer op bị chặn;衝 đột đồng thời → xử lý theo NFR-10/STD-03 | STD-03 |
| CD-09 Presence & Cursor | UC-08/07 · Viewer | `PresencePanelUI/ParticipantCursorLayer↔PresenceService↔SessionParticipantService` | publish/nhận presence + cursor + `connectionStatus` | participant rời → cursor/presence bị gỡ nhưng lịch sử giữ | STD-02 |
| CD-10 Leave Session | UC-10 · Viewer | `CollaborationSessionUI→CollaborationService→SessionParticipantService→SessionParticipant` | ghi `leftAt`, cập nhật connectionStatus; **không** đụng `DiagramAccess` (BR-15) | leave hai lần → idempotent/no-op | STD-01, STD-02 |
| CD-11 Reconnect & Resync | UC-11 · Viewer | `CollaborationSessionUI→SynchronizationService→SessionParticipantService→Diagram` | participant reconnect → đồng bộ lại state mới nhất, đánh dấu reconnected (NFR-06) | session đã Ended trong lúc mất kết nối → join lại theo DEC-06 | STD-01, STD-02, STD-03 |
| CD-12 AutoSave & Snapshot | UC-14/17 · Editor | `AutoSaveStatusIndicator→AutoSaveService→DiagramStorageService→Diagram` (nhánh A) và `VersionService→DiagramVersion` (nhánh B: thủ công/policy DEC-07) | **hai đường tách bạch:** A chỉ persist current content, không version (BR-17); B tạo `DiagramVersion`, cập nhật `currentVersionId`, không kích hoạt theo từng AutoSave | save thất bại → STD-04 SaveFailed + retry; Editor snapshot khi policy tắt → từ chối (DEC-03) | STD-04, STD-05 |
| CD-13 Version History | UC-23 · Editor | `VersionHistoryUI→VersionService→DiagramVersion` | liệt kê (`versionNumber/createdBy/createdAt/description`) + xem detail snapshot | Viewer truy cập UI này → server từ chối (DEC-02) | STD-05 (Idle→Viewing) |
| CD-14 Compare Versions | UC-24 · Editor | `VersionCompareUI→VersionService→DiagramVersion×2` | `compare(v1,v2)` theo Diagram Content Schema (§8.5) | hai version khác schema version → diff theo rule tương ứng | STD-05 |
| CD-15 Restore Version | UC-25 · Owner | `RestoreVersionDialog→VersionService→PermissionChecker→DiagramVersion→Diagram→SynchronizationService→PresenceService` | đúng 6 bước §8.4: verify quyền → **tạo version mới** từ snapshot → cập nhật `Diagram.content/currentVersionId` → broadcast cho participant active | Editor restore khi cờ tắt → từ chối (DEC-03); cấm ghi đè V cũ kiểm chứng bằng postcondition | STD-05, STD-03 |
| CD-16 Delete Diagram | UC-20 · Owner | `DiagramListWorkspacePage→DiagramStorageService→PermissionChecker→Diagram(+Version/Session/Access liên quan)` | xác nhận Owner → xóa Diagram và xử lý tường minh các bản ghi con (quyết định cascade được ghi trong mô tả UC-20, không vẽ ngầm) | non-Owner → từ chối; đang có session Active → xử lý/đóng session theo STD-01 | STD-01 |
| CD-17 Import | UC-15 · Editor | `DiagramEditorPage→DiagramEditorController/CanvasController→DiagramTypeRegistry→Diagram` | nạp nội dung theo schema + validate theo type rules trước khi ghi | file sai schema/rule của type → từ chối có thông báo | STD-04 (Dirty→Saving) |
| CD-18 Export | UC-16 · Editor | `DiagramEditorPage→DiagramStorageService→Diagram` | xuất nội dung hiện tại (JSON; hình ảnh là PROPOSAL DEC-08) | Viewer export khi chưa được phép theo policy → theo DEC-08 mặc định bị chặn (Editor+) | — |
| CD-19 Settings & Session Admin | UC-21/22 · Owner | `ShareAccessSettingsUI/CollaborationSessionUI→AccessService/CollaborationService→Diagram/SessionParticipant` | đổi cờ policy DEC-03, quản lý session/participant access | non-Owner → từ chối | STD-01, STD-02 |
| CD-20 Account/Session | UC-01 · User | `LoginSessionPage→AuthenticationController→User` | login/logout với email+`passwordHash` (PROPOSAL DEC-08) | đăng nhập sai → từ chối; không OAuth/social trong phạm vi | — |
| CD-21 Follow Realtime (Viewer) | UC-07 · Viewer | `DiagramEditorPage(read-only)←SynchronizationService←PresenceService` | nhận broadcast của CD-08 và áp dụng ở chế độ chỉ đọc | kênh tới Viewer không có đường gửi ngược operation sửa được | STD-03 |

**Coverage gate GATE-B2:** ma trận `UC-01..25 → CD` phải kín 25/25 (UC-14 được phủ bởi nhánh A của CD-12; UC-08 bởi CD-07/CD-09; UC-07 bởi CD-21; UC-21/22 bởi CD-19). Thiếu một ô = chưa được sang Phase C.

### 7.2. State Diagrams cho state-dependent control objects (7.b.2)

Mọi enum dưới đây được định nghĩa **một lần** tại BRD glossary + inventory và dùng nguyên văn trong CD v2, class spec và code (khi làm sản phẩm). Không tự đặt thêm giá trị trạng thái ở deliverable khác.

| STD | Đối tượng điều khiển | States | Transitions chính (kèm guard/event) |
|---|---|---|---|
| STD-01 | `DiagramSession` qua `CollaborationService` | `Created`, `Active`, `Ended` | Created→Active khi participant đầu tiên join hợp lệ (guard DEC-06: chưa có session Active khác của cùng Diagram) · Active→Ended khi participant cuối rời **hoặc** Owner đóng session qua UC-22 **hoặc** Diagram bị xóa (CD-16); ghi `endedAt` tại Ended. Không có transition Active→Created hay Ended→Active (muốn cộng tác lại phải tạo session mới) |
| STD-02 | `SessionParticipant` qua `SessionParticipantService` | `Joined`(connecting), `Connected`, `Disconnected` (tạm mất kết nối, có thể reconnect), `Left` (terminal cho bản ghi tham gia này) | Joined→Connected khi handshake realtime thành công · Connected→Disconnected khi mất kết nối · Disconnected→Connected khi reconnect trong cùng session còn Active (CD-11) · Connected/Disconnected→Left khi leave chủ động (CD-10), khi Owner đóng session, **hoặc bị buộc rời do thu hồi/hạ quyền (CD-06, DEC-09)**. `Left` giữ nguyên `leftAt` + `role` snapshot; tham gia lại tạo bản ghi participant mới, không tái sử dụng bản ghi `Left` |
| STD-03 | Synchronization qua `SynchronizationService` | `Synchronized`, `Syncing`, `ConflictResolving/Recovering` | Synchronized→Syncing khi có operation mới · Syncing→Synchronized khi broadcast tới mọi participant đủ quyền hoàn tất · Syncing→ConflictResolving khi phát hiện xung đột đồng thời (NFR-10) rồi quay về Synchronized sau khi hội tụ · Syncing→Recovering khi participant reconnect cần đồng bộ trạng thái (CD-11) rồi về Synchronized. Mọi operation trong mọi state đều qua `PermissionChecker` (BR-19) |
| STD-04 | AutoSave qua `AutoSaveService` | `Clean`, `Dirty`, `Saving`, `SaveFailed` | Clean→Dirty khi có thay đổi chưa persist · Dirty→Saving khi debounce trigger bắn · Saving→Clean khi persist `Diagram.content` thành công (**không** tạo version) · Saving→SaveFailed khi lỗi lưu trữ · SaveFailed→Dirty khi operation sửa mới tới hoặc retry thành công chuyển Saving→Clean. STD-04 không có transition nào sinh `DiagramVersion` |
| STD-05 | Version/Restore qua `VersionService` | `Idle`, `CreatingSnapshot`, `ViewingHistory`, `Comparing`, `Restoring`, `RestoreCompleted` (quay về Idle sau khi ghi nhận) | Idle→CreatingSnapshot theo UC-17/policy DEC-07 → Idle khi `DiagramVersion` mới được ghi + `currentVersionId` cập nhật · Idle→ViewingHistory (UC-23), →Comparing (UC-24) → Idle · Idle→Restoring (UC-25, guard DEC-03) → RestoreCompleted khi **version mới** đã tạo, `Diagram.content` đã cập nhật, broadcast đã gửi → Idle. Cấm transition ghi đè version đã tồn tại trong mọi state |

**Quy tắc cập nhật ngược bắt buộc:** sau khi vẽ STD-01..05, rà từng CD-01..21 và phát hành v2 với change-list (thêm guard state vào message nào, thêm/bớt message nào, đổi alt-flow nào). CD v1 được giữ làm bằng chứng vòng lặp L2 nhưng không dùng cho Item 8. Mọi giá trị enum (`DiagramSession.status`, `SessionParticipant.connectionStatus`, và các state nội bộ trên) trích dẫn nguyên văn từ bảng này.

---

## 8. Phase C — Design Modeling (Items 8–13)

### 8.1. Item 8 — Tích hợp Communication Diagrams thành kiến trúc sơ bộ (`T3-08-ARCH`)

Hợp nhất CD-01..21 **v2** thành một sơ đồ kiến trúc sơ bộ (component/package) và một bảng “class nào xuất hiện ở đâu trong kiến trúc”: các control của D2a-04 trở thành các service/component trong modular monolith (khuyên dùng theo Master §12, nhãn PROPOSAL cho tới khi Item 9 chốt), boundary trở thành các màn hình/component UI, entity trở thành domain model, `PermissionChecker` + `DiagramTypeRegistry` là hai thành phần cắt ngang duy nhất. Đầu ra kèm danh sách xung đột tích hợp phát hiện được (nếu có) và cách giải quyết — đây là đầu vào của bảng quyết định Item 9, không được bỏ qua.

### 8.2. Item 9 — Quyết định thiết kế (ADR) và chuyển đổi analysis→design

Mỗi quyết định ghi một dòng ADR: `ID | Quyết định | Các lựa chọn đã cân nhắc | Lý do chọn | Hệ quả lên biểu đồ (biểu đồ nào phải vẽ lại/vẽ mới) | Trạng thái CONFIRMED/PROPOSAL`. Các ADR bắt buộc tối thiểu:

| ADR | Nội dung phải chốt |
|---|---|
| ADR-01 | Chiến lược đồng bộ đồng thời: CRDT (ở Master gọi Yjs là PROPOSAL “nếu phù hợp”) **hay** server-ordered operations — chọn theo Diagram Content Schema (§8.5); ảnh hưởng CD-08/STD-03 ở tầng design |
| ADR-02 | Kênh giao tiếp: request/response API cho CRUD/sharing/version + kênh realtime hai chiều cho sync/presence/cursor (tên sản phẩm cụ thể chỉ xuất hiện trong PSM sau quyết định này) |
| ADR-03 | Lưu snapshot/export/import ở tầng lưu trữ chính hay object storage phụ thuộc kích thước snapshot (§12) — hệ quả trực tiếp lên VP4-DATA và `PersistenceGateway` |
| ADR-04 | Cơ chế Registry cho diagram types: đăng ký cấu hình (shapes/connectors/rules/render) dạng dữ liệu hay plugin code — phải giữ được tuyên bố “thêm type không redesign editor” (NFR-08) |
| ADR-05 | Khung frontend/canvas và backend framework (các ứng viên React+TypeScript / React Flow hoặc Konva / Spring Boot trong §12 chỉ là PROPOSAL cho tới ADR này) |
| ADR-06 | Chính sách session v1 (DEC-06) và cờ policy snapshot/restore (DEC-03) được thực thi ở tầng design ra sao |

**Biểu đồ design phải sinh ra tại Item 9:** `DCD-01` Design Class Diagram (§13.4 — tách bạch 6 domain entity khỏi service/UI class; các class ứng viên của §13.4 gồm `DiagramEditor`, `Canvas`, `DiagramObject`, `Shape`, `Connector`, `DiagramTypeRegistry`, `CollaborationService`, `VersionService`, `AccessService`, `SynchronizationService` — trong đó 5 class đầu là **bổ sung được phép** theo §13.4/Item 12, phải có justification riêng và không thay thế 6 entity lõi), `ERD-01` (đủ FK theo DEC-10 footnote + constraint: đúng một Owner mỗi Diagram, `versionNumber` duy nhất trong phạm vi một Diagram, `DiagramVersion`/`DiagramSession`/`SessionParticipant`/`DiagramAccess` mỗi bản ghi thuộc đúng một cha), và bản design của các CD/STD quan trọng đã đổi tên participant theo ADR. Bảng chuyển đổi analysis→design liệt kê từng biểu đồ Phase B: giữ nguyên / đổi tên class / tách lớp / thay bằng biểu đồ design nào.

### 8.3. Item 10 — Đánh giá thiết kế và thiết kế cải tiến

- **Ma trận đánh giá:** hàng = yếu tố thiết kế (service/component/biểu đồ), cột = Q1..Q6 + NFR-01..10 + BR then chốt (BR-08/09/17/18/19, BR-11), ô = Pass/Risk/Fail + bằng chứng (chỉ tới biểu đồ cụ thể).
- **Sáu kịch bản walkthrough bắt buộc** (mỗi kịch bản đi trên CD/SEQ v2 sau design): (1) độ trễ realtime <500ms của NFR-02 · (2) Viewer cố sửa bị server chặn BR-08/09/19 · (3) hai Editor sửa cùng một vùng đồng thời hội tụ, không mất update (NFR-10) · (4) restore không ghi đè lịch sử BR-11/18 · (5) reconnect sau gián đoạn không mất dữ liệu NFR-06 · (6) thêm một diagram type mới qua Registry mà không sửa Editor core (NFR-08).
- **Findings log + Improved Design (`T3-10-V2`):** mỗi finding có mức độ, biểu đồ bị ảnh hưởng và thay đổi đã áp dụng; toàn bộ biểu đồ thay đổi được phát hành lại với nhãn v2 và bảng delta tiền/hậu đánh giá để cải tiến là thứ kiểm chứng được, không phải viết lại lặng lẽ.

### 8.4. Item 11 — Kiến trúc theo tối thiểu 3 viewpoint (đã tiền cam kết)

| Viewpoint | Tên gói | Biểu đồ trong gói | Câu hỏi viewpoint trả lời |
|---|---|---|---|
| **VP1 — Logical** | `VP1-LOG` | `DCD-01` v2 + `T3-08-ARCH` v2 (component) | Hệ thống gồm những thành phần/lớp nào, quan hệ cấu trúc ra sao? |
| **VP2 — Process/Concurrency** | `VP2-PROC` | CD-08/CD-11/CD-15 v2 + SEQ-08/SEQ-11/SEQ-15 + STD-01..05 | Các luồng realtime, presence, sync, reconnect, restore-broadcast diễn tiến và đồng thời ra sao? |
| **VP3 — Deployment/Physical** | `VP3-DEP` | Deployment diagram: browser client ↔ backend ↔ Persistence Store/Object Storage, kênh realtime tách với kênh request/response | Phần mềm chạy ở đâu, qua mạng nào, thành phần nào nằm phía client/server? |
| **VP4 — Data/Persistence** (nộp bắt buộc theo §13.7) | `VP4-DATA` | `ERD-01` + quyết định ADR-03 về nơi lưu snapshot | Dữ liệu/bản ghi lịch sử được lưu và ràng buộc nhất quán bằng cấu trúc nào? |

Mỗi biểu đồ final được gán **đúng một** viewpoint trong register Item 13 — cấm 3 viewpoint là 3 bản copy của class diagram.

### 8.5. Item 12 — Đặc tả lớp chi tiết + Diagram Content Schema

- **Template mỗi class:** tên · stereotype/kind · viewpoint · module · attributes (kiểu/khóa/giá trị mặc định nếu có) · operations (chữ ký mức design + pre/postconditions) · associations & multiplicities · trace `UC+BR+NFR` · nhãn PIM/PSM. Đặc tả bao phủ: 6 entity (đủ thuộc tính §5), toàn bộ control trong D2a-05, 13 boundary, và 5 design class bổ sung của §13.4 (`DiagramEditor`, `Canvas`, `DiagramObject`, `Shape`, `Connector`) — mỗi class bổ sung kèm một đoạn justification theo §14.20.
- **Diagram Content Schema (subsection bắt buộc, là hợp đồng cho sync/compare/import-export):** cấu trúc JSON của `Diagram.content` và `DiagramVersion.snapshot` (object/node = shape/connector thuộc tính theo type từ `DiagramTypeRegistry`, connector gồm hai đầu nối + connection rules theo type, quy cách text/properties/style) · cách schema version được ghi và nội dung hai schema version khác nhau được so sánh/không được so sánh (nền cho CD-14 `compare`) · bất biến khi round-trip load/edit/save (NFR-09). Không có subsection này thì ADR-01 và CD-14 không thể được lập luận hợp lệ.

### 8.6. Item 13 — Phân nhóm PIM/PSM

Quy tắc PIM/PSM áp dụng ngược lên Phase B: biểu đồ Context, Entity, Boundary, CD, STD ở Phase B phải dùng tên trung lập theo nền tảng (“Persistence Store”, “Real-time Transport Channel”, “Concurrent-State Synchronization”) — tên sản phẩm cụ thể chỉ xuất hiện từ ADR của Item 9 trở đi. Register cuối `T3-13-PIMPSM`: cột `Biểu đồ final | Viewpoint | Nhóm PIM/PSM | Lý do phân loại | Được phép chứa tên sản phẩm?` cho **mọi** biểu đồ đã nộp. Định nghĩa áp dụng: PIM = mô hình độc lập nền tảng (nghiệp vụ/luồng/class khái niệm); PSM = mô hình đã buộc vào công nghệ cụ thể sau ADR (deployment với sản phẩm thật, class design chứa signature/framework type, ERD vật lý…). Một biểu đồ không được xuất hiện ở cả hai nhóm.

---

## 9. Ma trận truy vết BR-01..19 và NFR-01..10 → deliverable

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
| BR-17 | AutoSave ≠ Snapshot | BP-1/BP-4; UC-14 vs UC-17; CD-12 hai nhánh; STD-04 |
| BR-18 | Restore tạo version mới | UC-25; CD-15; STD-05; ADR tại Item 9 |
| BR-19 | Kiểm quyền phía server mọi thao tác | `PermissionChecker`; guard trong CD-03/04/06/08/15; walkthrough (2) |

| NFR | Deliverable chứng minh chính | NFR | Deliverable chứng minh chính |
|---|---|---|---|
| NFR-01 | T1.6 scenario; VP2-PROC; đánh giá Item 10 | NFR-06 | UC-11; CD-11; STD-02/03; walkthrough (5) |
| NFR-02 | CD-08/SEQ-08; Item 10 kịch bản (1) | NFR-07 | T1.5 SW-01; VP3-DEP ghi browser ở client |
| NFR-03 | CD-07/CD-08 (không số cứng ngoài PROPOSAL) | NFR-08 | `DiagramTypeRegistry`; DCD-01; kịch bản (6) |
| NFR-04 | Q2; BR-04/19 guards khắp CD | NFR-09 | Content Schema §8.5; ERD-01 |
| NFR-05 | BR-10/11/18; CD-13/15 | NFR-10 | ADR-01; CD-08; STD-03; kịch bản (3) |

---

## 10. Checklist nhất quán và cổng chất lượng (bẫy §14 theo phase)

Chạy nguyên văn tại từng cổng; bất kỳ ô “Fail” nào cũng đóng băng phase sau cho tới khi sửa. Dòng checklist viết dạng kiểm được (đếm/tìm chuỗi/ký duyệt), không dùng mỹ từ.

**GATE-A (sau Mục 5):** ☐ Tìm chuỗi cấm (`Classroom/Teacher/Student/Assignment/Grading/Attendance/Notification/Course`) trong mọi deliverable Phase A = 0 kết quả (trừ footnote BRD về `topic.md`) ☐ Đếm actor = 4, UC = 25, mỗi UC đúng 1 actor thấp nhất ☐ Mỗi BR-01..19 ≥1 UC ☐ Cụm “AutoSave không tạo version” và “restore tạo version mới” có mặt nguyên văn tại BRD/BP/UC-14/UC-17/UC-25/UI-07 ☐ Không entity thứ 7 (gồm cả `Visibility` theo DEC-05) ☐ Mọi con số ngoài “<500ms” gắn nhãn PROPOSAL ☐ DEC-01..10 được phản ánh đồng nhất.

**GATE-B1 (sau Mục 6):** ☐ Đếm entity = 6, không đường hợp nhất Diagram/Version/Session/Participant ☐ Cardinalities khớp §6 từng dòng ☐ `ownerId` không có dòng `DiagramAccess` cho Owner ☐ Boundary chỉ thao tác hiển thị, control không rỗng UC ☐ Mọi control mutating đi qua `PermissionChecker` (BR-19) ☐ Tên class đúng canonical catalogue §6.3, grep tên bị bãi bỏ = 0 ☐ Không hardcode danh sách 8 diagram types ngoài Registry ☐ Tên sản phẩm công nghệ (React/Spring Boot/Yjs/MySQL/Socket.IO) trong biểu đồ PIM = 0.

**GATE-B2 (sau Mục 7):** ☐ Ma trận UC→CD kín 25/25 ☐ Mỗi CD có đủ actor thấp nhất, alt-flow đúng BR/NFR, nhãn “State impact” ☐ STD-01..05 tồn tại, enum dùng nguyên văn bảng §7.2 ☐ CD v2 + change-list tồn tại cho từng CD bị STD chạm tới ☐ Guard DEC-06 (một session Active) và DEC-09 (forced-leave khi revoke) có mặt tại CD-06/07/08 và STD-01/02 ☐ CD-12 tách bạch hai nhánh AutoSave/Snapshot, snapshot policy DEC-07 xuất hiện ☐ CD-05 có nhánh redeem-link DEC-04 và không có đường ẩn danh.

**GATE-C (sau Mục 8, trước Mục 14):** ☐ ADR-01..06 có mặt, mỗi ADR nêu biểu đồ bị ảnh hưởng ☐ ERD-01 đủ FK + 3 constraint tại 8.2 ☐ Đánh giá Item 10 đủ ma trận + 6 walkthrough + findings log; biểu đồ v2 có delta ☐ ≥3 viewpoint khác bản chất + VP4-DATA/ERD ☐ Đặc tả Item 12 phủ 6 entity + controls + boundaries + 5 design class có justification ☐ Content Schema hiện diện và được CD-14/ADR-01 trích dẫn ☐ Register PIM/PSM phủ 100% biểu đồ final, không biểu đồ trùng hai nhóm.

---

## 11. Kế hoạch thực thi cho nhóm 4–5 người

Không ấn định ngày tháng cố định; tiến độ đo bằng **tuần/sprint tương đối** và cổng deliverable. Giả định nhịp 1 tuần/sprint với 1 buổi review plenary cuối mỗi sprint.

### 11.1. Các luồng công việc (workstreams)

| Workstream | Nội dung | Thành viên gợi ý |
|---|---|---|
| WS-A Yêu cầu nền | T1.1-BRD, T1.2-BPMN, T1.7-TRACE | 1 Lead + 1 phản biện §14 |
| WS-B Editing/Storage | UC-04/12/14/15/16, BP-1, CD-01/04/17/18 | 1–2 người |
| WS-C Collaboration | UC-07..11/13, BP-3, CD-07..11/21, STD-01..03 | 1–2 người |
| WS-D Sharing/Version | UC-17..25 (trừ 15/16), BP-2/BP-4, CD-05/06/12..15/16/19, STD-04/05 | 1–2 người |
| WS-E Tích hợp/Design | T1.5/T1.6 nhập từ các WS, D2a-05 catalogue owner, Phase C (Items 8–13), assembly báo cáo | 1 integrator (bắt buộc là một người có quyền reject tên class lạ) |

### 11.2. Chuỗi tuần tương đối (sprint)

- **Tuần 1:** WS-A viết khung BRD (glossary, role matrix, DEC register) + BP-1..5 nháp. Plenary chốt DEC-01..10. *Không* vẽ UC trước khi glossary qua.
- **Tuần 2:** T1.3-UCD + audit lowest-role; WS-B/C/D viết UC Descriptions theo module (song song, integrator giữ template). Cuối tuần: T1.5-IFACE bản nháp (UI-04/UI-07 trước).
- **Tuần 3:** hoàn tất T1.4 (25/25), T1.5, T1.6; chạy GATE-A. Nửa cuối tuần bắt đầu D2a-03 + D2a-01 trên nền UC đã ổn định.
- **Tuần 4:** D2a-02 (13 boundary + bảng ánh xạ UI) → D2a-04 (cây control) → D2a-05 đóng băng danh mục → GATE-B1. Đây là tuần “đóng băng tên” — integrator có quyền khóa catalogue.
- **Tuần 5:** CD-01..21 v1 theo workstream; coverage matrix 25/25.
- **Tuần 6:** STD-01..05 → CD v2 + change-list → GATE-B2.
- **Tuần 7:** Item 8 tích hợp kiến trúc; soạn ADR-01..06; vẽ DCD-01/ERD-01 và Content Schema.
- **Tuần 8:** Item 10 đánh giá (ma trận + 6 walkthrough) → phát hành thiết kế cải tiến v2; VP1..VP4.
- **Tuần 9:** Item 12 đặc tả chi tiết; Item 13 register PIM/PSM; assembly báo cáo theo `Template_ProjectAss`; chạy toàn bộ Mục 14 và Mục 10 lần cuối.

Các mốc trên là cột mốc phụ thuộc, không phải hạn nộp: nếu GATE-A/B chưa qua, ưu tiên sửa cổng hơn chạy theo tuần — kéo dài một tuần để catalogue nhất quán rẻ hơn vẽ lại toàn bộ CD.

### 11.3. Nhịp review

Mỗi sprint: 1 plenary review (soát checklist Mục 10 cho phase đang chạy) + peer review chéo hol deliverable của người khác + chạy grep từ cấm/tên bị bãi bỏ trước khi merge. Mọi thay đổi vào DEC-01..10 hoặc canonical catalogue phải có entry trong nhật ký thay đổi và thông báo toàn nhóm trong cùng ngày.

---

## 12. Quy ước repository và công cụ

### 12.1. Cấu trúc thư mục đề xuất

```
DiagramInteractionSystem/
  plan.md                     # tài liệu này
  DICS_Master_Project_Context.md
  topic.md
  docs/
    phase-a-requirements/     # T1.1-BRD, T1.2-BPMN, T1.4-UCDESC, T1.5-IFACE, T1.6-NFR, T1.7-TRACE
    phase-b-analysis/
      static/                 # D2a-01..06
      dynamic/                # CD-01..21 (v1,v2), SEQ-01..20, STD-01..05, ACT-01..03
    phase-c-design/           # T3-08-ARCH, DCD-01, ERD-01, T3-10-EVAL/V2, VP1..VP4, T3-12-SPEC, T3-13-PIMPSM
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
| R-03 | Nhầm AutoSave = Snapshot, restore ghi đè | Cao | Quy tắc §3.4 nguyên văn tại BP/UC/CD/UI; CD-12 hai nhánh; STD-04/05; walkthrough (4) |
| R-04 | Lệch tên class giữa các workstream (`…Controller` vs `…Service`) | Cao | Canonical catalogue §6.3 + GATE-B1 cấm tên lạ + integrator khóa danh mục Tuần 4 |
| R-05 | Thiếu CD cho UC “nhỏ” (Leave/Reconnect/Account/Import/Export/Delete) | Cao | CD-01..21 liệt kê tường minh + coverage matrix 25/25 tại GATE-B2 |
| R-06 | STD vẽ xong không truyền ngược vào CD | Trung bình–Cao | Vòng lặp L2 bắt buộc; CD v2 là đầu vào duy nhất của Item 8 (§7) |
| R-07 | Rò công nghệ cụ thể vào PIM (MySQL/Yjs…) | Trung bình | Quy tắc tên trung lập §8.6; grep tên sản phẩm tại GATE-B1; ADR giữ quyết định tại Phase C |
| R-08 | Ba viewpoint là một nội dung photocopy | Trung bình | Tiền cam kết VP1..VP4 khác câu hỏi (§8.4); register gán đúng một viewpoint/biểu đồ |
| R-09 | Bịa số NFR (kích thước người dùng, độ trễ) ngoài căn cứ | Trung bình | Chỉ NFR-02 được trích số; còn lại PROPOSAL (§5.6); cấm số 100-người của topic đấu giá |
| R-10 | UC chưa chốt (auth/link/import-export) bị đóng băng giả tạo | Trung bình | DEC-04/08 đóng băng mặc định tối thiểu có thể kiểm chứng; nhãn PROPOSAL rõ ràng; phương án loại trừ được ghi |
| R-11 | Khối lượng 25 UC + 21 CD + 5 STD vượt sức nhóm | Trung bình | Phân tầng full/standard ở T1.4 (không bỏ UC nào); workstream theo module Tuần 2/5; integrator tránh làm lại việc của các WS |
| R-12 | Template báo cáo ghi đè nội dung chuẩn | Thấp | `templates/` là ưu tiên 3, chỉ khung trình bày (Mục 2.1); không sửa template tại chỗ |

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
| 8 | Tích hợp Communication Diagrams thành kiến trúc sơ bộ | `T3-08-ARCH` | ☐ |
| 9 | Quyết định thiết kế + biến đổi biểu đồ analysis→design | ADR-01..06, `DCD-01`, `ERD-01`, bảng chuyển đổi | ☐ |
| 10 | Đánh giá thiết kế + đưa ra thiết kế cải thiện sau đánh giá | `T3-10-EVAL` (ma trận + 6 walkthrough + findings) → `T3-10-V2` | ☐ |
| 11 | Tổng kết kiến trúc với ít nhất 3 góc nhìn kèm biểu đồ theo từng góc nhìn | `VP1-LOG`, `VP2-PROC`, `VP3-DEP` (+ `VP4-DATA`) | ☐ |
| 12 | Đặc tả chi tiết các lớp đối tượng (được bổ sung lớp mới) | `T3-12-SPEC` — 6 entity, controls, boundaries, 5 design class + Content Schema | ☐ |
| 13 | Phân nhóm biểu đồ hoàn thiện thành PIM và PSM | `T3-13-PIMPSM` register phủ 100% biểu đồ final | ☐ |

**Cổng nộp bài cuối:** toàn bộ 17 dòng trên đạt ☐→☑, ba cổng GATE-A/B1/B2 và GATE-C (Mục 10) đều ký qua, và báo cáo cuối trong `docs/report/` được lắp nguyên vẹn từ các artefact này theo cấu trúc của `Template_ProjectAss` — không chứa nội dung nghiệp vụ nào ngoài những gì các artefact trên định nghĩa.