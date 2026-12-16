"""Generate the four COMET activity diagrams as BPMN-style pools with lanes."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "diagrams" / "analysis" / "activity"


def write(name, text):
    OUT.mkdir(parents=True, exist_ok=True)
    path = OUT / f"{name}.mmd"
    path.write_text(text.strip() + "\n", encoding="utf-8")
    return path


CREATION = """
flowchart TB
    subgraph POOL["Pool: DIS - Diagram Creation"]
    direction TB
        subgraph L1["Lane: User"]
        direction LR
            U1(["Start: authenticated user"])
            U2["Click New Diagram"]
            U3["Select diagram type"]
            U4{"Type valid?"}
            U5["Show type error"]
            U6(["End: diagram created, user is Owner"])
        end
        subgraph L2["Lane: Editor UI"]
        direction LR
            E1["Show creation error"]
            E2["Open editor with blank canvas"]
        end
        subgraph L3["Lane: Application Service"]
        direction LR
            S1["DiagramEditorController.createDiagram"]
            S2["Authorize authenticated user"]
            S3["Create Diagram with ownerId"]
        end
        subgraph L4["Lane: Persistence"]
        direction LR
            P1["Persist Diagram row"]
            P2{"Save successful?"}
            P3["Rollback transaction"]
        end
    end

    U1 --> U2 --> U3 --> U4
    U4 -->|No| U5 --> U2
    U4 -->|Yes| S1 --> S2 --> S3 --> P1 --> P2
    P2 -->|No| P3 --> E1 --> U2
    P2 -->|Yes| E2 --> U6
"""

JOINING = """
flowchart TB
    subgraph POOL["Pool: DIS - Join Collaboration Session"]
    direction TB
        subgraph L1["Lane: User / Editor"]
        direction LR
            U1(["Start: diagram opened"])
            U2["Click Join Collaboration"]
            U3["Show Access Denied"]
            U4(["End: denied"])
            U5(["End: joined as Editor or Viewer"])
        end
        subgraph L2["Lane: Client UI"]
        direction LR
            E1["Disable editing until handshake completes"]
            E2["Show participants and presence"]
            E3["Show reconnecting banner"]
        end
        subgraph L3["Lane: Collaboration Service"]
        direction LR
            C1["Check membership in RAM authz cache"]
            C2{"Has access?"}
            C3["Get or create ACTIVE DiagramSession"]
            C4["Create SessionParticipant joinedAt, role"]
        end
        subgraph L4["Lane: Synchronization Service"]
        direction LR
            S1["Receive JOIN clientId, lastSeq"]
            S2{"Ring-buffer covers lastSeq?"}
            S3["REPLAY ordered transactions"]
            S4["RESYNC_FULL_STATE snapshot, serverSeq"]
            S5["Mark client ready"]
            S6["Connection lost: exponential backoff"]
        end
        subgraph L5["Lane: Presence"]
        direction LR
            R1["Publish Awareness state"]
            R2["Broadcast presence to participants"]
        end
    end

    U1 --> U2 --> C1 --> C2
    C2 -->|No| U3 --> U4
    C2 -->|Yes| C3 --> C4 --> S1 --> S2
    S2 -->|Yes| S3 --> S5
    S2 -->|No| S4 --> S5
    S5 --> E1 --> R1 --> R2 --> E2 --> U5
    S5 --> S6 --> S1
    E3 -.-> S6
