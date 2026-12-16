# DICS — Biểu đồ theo 5 Business Module (draw.io)

Nguồn chuẩn: `../DIS_Master_Project_Context.md` v1.2 và `../plan.md`. Tên file: `DICS-<phase>-<type>-<n>.drawio` (phase `A|B|C`). Mở bằng draw.io / diagrams.net. File CD-01..CD-20 có **2 trang**: trang 1 Communication Diagram v2, trang 2 Sequence Diagram đi kèm (SEQ tương ứng); CD-21 có 1 trang theo plan.

Thiết kế nền của bản vẽ lại: live document nằm trên RAM của collaboration sidecar, client đồng bộ bằng Yjs, snapshot tạm 5 giây là **cột DB** `DiagramSession.tempSnapshot`, FlushScheduler là single writer. Khi participant cuối rời, session vẫn `ACTIVE` qua grace 2 phút; hết grace mới final-flush, tạo tối đa một `DiagramVersion(source=FINAL_FLUSH)` nếu nội dung thay đổi, rồi `Ended`. Toàn bộ file được sinh lại từ `diagrams/_generator/` (`gen_main.py`); chạy generator trước khi sửa tay một file `.drawio` để lần sinh sau không ghi đè thay đổi thủ công.

Các biểu đồ chạy xuyên nhiều module (Use-Case, Context, Entity, Boundary, Control Tree, ARCH, DCD, ERD, EVAL, V2, VP1/VP3, PIMPSM) được lưu **một lần duy nhất** trong `00_SystemWide_CrossCutting/` — các module khác tham chiếu tới thư mục này, không nhân bản file. Bảng ở cuối trang ghi file dùng chung phục vụ MBF nào.

## Cấu trúc thư mục

```
diagrams/
  README.md (file này)
  _generator/                                   — mã nguồn sinh lại toàn bộ .drawio
  00_SystemWide_CrossCutting/                 (13 file) — dùng chung toàn hệ thống
  BM01_UserAccess_Discovery/                  (4 file)  — MBF-01
  BM02_DiagramCreation_Editing_Storage/       (7 file)  — MBF-02 + MBF-03
  BM03_DiagramSharing_AccessManagement/       (3 file)  — MBF-04
  BM04_RealtimeCollaboration_SessionManagement/ (13 file) — MBF-05 + MBF-06
  BM05_DiagramVersion_LifecycleManagement/    (10 file) — MBF-07 + MBF-08
```

| Module | Business Flows | Mục tiêu |
|---|---|---|
| BM01 — User Access & Discovery | MBF-01 | Quản lý truy cập và khám phá Diagram |
| BM02 — Diagram Creation, Editing & Storage | MBF-02 + MBF-03 | Tạo, chỉnh sửa và lưu trữ Diagram |
| BM03 — Diagram Sharing & Access Management | MBF-04 | Chia sẻ Diagram và quản lý quyền truy cập |
| BM04 — Real-time Collaboration & Session Management | MBF-05 + MBF-06 | Quản lý cộng tác và đồng bộ chỉnh sửa thời gian thực |
| BM05 — Diagram Version & Lifecycle Management | MBF-07 + MBF-08 | Quản lý phiên bản và vòng đời Diagram |

---

## BM01 — User Access & Discovery (MBF-01)

*Người dùng truy cập hệ thống, xem và tìm kiếm các Diagram mà họ có quyền khám phá.*

| File | Biểu đồ | Nội dung chính |
|---|---|---|
| `DICS-A-BP-05.drawio` | BP-5 Discover/Open/Delete (phụ) | Search owned+granted (DEC-05) → open (cold-load + overlay temp snapshot khi `lastSnapshotSeq > lastFlushedSeq`) → xóa Owner-only; phần discover/open thuộc MBF-01, phần delete thuộc MBF-08/BM05 |
| `DICS-B-CD-02.drawio` | CD-02 List & Search (UC-02/03) | WorkspacePage → Facade → PermissionChecker → Storage; owned+granted (DEC-05), không có public access ở v1 |
| `DICS-B-CD-03.drawio` | CD-03 Open & View (UC-05/06) | Kiểm quyền mở BR-04/19 → tải `Diagram.content` đã flushed, overlay `tempSnapshot` nếu có, seed `serverSeq`; chưa join nên chưa tạo/khuyên dùng live document |
| `DICS-B-CD-20.drawio` | CD-20 Account/Session (UC-01) | UC-01 được đánh dấu PROPOSAL (DEC-08) với điều kiện authentication hook |

