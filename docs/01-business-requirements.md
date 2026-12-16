# Diagram Interaction System: Business Requirements

Truy vết use case giữa các tài liệu: [00 · Use case traceability](00-brief-traceability.md#use-case-traceability).

## 1. Mục đích và bối cảnh

DIS cung cấp một môi trường web để một người hoặc nhiều người cùng tạo, chỉnh sửa, lưu, chia sẻ và quản lý lịch sử của sơ đồ. Bài toán nghiệp vụ không nằm ở quản lý người dùng hay tổ chức, mà ở việc bảo đảm **Diagram** luôn là nguồn sự thật trung tâm: ai được xem, ai được sửa, thay đổi nào đã được đồng bộ, trạng thái nào đã được lưu bền, và phiên bản nào có thể khôi phục.

Điểm khó nhất là cộng tác đồng thời. Hai Editor có thể sửa cùng một object, một Viewer có thể đang theo dõi, đường mạng có thể đứt giữa lúc broadcast và flush, và một Owner có thể thu hồi quyền trong khi session vẫn mở. Hệ thống phải phân biệt rõ trạng thái sống trên RAM với trạng thái đã flush xuống DB, đồng thời không biến Auto Save thành Version Snapshot.

## 2. Stakeholders

| Stakeholder | Trách nhiệm | Quan tâm chính |
|---|---|---|
| User | Người đã đăng nhập dùng workspace | Tìm thấy Diagram mình được phép truy cập và tạo Diagram mới nhanh |
| Viewer | Người được chia sẻ quyền đọc | Xem nội dung, theo dõi cập nhật và presence mà không sửa được dữ liệu |
| Editor | Người được phép chỉnh sửa | Thao tác mượt, không mất dữ liệu, không bị ghi đè khi cộng tác |
| Owner | Người sở hữu Diagram | Kiểm soát chia sẻ, quyền, phiên bản, session và việc xóa Diagram |
| Nhóm phát triển | Xây dựng frontend, backend, sidecar và migration | Mô hình sáu thực thể nhất quán, kiến trúc rõ ràng, kiểm thử được |
| Vận hành hệ thống | Triển khai, giám sát, phục hồi | Metrics, load test, fault test, khả năng phục hồi sau reconnect |
| Bảo mật và kiểm toán | Đánh giá phân quyền và dấu vết | Kiểm tra quyền ở server, audit join/leave, không lộ Diagram riêng tư |
| Giảng viên/Người đánh giá | Nghiệm thu học thuật | Tài liệu COMET đầy đủ, UML hợp lệ, truy vết và quyết định thiết kế có lý do |

## 3. Mục tiêu nghiệp vụ

| ID | Mục tiêu | Tiêu chí nghiệm thu |
|---|---|---|
| BO-01 | Lấy Diagram làm trung tâm | Mọi module chính đều gắn với vòng đời của Diagram; không có module lớp học/dự án |
| BO-02 | Cho đúng người làm đúng việc | Owner có toàn quyền trên Diagram của mình; Editor chỉ sửa nội dung; Viewer chỉ đọc; User chỉ truy cập tài nguyên được phép |
| BO-03 | Cộng tác không mất cập nhật | Hai thay đổi khác field hội tụ; cùng field theo Yjs; gap được phát hiện và replay/resync, không áp lệch thứ tự |
| BO-04 | Tách rõ các mức lưu | Broadcast RAM, dirty flush, temp snapshot và final flush/version là bốn khái niệm khác nhau và có metric riêng |
| BO-05 | Bảo toàn lịch sử | Restore không xóa version cũ; mỗi lần restore tạo version mới ở trạng thái RESTORE |
| BO-06 | Mở rộng loại sơ đồ | Thêm loại mới qua registry mà không sửa luồng cốt lõi của editor |
| BO-07 | Phục hồi sau sự cố mạng | Client reconnect bằng `JOIN{lastSeq}`; nhận REPLAY hoặc RESYNC_FULL_STATE trước khi gửi op mới |

## 4. Phạm vi

**Trong phạm vi:** tạo/mở/xem/sửa/xóa/tìm kiếm Diagram; chia sẻ và phân quyền; cộng tác realtime; presence/cursor; quản lý session; lịch sử và khôi phục version; các cơ chế lưu RAM/DB và phục hồi kết nối đi kèm.

**Ngoài phạm vi:** quản lý lớp học, khóa học, bài tập, chấm điểm, điểm danh; actor Teacher/Student; thanh toán; lịch; quản trị doanh nghiệp; op-log bền ở v1.2 (nếu thêm phải là đề xuất thực thể thứ bảy được duyệt).

## 5. Quy trình nghiệp vụ

1. **Tạo và chỉnh sửa cá nhân.** User mở workspace, tạo Diagram hoặc mở Diagram được phép, chọn loại sơ đồ, thêm/move/resize/text/style/connect object. Editor gửi thay đổi theo field; server xác thực quyền, áp vào LiveDocument, cấp `serverSeq`, broadcast và để `FlushScheduler` ghi DB bất đồng bộ.
2. **Chia sẻ và kiểm soát truy cập.** Owner mời User, cấp Viewer/Editor, đổi hoặc thu hồi quyền. Server kiểm tra Owner, ghi `DiagramAccess`, làm mới membership cache và chặn ephemeral của người đã bị thu hồi.
3. **Tham gia và cộng tác.** Editor join session; hệ thống tái sử dụng ACTIVE session nếu còn grace, hoặc tạo session mới. Participant thực hiện handshake `lastSeq`, nhận REPLAY/RESYNC, rồi mới gửi transaction mới.
4. **Rời phiên và kết thúc.** Khi participant cuối rời, session còn ACTIVE trong grace 2 phút. Rejoin sẽ hủy đóng; hết grace thì final flush, tối đa một `FINAL_FLUSH` version nếu nội dung đổi, xóa temp snapshot, đánh dấu ENDED và evict LiveDocument sạch.
5. **Quản lý phiên bản.** Owner xem lịch sử, tạo snapshot thủ công hoặc restore version cũ. Restore tạo một version RESTORE mới, cập nhật Diagram hiện tại và broadcast trạng thái đã khôi phục cho participant đang mở.

![Quy trình nghiệp vụ Diagram Interaction System](../diagrams/requirements/business-process.png)

Hình 1. Pool BPMN của vòng đời Diagram: user/editor/owner, web client, Spring services, collaboration sidecar và persistence. [Open image](../diagrams/requirements/business-process.png).

## 6. Yêu cầu nghiệp vụ

| ID | Kết quả nghiệp vụ bắt buộc | Use case |
|---|---|---|
| BRQ-01 | Người dùng chỉ thấy Diagram mình sở hữu hoặc được cấp quyền; tìm kiếm cũng bị giới hạn theo quyền. | [UC-01](02-software-requirements.md#uc-01-access-workspace-and-search-diagrams), [UC-12](02-software-requirements.md#uc-12-delete-diagram) |
| BRQ-02 | Mỗi Diagram có đúng một Owner; người tạo trở thành Owner; một User có thể tạo nhiều Diagram. | [UC-02](02-software-requirements.md#uc-02-create-diagram) |
| BRQ-03 | Owner quản lý chia sẻ và quyền theo từng Diagram; quyền được kiểm tra ở server. | [UC-03](02-software-requirements.md#uc-03-open-and-view-diagram), [UC-11](02-software-requirements.md#uc-11-share-diagram-and-manage-access) |
| BRQ-04 | Thay đổi hợp lệ được đồng bộ cho mọi participant được phép, theo `serverSeq`; gap phải replay/resync. | [UC-04](02-software-requirements.md#uc-04-follow-live-updates-and-presence), [UC-05](02-software-requirements.md#uc-05-edit-diagram-content), [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time), [UC-08](02-software-requirements.md#uc-08-undo-and-redo-edit), [UC-10](02-software-requirements.md#uc-10-reconnect-and-resynchronize) |
| BRQ-05 | Session và participant được ghi nhận trung thực; join/leave có timestamp; rời session không thu hồi DiagramAccess. | [UC-06](02-software-requirements.md#uc-06-join-collaboration-session), [UC-09](02-software-requirements.md#uc-09-leave-collaboration-session), [UC-16](02-software-requirements.md#uc-16-manage-collaboration-session) |
| BRQ-06 | Xung đột được xử lý theo field bằng Yjs; thao tác đang kéo được rebase hoặc hủy sạch nếu object bị xóa từ xa. | [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time) |
| BRQ-07 | Auto Save và Version Snapshot tách biệt; lịch sử version bền vững và xem được bởi Owner. | [UC-13](02-software-requirements.md#uc-13-create-version-snapshot), [UC-14](02-software-requirements.md#uc-14-view-version-history) |
| BRQ-08 | Restore dựa trên snapshot được chọn nhưng tạo version mới, không sửa/xóa version cũ. | [UC-15](02-software-requirements.md#uc-15-restore-diagram-version) |
| BRQ-09 | Khi participant cuối rời, grace 2 phút quyết định kết thúc; final flush chỉ tạo tối đa một version nếu nội dung đổi. | [UC-09](02-software-requirements.md#uc-09-leave-collaboration-session), [UC-16](02-software-requirements.md#uc-16-manage-collaboration-session) |
| BRQ-10 | Viewer chỉ đọc; Editor/Owner mới được sửa; quyền hiệu lực là cao nhất theo thứ bậc tích lũy. | [UC-03](02-software-requirements.md#uc-03-open-and-view-diagram), [UC-05](02-software-requirements.md#uc-05-edit-diagram-content) |
| BRQ-11 | Cursor, drag và presence là ephemeral; không DB, không `serverSeq`, không replay/flush. | [UC-04](02-software-requirements.md#uc-04-follow-live-updates-and-presence), [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time) |
| BRQ-12 | Mọi thay đổi nghiệp vụ phải quy được về người thực hiện và được kiểm tra quyền ở server. | Tất cả UC |
| BRQ-13 | Hệ thống chịu được 100 WebSocket client đồng thời với tiêu chí gap/lost transaction bằng 0 trong load test đã công bố. | [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time), [UC-10](02-software-requirements.md#uc-10-reconnect-and-resynchronize) |

## 7. Tài liệu tham chiếu

- [DIS Master Project Context](../DIS_Master_Project_Context.md)
- [Project brief](brief/project-brief.md)
- [Software Requirements Specification](02-software-requirements.md)
- [Analysis Model](03-analysis-model.md)
- [Architecture and Detailed Design](04-architecture-design.md)