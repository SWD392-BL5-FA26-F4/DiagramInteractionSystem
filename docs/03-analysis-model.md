# Analysis model

Tài liệu này áp dụng COMET để chuyển SRS thành mô hình phân tích: cấu trúc object, mô hình tĩnh (boundary/entity/control), mô hình động (sequence + communication cho từng use case), điều khiển phụ thuộc trạng thái và activity model. Tất cả Diagram trong tài liệu được sinh từ Mermaid, chuyển sang Draw.io và xuất PNG.

## 1. Object structuring

### 1.1 Boundary classes

Boundary class là điểm tương tác giữa actor và hệ thống. Mỗi boundary chỉ hiển thị dữ liệu đã được server cho phép và không tự quyết định quyền.

| Boundary | Trách nhiệm |
|---|---|
| `WorkspaceUI` | Danh sách Diagram, tìm kiếm, mở/xóa Diagram |
| `EditorUI` | Mở editor, join/leave, trạng thái kết nối |
| `CanvasUI` | Nhận thao tác chỉnh sửa, render remote update, cursor/ghost |
| `ShareUI` | Mời người dùng, cấp/đổi/thu hồi quyền |
| `VersionUI` | Danh sách version, tạo snapshot, restore |
| `PresenceUI` | Hiển thị participant và cursor |
| `SessionUI` | Xem participant, leave, force end |
| `ReconnectUI` | Banner reconnect/backoff/resynced |
| `AccessDeniedUI` | Từ chối truy cập mà không lộ nội dung |

### 1.2 Entity classes

Sáu entity class là mô hình miền bền vững; không có thực thể thứ bảy trong v1.2.

| Entity | Trách nhiệm |
|---|---|
| `User` | Tài khoản, vai trò nền, quyền sở hữu/tham gia |
| `Diagram` | Trung tâm của hệ thống; nội dung hiện tại, Owner, `serverSeq`, `@Version` |
| `DiagramVersion` | Snapshot bất biến (MANUAL/FINAL_FLUSH/RESTORE) |
| `DiagramSession` | Vòng đời phiên cộng tác, temp snapshot, mốc flush |
| `SessionParticipant` | Lịch sử join/leave và trạng thái kết nối |
| `DiagramAccess` | Grant quyền cho User trên Diagram |

### 1.3 Control classes

| Control | Trách nhiệm |
|---|---|
| `AccessController` | Xác định vai trò hiệu lực, kiểm tra quyền, quản lý `DiagramAccess` |
| `DiagramEditorController` | Tạo/mở/xóa Diagram, điều phối editor |
| `CollaborationController` | Join/leave, tái sử dụng hoặc tạo session, participant |
| `SynchronizationController` | Authz callback, lock, áp update, sequence, broadcast |
| `SequenceService` | Cấp `serverSeq`, giữ replay ring-buffer |
| `FlushScheduler` | Writer duy nhất của `Diagram.content` và `tempSnapshot` |
| `SnapshotScheduler` | Đánh dấu temp snapshot đến hạn; không ghi trực tiếp |
| `SessionGraceSweeper` | Grace 2 phút, final flush, ENDED, evict |
| `VersionController` | Tạo/xem/restore version |
| `SessionController` | Quản trị session ACTIVE, force end |
| `MembershipCache` | Cache authz RAM, evict khi quyền đổi |
| `LiveDocumentStore` | Registry LiveDocument, per-diagram lock, nạp/evict |
| `UndoManager` (client) | Stack inverse transaction của chính tác giả |

## 2. Static model

### 2.1 Context và biên hệ thống

Bốn actor tương tác với năm module chức năng. `Viewer` kế thừa `User`, `Editor` kế thừa `Viewer`, `Owner` kế thừa `Editor`; quyền hiệu lực phụ thuộc từng Diagram.

![Context của Diagram Interaction System](../diagrams/analysis/context.png)

Hình 1. Context và các module chức năng. [Open image](../diagrams/analysis/context.png).

![Boundary classes và actor](../diagrams/analysis/external-boundary-classes.png)