## BM02 — Diagram Creation, Editing & Storage (MBF-02 + MBF-03)

*Tạo Diagram mới, chọn loại Diagram và thiết lập thông tin ban đầu (MBF-02); chỉnh sửa nội dung, đồng bộ field-set và flush server-side (MBF-03).*

| File | Biểu đồ | Nội dung chính |
|---|---|---|
| `DICS-A-BP-01.drawio` | BP-1 Create–Edit–AutoSave | Tạo qua Registry, người tạo thành Owner (BR-01) → sửa field-set → FlushScheduler single-writer ghi dirty flush + temp snapshot nhưng không tạo version (BR-17) |
| `DICS-B-CD-01.drawio` | CD-01 Create Diagram (UC-04) | SelectorUI → EditorController → Registry → Storage → `Diagram`; người tạo là Owner qua `ownerId`, không phát sinh dòng `DiagramAccess` cho Owner |
| `DICS-B-CD-04.drawio` | CD-04 Edit Content (UC-12) | MOVE chỉ `{objectId, x, y}`, text/style/size tách patch; merge theo field, rebase drag đang kéo, hủy drag nếu object bị xóa từ xa; undo/redo là inverse transaction có `serverSeq` mới |
| `DICS-B-CD-17.drawio` | CD-17 Import (UC-15) | Import phải qua cùng lock + `serverSeq` khi session `ACTIVE`; checkpoint ghi toàn bộ bắt buộc kèm `expectedVersion` + `expectedServerSeq`, sai lệch trả 409 |
| `DICS-B-CD-18.drawio` | CD-18 Export (UC-16) | Export đọc `Diagram.content` đã flushed, không đọc trực tiếp RAM live document; định dạng hình ảnh là PROPOSAL |
| `DICS-B-STD-04.drawio` | STD-04 AutoSave | Clean → Dirty → Flushing; timer 5 giây → SnapshotDue; grace hết → FinalFlushing. Dirty/temp không sinh `DiagramVersion` (BR-17/32) |
| `DICS-B-ACT-01.drawio` | ACT-01 Diagram Creation | Activity tinh chế từ BP-1 (Master §13.6): individual là live document một participant dùng cùng pipeline cộng tác |

> Nhánh AutoSave (UC-14) của `DICS-B-CD-12` nằm ở BM05 vì file mô hình ba đường tách bạch gồm dirty flush, temp snapshot và final-flush/manual version.

## BM03 — Diagram Sharing & Access Management (MBF-04)

*Chia sẻ Diagram, mời người dùng, cấp, thay đổi và thu hồi quyền truy cập.*

| File | Biểu đồ | Nội dung chính |
|---|---|---|
| `DICS-A-BP-02.drawio` | BP-2 Share & Access Control | Invite/grant Viewer/Editor, share link cần đăng nhập (DEC-04); server kiểm quyền mọi truy cập (BR-19); rời session không phải thu hồi quyền (BR-15) |
| `DICS-B-CD-05.drawio` | CD-05 Share, Grant & Redeem Link (UC-18) | `grantAccess` tạo `DiagramAccess`; redeem link bắt buộc đăng nhập — không cấp quyền ẩn danh (BR-04) |
| `DICS-B-CD-06.drawio` | CD-06 Change/Revoke Access (UC-19) | Đổi/thu hồi quyền phải evict membership cache RAM và force-disconnect subscription đang hoạt động tại thời điểm evict (BR-33), nhưng giữ `SessionParticipant` audit (`joinedAt`/`leftAt`/role) |

## BM04 — Real-time Collaboration & Session Management (MBF-05 + MBF-06)

