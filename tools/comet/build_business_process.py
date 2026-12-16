"""Generate the end-to-end DIS business process as a BPMN-style pool."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "diagrams" / "requirements"

PROCESS = """
flowchart TB
    subgraph POOL["Pool: DIS - Diagram Lifecycle"]
    direction TB
        subgraph L1["Lane: User / Editor / Owner"]
        direction LR
            U1(["Start: authenticated user"])
            U2["Open workspace or search diagrams"]
            U3["Create or open diagram"]
            U4["Edit diagram"]
            U5["Join collaboration"]
            U6["Leave collaboration"]
            U7["Share, manage access or versions"]
            U8(["End: diagram state available"])
        end
        subgraph L2["Lane: Web Client"]
        direction LR
            W1["Render workspace"]
            W2["Render editor and canvas"]
            W3["Stream cursor and drag ephemeral"]
            W4["Show presence and reconnect state"]
            W5["Show version history"]
        end
        subgraph L3["Lane: Spring Application Services"]
        direction LR
            S1["Authorize role Owner to Editor to Viewer to User"]
            S2["Coordinate session join and leave"]
            S3["Schedule dirty flush, snapshot and final flush"]
            S4["Create or restore version"]
            S5["Grant, change or revoke access"]
        end
        subgraph L4["Lane: Collaboration Sidecar"]
        direction LR
            C1["JOIN lastSeq and replay or resync"]
            C2["Serialize transaction by diagram"]
            C3["Assign serverSeq and broadcast inside lock"]
            C4["Merge Yjs fields and rebase drag"]
            C5["Grace 2 minutes then close session"]
        end
        subgraph L5["Lane: Persistence"]
        direction LR
            P1[("Diagram and access rows")]
            P2[("DiagramSession and participants")]
            P3[("Diagram.content and tempSnapshot")]
            P4[("DiagramVersion history")]
        end
    end

    U1 --> U2 --> W1 --> U3 --> W2 --> U4
    U4 --> C1 --> C2 --> C3 --> C4 --> W2
    U4 -.-> W3 -.-> C4
    U5 --> S2 --> C1
    U5 --> P2
    U4 --> S3
    S3 --> P3
    S3 --> P4
    U6 --> S2 --> C5
    C5 --> S3
    U7 --> S5 --> P1
    U7 --> S4 --> P4
    S4 --> W5 --> U8
    S1 --> S2
    S1 --> S4
    S1 --> S5
    C3 --> W4
    U3 --> P1
"""


def build():
    OUT.mkdir(parents=True, exist_ok=True)
    path = OUT / "business-process.mmd"
    path.write_text(PROCESS.strip() + "\n", encoding="utf-8")
    return [path]


if __name__ == "__main__":
    for item in build():
        print(item.relative_to(ROOT))