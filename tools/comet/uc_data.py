"""Canonical DIS use cases and their analysis-level interaction traces.

Each entry is the single source for the sequence diagram, the communication
diagram, and the use-case tables in the docs. Keep technical names in English.
"""

UCS = [
    dict(
        id="UC-01", slug="access-workspace-search", title="Access Workspace and Search Diagrams",
        actor="User", module="Basic User/Application Access", priority="High",
        rules="BR-04, BR-07, NFR-04",
        seq="""
UserActor->>WorkspaceUI: open workspace
WorkspaceUI->>AccessController: loadAccessibleDiagrams(userId)
AccessController->>MySQL: select owned and granted diagrams
MySQL-->>AccessController: diagram summaries
AccessController-->>WorkspaceUI: authorized list
WorkspaceUI-->>UserActor: render workspace
UserActor->>WorkspaceUI: search keyword
WorkspaceUI->>AccessController: searchAccessibleDiagrams(userId, keyword)
AccessController->>MySQL: filter by name or description
MySQL-->>AccessController: matching summaries
AccessController-->>WorkspaceUI: filtered list
WorkspaceUI-->>UserActor: render results
"""),
    dict(
        id="UC-02", slug="create-diagram", title="Create Diagram",
        actor="User", module="Diagram Editing", priority="High",
        rules="BR-01, BR-02, BR-19",
        seq="""
UserActor->>WorkspaceUI: create diagram name, type
WorkspaceUI->>DiagramEditorController: createDiagram(userId, name, typeId)
DiagramEditorController->>AccessController: requireAuthenticated(userId)
AccessController-->>DiagramEditorController: authenticated
DiagramEditorController->>Diagram: new Diagram(ownerId, typeId)
DiagramEditorController->>MySQL: insert Diagram
MySQL-->>DiagramEditorController: diagramId
DiagramEditorController->>LiveDocument: create empty live document
DiagramEditorController-->>EditorUI: open editor
EditorUI-->>UserActor: blank canvas, role Owner
"""),
    dict(
        id="UC-03", slug="open-view-diagram", title="Open and View Diagram",
        actor="Viewer", module="Diagram Storage", priority="High",
        rules="BR-04, BR-05, BR-09, BR-19",
        seq="""
ViewerActor->>WorkspaceUI: open diagram
WorkspaceUI->>AccessController: resolveEffectiveRole(userId, diagramId)
AccessController->>MySQL: load owner and DiagramAccess
MySQL-->>AccessController: ownership and grants
AccessController-->>WorkspaceUI: effective role
alt no access
WorkspaceUI-->>ViewerActor: access denied
else Viewer or higher
WorkspaceUI->>DiagramEditorController: loadDiagram(diagramId)
DiagramEditorController->>MySQL: select Diagram content
MySQL-->>DiagramEditorController: content and metadata
DiagramEditorController-->>EditorUI: open diagram
EditorUI->>CanvasUI: render content read-only or editable
CanvasUI-->>ViewerActor: diagram view
end
"""),
    dict(
        id="UC-04", slug="follow-live-updates-presence", title="Follow Live Updates and Presence",
        actor="Viewer", module="Real-time Collaboration", priority="High",
        rules="BR-16, BR-29, BR-30, BR-34",
        seq="""
ViewerActor->>EditorUI: open shared diagram
EditorUI->>SynchronizationController: subscribe(diagramId, lastSeq)
SynchronizationController->>YjsSidecar: JOIN clientId, lastSeq
alt replay available
YjsSidecar-->>SynchronizationController: REPLAY ordered transactions
else history unavailable
YjsSidecar-->>SynchronizationController: RESYNC_FULL_STATE snapshot, serverSeq
end
SynchronizationController->>LiveDocument: attach observer
SynchronizationController-->>CanvasUI: apply current state
YjsSidecar-->>AwarenessChannel: presence update
AwarenessChannel-->>PresenceUI: participants and cursors
PresenceUI-->>ViewerActor: live view
"""),
    dict(
        id="UC-05", slug="edit-diagram-content", title="Edit Diagram Content",
        actor="Editor", module="Diagram Editing", priority="High",
        rules="BR-08, BR-19, BR-25, BR-26",
        seq="""
EditorActor->>CanvasUI: edit object fields
CanvasUI->>DiagramEditorController: applyLocalEdit(diagramId, objectId, fieldSet)
DiagramEditorController->>AccessController: requireEditRole(userId, diagramId)
AccessController-->>DiagramEditorController: authorized
DiagramEditorController->>Diagram: validate object and fields
DiagramEditorController->>YjsSidecar: Yjs transaction field-set
YjsSidecar->>SynchronizationController: authorize transaction
SynchronizationController-->>YjsSidecar: accepted
YjsSidecar-->>CanvasUI: transaction acknowledged
CanvasUI-->>EditorActor: render updated object
"""),
    dict(
        id="UC-06", slug="join-collaboration-session", title="Join Collaboration Session",
        actor="Editor", module="Real-time Collaboration", priority="High",
        rules="BR-12, BR-13, BR-14, BR-19, BR-33",
        seq="""
EditorActor->>EditorUI: join collaboration
EditorUI->>CollaborationController: join(diagramId, userId)
CollaborationController->>AccessController: checkMembershipAtSubscribe(userId, diagramId)
AccessController-->>CollaborationController: role or denied
alt denied
CollaborationController-->>EditorUI: access denied
else allowed
CollaborationController->>DiagramSession: getOrCreateActive(diagramId)
DiagramSession-->>CollaborationController: session
CollaborationController->>SessionParticipant: create joinedAt, role
CollaborationController->>SynchronizationController: attach participant
SynchronizationController->>YjsSidecar: JOIN lastSeq
YjsSidecar-->>SynchronizationController: replay or resync
SynchronizationController-->>EditorUI: connected
EditorUI-->>EditorActor: participant list visible
end
"""),
    dict(
        id="UC-07", slug="collaborate-real-time", title="Collaborate in Real Time",
        actor="Editor", module="Real-time Collaboration", priority="High",
        rules="BR-16, BR-21, BR-22, BR-26, BR-28, BR-29",
        seq="""
EditorActor->>CanvasUI: move object
CanvasUI->>YjsSidecar: Yjs update MOVE x, y
YjsSidecar->>SynchronizationController: authz callback
SynchronizationController->>AccessController: canEdit(userId, diagramId)
alt unauthorized
AccessController-->>SynchronizationController: denied
SynchronizationController-->>YjsSidecar: reject transaction
YjsSidecar-->>CanvasUI: rejection, no seq
else authorized
AccessController-->>SynchronizationController: allowed
SynchronizationController->>LiveDocument: acquire per-diagram lock
SynchronizationController->>LiveDocument: apply Yjs transaction
SynchronizationController->>SequenceService: assign serverSeq
SequenceService->>LiveDocument: append replay ring-buffer
SynchronizationController->>YjsSidecar: broadcast serverSeq, clientId, update
YjsSidecar-->>CanvasUI: remote update to participants
SynchronizationController->>LiveDocument: release lock
LiveDocument-->>FlushScheduler: mark dirty
FlushScheduler->>MySQL: debounce flush Diagram.content
CanvasUI-->>EditorActor: canvas updated
end
"""),
    dict(
        id="UC-08", slug="undo-redo-edit", title="Undo and Redo Edit",
        actor="Editor", module="Diagram Editing", priority="Medium",
        rules="BR-27, BR-28",
        seq="""
EditorActor->>CanvasUI: undo or redo
CanvasUI->>UndoManager: select inverse local transaction
UndoManager->>YjsSidecar: send inverse Yjs transaction
YjsSidecar->>SynchronizationController: authz callback
SynchronizationController->>SequenceService: assign serverSeq
SequenceService->>YjsSidecar: broadcast inverse update
YjsSidecar-->>CanvasUI: apply inverse update
CanvasUI-->>EditorActor: previous state restored
"""),
    dict(
        id="UC-09", slug="leave-collaboration-session", title="Leave Collaboration Session",
        actor="Editor", module="Real-time Collaboration", priority="High",
        rules="BR-14, BR-15, BR-20, BR-32",
        seq="""
EditorActor->>SessionUI: leave collaboration
SessionUI->>CollaborationController: leave(sessionId, userId)
CollaborationController->>SessionParticipant: set leftAt
CollaborationController->>YjsSidecar: detach awareness
alt other participants remain
CollaborationController-->>SessionUI: session stays ACTIVE
else last participant
CollaborationController->>DiagramSession: mark inactive, lastActiveAt
CollaborationController->>SessionGraceSweeper: schedule grace 120s
SessionGraceSweeper->>FlushScheduler: final flush
FlushScheduler->>MySQL: write Diagram.content
FlushScheduler->>DiagramVersion: create FINAL_FLUSH if changed
FlushScheduler->>DiagramSession: ENDED, clear tempSnapshot
FlushScheduler->>LiveDocument: evict clean document
end
SessionUI-->>EditorActor: left session
"""),
    dict(
        id="UC-10", slug="reconnect-resynchronize", title="Reconnect and Resynchronize",
        actor="Editor", module="Real-time Collaboration", priority="High",
        rules="BR-29, BR-30, NFR-06",
        seq="""
EditorActor->>ReconnectUI: connection lost
ReconnectUI->>SynchronizationController: retry with backoff
SynchronizationController->>YjsSidecar: JOIN clientId, lastSeq
alt ring-buffer covers lastSeq
YjsSidecar-->>SynchronizationController: REPLAY ordered transactions
else history unavailable
YjsSidecar-->>SynchronizationController: RESYNC_FULL_STATE snapshot
end
SynchronizationController->>CanvasUI: apply replay or snapshot
SynchronizationController->>YjsSidecar: drain queued local transactions
ReconnectUI-->>EditorActor: connected
"""),
    dict(
        id="UC-11", slug="share-manage-access", title="Share Diagram and Manage Access",
        actor="Owner", module="Diagram Sharing & Access Control", priority="High",
        rules="BR-03, BR-04, BR-05, BR-19",
        seq="""
OwnerActor->>ShareUI: invite user, permission
ShareUI->>AccessController: grantAccess(diagramId, userId, permission)
AccessController->>AccessController: requireOwner(ownerId, diagramId)
AccessController->>DiagramAccess: create or update grant
AccessController->>MySQL: persist grant
AccessController->>YjsSidecar: refresh membership cache
AccessController-->>ShareUI: access granted
ShareUI-->>OwnerActor: updated access list
OwnerActor->>ShareUI: revoke access
ShareUI->>AccessController: revokeAccess(diagramId, userId)
AccessController->>MySQL: delete grant
AccessController->>YjsSidecar: evict membership
"""),
    dict(
        id="UC-12", slug="delete-diagram", title="Delete Diagram",
        actor="Owner", module="Diagram Storage", priority="High",
        rules="BR-01, BR-19",
        seq="""
OwnerActor->>WorkspaceUI: delete diagram
WorkspaceUI->>AccessController: requireOwner(userId, diagramId)
AccessController-->>WorkspaceUI: authorized
WorkspaceUI->>DiagramEditorController: deleteDiagram(diagramId)
DiagramEditorController->>DiagramSession: force end active sessions
DiagramEditorController->>LiveDocument: evict after final flush
DiagramEditorController->>MySQL: delete access, versions, participants, sessions, diagram
MySQL-->>DiagramEditorController: deleted
DiagramEditorController-->>WorkspaceUI: removed from workspace
"""),
    dict(
        id="UC-13", slug="create-version-snapshot", title="Create Version Snapshot",
        actor="Owner", module="Version Management", priority="High",
        rules="BR-10, BR-17",
        seq="""
OwnerActor->>VersionUI: create snapshot description
VersionUI->>VersionController: createManualVersion(diagramId, description)
VersionController->>AccessController: requireOwner(userId, diagramId)
AccessController-->>VersionController: authorized
VersionController->>LiveDocument: serialize current state and serverSeq
LiveDocument-->>VersionController: snapshot, serverSeq
VersionController->>DiagramVersion: new MANUAL version
VersionController->>MySQL: insert version
MySQL-->>VersionController: versionId, versionNumber
VersionController->>Diagram: update currentVersionId
VersionController-->>VersionUI: version created
VersionUI-->>OwnerActor: history updated
"""),
    dict(
        id="UC-14", slug="view-version-history", title="View Version History",
        actor="Owner", module="Version Management", priority="Medium",
        rules="BR-10, BR-19",
        seq="""
OwnerActor->>VersionUI: open history
VersionUI->>VersionController: listVersions(diagramId)
VersionController->>AccessController: requireOwner(userId, diagramId)
VersionController->>MySQL: select versions ordered
MySQL-->>VersionController: version rows
VersionController-->>VersionUI: history
VersionUI-->>OwnerActor: render versions
OwnerActor->>VersionUI: inspect version details
VersionUI->>VersionController: getVersion(versionId)
VersionController->>MySQL: select snapshot metadata
VersionController-->>VersionUI: details
"""),
    dict(
        id="UC-15", slug="restore-diagram-version", title="Restore Diagram Version",
        actor="Owner", module="Version Management", priority="High",
        rules="BR-11, BR-18, BR-24",
        seq="""
OwnerActor->>VersionUI: restore version
VersionUI->>VersionController: restore(versionId)
VersionController->>AccessController: requireOwner(userId, diagramId)
AccessController-->>VersionController: authorized
VersionController->>MySQL: load selected snapshot
MySQL-->>VersionController: snapshot
VersionController->>LiveDocument: acquire diagram lock
VersionController->>DiagramVersion: create RESTORE version
VersionController->>MySQL: insert version and update Diagram @Version
MySQL-->>VersionController: committed
VersionController->>LiveDocument: replace authoritative state
VersionController->>SequenceService: assign restore serverSeq
SequenceService->>YjsSidecar: broadcast restore transaction
YjsSidecar-->>CanvasUI: participants receive restored state
VersionController->>LiveDocument: release diagram lock
VersionController-->>VersionUI: restored as new version
"""),
    dict(
        id="UC-16", slug="manage-collaboration-session", title="Manage Collaboration Session",
        actor="Owner", module="Real-time Collaboration", priority="Medium",
        rules="BR-12, BR-14, BR-19, BR-32",
        seq="""
OwnerActor->>SessionUI: inspect active session
SessionUI->>SessionController: getActiveSession(diagramId)
SessionController->>MySQL: query DiagramSession and participants
MySQL-->>SessionController: session rows
SessionController-->>SessionUI: participants, status
OwnerActor->>SessionUI: force end session
SessionUI->>SessionController: endSession(sessionId)
SessionController->>AccessController: requireOwner
AccessController-->>SessionController: authorized
SessionController->>FlushScheduler: final flush now
FlushScheduler->>MySQL: write content and clear tempSnapshot
FlushScheduler->>DiagramVersion: create FINAL_FLUSH if changed
SessionController->>DiagramSession: set ENDED, endedAt
SessionController->>YjsSidecar: disconnect participants
SessionController->>LiveDocument: evict clean document
SessionController-->>SessionUI: session ended
"""),
]

BY_ID = {uc["id"]: uc for uc in UCS}