*Nhiều người cùng chỉnh sửa một Diagram theo thời gian thực (MBF-05); tham gia, rời khỏi và quản lý phiên cộng tác, theo dõi người tham gia (MBF-06).*

| File | Biểu đồ | Nội dung chính |
|---|---|---|
| `DICS-A-BP-03.drawio` | BP-3 Join–Collaborate–Leave/Reconnect | JOIN `{clientId,lastSeq}` → REPLAY hoặc RESYNC; rejoin trong grace tái dùng đúng session/live document; cursor/drag là ephemeral không seq/DB |
| `DICS-B-CD-07.drawio` | CD-07 Join Session (UC-09/08) | `getOrCreateActiveSession` tái dùng session `ACTIVE` duy nhất kể cả GraceWaiting; `DiagramSession` tạo `SessionParticipant` (role snapshot DEC-09); handshake trước khi gửi op mới |
| `DICS-B-CD-08.drawio` | CD-08 Realtime Editing & Sync (UC-13) | Chuỗi canonical: membership/authz một lần hoặc cache → per-diagram lock → apply Y.Doc theo field → gán `serverSeq` → ring-buffer → broadcast trước khi nhả lock. Chỉ số 500ms ràng buộc p95 của NFR-02 khi được đo, không phải tuyên bố mọi op |
| `DICS-B-CD-09.drawio` | CD-09 Presence & Cursor (UC-08/07) | Awareness ephemeral: presence/cursor/drag 30–60/s, drop/coalesce latest-wins, chỉ commit op bền một lần khi thả drag; cursor không vào DB, không seq, không flush/version; client merge bằng rAF vào DOM overlay (BR-34/36) |
| `DICS-B-CD-10.drawio` | CD-10 Leave Session (UC-10) | Ghi `leftAt`, cập nhật `lastActiveAt`; participant cuối rời chỉ vào GraceWaiting 2 phút, session vẫn `ACTIVE`, không đụng `DiagramAccess` (BR-15) |
| `DICS-B-CD-11.drawio` | CD-11 Reconnect & Resync (UC-11) | Reconnect gửi JOIN `lastSeq`; replay từ ring-buffer nếu còn, ngược lại RESYNC_FULL_STATE; gap dùng REQUEST_REPLAY và ordered-buffer/dedupe |
| `DICS-B-CD-21.drawio` | CD-21 Follow Realtime — Viewer (UC-07) | Viewer nhận durable stream qua SynchronizationService và ephemeral cursor tách riêng; op sửa bị chặn server-side, không chỉ ẩn UI (1 trang) |
| `DICS-B-STD-01.drawio` | STD-01 DiagramSession | Created → Active (gồm GraceWaiting) → Ended; Ended chỉ qua grace-end/force-end/delete sau khi flush/evict đúng thứ tự |
| `DICS-B-STD-02.drawio` | STD-02 SessionParticipant | Joined → Connected ⇄ Disconnected → Left; Left giữ audit, tham gia lại tạo bản ghi mới |
| `DICS-B-STD-03.drawio` | STD-03 Synchronization | Synchronized ⇄ Syncing ⇄ Buffering ⇄ GapDetected/Replaying/Resyncing; conflict cùng field dùng Yjs merge + rebase. Ring-buffer bound là PROPOSAL sizing tại ADR-01 |
| `DICS-B-ACT-02.drawio` | ACT-02 Joining Session | Activity tinh chế từ BP-3/CD-07: reuse ACTIVE+grace → membership cache → JOIN handshake → REPLAY/RESYNC |
| `DICS-B-ACT-03.drawio` | ACT-03 Collaborative Editing | Activity tinh chế từ BP-3/CD-08: lock/apply/seq/broadcast-in-lock, receiver xử lý gap/rebase, sau đó flush async |
| `DICS-C-VP2-PROC.drawio` | VP2 Process/Concurrency Viewpoint | Chuỗi lock/seq/broadcast, JOIN replay/resync, 3 lớp flush và kênh ephemeral (MBF-05/06) |

## BM05 — Diagram Version & Lifecycle Management (MBF-07 + MBF-08)