"""

EDITING = """
flowchart TB
    subgraph POOL["Pool: DIS - Collaborative Editing"]
    direction TB
        subgraph L1["Lane: Editor Client"]
        direction LR
            E1(["Start: ACTIVE session connected"])
            E2["Perform edit operation"]
            E3["Build Yjs transaction with field-set"]
            E4["Show rejection"]
            E5["Drag ephemeral cursor or object"]
            E6["Coalesce Awareness updates by rAF"]
            E7["Mouse release: send one x,y transaction"]
            E8{"More edits?"}
            E9(["End: edits synchronized and flushed"])
        end
        subgraph L2["Lane: Sidecar Sync"]
        direction LR
            S1["Receive WebSocket binary update"]
            S2["Reject: no seq, no broadcast"]
            S3["Acquire per-diagram lock"]
            S4["Apply update to Y.Doc"]
            S5["Append replay ring-buffer"]
            S6["Broadcast serverSeq, clientId, update"]
            S7["Release lock"]
        end
        subgraph L3["Lane: Application Authz and Sequence"]
        direction LR
            A1["Authz callback canEdit"]
            A2{"Authorized?"}
            A3["Assign one serverSeq"]
            A4{"Remote op touches dragging object?"}
            A5["Rebase local delta"]
            A6["Object deleted remotely: cancel drag"]
        end
        subgraph L4["Lane: Viewer and Presence"]
        direction LR
            V1["Receive broadcast"]
            V2{"Compare seq with lastApplied + 1"}
            V3["Apply in order and drain buffer"]
            V4["Discard duplicate"]
            V5["Buffer gap and REQUEST_REPLAY"]
            V6["Render remote ghost and cursor"]
        end
        subgraph L5["Lane: Flush and Persistence"]
        direction LR
            F1["Mark diagram dirty"]
            F2["Debounce 250-1000 ms"]
            F3["Serialize LiveDocument"]
            F4["Write Diagram.content with @Version"]
            F5{"Optimistic-lock retry available?"}
            F6["Retry in next writer cycle"]
            F7["Advance lastFlushedSeq"]
        end
    end

    E1 --> E2 --> E3 --> S1 --> S3 --> S4 --> A3 --> S5 --> S6 --> S7
    S1 --> A1 --> A2
    A2 -->|No| S2 --> E4
    A2 -->|Yes| S3
    S4 --> A4
    A4 -->|Yes| A5
    A4 -->|Object deleted| A6
    A4 -->|No| S5
    A5 --> S5
    S6 --> V1 --> V2
    V2 -->|Equal| V3
    V2 -->|Duplicate| V4
    V2 -->|Greater| V5 --> V3
    V1 --> V6
    S4 --> F1 --> F2 --> F3 --> F4 --> F5
    F5 -->|Yes| F7
    F5 -->|No| F6 --> F2
    E5 --> E6 --> E7 --> E3
    E9 --> E8
    E8 -->|Yes| E2
    E8 -->|No| E9
    V3 --> E8
    F7 --> E8
"""

RESTORATION = """
flowchart TB
    subgraph POOL["Pool: DIS - Version Restoration"]
    direction TB
        subgraph L1["Lane: Owner"]
        direction LR
            O1(["Start: owner opens history"])
            O2["Select version to restore"]
            O3["Confirm restoration"]
            O4(["End: restored as a new version"])
        end
        subgraph L2["Lane: Version UI"]
        direction LR
            V1["Request restore versionId"]
            V2["Show access denied"]
            V3["Show restored version number"]
        end
        subgraph L3["Lane: Version Service"]
        direction LR
            S1["Authorize Owner"]
            S2{"Owner?"}
            S3["Acquire diagram lock"]
            S4["Replace authoritative LiveDocument state"]
            S5["Create RESTORE DiagramVersion"]
        end
        subgraph L4["Lane: Live and Sync"]
        direction LR
            Q1["Assign restore serverSeq"]
            Q2["Broadcast restored state"]
            Q3["Participants apply ordered update"]
        end
        subgraph L5["Lane: Persistence"]
        direction LR
            P1["Load selected snapshot"]
            P2["Insert RESTORE version"]
            P3["Update Diagram content and currentVersionId"]
        end
    end

    O1 --> O2 --> O3 --> V1 --> S1 --> S2
    S2 -->|No| V2
    S2 -->|Yes| P1 --> S3 --> S4 --> Q1 --> Q2 --> Q3
    S4 --> S5 --> P2 --> P3 --> V3 --> O4
"""


def build():
    return [
        write("diagram-creation", CREATION),
        write("joining", JOINING),
        write("collaborative-editing", EDITING),
        write("version-restoration", RESTORATION),
    ]


if __name__ == "__main__":
    for path in build():
        print(path.relative_to(ROOT))