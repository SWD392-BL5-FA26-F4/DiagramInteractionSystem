# DICS — Biểu đồ theo 5 Business Module (draw.io)

Nguồn chuẩn: `../DICS_Master_Project_Context.md` v1.1 và `../plan.md`. Tên file: `DICS-<phase>-<type>-<n>.drawio` (phase `A|B|C`). Mở bằng draw.io / diagrams.net. File CD-01..CD-20 có **2 trang**: trang 1 Communication Diagram v2, trang 2 Sequence Diagram đi kèm (SEQ tương ứng); CD-21 có 1 trang theo plan.

Các biểu đồ chạy xuyên nhiều module (Use-Case, Context, Entity, Boundary, Control Tree, ARCH, DCD, ERD, EVAL, V2, VP1/VP3, PIMPSM) được lưu **một lần duy nhất** trong `00_SystemWide_CrossCutting/` — các module khác tham chiếu tới thư mục này, không nhân bản file. Bảng ở cuối trang ghi file dùng chung phục vụ MBF nào.

## Cấu trúc thư mục

```
diagrams/
  README.md (file này)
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
| `DICS-A-BP-05.drawio` | BP-5 Discover/Open/Delete (phụ) | Search owned+granted (DEC-05) → open → xóa Owner-only; phần discover/open thuộc MBF-01, phần delete thuộc MBF-08/BM05 |
| `DICS-B-CD-02.drawio` | CD-02 List & Search (UC-02/03) | WorkspacePage → Facade → PermissionChecker → Storage; không có public access ở v1 (DEC-05) |
| `DICS-B-CD-03.drawio` | CD-03 Open & View (UC-05/06) | Kiểm quyền mở BR-04/19 → tải `Diagram.content`; Viewer read-only (phục vụ MBF-08 ở nhánh lifecycle) |
| `DICS-B-CD-20.drawio` | CD-20 Account/Session (UC-01) | Login/logout email+passwordHash — PROPOSAL DEC-08 |

## BM02 — Diagram Creation, Editing & Storage (MBF-02 + MBF-03)

*Tạo Diagram mới, chọn loại Diagram và thiết lập thông tin ban đầu (MBF-02); chỉnh sửa nội dung và tự động lưu thay đổi (MBF-03).*

| File | Biểu đồ | Nội dung chính |
|---|---|---|
| `DICS-A-BP-01.drawio` | BP-1 Create–Edit–AutoSave | Tạo (Registry type, người tạo thành Owner BR-01) → sửa → AutoSave ≠ version (BR-17) |
| `DICS-B-CD-01.drawio` | CD-01 Create Diagram (UC-04) | SelectorUI → EditorController → Registry → Storage → `Diagram` |
| `DICS-B-CD-04.drawio` | CD-04 Edit Content (UC-12) | Canvas/ObjectController → `canEdit()` → Diagram/Sync; undo/redo local, không broadcast |
| `DICS-B-CD-17.drawio` | CD-17 Import (UC-15) | Registry validate schema/rules trước khi ghi (DEC-08) |
| `DICS-B-CD-18.drawio` | CD-18 Export (UC-16) | Editor+ xuất JSON; hình ảnh là PROPOSAL (DEC-08) |
| `DICS-B-STD-04.drawio` | STD-04 AutoSave | Clean ⇄ Dirty ⇄ Saving ⇄ SaveFailed — không transition nào sinh version |
| `DICS-B-ACT-01.drawio` | ACT-01 Diagram Creation | Activity tinh chế từ BP-1 (Master §13.6) |

> Nhánh AutoSave (UC-14) của `DICS-B-CD-12` nằm ở BM05 (xem ghi chú dưới) vì file đó mô hình hai đường AutoSave/Snapshot trong cùng một tương tác.

## BM03 — Diagram Sharing & Access Management (MBF-04)

*Chia sẻ Diagram, mời người dùng, cấp, thay đổi và thu hồi quyền truy cập.*

| File | Biểu đồ | Nội dung chính |
|---|---|---|
| `DICS-A-BP-02.drawio` | BP-2 Share & Access Control | Invite/grant Viewer/Editor, share link (DEC-04), server check mọi truy cập (BR-19); rời session ≠ thu hồi quyền (BR-15) |
| `DICS-B-CD-05.drawio` | CD-05 Share, Grant & Redeem Link (UC-18) | `grantAccess` / `createShareLink` / `redeemShareLink` — redeem bắt buộc đăng nhập, không ẩn danh (BR-04) |
| `DICS-B-CD-06.drawio` | CD-06 Change/Revoke Access (UC-19) | Đổi/thu hồi quyền; participant đang online bị hạ quyền bị buộc rời session nhưng giữ lịch sử (DEC-09) |

## BM04 — Real-time Collaboration & Session Management (MBF-05 + MBF-06)

*Nhiều người cùng chỉnh sửa một Diagram theo thời gian thực (MBF-05); tham gia, rời khỏi và quản lý phiên cộng tác, theo dõi người tham gia (MBF-06).*

| File | Biểu đồ | Nội dung chính |
|---|---|---|
| `DICS-A-BP-03.drawio` | BP-3 Join–Collaborate–Leave/Reconnect | Join (một session Active DEC-06) → presence/cursor → sync → leave/reconnect |
| `DICS-B-CD-07.drawio` | CD-07 Join Session (UC-09/08) | `getOrCreateActiveSession` → tạo `SessionParticipant` (role snapshot DEC-09) |
| `DICS-B-CD-08.drawio` | CD-08 Realtime Editing & Sync (UC-13) | Kiểm quyền từng op (BR-19) → apply → broadcast (BR-16), mục tiêu <500ms (NFR-02) |
| `DICS-B-CD-09.drawio` | CD-09 Presence & Cursor (UC-08/07) | PresenceService ↔ SessionParticipantService |
| `DICS-B-CD-10.drawio` | CD-10 Leave Session (UC-10) | Ghi `leftAt`; **không** đụng `DiagramAccess` (BR-15) |
| `DICS-B-CD-11.drawio` | CD-11 Reconnect & Resync (UC-11) | `recoverStateOnReconnect` (NFR-06), hội tụ không mất update (NFR-10) |
| `DICS-B-CD-21.drawio` | CD-21 Follow Realtime — Viewer (UC-07) | Kênh một chiều từ CD-08 tới Viewer read-only (1 trang) |
| `DICS-B-STD-01.drawio` | STD-01 DiagramSession | Created → Active → Ended |
| `DICS-B-STD-02.drawio` | STD-02 SessionParticipant | Joined → Connected ⇄ Disconnected → Left |
| `DICS-B-STD-03.drawio` | STD-03 Synchronization | Synchronized ⇄ Syncing ⇄ ConflictResolving / Recovering |
| `DICS-B-ACT-02.drawio` | ACT-02 Joining Session | Activity tinh chế từ BP-3/CD-07 |
| `DICS-B-ACT-03.drawio` | ACT-03 Collaborative Editing | Activity tinh chế từ BP-3/CD-08 |
| `DICS-C-VP2-PROC.drawio` | VP2 Process/Concurrency Viewpoint | Luồng realtime/reconnect đồng thời (MBF-05/06); nhánh restore-broadcast phục vụ MBF-07 |

## BM05 — Diagram Version & Lifecycle Management (MBF-07 + MBF-08)

*Tạo, xem, so sánh và khôi phục các phiên bản (MBF-07); mở, cập nhật thông tin, quản lý và xóa Diagram (MBF-08).*

| File | Biểu đồ | Nội dung chính |
|---|---|---|
| `DICS-A-BP-04.drawio` | BP-4 Snapshot & Restore | Snapshot thủ công/policy (DEC-07) → restore tạo version **mới** (BR-11/18) |
| `DICS-B-CD-12.drawio` | CD-12 AutoSave & Snapshot (UC-14/17) | Hai đường tách bạch: A AutoSave không version (BR-17, MBF-03) / B Snapshot tạo `DiagramVersion` (MBF-07) — lưu ở BM05 |
| `DICS-B-CD-13.drawio` | CD-13 Version History (UC-23) | Liệt kê/chi tiết version (Editor+ per DEC-02) |
| `DICS-B-CD-14.drawio` | CD-14 Compare Versions (UC-24) | `compare(v1,v2)` theo Diagram Content Schema |
| `DICS-B-CD-15.drawio` | CD-15 Restore Version (UC-25) | 6 bước §8.4: tạo version mới → cập nhật content → broadcast; V3/V4 giữ nguyên khi restore V2 |
| `DICS-B-CD-16.drawio` | CD-16 Delete Diagram (UC-20) | Owner-only; xử lý tường minh Version/Session/Access con (MBF-08) |
| `DICS-B-CD-19.drawio` | CD-19 Settings & Session Admin (UC-21/22) | Cập nhật thông tin/cờ policy (MBF-08, chính); quản lý session phía Owner (MBF-06, phụ) |
| `DICS-B-STD-05.drawio` | STD-05 Version/Restore | Idle, CreatingSnapshot, ViewingHistory, Comparing, Restoring, RestoreCompleted |
| `DICS-B-ACT-04.drawio` | ACT-04 Version Restoration | Activity tinh chế từ BP-4/CD-15 |
| `DICS-C-VP4-DATA.drawio` | VP4 Data/Persistence Viewpoint | `Diagram.content` hiện tại vs `DiagramVersion` bất biến; quyết định lưu snapshot (ADR-03) |

## 00 — SystemWide / Cross-Cutting (dùng chung, không nhân bản)

| File | Biểu đồ | Phục vụ MBF | COMET |
|---|---|---|---|
| `DICS-A-UC-01.drawio` | Use-Case Diagram (4 actor, 25 UC) | MBF-01..08 | Item 3 |
| `DICS-B-D2a-01.drawio` | Context Diagram | MBF-01..08 | 7.a.1 |
| `DICS-B-D2a-02.drawio` | External & Boundary Class (13 boundary) | MBF-01..08 | 7.a.1 |
| `DICS-B-D2a-03.drawio` | Entity Class Diagram (6 entity) | MBF-01..08 | 7.a.2 |
| `DICS-B-D2a-04.drawio` | Control Hierarchy Tree (M1–M5 + cắt ngang) | MBF-01..08 | 7.a.3 |
| `DICS-C-ARCH-01.drawio` | Preliminary Architecture (tích hợp CD v2) | MBF-01..08 | Item 8 |
| `DICS-C-DCD-01.drawio` | Design Class Diagram | MBF-01..08 | Item 9 |
| `DICS-C-ERD-01.drawio` | ERD vật lý (PK/FK, UNIQUE) | MBF-01..08 | Item 9 |
| `DICS-C-EVAL-01.drawio` | Evaluation Matrix + 6 walkthrough | MBF-01..08 | Item 10 |
| `DICS-C-V2-01.drawio` | Improved Design v1→v2 | MBF-01..08 | Item 10 |
| `DICS-C-VP1-LOG.drawio` | VP1 Logical Viewpoint | MBF-01..08 | Item 11 |
| `DICS-C-VP3-DEP.drawio` | VP3 Deployment Viewpoint (PSM, PROPOSAL) | MBF-01..08 | Item 11 |
| `DICS-C-PIMPSM-01.drawio` | PIM/PSM Register | MBF-01..08 | Item 13 |

## Ma trận tham chiếu chéo BM ↔ MBF ↔ File

| MBF | Module chính | File chính (nằm ở thư mục module) | File dùng chung liên quan |
|---|---|---|---|
| MBF-01 User Access & Diagram Discovery | BM01 | BP-05, CD-02, CD-03, CD-20 | UC-01, D2a-01/02/03 |
| MBF-02 Create Diagram | BM02 | BP-01, CD-01, ACT-01 | UC-01, D2a-03 |
| MBF-03 Edit & Save Diagram | BM02 | BP-01, CD-04, CD-17, CD-18, STD-04 | CD-12 (nhánh A, ở BM05), DCD-01 |
| MBF-04 Sharing & Access Management | BM03 | BP-02, CD-05, CD-06 | CD-19 (phụ, ở BM05), ARCH-01 |
| MBF-05 Real-time Collaborative Editing | BM04 | BP-03, CD-08, CD-09, CD-21, ACT-03, VP2-PROC | STD-03, ARCH-01 |
| MBF-06 Collaboration Session Management | BM04 | CD-07, CD-10, CD-11, ACT-02 | CD-19 (phụ, ở BM05), STD-01/02 |
| MBF-07 Diagram Version Management | BM05 | BP-04, CD-12 (nhánh B), CD-13, CD-14, CD-15, STD-05, ACT-04, VP4-DATA | VP2-PROC (restore broadcast) |
| MBF-08 Diagram Lifecycle Management | BM05 | CD-16, CD-19 | BP-05 + CD-03 (ở BM01), ERD-01 |

## Quy tắc nhất quán cho mọi file

- Chỉ 6 entity lõi; không hợp nhất `Diagram`/`DiagramVersion`/`DiagramSession`/`SessionParticipant`; Owner qua `Diagram.ownerId` (không dòng `DiagramAccess` thừa).
- AutoSave chỉ persist `Diagram.content`, không tạo version (BR-17); restore luôn tạo version mới, giữ lịch sử (BR-11/18).
- Kiểm quyền phía server ở mọi thao tác (BR-19) — disable UI của Viewer không thay thế.
- Phase A/B (PIM) dùng tên trung lập ("Persistence Store", "Real-time Transport Channel"); tên sản phẩm chỉ ở Phase C PSM kèm nhãn PROPOSAL.
- Không có khái niệm lớp học/Teacher/Student trong bất kỳ biểu đồ nào (Master §14.1, §14.13–14.14).

*50 file, 70 trang (đã kiểm chứng XML hợp lệ sau khi gom nhóm). File `textholder.txt` gốc được giữ ở thư mục gốc `diagrams/`.*