Hình 2. Boundary classes giao tiếp với actor. [Open image](../diagrams/analysis/external-boundary-classes.png).

### 2.2 Entity classes

`Diagram` là trung tâm. `User` sở hữu Diagram; Diagram có nhiều Version, Session và Access; Session chứa Participant; User tham gia Participant và nhận Access. Các quan hệ và bội số được thể hiện trên hình.

![Sáu entity classes của DIS](../diagrams/analysis/entity-classes.png)

Hình 3. Entity class diagram: User, Diagram, DiagramVersion, DiagramSession, SessionParticipant, DiagramAccess. [Open image](../diagrams/analysis/entity-classes.png).

### 2.3 Control class hierarchy

`DiagramControl` là abstraction chung. Các controller chuyên biệt phụ thuộc `AccessController`; `SynchronizationController` phụ thuộc `SequenceService`; `SessionController` phụ thuộc `FlushScheduler` và `SessionGraceSweeper`.

![Thứ bậc control classes](../diagrams/analysis/control-classes.png)

Hình 4. Control hierarchy và quan hệ phụ thuộc chính. [Open image](../diagrams/analysis/control-classes.png).

### 2.4 Algorithm specifications

#### F-01 `resolveEffectiveRole(userId, diagramId)`

**Input:** userId, diagramId. **Output:** OWNER | EDITOR | VIEWER | USER | NONE.

```text
if Diagram.ownerId == userId: return OWNER
grant := DiagramAccess.find(diagramId, userId)
if grant exists: return grant.permission
if Diagram is public and policy allows discovery: return VIEWER
return NONE
```

#### F-02 `authorize(action, role)`

**Input:** action ∈ {VIEW, EDIT, SHARE, DELETE, VERSION, SESSION_ADMIN}, role. **Output:** allow/deny.

```text
VIEW        : role in {VIEWER, EDITOR, OWNER}
EDIT        : role in {EDITOR, OWNER}
SHARE       : role == OWNER
VERSION     : role == OWNER
SESSION_ADMIN: role == OWNER
DELETE      : role == OWNER
otherwise deny
```

#### F-03 `joinOrCreateSession(diagramId, userId)`

**Input:** diagramId, userId. **Output:** session, participant, reused flag.

```text
role := F-01(userId, diagramId)
if not F-02(EDIT, role): reject ACCESS_DENIED
session := DiagramSession.findActive(diagramId)
if session exists:
    reused := true
    cancel pending grace close
else:
    try create ACTIVE session
    on duplicate activeDiagramId: session := findActive(diagramId); reused := true
participant := SessionParticipant.create(session, user, joinedAt, role, JOINED)
return session, participant, reused
```

#### F-04 `acceptTransaction(diagramId, clientId, update)`

**Input:** diagramId, clientId, Yjs update. **Output:** serverSeq hoặc REJECT.

```text
role := authzCallback(userId, diagramId)
if not F-02(EDIT, role): return REJECT without seq
lock := LiveDocumentStore.acquire(diagramId)
try:
    live := LiveDocumentStore.getOrLoad(diagramId)
    live.doc.apply(update)
    seq := SequenceService.next(diagramId)
    buffer.append(seq, clientId, update)
    broadcast(seq, clientId, update)       # before release
    live.dirty := true
    return seq
finally:
    lock.release()
```

#### F-05 `orderedApply(clientBuffer, incoming)`

**Input:** incoming `{serverSeq, transactionId, update}`, lastApplied. **Output:** APPLY | BUFFER | DISCARD | REQUEST_REPLAY.

```text
if serverSeq <= lastApplied or transactionId seen: return DISCARD
if serverSeq > lastApplied + 1:
    buffer.insert(incoming)
    return REQUEST_REPLAY if gap persists
apply incoming; lastApplied := serverSeq
while buffer contains lastApplied + 1:
    apply next; lastApplied += 1
return APPLY
```

#### F-06 `handshake(clientId, lastSeq)`

**Input:** clientId, lastSeq. **Output:** REPLAY[] hoặc RESYNC_FULL_STATE.

