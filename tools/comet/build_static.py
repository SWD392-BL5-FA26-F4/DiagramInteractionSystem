"""Generate the static analysis model and state-dependent control diagrams."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "diagrams"


def write(rel, text):
    path = OUT / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text.strip() + "\n", encoding="utf-8")
    return path


USE_CASE = """
flowchart LR
    UserActor(["&laquo;actor&raquo;<br/>User"])
    ViewerActor(["&laquo;actor&raquo;<br/>Viewer"])
    EditorActor(["&laquo;actor&raquo;<br/>Editor"])
    OwnerActor(["&laquo;actor&raquo;<br/>Owner"])

    OwnerActor -.->|generalization| EditorActor
    EditorActor -.->|generalization| ViewerActor
    ViewerActor -.->|generalization| UserActor

    subgraph DIS["Diagram Interaction System"]
    direction TB
        subgraph BASIC["Basic User/Application Access"]
            UC01(("UC-01<br/>Access Workspace<br/>and Search"))
            UC02(("UC-02<br/>Create Diagram"))
        end
        subgraph STORAGE["Diagram Storage"]
            UC03(("UC-03<br/>Open and View Diagram"))
        end
        subgraph COLLAB["Real-time Collaboration"]
            UC04(("UC-04<br/>Follow Live Updates<br/>and Presence"))
            UC06(("UC-06<br/>Join Collaboration<br/>Session"))
            UC07(("UC-07<br/>Collaborate in Real Time"))
            UC09(("UC-09<br/>Leave Collaboration<br/>Session"))
            UC10(("UC-10<br/>Reconnect and<br/>Resynchronize"))
            UC16(("UC-16<br/>Manage Collaboration<br/>Session"))
        end
        subgraph EDIT["Diagram Editing"]
            UC05(("UC-05<br/>Edit Diagram Content"))
            UC08(("UC-08<br/>Undo and Redo Edit"))
        end
        subgraph SHARE["Diagram Sharing and Access Control"]
            UC11(("UC-11<br/>Share Diagram and<br/>Manage Access"))
            UC12(("UC-12<br/>Delete Diagram"))
        end
        subgraph VERSION["Version Management"]
            UC13(("UC-13<br/>Create Version Snapshot"))
            UC14(("UC-14<br/>View Version History"))
            UC15(("UC-15<br/>Restore Diagram Version"))
        end
    end

    UserActor --- UC01
    UserActor --- UC02
    ViewerActor --- UC03
    ViewerActor --- UC04
    EditorActor --- UC05
    EditorActor --- UC06
    EditorActor --- UC07
    EditorActor --- UC08
    EditorActor --- UC09
    EditorActor --- UC10
    OwnerActor --- UC11
    OwnerActor --- UC12
    OwnerActor --- UC13
    OwnerActor --- UC14
    OwnerActor --- UC15
    OwnerActor --- UC16
"""

CONTEXT = """
flowchart LR
    UserActor(["User"])
    ViewerActor(["Viewer"])
    EditorActor(["Editor"])
    OwnerActor(["Owner"])

    subgraph SYS["Diagram Interaction and Collaboration System (DIS)"]
    direction TB
        M1["Diagram Editing"]
        M2["Diagram Storage"]
        M3["Diagram Sharing and Access Control"]
        M4["Real-time Collaboration"]
        M5["Version Management"]
    end

    UserActor --> M1
    UserActor --> M2
    ViewerActor --> M2
    ViewerActor --> M4
    EditorActor --> M1
    EditorActor --> M4
    OwnerActor --> M3
    OwnerActor --> M5
    M1 --> M2
    M3 --> M2
    M4 --> M2
    M5 --> M2
"""

ENTITY_CLASSES = """
classDiagram
    direction LR
    class User {
        +Long userId
        +String fullName
        +String email
        +String passwordHash
        +Instant createdAt
    }
    class Diagram {
        +Long diagramId
        +Long ownerId
        +String name
        +String description
        +String diagramType
        +JSON content
        +Long currentVersionId
        +Long serverSeq
        +Long lastFlushedSeq
        +Instant flushedAt
        +Long objectVersion
        +Instant createdAt
        +Instant updatedAt
    }
    class DiagramVersion {
        +Long versionId
        +Long diagramId
        +Integer versionNumber
        +JSON snapshot
        +Long createdBy
        +String description
        +Long sessionId
        +Long serverSeq
        +VersionSource source
        +Instant createdAt
    }
    class DiagramSession {
        +Long sessionId
        +Long diagramId
        +SessionStatus status
        +Instant startedAt
        +Instant endedAt
        +Instant lastActiveAt
        +JSON tempSnapshot
        +Instant lastSnapshotAt
        +Long lastSnapshotSeq
        +Long flushedSeq
        +Instant flushedAt
        +Long activeDiagramId
    }
    class SessionParticipant {
        +Long participantId
        +Long sessionId
        +Long userId
        +DiagramRole role
        +Instant joinedAt
        +Instant leftAt
        +ConnectionStatus connectionStatus
    }
    class DiagramAccess {
        +Long accessId
        +Long diagramId
        +Long userId
        +Permission permission
        +Instant grantedAt
    }

    User "1" --> "0..*" Diagram : owns
    Diagram "1" --> "0..*" DiagramVersion : has
    Diagram "1" --> "0..*" DiagramSession : has
    DiagramSession "1" --> "0..*" SessionParticipant : contains
    User "1" --> "0..*" SessionParticipant : participates
    Diagram "1" --> "0..*" DiagramAccess : grants
    User "1" --> "0..*" DiagramAccess : receives
    User "1" --> "0..*" DiagramVersion : creates
