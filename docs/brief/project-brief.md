# Project Brief: Diagram Interaction System (DIS)

**Loại tài liệu:** Project brief / đầu vào COMET  
**Hệ thống:** Diagram Interaction & Collaboration System (DICS/DIS)  
**Phiên bản nguồn:** DIS Master Project Context v1.2  
**Ngôn ngữ:** Giải thích tiếng Việt; tên lớp, thực thể và API bằng tiếng Anh.

## 1. Bối cảnh

DIS là nền tảng web chỉnh sửa và cộng tác sơ đồ theo thời gian thực, lấy **Diagram** làm thực thể trung tâm. Người dùng có thể tạo, mở, chỉnh sửa, lưu, chia sẻ và cùng chỉnh sửa một sơ đồ. Hệ thống không phải là nền tảng quản lý lớp học, dự án hay tổ chức; mọi module phải phục vụ vòng đời của Diagram và tương tác quanh Diagram.

Sản phẩm hướng tới trải nghiệm tương tự draw.io nhưng tập trung vào cộng tác thời gian thực, phân quyền theo từng Diagram và quản lý phiên bản. Kiến trúc phải hỗ trợ nhiều loại sơ đồ mở rộng được, thay vì hard-code một danh sách cố định.

## 2. Mục tiêu

| ID | Mục tiêu | Tiêu chí chấp nhận |
|---|---|---|
| PB-01 | Quản lý vòng đời Diagram | Tạo, mở, sửa, lưu, xóa và tìm kiếm Diagram theo quyền |
| PB-02 | Cộng tác thời gian thực | Nhiều participant chỉnh sửa cùng Diagram; broadcast dưới 500 ms trong điều kiện mạng ổn định |
| PB-03 | Phân quyền nhất quán | Thứ bậc Owner → Editor → Viewer → User; kiểm tra quyền ở server |
| PB-04 | Toàn vẹn phiên bản | Auto Save tách khỏi Version Snapshot; restore không mất lịch sử |
| PB-05 | Mở rộng loại sơ đồ | Diagram Type Registry cho phép thêm loại mới mà không đổi editor lõi |
| PB-06 | Chống mất dữ liệu | LiveDocument trên RAM, flush có `@Version`, retry giới hạn, temp snapshot lưu DB |
| PB-07 | Phục hồi kết nối | `serverSeq`, ordered buffer, `JOIN{lastSeq}`, REPLAY hoặc RESYNC_FULL_STATE |

## 3. Phạm vi

**Trong phạm vi**

- Diagram Editing: canvas, shape, connector, text/style, zoom, undo/redo, import/export.
- Diagram Storage: danh sách, tìm kiếm, nội dung có cấu trúc, LiveDocument, flush và snapshot.
- Diagram Sharing & Access Control: chia sẻ, cấp/thu hồi quyền, link truy cập.
- Real-time Collaboration: join/leave, presence, cursor, drag ephemeral, reconnect, đồng bộ Yjs.
- Version Management: lịch sử, tạo snapshot, xem chi tiết, so sánh, restore.
- Sáu thực thể miền: `User`, `Diagram`, `DiagramVersion`, `DiagramSession`, `SessionParticipant`, `DiagramAccess`.

**Ngoài phạm vi**

- Quản lý lớp học, khóa học, bài tập, điểm danh, chấm điểm.
- Actor Teacher/Student hoặc module tổ chức.
- Thanh toán, lịch, quản trị doanh nghiệp, thông báo quản lý.
- Op-log bền hoặc bảng per-object ở v1.2; nếu cần phải trình bày như thực thể thứ bảy và được phê duyệt.

## 4. Actor và quan hệ vai trò

Thứ bậc: **Owner → Editor → Viewer → User** (mũi tên generalization trỏ về vai trò tổng quát hơn). `User` là vai trò nền cấp hệ thống; `Viewer`, `Editor`, `Owner` là vai trò theo từng Diagram.

| Actor | Quyền chính |
|---|---|
| User | Truy cập ứng dụng, xem/tìm Diagram được phép, tạo Diagram |
| Viewer | Kế thừa User; xem Diagram, theo dõi cập nhật và presence |
| Editor | Kế thừa Viewer; chỉnh sửa nội dung, cộng tác, undo/redo |
| Owner | Kế thừa Editor; chia sẻ, cấp quyền, xóa, quản lý version và session |

Mỗi Diagram có đúng một Owner. Một User có thể là Owner của Diagram này, Editor của Diagram khác và Viewer của Diagram thứ ba.

## 5. Kiến trúc ràng buộc

- Modular Monolith v1: Spring Boot + React + MySQL, cộng Node.js collaboration sidecar chạy Yjs.
- Client ↔ sidecar: WebSocket binary (Yjs sync + Awareness).
- Client ↔ Spring: REST và STOMP cho presence/flush notification.
- Một `FlushScheduler` là writer duy nhất của `Diagram.content` và `DiagramSession.tempSnapshot`.
- Per-diagram lock bảo vệ thứ tự authz → áp Y.Doc → gán `serverSeq` → ring-buffer → broadcast trước khi release.
- `Diagram.objectVersion` (`@Version`) bảo vệ ghi DB; `Diagram.serverSeq` là sequence authority duy nhất.
- Grace period 2 phút trước final flush và kết thúc session; tối đa một `DiagramVersion(source=FINAL_FLUSH)`.
- Một ACTIVE session trên mỗi Diagram được bảo đảm bằng generated column + UNIQUE index.

## 6. Sản phẩm bàn giao

1. Business Requirements Document.
2. Software Requirements Specification với 16 use case.
3. COMET Analysis Model: context, boundary/entity/control classes, sequence và communication cho từng UC, statechart, activity diagram.
4. Architecture and Detailed Design: integrated communication, preliminary/improved architecture, task architecture, component/package/class design, design sequence, deployment và ERD.
5. Bộ diagram nguồn Mermaid (`.mmd`), bản chỉnh sửa Draw.io (`.drawio`) và ảnh xuất (`.png`).

## 7. Tiêu chí thành công

- Mọi use case truy vết được từ brief → business requirement → SRS → analysis → design.
- Không có mâu thuẫn về sáu thực thể miền, thứ bậc actor hoặc quyền ghi dữ liệu.
- Realtime path không ghi trực tiếp DB; reconnect không bỏ qua gap; restore luôn tạo version mới.
- Tài liệu và sơ đồ dùng cùng một bộ thuật ngữ: `LiveDocument`, `serverSeq`, `temp snapshot`, `dirty flush`, `final flush`, `ephemeral channel`.