```text
if ReplayBuffer.covers(lastSeq):
    return REPLAY(transactions with seq > lastSeq in order)
else:
    snapshot := serialize(LiveDocument or persisted Diagram.content)
    return RESYNC_FULL_STATE(snapshot, Diagram.serverSeq)
```
#### F-07 `dirtyFlush(diagramId)`

**Input:** dirty Diagram. **Output:** FLUSHED | RETRY_LATER.

```text
if a flush is already running for diagramId: return (single-flight)
lock := acquire(diagramId)
try:
    live := LiveDocumentStore.get(diagramId)
    payload := serialize(live.doc)
    for attempt in 1..5:
        try:
            DiagramRepository.writeContent(payload, expectedObjectVersion)
            advance Diagram.lastFlushedSeq, flushedAt, DiagramSession.flushedSeq
            live.dirty := false
            return FLUSHED
        except OptimisticLockException:
            backoff
    return RETRY_LATER                 # keep dirty on RAM
finally:
    lock.release()
```

#### F-08 `tempSnapshot(sessionId)`

**Input:** ACTIVE session dirty kể từ snapshot trước. **Output:** snapshot metadata updated.

```text
payload := serialize(LiveDocument)
if payload == lastFlushedPayload:
    update lastSnapshotAt, lastSnapshotSeq only   # coalescing
else:
    DiagramSession.tempSnapshot := payload
    update lastSnapshotAt, lastSnapshotSeq
# never creates DiagramVersion
```

#### F-09 `finalFlush(sessionId)`

**Input:** session hết grace với 0 participant. **Output:** ENDED + tối đa một FINAL_FLUSH.

```text
run F-07 for remaining dirty data
if content changed since session start:
    with unique guard finalFlushSessionId:
        DiagramVersion.create(source=FINAL_FLUSH, sessionId, serverSeq)
        Diagram.currentVersionId := newVersion
clear DiagramSession.tempSnapshot
DiagramSession.status := ENDED; endedAt := now
LiveDocumentStore.evictIfClean(diagramId)
```

#### F-10 `restoreVersion(versionId, userId)`

**Input:** versionId, Owner. **Output:** version RESTORE mới.

```text
authorize OWNER on Diagram
snapshot := VersionRepository.load(versionId)
lock := acquire(diagramId)
try:
    newVersion := DiagramVersion.create(source=RESTORE, snapshot)
    Diagram.content := snapshot; Diagram.currentVersionId := newVersion.id
    persist(newVersion, Diagram) with @Version       # DB commit first
    LiveDocumentStore.replaceAuthoritativeState(snapshot)
    seq := SequenceService.next(diagramId)
    broadcast(seq, RESTORE, snapshot)
    return newVersion
finally:
    lock.release()
```

#### F-11 `evictMembership(userId, diagramId, reason)`

**Input:** revoke/downgrade/leave/close. **Output:** cache entry removed.

```text
MembershipCache.remove(userId, diagramId)
increment generation for participant channel
sidecar closes or rejects ephemeral updates at next message
SessionParticipant audit row keeps join/leave history
# cursor handler performs zero DB queries
```

#### F-12 `rebaseOrCancelDrag(localDrag, remoteOp)`

**Input:** drag đang hoạt động, remote operation. **Output:** REBASED | CANCELLED.

```text
if remoteOp deleted dragged object:
    cancel local drag; send no commit; never resurrect object
else if remoteOp changes same object origin:
    rebase local delta onto latest origin; keep uncommitted drag ephemeral
else:
    field merge through Yjs
# on mouse release: send exactly one {x,y} transaction
```

## 3. Dynamic model

Sequence diagram mô tả thứ tự thông điệp; communication diagram mô tả cùng các object và thông điệp có đánh số, thuận lợi để kiểm tra cấu trúc cộng tác. Hai loại được sinh từ cùng một trace trong `tools/comet/uc_data.py` nên không lệch nội dung.