*Tạo, xem, so sánh và khôi phục các phiên bản (MBF-07); mở, cập nhật thông tin, quản lý và xóa Diagram (MBF-08).*

| File | Biểu đồ | Nội dung chính |
|---|---|---|
| `DICS-A-BP-04.drawio` | BP-4 Snapshot & Restore | Snapshot thủ công/policy (DEC-07) và nhánh hệ thống grace-end → FINAL_FLUSH; temp snapshot 5 giây không xuất hiện trong history; restore luôn tạo version mới (BR-11/18) |
| `DICS-B-CD-12.drawio` | CD-12 AutoSave & Snapshot (UC-14/17) | Ba đường tách bạch: (A) dirty flush debounce 250–1000ms ghi `Diagram.content` bằng `@Version`+retry, không version; (B) temp snapshot 5 giây vào cột `tempSnapshot`, không version; (C) FINAL_FLUSH tối đa 1 khi grace hết nếu nội dung đổi; (D) MANUAL snapshot qua VersionService. FlushScheduler là writer duy nhất |
| `DICS-B-CD-13.drawio` | CD-13 Version History (UC-23) | Liệt kê/chi tiết version cho Editor+ (DEC-02); dirty/temp không nằm trong history |
| `DICS-B-CD-14.drawio` | CD-14 Compare Versions (UC-24) | `compare(v1,v2)` so sánh theo Diagram Content Schema |
| `DICS-B-CD-15.drawio` | CD-15 Restore Version (UC-25) | Đúng 6 bước §8.4: authority + guard → load snapshot → khóa theo diagram nếu ACTIVE → áp qua flush/broadcast → tạo version RESTORE mới → cập nhật `currentVersionId`; version cũ giữ nguyên |
| `DICS-B-CD-16.drawio` | CD-16 Delete Diagram (UC-20) | Owner-only; trong lock theo diagram: force final-flush → Ended/evict → xóa Diagram và các con tường minh (versions, sessions, participants, accesses) |
| `DICS-B-CD-19.drawio` | CD-19 Settings & Session Admin (UC-21/22) | Cập nhật thông tin/cờ policy (MBF-08, chính); force-end session phải force-flush trước khi đóng (MBF-06, phụ) |
| `DICS-B-STD-05.drawio` | STD-05 Version/Restore | Idle, CreatingSnapshot, ViewingHistory, Comparing, Restoring, RestoreCompleted; bốn đường tạo version là MANUAL, policy MANUAL, FINAL_FLUSH, RESTORE |
| `DICS-B-ACT-04.drawio` | ACT-04 Version Restoration | Activity tinh chế từ BP-4/CD-15 với guard DEC-03 |
| `DICS-C-VP4-DATA.drawio` | VP4 Data/Persistence Viewpoint | LiveDocument RAM (không có bảng) → FlushScheduler single writer → `diagrams` đã flushed / `diagram_sessions.tempSnapshot` / `diagram_versions.source`; crash-loss bound ≤ cửa sổ debounce khi flush khỏe, ≤5 giây chỉ khi temp 5 giây thành công |

## 00 — SystemWide / Cross-Cutting (dùng chung, không nhân bản)