"""

BOUNDARY_CLASSES = """
classDiagram
    direction LR
    class UserActor { <<actor>> }
    class ViewerActor { <<actor>> }
    class EditorActor { <<actor>> }
    class OwnerActor { <<actor>> }

    class WorkspaceUI {
        +openWorkspace()
        +searchDiagrams(keyword)
        +openDiagram(diagramId)
        +deleteDiagram(diagramId)
    }
    class EditorUI {
        +openEditor(diagramId)
        +joinCollaboration()
        +showConnectionStatus()
    }
    class CanvasUI {
        +applyLocalEdit(objectId, fieldSet)
        +renderRemoteUpdate(update)
        +showRemoteCursor(cursor)
    }
    class ShareUI {
        +inviteUser(email, permission)
        +changePermission(accessId, permission)
        +revokeAccess(accessId)
    }
    class VersionUI {
        +listVersions(diagramId)
        +createSnapshot(description)
        +restoreVersion(versionId)
    }
    class PresenceUI {
        +renderParticipants(list)
        +renderCursor(cursor)
    }
    class SessionUI {
        +listParticipants(sessionId)
        +leaveSession(sessionId)
        +forceEndSession(sessionId)
    }
    class ReconnectUI {
        +showReconnecting()
        +showResynced()
    }
    class AccessDeniedUI {
        +showDenied(reason)
    }

    UserActor --> WorkspaceUI
    ViewerActor --> WorkspaceUI
    ViewerActor --> EditorUI
    EditorActor --> CanvasUI
    EditorActor --> SessionUI
    OwnerActor --> ShareUI
    OwnerActor --> VersionUI
    OwnerActor --> SessionUI
    EditorUI --> PresenceUI
    EditorUI --> ReconnectUI
    WorkspaceUI --> AccessDeniedUI
"""

CONTROL_CLASSES = """
classDiagram
    direction TB
    class DiagramControl { <<abstract>> }
    class AccessController
    class DiagramEditorController
    class CollaborationController
    class SynchronizationController
    class SequenceService
    class FlushScheduler
    class SnapshotScheduler
    class SessionGraceSweeper
    class VersionController
    class SessionController

    DiagramControl <|-- AccessController
    DiagramControl <|-- DiagramEditorController
    DiagramControl <|-- CollaborationController
    DiagramControl <|-- VersionController
    DiagramControl <|-- SessionController
    DiagramControl <|-- SynchronizationController

    DiagramEditorController --> AccessController
    CollaborationController --> AccessController
    VersionController --> AccessController
    SessionController --> AccessController
    SynchronizationController --> AccessController
    SynchronizationController --> SequenceService
    CollaborationController --> SessionController
    SessionController --> FlushScheduler
    SessionController --> SessionGraceSweeper
    SnapshotScheduler --> FlushScheduler
    FlushScheduler --> SequenceService
"""

STATE_SESSION = """
stateDiagram-v2
    [*] --> Active
    state Active {
        [*] --> Occupied
        Occupied --> WaitingGrace : last participant leaves
        WaitingGrace --> Occupied : rejoin or activity
        WaitingGrace --> Closing : now - lastActiveAt > 2 minutes
        Closing --> [*] : final flush complete
    }
    Active --> Ended : owner force end
    Ended --> [*]
"""

STATE_PARTICIPANT = """
stateDiagram-v2
    [*] --> Joined
    Joined --> Connected : handshake complete
    Connected --> Disconnected : transport lost
    Disconnected --> Connected : reconnect before grace end
    Connected --> Left : leave
    Disconnected --> Left : session ends or membership evicted
    Left --> [*]
"""

STATE_SYNC = """
stateDiagram-v2
    [*] --> Disconnected
    Disconnected --> Handshaking : JOIN clientId, lastSeq
    Handshaking --> Replaying : ring-buffer covers lastSeq
    Handshaking --> Resyncing : history unavailable
    Replaying --> Ready : ordered replay applied
    Resyncing --> Ready : full state applied
    Ready --> Ready : seq = lastApplied + 1
    Ready --> Ready : duplicate seq discarded
    Ready --> BufferingGap : seq > lastApplied + 1
    BufferingGap --> Ready : REQUEST_REPLAY applied
    Ready --> Disconnected : transport lost
"""

STATE_FLUSH = """
stateDiagram-v2
    [*] --> Clean
    Clean --> Dirty : accepted transaction
    Dirty --> Dirty : new transaction resets debounce
    Dirty --> FlushDue : debounce 250-1000 ms
    Dirty --> SnapshotDue : 5 s snapshot timer
    FlushDue --> Flushing : acquire writer and diagram lock
    SnapshotDue --> Flushing : acquire writer and diagram lock
    Flushing --> Clean : write succeeds, seq advanced
    Flushing --> Dirty : optimistic-lock retry exhausted
    Flushing --> Dirty : transient failure, retry later
    Clean --> Clean : snapshot coalesced with flushed content
"""


def build():
    return [
        write("requirements/use-case.mmd", USE_CASE),
        write("analysis/context.mmd", CONTEXT),
        write("analysis/entity-classes.mmd", ENTITY_CLASSES),
        write("analysis/external-boundary-classes.mmd", BOUNDARY_CLASSES),
        write("analysis/control-classes.mmd", CONTROL_CLASSES),
        write("analysis/state/diagram-session.mmd", STATE_SESSION),
        write("analysis/state/session-participant.mmd", STATE_PARTICIPANT),
        write("analysis/state/synchronization.mmd", STATE_SYNC),
        write("analysis/state/flush-scheduler.mmd", STATE_FLUSH),
    ]


if __name__ == "__main__":
    for path in build():
        print(path.relative_to(ROOT))