Nguyên tắc chung: mọi op bền vững đi qua authz → per-diagram lock → áp Y.Doc → `serverSeq` → ring-buffer → broadcast trước release. Client áp theo ordered buffer. Cursor/drag ephemeral không đi qua chuỗi này.

| Use case | Sequence | Communication |
|---|---|---|
| UC-01 Access Workspace and Search | [PNG](../diagrams/analysis/sequence/UC-01-access-workspace-search.png) | [PNG](../diagrams/analysis/communication/UC-01-access-workspace-search.png) |
| UC-02 Create Diagram | [PNG](../diagrams/analysis/sequence/UC-02-create-diagram.png) | [PNG](../diagrams/analysis/communication/UC-02-create-diagram.png) |
| UC-03 Open and View Diagram | [PNG](../diagrams/analysis/sequence/UC-03-open-view-diagram.png) | [PNG](../diagrams/analysis/communication/UC-03-open-view-diagram.png) |
| UC-04 Follow Live Updates and Presence | [PNG](../diagrams/analysis/sequence/UC-04-follow-live-updates-presence.png) | [PNG](../diagrams/analysis/communication/UC-04-follow-live-updates-presence.png) |
| UC-05 Edit Diagram Content | [PNG](../diagrams/analysis/sequence/UC-05-edit-diagram-content.png) | [PNG](../diagrams/analysis/communication/UC-05-edit-diagram-content.png) |
| UC-06 Join Collaboration Session | [PNG](../diagrams/analysis/sequence/UC-06-join-collaboration-session.png) | [PNG](../diagrams/analysis/communication/UC-06-join-collaboration-session.png) |
| UC-07 Collaborate in Real Time | [PNG](../diagrams/analysis/sequence/UC-07-collaborate-real-time.png) | [PNG](../diagrams/analysis/communication/UC-07-collaborate-real-time.png) |
| UC-08 Undo and Redo Edit | [PNG](../diagrams/analysis/sequence/UC-08-undo-redo-edit.png) | [PNG](../diagrams/analysis/communication/UC-08-undo-redo-edit.png) |
| UC-09 Leave Collaboration Session | [PNG](../diagrams/analysis/sequence/UC-09-leave-collaboration-session.png) | [PNG](../diagrams/analysis/communication/UC-09-leave-collaboration-session.png) |
| UC-10 Reconnect and Resynchronize | [PNG](../diagrams/analysis/sequence/UC-10-reconnect-resynchronize.png) | [PNG](../diagrams/analysis/communication/UC-10-reconnect-resynchronize.png) |
| UC-11 Share Diagram and Manage Access | [PNG](../diagrams/analysis/sequence/UC-11-share-manage-access.png) | [PNG](../diagrams/analysis/communication/UC-11-share-manage-access.png) |
| UC-12 Delete Diagram | [PNG](../diagrams/analysis/sequence/UC-12-delete-diagram.png) | [PNG](../diagrams/analysis/communication/UC-12-delete-diagram.png) |
| UC-13 Create Version Snapshot | [PNG](../diagrams/analysis/sequence/UC-13-create-version-snapshot.png) | [PNG](../diagrams/analysis/communication/UC-13-create-version-snapshot.png) |
| UC-14 View Version History | [PNG](../diagrams/analysis/sequence/UC-14-view-version-history.png) | [PNG](../diagrams/analysis/communication/UC-14-view-version-history.png) |
| UC-15 Restore Diagram Version | [PNG](../diagrams/analysis/sequence/UC-15-restore-diagram-version.png) | [PNG](../diagrams/analysis/communication/UC-15-restore-diagram-version.png) |
| UC-16 Manage Collaboration Session | [PNG](../diagrams/analysis/sequence/UC-16-manage-collaboration-session.png) | [PNG](../diagrams/analysis/communication/UC-16-manage-collaboration-session.png) |

### UC-01 Access Workspace and Search Diagrams

Workspace tải danh sách đã được lọc theo quyền; tìm kiếm chạy trên cùng tập được phép. `AccessController` là nơi duy nhất quyết định danh sách và kết quả.