| File | Biểu đồ | Phục vụ MBF | COMET |
|---|---|---|---|
| `DICS-A-UC-01.drawio` | Use-Case Diagram (4 actor xếp chồng, 25 UC gắn role thấp nhất) | MBF-01..08 | Item 3 |
| `DICS-B-D2a-01.drawio` | Context Diagram | MBF-01..08 | 7.a.1 |
| `DICS-B-D2a-02.drawio` | External & Boundary Class (13 boundary) | MBF-01..08 | 7.a.1 |
| `DICS-B-D2a-03.drawio` | Entity Class Diagram (6 entity) | MBF-01..08 | 7.a.2 |
| `DICS-B-D2a-04.drawio` | Control Hierarchy Tree (M1–M5 + cắt ngang) | MBF-01..08 | 7.a.3 |
| `DICS-C-ARCH-01.drawio` | Preliminary Architecture | MBF-01..08 | Item 8 |
| `DICS-C-DCD-01.drawio` | Design Class Diagram | MBF-01..08 | Item 9 |
| `DICS-C-ERD-01.drawio` | ERD vật lý (PK/FK, UNIQUE, INDEX, cột v1.2) | MBF-01..08 | Item 9 |
| `DICS-C-EVAL-01.drawio` | Evaluation Matrix + 8 walkthrough | MBF-01..08 | Item 10 |
| `DICS-C-V2-01.drawio` | Improved Design v1→v2 | MBF-01..08 | Item 10 |
| `DICS-C-VP1-LOG.drawio` | VP1 Logical Viewpoint | MBF-01..08 | Item 11 |
| `DICS-C-VP3-DEP.drawio` | VP3 Deployment Viewpoint (PSM) | MBF-01..08 | Item 11 |
| `DICS-C-PIMPSM-01.drawio` | PIM/PSM Register | MBF-01..08 | Item 13 |

## Ma trận tham chiếu chéo BM ↔ MBF ↔ File

| MBF | Module chính | File chính (nằm ở thư mục module) | File dùng chung liên quan |
|---|---|---|---|
| MBF-01 User Access & Diagram Discovery | BM01 | BP-05, CD-02, CD-03, CD-20 | UC-01, D2a-01/02/03 |
| MBF-02 Create Diagram | BM02 | BP-01, CD-01, ACT-01 | UC-01, D2a-03 |
| MBF-03 Edit & Save Diagram | BM02 | BP-01, CD-04, CD-17, CD-18, STD-04 | CD-12 (ba đường ở BM05), DCD-01 |
| MBF-04 Sharing & Access Management | BM03 | BP-02, CD-05, CD-06 | CD-19 (phụ, ở BM05), ARCH-01 |
| MBF-05 Real-time Collaborative Editing | BM04 | BP-03, CD-08, CD-09, CD-21, ACT-03, VP2-PROC | STD-03, ARCH-01 |
| MBF-06 Collaboration Session Management | BM04 | BP-03, CD-07, CD-10, CD-11, ACT-02 | CD-19 (phụ, ở BM05), STD-01/02 |
| MBF-07 Diagram Version Management | BM05 | BP-04, CD-12, CD-13, CD-14, CD-15, STD-05, ACT-04, VP4-DATA | VP2-PROC (restore broadcast) |
| MBF-08 Diagram Lifecycle Management | BM05 | CD-16, CD-19 | BP-05 + CD-03 (ở BM01), ERD-01 |

## Quy tắc nhất quán cho mọi file

- Chỉ 6 entity lõi; không hợp nhất `Diagram`/`DiagramVersion`/`DiagramSession`/`SessionParticipant`; Owner qua `Diagram.ownerId` (không dòng `DiagramAccess` thừa).
- Live document chỉ sống trên RAM của sidecar; DB nhận qua FlushScheduler. Dirty flush và temp snapshot không tạo version (BR-17/32); restore luôn tạo version mới (BR-18).
- Transaction bền đi qua authz callback/membership cache trong per-diagram lock, được cấp đúng một `serverSeq` khi được chấp nhận và broadcast trước khi nhả lock; transaction bị từ chối không có seq/không broadcast.
- Kiểm quyền phía server ở mọi thao tác (BR-19) — tình trạng read-only trên UI không thay thế server. Presence/cursor/drag dùng kênh ephemeral Awareness: không DB, không seq, không kích hoạt flush/version.
- Phase A/B (PIM) dùng tên trung lập (ví dụ "Persistence Store", "Collaboration Sidecar", "LiveDocument Store"); tên sản phẩm chỉ ở Phase C PSM kèm nhãn PROPOSAL/ADR liên quan.
- Không có khái niệm lớp học/Teacher/Student trong bất kỳ biểu đồ nào (Master §14.1, §14.13–14.14).

*50 file, 70 trang (đã kiểm chứng XML hợp lệ, đủ 50 file và các cạnh không treo). File `textholder.txt` gốc được giữ ở thư mục gốc `diagrams/`.*
