# Analysis Model

This document applies COMET to transform the SRS into an analysis model: object structuring, a static model (boundary/entity/control), a dynamic model (sequence + communication for every use case), state-dependent control and an activity model. Every diagram is generated from Mermaid, converted to Draw.io and exported as PNG.

## 1. Object structuring

### 1.1 Boundary classes

A boundary class is the interaction point between an actor and the system. Each boundary displays only data the server has authorized and never decides permission itself.

| Boundary | Responsibility |
|---|---|
| `WorkspaceUI` | Diagram list, search, open/delete |
| `EditorUI` | Open editor, join/leave, connection status |
| `CanvasUI` | Local edits, remote update rendering, cursor/ghost |
| `ShareUI` | Invite users, grant/change/revoke access |
| `VersionUI` | Version list, snapshot creation, restore |
| `PresenceUI` | Participant and cursor display |
| `SessionUI` | Participant inspection, leave, force end |
| `ReconnectUI` | Reconnect/backoff/resynced banner |
| `AccessDeniedUI` | Deny access without revealing content |

### 1.2 Entity classes

Six entity classes form the durable domain model; there is no seventh entity in v1.2.

| Entity | Responsibility |
|---|---|
| `User` | Account, base role, ownership/participation |
| `Diagram` | System center: current content, Owner, `serverSeq`, `@Version` |
| `DiagramVersion` | Immutable snapshot (MANUAL/FINAL_FLUSH/RESTORE) |
| `DiagramSession` | Collaboration lifecycle, temp snapshot, flush milestones |
| `SessionParticipant` | Join/leave history and connection state |
| `DiagramAccess` | Permission grant for a User on a Diagram |

### 1.3 Control classes

| Control | Responsibility |
|---|---|
| `AccessController` | Resolve effective role, authorize, manage `DiagramAccess` |
| `DiagramEditorController` | Create/open/delete Diagram, coordinate editor |
| `CollaborationController` | Join/leave, reuse or create session, participants |
| `SynchronizationController` | Authz callback, lock, apply, sequence, broadcast |
| `SequenceService` | Assign `serverSeq`, keep the replay ring buffer |
| `FlushScheduler` | Sole writer of `Diagram.content` and `tempSnapshot` |
| `SnapshotScheduler` | Mark temp snapshots due; never writes directly |
| `SessionGraceSweeper` | Two-minute grace, final flush, ENDED, eviction |
| `VersionController` | Create/list/restore versions |
| `SessionController` | Administer ACTIVE session, force end |
| `MembershipCache` | RAM authz cache, evict on permission change |
| `LiveDocumentStore` | LiveDocument registry, per-diagram lock, load/evict |
| `UndoManager` (client) | Author-owned inverse-transaction stack |

## 2. Static model

### 2.1 Context and system boundary

Four actors interact with five functional modules. `Viewer` inherits `User`, `Editor` inherits `Viewer`, and `Owner` inherits `Editor`; effective authority depends on the Diagram.

![DIS context](../diagrams/analysis/context.png)

Figure 1. Context and functional modules. [Open image](../diagrams/analysis/context.png).

![Boundary classes and actors](../diagrams/analysis/external-boundary-classes.png)

Figure 2. Boundary classes communicating with actors. [Open image](../diagrams/analysis/external-boundary-classes.png).

### 2.2 Entity classes

`Diagram` is central. `User` owns Diagrams; a Diagram has many Versions, Sessions and Access grants; a Session contains Participants; a User participates in Sessions and receives Access grants. The multiplicities are shown below.

![Six DIS entity classes](../diagrams/analysis/entity-classes.png)

Figure 3. Entity class diagram: User, Diagram, DiagramVersion, DiagramSession, SessionParticipant, DiagramAccess. [Open image](../diagrams/analysis/entity-classes.png).

### 2.3 Control class hierarchy

`DiagramControl` is the shared abstraction. Specialized controllers depend on `AccessController`; `SynchronizationController` depends on `SequenceService`; `SessionController` depends on `FlushScheduler` and `SessionGraceSweeper`.

![Control class hierarchy](../diagrams/analysis/control-classes.png)