![UC-01 sequence: access workspace and search](../diagrams/analysis/sequence/UC-01-access-workspace-search.png)

Hình 5. [UC-01](02-software-requirements.md#uc-01-access-workspace-and-search-diagrams) sequence: tải workspace và tìm kiếm. [Open image](../diagrams/analysis/sequence/UC-01-access-workspace-search.png).

![UC-01 communication: access workspace and search](../diagrams/analysis/communication/UC-01-access-workspace-search.png)

Hình 6. UC-01 communication: các object và thông điệp được đánh số. [Open image](../diagrams/analysis/communication/UC-01-access-workspace-search.png).

### UC-02 Create Diagram

`DiagramEditorController` kiểm tra phiên, tạo Diagram với Owner là người tạo, persist rồi mới mở LiveDocument và editor. Không có session nào được mở nếu DB ghi thất bại.

![UC-02 sequence: create diagram](../diagrams/analysis/sequence/UC-02-create-diagram.png)

Hình 7. [UC-02](02-software-requirements.md#uc-02-create-diagram) sequence: tạo Diagram. [Open image](../diagrams/analysis/sequence/UC-02-create-diagram.png).

![UC-02 communication: create diagram](../diagrams/analysis/communication/UC-02-create-diagram.png)

Hình 8. UC-02 communication. [Open image](../diagrams/analysis/communication/UC-02-create-diagram.png).

### UC-03 Open and View Diagram

Quyền hiệu lực được resolve trước khi tải nội dung. Viewer nhận chế độ read-only; Editor/Owner nhận chế độ editable. Diagram không được phép không bao giờ được tải.

![UC-03 sequence: open and view](../diagrams/analysis/sequence/UC-03-open-view-diagram.png)

Hình 9. [UC-03](02-software-requirements.md#uc-03-open-and-view-diagram) sequence: mở và xem. [Open image](../diagrams/analysis/sequence/UC-03-open-view-diagram.png).

![UC-03 communication: open and view](../diagrams/analysis/communication/UC-03-open-view-diagram.png)

Hình 10. UC-03 communication. [Open image](../diagrams/analysis/communication/UC-03-open-view-diagram.png).

### UC-04 Follow Live Updates and Presence

Client handshake bằng `lastSeq`; nếu ring-buffer còn dữ liệu thì REPLAY, nếu không thì RESYNC_FULL_STATE. Presence đi Awareness và không ảnh hưởng sequence bền vững.

![UC-04 sequence: follow updates and presence](../diagrams/analysis/sequence/UC-04-follow-live-updates-presence.png)

Hình 11. [UC-04](02-software-requirements.md#uc-04-follow-live-updates-and-presence) sequence. [Open image](../diagrams/analysis/sequence/UC-04-follow-live-updates-presence.png).

![UC-04 communication: follow updates and presence](../diagrams/analysis/communication/UC-04-follow-live-updates-presence.png)

Hình 12. UC-04 communication. [Open image](../diagrams/analysis/communication/UC-04-follow-live-updates-presence.png).

### UC-05 Edit Diagram Content

Editor gửi field-set thay vì whole object. `DiagramEditorController` xác thực quyền và object trước khi sidecar nhận transaction. Client không ghi DB trong luồng này.

![UC-05 sequence: edit content](../diagrams/analysis/sequence/UC-05-edit-diagram-content.png)

Hình 13. [UC-05](02-software-requirements.md#uc-05-edit-diagram-content) sequence. [Open image](../diagrams/analysis/sequence/UC-05-edit-diagram-content.png).

![UC-05 communication: edit content](../diagrams/analysis/communication/UC-05-edit-diagram-content.png)

Hình 14. UC-05 communication. [Open image](../diagrams/analysis/communication/UC-05-edit-diagram-content.png).

### UC-06 Join Collaboration Session

Join kiểm tra membership cache, tái sử dụng ACTIVE session nếu có, tạo participant và handshake trước khi cho phép chỉnh sửa. Race tạo session được xử lý bằng unique `activeDiagramId`.

![UC-06 sequence: join session](../diagrams/analysis/sequence/UC-06-join-collaboration-session.png)

Hình 15. [UC-06](02-software-requirements.md#uc-06-join-collaboration-session) sequence. [Open image](../diagrams/analysis/sequence/UC-06-join-collaboration-session.png).

![UC-06 communication: join session](../diagrams/analysis/communication/UC-06-join-collaboration-session.png)

Hình 16. UC-06 communication. [Open image](../diagrams/analysis/communication/UC-06-join-collaboration-session.png).
### UC-07 Collaborate in Real Time

Đây là luồng lõi. Sidecar giữ per-diagram lock, kiểm tra authz, áp update, cấp đúng một `serverSeq`, ghi ring-buffer và broadcast trước khi release. Transaction bị từ chối không đốt seq. Flush DB chạy ngoài đường broadcast.

![UC-07 sequence: collaborative editing](../diagrams/analysis/sequence/UC-07-collaborate-real-time.png)

Hình 17. [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time) sequence: lock, seq, broadcast và flush. [Open image](../diagrams/analysis/sequence/UC-07-collaborate-real-time.png).

![UC-07 communication: collaborative editing](../diagrams/analysis/communication/UC-07-collaborate-real-time.png)

Hình 18. UC-07 communication: các object tham gia đường realtime. [Open image](../diagrams/analysis/communication/UC-07-collaborate-real-time.png).

### UC-08 Undo and Redo Edit

Undo/redo không khôi phục mảng snapshot. Client tạo inverse transaction từ stack của chính mình và gửi như một op mới, qua đúng lock/seq/broadcast.

![UC-08 sequence: undo and redo](../diagrams/analysis/sequence/UC-08-undo-redo-edit.png)

Hình 19. [UC-08](02-software-requirements.md#uc-08-undo-and-redo-edit) sequence. [Open image](../diagrams/analysis/sequence/UC-08-undo-redo-edit.png).

![UC-08 communication: undo and redo](../diagrams/analysis/communication/UC-08-undo-redo-edit.png)

Hình 20. UC-08 communication. [Open image](../diagrams/analysis/communication/UC-08-undo-redo-edit.png).

### UC-09 Leave Collaboration Session

Leave ghi `leftAt` và detach awareness. Participant cuối chuyển session sang chờ grace, không đóng ngay. Rejoin trong grace dùng lại session; hết grace mới final flush và ENDED.

![UC-09 sequence: leave session](../diagrams/analysis/sequence/UC-09-leave-collaboration-session.png)

Hình 21. [UC-09](02-software-requirements.md#uc-09-leave-collaboration-session) sequence. [Open image](../diagrams/analysis/sequence/UC-09-leave-collaboration-session.png).

![UC-09 communication: leave session](../diagrams/analysis/communication/UC-09-leave-collaboration-session.png)

Hình 22. UC-09 communication. [Open image](../diagrams/analysis/communication/UC-09-leave-collaboration-session.png).

### UC-10 Reconnect and Resynchronize

Reconnect không tải lại trang. Client backoff, JOIN với `lastSeq`, nhận REPLAY hoặc RESYNC_FULL_STATE, áp ordered buffer rồi mới xả transaction đang xếp hàng.

![UC-10 sequence: reconnect](../diagrams/analysis/sequence/UC-10-reconnect-resynchronize.png)

Hình 23. [UC-10](02-software-requirements.md#uc-10-reconnect-and-resynchronize) sequence. [Open image](../diagrams/analysis/sequence/UC-10-reconnect-resynchronize.png).

![UC-10 communication: reconnect](../diagrams/analysis/communication/UC-10-reconnect-resynchronize.png)

Hình 24. UC-10 communication. [Open image](../diagrams/analysis/communication/UC-10-reconnect-resynchronize.png).

### UC-11 Share Diagram and Manage Access

Owner cấp/đổi/thu hồi quyền. Thay đổi quyền phải làm mới hoặc evict membership cache để ephemeral của người bị thu hồi bị chặn ngay, không chờ TTL.

![UC-11 sequence: share and access](../diagrams/analysis/sequence/UC-11-share-manage-access.png)

Hình 25. [UC-11](02-software-requirements.md#uc-11-share-diagram-and-manage-access) sequence. [Open image](../diagrams/analysis/sequence/UC-11-share-manage-access.png).

![UC-11 communication: share and access](../diagrams/analysis/communication/UC-11-share-manage-access.png)

Hình 26. UC-11 communication. [Open image](../diagrams/analysis/communication/UC-11-share-manage-access.png).

### UC-12 Delete Diagram

Delete chỉ dành cho Owner. Hệ thống phải kết thúc session, final flush và evict LiveDocument trước khi xóa các bảng phụ thuộc trong một transaction. Nếu flush lỗi, không được xóa.

![UC-12 sequence: delete diagram](../diagrams/analysis/sequence/UC-12-delete-diagram.png)

Hình 27. [UC-12](02-software-requirements.md#uc-12-delete-diagram) sequence. [Open image](../diagrams/analysis/sequence/UC-12-delete-diagram.png).

![UC-12 communication: delete diagram](../diagrams/analysis/communication/UC-12-delete-diagram.png)

Hình 28. UC-12 communication. [Open image](../diagrams/analysis/communication/UC-12-delete-diagram.png).
### UC-13 Create Version Snapshot

Owner tạo snapshot thủ công từ trạng thái RAM nếu session đang mở, hoặc từ `Diagram.content` đã flush nếu không. Version là bất biến và có `source=MANUAL`.

![UC-13 sequence: create version](../diagrams/analysis/sequence/UC-13-create-version-snapshot.png)

Hình 29. [UC-13](02-software-requirements.md#uc-13-create-version-snapshot) sequence. [Open image](../diagrams/analysis/sequence/UC-13-create-version-snapshot.png).

![UC-13 communication: create version](../diagrams/analysis/communication/UC-13-create-version-snapshot.png)

Hình 30. UC-13 communication. [Open image](../diagrams/analysis/communication/UC-13-create-version-snapshot.png).

### UC-14 View Version History

History là thao tác chỉ đọc: lấy danh sách version theo Diagram và cho Owner xem metadata/chi tiết. Không có mutation.

![UC-14 sequence: view history](../diagrams/analysis/sequence/UC-14-view-version-history.png)

Hình 31. [UC-14](02-software-requirements.md#uc-14-view-version-history) sequence. [Open image](../diagrams/analysis/sequence/UC-14-view-version-history.png).

![UC-14 communication: view history](../diagrams/analysis/communication/UC-14-view-version-history.png)

Hình 32. UC-14 communication. [Open image](../diagrams/analysis/communication/UC-14-view-version-history.png).

### UC-15 Restore Diagram Version

Restore thay trạng thái authoritative dưới lock, cấp seq và broadcast cho participant, sau đó tạo một version RESTORE mới. Version được chọn và toàn bộ version cũ vẫn còn.

![UC-15 sequence: restore version](../diagrams/analysis/sequence/UC-15-restore-diagram-version.png)

Hình 33. [UC-15](02-software-requirements.md#uc-15-restore-diagram-version) sequence. [Open image](../diagrams/analysis/sequence/UC-15-restore-diagram-version.png).

![UC-15 communication: restore version](../diagrams/analysis/communication/UC-15-restore-diagram-version.png)

Hình 34. UC-15 communication. [Open image](../diagrams/analysis/communication/UC-15-restore-diagram-version.png).

### UC-16 Manage Collaboration Session

Owner xem participant/status và có thể force end. Force end dùng cùng con đường final flush, unique guard và evict như grace sweeper.

![UC-16 sequence: manage session](../diagrams/analysis/sequence/UC-16-manage-collaboration-session.png)

Hình 35. [UC-16](02-software-requirements.md#uc-16-manage-collaboration-session) sequence. [Open image](../diagrams/analysis/sequence/UC-16-manage-collaboration-session.png).

![UC-16 communication: manage session](../diagrams/analysis/communication/UC-16-manage-collaboration-session.png)

Hình 36. UC-16 communication. [Open image](../diagrams/analysis/communication/UC-16-manage-collaboration-session.png).

## 4. State-dependent control

### DiagramSession

Composite state `Active` chứa `Occupied` và `WaitingGrace`. Participant cuối rời chuyển sang chờ grace; rejoin quay lại Occupied; hết 2 phút đóng sau final flush. Owner force end cũng dẫn tới Ended.

![Statechart của DiagramSession](../diagrams/analysis/state/diagram-session.png)

Hình 37. Statechart `DiagramSession`. [Open image](../diagrams/analysis/state/diagram-session.png).

### SessionParticipant

Participant đi từ Joined → Connected → Disconnected/Left. Reconnect trong grace quay lại Connected; session kết thúc hoặc membership bị evict dẫn tới Left.

![Statechart của SessionParticipant](../diagrams/analysis/state/session-participant.png)

Hình 38. Statechart `SessionParticipant`. [Open image](../diagrams/analysis/state/session-participant.png).

### Synchronization

Trạng thái client phản ánh handshake và ordered buffer: Disconnected → Handshaking → Replaying/Resyncing → Ready. Gap đưa về BufferingGap và chỉ trở lại Ready sau REQUEST_REPLAY.

![Statechart của synchronization](../diagrams/analysis/state/synchronization.png)

Hình 39. Statechart `SynchronizationController`. [Open image](../diagrams/analysis/state/synchronization.png).

### FlushScheduler

Dirty được đặt bởi transaction đã broadcast. Debounce/snapshot chỉ đánh dấu due; writer chuyển Flushing và chỉ trở lại Clean khi ghi thành công. Lỗi hoặc optimistic-lock hết retry quay về Dirty.

![Statechart của FlushScheduler](../diagrams/analysis/state/flush-scheduler.png)

Hình 40. Statechart `FlushScheduler`. [Open image](../diagrams/analysis/state/flush-scheduler.png).

## 5. Activity model

Các activity diagram dùng pool BPMN lớn chứa nhiều lane. Luồng trong lane chạy trái sang phải; lane xếp dọc trong pool.

### Diagram creation

User chọn loại, hệ thống kiểm tra, tạo Diagram và persist. Nhánh lỗi quay lại bước chọn; không mở editor khi chưa lưu thành công.

![Activity diagram: diagram creation](../diagrams/analysis/activity/diagram-creation.png)

Hình 41. Activity Diagram Creation. [Open image](../diagrams/analysis/activity/diagram-creation.png).

### Joining

Join gồm authz, lấy/tạo session, tạo participant, JOIN `lastSeq` và rẽ nhánh REPLAY/RESYNC. Mất kết nối quay về bước JOIN với backoff.

![Activity diagram: joining](../diagrams/analysis/activity/joining.png)

Hình 42. Activity Joining. [Open image](../diagrams/analysis/activity/joining.png).

### Collaborative editing

Activity thể hiện nhánh authz, lock/seq/broadcast, quyết định rebase khi remote op chạm object đang kéo, ordered buffer khi có gap, drag ephemeral và flush bất đồng bộ.

![Activity diagram: collaborative editing](../diagrams/analysis/activity/collaborative-editing.png)

Hình 43. Activity Collaborative Editing. [Open image](../diagrams/analysis/activity/collaborative-editing.png).

### Version restoration

Owner chọn version; hệ thống authz, nạp snapshot, lock, thay LiveDocument, cấp seq, broadcast, tạo version RESTORE và cập nhật Diagram hiện tại.

![Activity diagram: version restoration](../diagrams/analysis/activity/version-restoration.png)

Hình 44. Activity Version Restoration. [Open image](../diagrams/analysis/activity/version-restoration.png).

## References

- [DIS Master Project Context](../DIS_Master_Project_Context.md)
- [Software Requirements Specification](02-software-requirements.md)
- [Architecture and Detailed Design](04-architecture-design.md)
- Nguồn Mermaid và công cụ sinh: `tools/comet/`