Figure 4. Control hierarchy and main dependencies. [Open image](../diagrams/analysis/control-classes.png).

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
VIEW         : role in {VIEWER, EDITOR, OWNER}
EDIT         : role in {EDITOR, OWNER}
SHARE        : role == OWNER
VERSION      : role == OWNER
SESSION_ADMIN: role == OWNER
DELETE       : role == OWNER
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

**Input:** diagramId, clientId, Yjs update. **Output:** serverSeq or REJECT.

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

**Input:** clientId, lastSeq. **Output:** REPLAY[] or RESYNC_FULL_STATE.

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

**Input:** ACTIVE session dirty since the previous snapshot. **Output:** snapshot metadata updated.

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

**Input:** session past grace with zero participants. **Output:** ENDED + at most one FINAL_FLUSH.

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

**Input:** versionId, Owner. **Output:** new RESTORE version.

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
sidecar closes or rejects ephemeral updates at the next message
SessionParticipant audit row keeps join/leave history
# cursor handler performs zero DB queries
```

#### F-12 `rebaseOrCancelDrag(localDrag, remoteOp)`

**Input:** active drag, remote operation. **Output:** REBASED | CANCELLED.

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

Sequence diagrams show message order; communication diagrams show the same objects and numbered messages, which makes collaboration structure easier to inspect. Both are generated from one trace in `tools/comet/uc_data.py`, so their content cannot diverge.

General rule: every durable op passes through authz → per-diagram lock → apply Y.Doc → `serverSeq` → ring buffer → broadcast before release. Clients apply through an ordered buffer. Ephemeral cursor/drag traffic bypasses this chain.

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

The workspace loads the permitted Diagram list; search runs over the same permitted set. `AccessController` is the single place that decides both the list and the results.

![UC-01 sequence: access workspace and search](../diagrams/analysis/sequence/UC-01-access-workspace-search.png)

Figure 5. [UC-01](02-software-requirements.md#uc-01-access-workspace-and-search-diagrams) sequence: load workspace and search. [Open image](../diagrams/analysis/sequence/UC-01-access-workspace-search.png).

![UC-01 communication: access workspace and search](../diagrams/analysis/communication/UC-01-access-workspace-search.png)

Figure 6. UC-01 communication: numbered objects and messages. [Open image](../diagrams/analysis/communication/UC-01-access-workspace-search.png).

### UC-02 Create Diagram

`DiagramEditorController` checks the session, creates a Diagram whose Owner is the creator, persists it, and only then opens the LiveDocument and editor. No session opens if the DB write fails.

![UC-02 sequence: create diagram](../diagrams/analysis/sequence/UC-02-create-diagram.png)

Figure 7. [UC-02](02-software-requirements.md#uc-02-create-diagram) sequence: create Diagram. [Open image](../diagrams/analysis/sequence/UC-02-create-diagram.png).

![UC-02 communication: create diagram](../diagrams/analysis/communication/UC-02-create-diagram.png)

Figure 8. UC-02 communication. [Open image](../diagrams/analysis/communication/UC-02-create-diagram.png).

### UC-03 Open and View Diagram

The effective role is resolved before content is loaded. Viewer receives read-only mode; Editor/Owner receive editable mode. An unauthorized Diagram is never loaded.

![UC-03 sequence: open and view](../diagrams/analysis/sequence/UC-03-open-view-diagram.png)

Figure 9. [UC-03](02-software-requirements.md#uc-03-open-and-view-diagram) sequence: open and view. [Open image](../diagrams/analysis/sequence/UC-03-open-view-diagram.png).

![UC-03 communication: open and view](../diagrams/analysis/communication/UC-03-open-view-diagram.png)

Figure 10. UC-03 communication. [Open image](../diagrams/analysis/communication/UC-03-open-view-diagram.png).

### UC-04 Follow Live Updates and Presence

The client handshakes with `lastSeq`; if the ring buffer covers it, REPLAY is used, otherwise RESYNC_FULL_STATE. Presence travels over Awareness and has no effect on the durable sequence.

![UC-04 sequence: follow updates and presence](../diagrams/analysis/sequence/UC-04-follow-live-updates-presence.png)

Figure 11. [UC-04](02-software-requirements.md#uc-04-follow-live-updates-and-presence) sequence. [Open image](../diagrams/analysis/sequence/UC-04-follow-live-updates-presence.png).

![UC-04 communication: follow updates and presence](../diagrams/analysis/communication/UC-04-follow-live-updates-presence.png)

Figure 12. UC-04 communication. [Open image](../diagrams/analysis/communication/UC-04-follow-live-updates-presence.png).

### UC-05 Edit Diagram Content

The Editor sends a field set instead of a whole object. `DiagramEditorController` validates permission and the object before the sidecar accepts the transaction. The client does not write the database on this path.

![UC-05 sequence: edit content](../diagrams/analysis/sequence/UC-05-edit-diagram-content.png)

Figure 13. [UC-05](02-software-requirements.md#uc-05-edit-diagram-content) sequence. [Open image](../diagrams/analysis/sequence/UC-05-edit-diagram-content.png).

![UC-05 communication: edit content](../diagrams/analysis/communication/UC-05-edit-diagram-content.png)

Figure 14. UC-05 communication. [Open image](../diagrams/analysis/communication/UC-05-edit-diagram-content.png).

### UC-06 Join Collaboration Session

Join checks the membership cache, reuses an ACTIVE session when one exists, creates the participant and completes the handshake before editing is enabled. The unique `activeDiagramId` resolves session-creation races.

![UC-06 sequence: join session](../diagrams/analysis/sequence/UC-06-join-collaboration-session.png)

Figure 15. [UC-06](02-software-requirements.md#uc-06-join-collaboration-session) sequence. [Open image](../diagrams/analysis/sequence/UC-06-join-collaboration-session.png).

![UC-06 communication: join session](../diagrams/analysis/communication/UC-06-join-collaboration-session.png)

Figure 16. UC-06 communication. [Open image](../diagrams/analysis/communication/UC-06-join-collaboration-session.png).
### UC-07 Collaborate in Real Time

This is the core path. The sidecar holds the per-diagram lock, checks authz, applies the update, assigns exactly one `serverSeq`, appends the ring buffer and broadcasts before release. A rejected transaction burns no sequence. Database flush runs outside the broadcast path.

![UC-07 sequence: collaborative editing](../diagrams/analysis/sequence/UC-07-collaborate-real-time.png)

Figure 17. [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time) sequence: lock, sequence, broadcast and flush. [Open image](../diagrams/analysis/sequence/UC-07-collaborate-real-time.png).

![UC-07 communication: collaborative editing](../diagrams/analysis/communication/UC-07-collaborate-real-time.png)

Figure 18. UC-07 communication: objects on the realtime path. [Open image](../diagrams/analysis/communication/UC-07-collaborate-real-time.png).

### UC-08 Undo and Redo Edit

Undo/redo does not restore an array snapshot. The client creates an inverse transaction from its own stack and sends it as a new operation through the same lock/sequence/broadcast path.

![UC-08 sequence: undo and redo](../diagrams/analysis/sequence/UC-08-undo-redo-edit.png)

Figure 19. [UC-08](02-software-requirements.md#uc-08-undo-and-redo-edit) sequence. [Open image](../diagrams/analysis/sequence/UC-08-undo-redo-edit.png).

![UC-08 communication: undo and redo](../diagrams/analysis/communication/UC-08-undo-redo-edit.png)

Figure 20. UC-08 communication. [Open image](../diagrams/analysis/communication/UC-08-undo-redo-edit.png).

### UC-09 Leave Collaboration Session

Leave records `leftAt` and detaches awareness. The last participant moves the session into grace rather than closing it immediately. A rejoin during grace reuses the session; final flush and ENDED happen only after expiry.

![UC-09 sequence: leave session](../diagrams/analysis/sequence/UC-09-leave-collaboration-session.png)

Figure 21. [UC-09](02-software-requirements.md#uc-09-leave-collaboration-session) sequence. [Open image](../diagrams/analysis/sequence/UC-09-leave-collaboration-session.png).

![UC-09 communication: leave session](../diagrams/analysis/communication/UC-09-leave-collaboration-session.png)

Figure 22. UC-09 communication. [Open image](../diagrams/analysis/communication/UC-09-leave-collaboration-session.png).

### UC-10 Reconnect and Resynchronize

Reconnect does not reload the page. The client backs off, sends JOIN with `lastSeq`, receives REPLAY or RESYNC_FULL_STATE, applies the ordered buffer, and only then drains queued transactions.

![UC-10 sequence: reconnect](../diagrams/analysis/sequence/UC-10-reconnect-resynchronize.png)

Figure 23. [UC-10](02-software-requirements.md#uc-10-reconnect-and-resynchronize) sequence. [Open image](../diagrams/analysis/sequence/UC-10-reconnect-resynchronize.png).

![UC-10 communication: reconnect](../diagrams/analysis/communication/UC-10-reconnect-resynchronize.png)

Figure 24. UC-10 communication. [Open image](../diagrams/analysis/communication/UC-10-reconnect-resynchronize.png).

### UC-11 Share Diagram and Manage Access

The Owner grants, changes and revokes access. A permission change must refresh or evict the membership cache so a revoked user's ephemeral traffic is blocked immediately rather than after a TTL.

![UC-11 sequence: share and access](../diagrams/analysis/sequence/UC-11-share-manage-access.png)

Figure 25. [UC-11](02-software-requirements.md#uc-11-share-diagram-and-manage-access) sequence. [Open image](../diagrams/analysis/sequence/UC-11-share-manage-access.png).

![UC-11 communication: share and access](../diagrams/analysis/communication/UC-11-share-manage-access.png)

Figure 26. UC-11 communication. [Open image](../diagrams/analysis/communication/UC-11-share-manage-access.png).

### UC-12 Delete Diagram

Delete is Owner-only. The system must end the session, final-flush and evict the LiveDocument before deleting dependent tables in one transaction. A flush failure prevents deletion.

![UC-12 sequence: delete diagram](../diagrams/analysis/sequence/UC-12-delete-diagram.png)

Figure 27. [UC-12](02-software-requirements.md#uc-12-delete-diagram) sequence. [Open image](../diagrams/analysis/sequence/UC-12-delete-diagram.png).

![UC-12 communication: delete diagram](../diagrams/analysis/communication/UC-12-delete-diagram.png)

Figure 28. UC-12 communication. [Open image](../diagrams/analysis/communication/UC-12-delete-diagram.png).
### UC-13 Create Version Snapshot

The Owner creates a manual snapshot from RAM when a session is open, or from flushed `Diagram.content` otherwise. The version is immutable and has `source=MANUAL`.

![UC-13 sequence: create version](../diagrams/analysis/sequence/UC-13-create-version-snapshot.png)

Figure 29. [UC-13](02-software-requirements.md#uc-13-create-version-snapshot) sequence. [Open image](../diagrams/analysis/sequence/UC-13-create-version-snapshot.png).

![UC-13 communication: create version](../diagrams/analysis/communication/UC-13-create-version-snapshot.png)

Figure 30. UC-13 communication. [Open image](../diagrams/analysis/communication/UC-13-create-version-snapshot.png).

### UC-14 View Version History

History is read-only: it loads versions for a Diagram and lets the Owner inspect metadata/details. It performs no mutation.

![UC-14 sequence: view history](../diagrams/analysis/sequence/UC-14-view-version-history.png)

Figure 31. [UC-14](02-software-requirements.md#uc-14-view-version-history) sequence. [Open image](../diagrams/analysis/sequence/UC-14-view-version-history.png).

![UC-14 communication: view history](../diagrams/analysis/communication/UC-14-view-version-history.png)

Figure 32. UC-14 communication. [Open image](../diagrams/analysis/communication/UC-14-view-version-history.png).

### UC-15 Restore Diagram Version

Restore replaces authoritative state under the lock, assigns a sequence and broadcasts to participants. The RESTORE version and Diagram checkpoint are committed first, so a database failure cannot leave clients with an unpersisted restore. The selected version and all older versions remain.

![UC-15 sequence: restore version](../diagrams/analysis/sequence/UC-15-restore-diagram-version.png)

Figure 33. [UC-15](02-software-requirements.md#uc-15-restore-diagram-version) sequence. [Open image](../diagrams/analysis/sequence/UC-15-restore-diagram-version.png).

![UC-15 communication: restore version](../diagrams/analysis/communication/UC-15-restore-diagram-version.png)

Figure 34. UC-15 communication. [Open image](../diagrams/analysis/communication/UC-15-restore-diagram-version.png).

### UC-16 Manage Collaboration Session

The Owner inspects participants/status and may force end. Force end follows the same final flush, unique guard and eviction path as the grace sweeper.

![UC-16 sequence: manage session](../diagrams/analysis/sequence/UC-16-manage-collaboration-session.png)

Figure 35. [UC-16](02-software-requirements.md#uc-16-manage-collaboration-session) sequence. [Open image](../diagrams/analysis/sequence/UC-16-manage-collaboration-session.png).

![UC-16 communication: manage session](../diagrams/analysis/communication/UC-16-manage-collaboration-session.png)

Figure 36. UC-16 communication. [Open image](../diagrams/analysis/communication/UC-16-manage-collaboration-session.png).

## 4. State-dependent control

### DiagramSession

Composite state `Active` contains `Occupied` and `WaitingGrace`. The last participant leaving enters grace; a rejoin returns to Occupied; two-minute expiry closes after final flush. Owner force end also leads to Ended.

![DiagramSession statechart](../diagrams/analysis/state/diagram-session.png)

Figure 37. `DiagramSession` statechart. [Open image](../diagrams/analysis/state/diagram-session.png).

### SessionParticipant

A participant moves Joined → Connected → Disconnected/Left. Reconnect during grace returns to Connected; session end or membership eviction leads to Left.

![SessionParticipant statechart](../diagrams/analysis/state/session-participant.png)

Figure 38. `SessionParticipant` statechart. [Open image](../diagrams/analysis/state/session-participant.png).

### Synchronization

The client state reflects handshake and ordered buffer: Disconnected → Handshaking → Replaying/Resyncing → Ready. A gap enters BufferingGap and returns to Ready only after REQUEST_REPLAY.

![Synchronization statechart](../diagrams/analysis/state/synchronization.png)

Figure 39. `SynchronizationController` statechart. [Open image](../diagrams/analysis/state/synchronization.png).

### FlushScheduler

Dirty is set by a broadcast transaction. Debounce/snapshot only mark due work; the writer enters Flushing and returns to Clean only after a successful write. Failure or exhausted optimistic-lock retry returns to Dirty.

![FlushScheduler statechart](../diagrams/analysis/state/flush-scheduler.png)

Figure 40. `FlushScheduler` statechart. [Open image](../diagrams/analysis/state/flush-scheduler.png).

## 5. Activity model

The activity diagrams use a large BPMN pool containing multiple lanes. Flow inside a lane runs left to right; lanes are stacked vertically in the pool.

### Diagram creation

The User chooses a type, the system validates it, creates the Diagram and persists it. The error branch returns to type selection; the editor never opens before a successful save.

![Activity diagram: diagram creation](../diagrams/analysis/activity/diagram-creation.png)

Figure 41. Activity Diagram Creation. [Open image](../diagrams/analysis/activity/diagram-creation.png).

### Joining

Join covers authorization, get/create session, participant creation, JOIN `lastSeq` and the REPLAY/RESYNC branch. A disconnect returns to JOIN with backoff.

![Activity diagram: joining](../diagrams/analysis/activity/joining.png)

Figure 42. Activity Joining. [Open image](../diagrams/analysis/activity/joining.png).

### Collaborative editing

The activity shows authorization, lock/sequence/broadcast, the rebase decision when a remote op touches a dragged object, ordered buffering on a gap, ephemeral drag and asynchronous flush.

![Activity diagram: collaborative editing](../diagrams/analysis/activity/collaborative-editing.png)

Figure 43. Activity Collaborative Editing. [Open image](../diagrams/analysis/activity/collaborative-editing.png).

### Version restoration

The Owner selects a version; the system authorizes, loads the snapshot, locks, commits the RESTORE version and Diagram checkpoint, replaces LiveDocument state, assigns the sequence and broadcasts.

![Activity diagram: version restoration](../diagrams/analysis/activity/version-restoration.png)

Figure 44. Activity Version Restoration. [Open image](../diagrams/analysis/activity/version-restoration.png).

## References

- [DIS Master Project Context](../DIS_Master_Project_Context.md)
- [Software Requirements Specification](02-software-requirements.md)
- [Architecture and Detailed Design](04-architecture-design.md)
- Mermaid sources and generators: `tools/comet/`