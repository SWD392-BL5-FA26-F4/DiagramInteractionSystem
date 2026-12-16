"""Generate the COMET design-level DIS diagrams as Mermaid sources."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "diagrams" / "design"


def write(name, text):
    OUT.mkdir(parents=True, exist_ok=True)
    path = OUT / f"{name}.mmd"
    path.write_text(text.strip() + "\n", encoding="utf-8")
    return path


INTEGRATED = """
flowchart LR
    subgraph CLIENT["Client Subsystem"]
    direction TB
        WUI["WorkspaceUI"]
        EUI["EditorUI"]
        CUI["CanvasUI"]
        PUI["PresenceUI"]
        SHUI["ShareUI"]
        VUI["VersionUI"]
        SUI["SessionUI"]
    end
    subgraph SPRING["Spring Application Subsystem"]
    direction TB
        AC["AccessController"]
        DEC["DiagramEditorController"]
        CC["CollaborationController"]
        VC["VersionController"]
        SC["SessionController"]
        FS["FlushScheduler"]
        GS["SessionGraceSweeper"]
        MC["MembershipCache"]
    end
    subgraph SIDE["Collaboration Sidecar Subsystem"]
    direction TB
        YS["YjsSidecar"]
        SYNC["SynchronizationController"]
        SEQ["SequenceService"]
        LD["LiveDocument"]
        RB["ReplayBuffer"]
    end
    subgraph DATA["Persistence Subsystem"]
        DB[("MySQL")]
    end

    WUI -->|UC-01, UC-02, UC-03, UC-12| AC
    SHUI -->|UC-11| AC
    VUI -->|UC-13, UC-14, UC-15| VC
    SUI -->|UC-09, UC-16| CC
    CUI -->|UC-05, UC-07, UC-08| YS
    EUI -->|UC-04, UC-06, UC-10| SYNC
    PUI <-->|presence| YS
    AC --> MC
    DEC --> AC
    CC --> AC
    VC --> AC
    SC --> AC
    SYNC --> AC
    SYNC --> SEQ
    YS --> SYNC
    SYNC --> LD
    SEQ --> RB
    SC --> FS
    SC --> GS
    FS --> DB
    AC --> DB
    DEC --> DB
    VC --> DB
"""

PRELIMINARY = """
flowchart TB
    subgraph PRES["Presentation Layer"]
    direction LR
        SPA["React SPA"]
        EDITOR["Diagram Editor"]
        CANVAS["Canvas Renderer"]
        OVERLAY["Presence Overlay outside React"]
    end
    subgraph APP["Application Layer - Spring Boot"]
    direction LR
        API["REST and STOMP API"]
        AUTHZ["Access and Role Service"]
        DIAG["Diagram Application Service"]
        VERS["Version Application Service"]
        SESSION["Session Coordination Service"]
        FLUSH["Flush Scheduler - single writer"]
    end
    subgraph RT["Realtime Layer - Node Sidecar"]
    direction LR
        WS["Yjs WebSocket Gateway"]
        LOCK["Per-diagram Lock"]
        SEQ["Sequence Service"]
        LIVE["LiveDocument Store"]
        REPLAY["Replay Ring Buffer"]
    end
    subgraph DOM["Domain Layer"]
    direction LR
        ENT["User, Diagram, DiagramVersion, DiagramSession, SessionParticipant, DiagramAccess"]
    end
    subgraph INFRA["Infrastructure Layer"]
    direction LR
        MYSQL[("MySQL")]
        FLYWAY["Flyway"]
        METRICS["Micrometer to Prometheus"]
    end

    SPA --> API
    EDITOR --> CANVAS
    EDITOR --> OVERLAY
    EDITOR <--> WS
    API --> AUTHZ
    API --> DIAG
    API --> VERS
    API --> SESSION
    WS --> LOCK --> LIVE
    WS --> SEQ --> REPLAY
    WS --> AUTHZ
    DIAG --> ENT
    VERS --> ENT
    SESSION --> ENT
    LIVE --> FLUSH
    FLUSH --> MYSQL
    DIAG --> MYSQL
    VERS --> MYSQL
    SESSION --> MYSQL
    FLYWAY --> MYSQL
    APP --> METRICS
    RT --> METRICS
"""

IMPROVED = """
flowchart TB
    subgraph CLIENT["Client"]
    direction LR
        UI["React UI"]
        YC["Yjs Client"]
        AW["Awareness and rAF Overlay"]
        OB["Ordered Buffer"]
        UNDO["Undo Manager"]
    end
    subgraph EDGE["Edge and Realtime"]
    direction LR
        WS["WebSocket Binary Gateway"]
        LOCK["Per-diagram Lock"]
        SEQ["serverSeq Authority"]
        LIVE["LiveDocument RAM Truth"]
        RB["Replay Ring Buffer"]
    end
    subgraph APP["Spring Services"]
    direction LR
        AUTHZ["Authz Callback and Membership Cache"]
        FLUSH["FlushScheduler - only writer"]
        SNAP["SnapshotScheduler - marks due only"]
        SWEEP["SessionGraceSweeper"]
        VERS["VersionService"]
        SESSION["CollaborationService"]
    end
    subgraph DB["Persistence"]
        MYSQL[("MySQL with Flyway DDL")]
    end

    UI --> YC
    YC --> WS
    WS --> AUTHZ
    AUTHZ --> LOCK
    LOCK --> LIVE
    LIVE --> SEQ
    SEQ --> RB
    RB --> WS
    WS --> OB
    OB --> YC
    AW --> WS
    UNDO --> YC
    LIVE --> FLUSH
    SNAP --> FLUSH
    FLUSH --> MYSQL
    SWEEP --> FLUSH
    SWEEP --> SESSION
    SESSION --> MYSQL
    VERS --> LIVE
    VERS --> MYSQL

    G1["GUARD: one transaction = one serverSeq; broadcast before lock release"]
    G2["GUARD: @Version objectVersion plus bounded retry"]
    G3["GUARD: one writer for Diagram.content and tempSnapshot"]
    G4["GUARD: membership cache evicted on revoke or downgrade"]
    G5["GUARD: generated activeDiagramId UNIQUE enforces one ACTIVE session"]
    G6["GUARD: reconnect JOIN lastSeq before new operations"]
    LOCK --- G1
    FLUSH --- G2
    FLUSH --- G3
    AUTHZ --- G4
    SESSION --- G5
    OB --- G6
"""

TASK = """
flowchart LR
    subgraph BROWSER["Browser Node"]
    direction TB
        UI_TASK["UI Event Task"]
        Y_TASK["Yjs Client Task"]
        AW_TASK["Awareness / rAF Task"]
        BUF_TASK["Ordered Buffer Task"]
        UNDO_TASK["Undo Stack Task"]
    end
    subgraph SPRING["Spring Boot Node"]
    direction TB
        REST_TASK["REST and STOMP Task"]
        AUTH_TASK["Authz / Membership Cache Task"]
        FLUSH_TASK["Flush Writer Task"]
        SWEEP_TASK["Grace Sweeper Task"]
        VERSION_TASK["Version Task"]
    end
    subgraph SIDECAR["Node.js Collaboration Sidecar"]
    direction TB
        WS_TASK["WebSocket Session Task"]
        LOCK_TASK["Per-diagram Serialization Task"]
        SEQ_TASK["Sequence and Broadcast Task"]
        LIVE_TASK["LiveDocument Registry Task"]
    end
    subgraph DBNODE["MySQL Node"]
        DB_TASK[("Transaction and Index I/O")]
    end
    subgraph OBS["Observability"]
        METRIC["Prometheus Scrape"]
    end

    UI_TASK --> Y_TASK
    Y_TASK <-->|WebSocket binary| WS_TASK
    AW_TASK <-->|Awareness| WS_TASK
    WS_TASK <--> BUF_TASK
    UNDO_TASK --> Y_TASK
    WS_TASK --> LOCK_TASK --> LIVE_TASK
    LOCK_TASK --> SEQ_TASK
    SEQ_TASK --> WS_TASK
    WS_TASK <-->|authz callback| AUTH_TASK
    LIVE_TASK -->|persist callback| FLUSH_TASK
    REST_TASK --> AUTH_TASK
    REST_TASK --> VERSION_TASK
    SWEEP_TASK --> FLUSH_TASK
    FLUSH_TASK --> DB_TASK
    VERSION_TASK --> DB_TASK
    AUTH_TASK --> DB_TASK
    SPRING --> METRIC
    SIDECAR --> METRIC
"""

COMPONENTS = """
flowchart TB
    subgraph FRONT["Web Client"]
    direction LR
        C1[["Workspace Component"]]
        C2[["Diagram Editor Component"]]
        C3[["Collaboration Client Component"]]
        C4[["Presence Overlay Component"]]
        C5[["Share and Version Component"]]
    end
    subgraph BACK["Spring Boot Application"]
    direction LR
        C6[["REST API Component"]]
        C7[["Authorization Component"]]
        C8[["Diagram Management Component"]]
        C9[["Collaboration Coordination Component"]]
        C10[["Version Management Component"]]
        C11[["Flush Scheduler Component"]]
    end
    subgraph SIDE["Collaboration Sidecar"]
    direction LR
        C12[["Yjs Session Component"]]
        C13[["Sequence and Replay Component"]]
        C14[["LiveDocument Registry Component"]]
    end
    subgraph INFRA["Infrastructure"]
    direction LR
        C15[["MySQL Adapter"]]
        C16[["Flyway Migration Component"]]
        C17[["Metrics Component"]]
    end

    C1 --> C6
    C2 --> C6
    C3 --> C12
    C4 --> C12
    C5 --> C6
    C6 --> C7
    C6 --> C8
    C6 --> C9
    C6 --> C10
    C7 --> C9
    C9 --> C11
    C9 --> C12
    C12 --> C13
    C12 --> C14
    C8 --> C15
    C10 --> C15
    C11 --> C15
    C9 --> C15
    C16 --> C15
    BACK --> C17
    SIDE --> C17
"""

PACKAGES = """
flowchart TB
    subgraph FE["com.dis.frontend"]
    direction LR
        FE1["workspace"]
        FE2["editor"]
        FE3["canvas"]
        FE4["presence"]
        FE5["share"]
        FE6["version"]
    end
    subgraph API["com.dis.api"]
    direction LR
        API1["workspace"]
        API2["diagram"]
        API3["access"]
        API4["collaboration"]
        API5["version"]
        API6["session"]
    end
    subgraph DOMAIN["com.dis.domain"]
    direction LR
        D1["user"]
        D2["diagram"]
        D3["version"]
        D4["session"]
        D5["participant"]
        D6["access"]
    end
    subgraph RUNTIME["com.dis.runtime"]
    direction LR
        R1["livedocument"]
        R2["sequence"]
        R3["flush"]
        R4["sweeper"]
        R5["membership"]
    end
    subgraph INFRA["com.dis.infrastructure"]
    direction LR
        I1["persistence"]
        I2["yjs"]
        I3["metrics"]
        I4["security"]
        I5["migration"]
    end
    subgraph SIDECAR["com.dis.sidecar"]
    direction LR
        S1["session"]
        S2["sync"]
        S3["authz-client"]
        S4["sequence"]
    end

    FE --> API
    API --> DOMAIN
    API --> RUNTIME
    RUNTIME --> DOMAIN
    RUNTIME --> INFRA
    SIDECAR --> RUNTIME
    SIDECAR --> API
    INFRA --> DOMAIN
"""

DESIGN_CLASSES = """
classDiagram
    direction TB
    namespace Domain {
        class User {
            +Long userId
            +String email
        }
        class Diagram {
            +Long diagramId
            +JSON content
            +Long serverSeq
            +Long objectVersion
        }
        class DiagramVersion {
            +Long versionId
            +Integer versionNumber
            +JSON snapshot
            +VersionSource source
        }
        class DiagramSession {
            +Long sessionId
            +SessionStatus status
            +JSON tempSnapshot
            +Instant lastActiveAt
        }
        class SessionParticipant {
            +Long participantId
            +DiagramRole role
            +ConnectionStatus connectionStatus
        }
        class DiagramAccess {
            +Long accessId
            +Permission permission
        }
    }
    namespace Application {
        class DiagramEditorController
        class AccessController
        class CollaborationController
        class VersionController
        class SessionController
    }
    namespace Runtime {
        class LiveDocumentStore {
            +acquire(diagramId)
            +getOrLoad(diagramId)
            +evictIfClean(diagramId)
        }
        class LiveDocument {
            +YDoc doc
            +Long serverSeq
            +boolean dirty
        }
        class SequenceService {
            +long next(diagramId)
            +append(transaction)
        }
        class ReplayBuffer {
            +boolean covers(lastSeq)
            +List since(lastSeq)
        }
        class FlushScheduler {
            +markDirty(diagramId)
            +flushDue()
        }
        class SnapshotScheduler
        class SessionGraceSweeper
        class MembershipCache
    }
    namespace Infrastructure {
        class DiagramRepository
        class VersionRepository
        class AccessRepository
        class SessionRepository
        class ParticipantRepository
        class YjsGateway
        class MetricRegistry
    }
    namespace Client {
        class WorkspaceUI
        class EditorUI
        class CanvasUI
        class PresenceUI
        class UndoManager
        class OrderedBuffer
    }

    Diagram "1" -- "0..*" DiagramVersion
    Diagram "1" -- "0..*" DiagramSession
    Diagram "1" -- "0..*" DiagramAccess
    DiagramSession "1" -- "0..*" SessionParticipant
    User "1" -- "0..*" DiagramAccess
    User "1" -- "0..*" SessionParticipant
    DiagramEditorController --> AccessController
    CollaborationController --> AccessController
    VersionController --> AccessController
    SessionController --> AccessController
    DiagramEditorController --> DiagramRepository
    VersionController --> VersionRepository
    CollaborationController --> SessionRepository
    SessionController --> ParticipantRepository
    CollaborationController --> LiveDocumentStore
    VersionController --> LiveDocumentStore
    LiveDocumentStore --> LiveDocument
    LiveDocumentStore --> SequenceService
    SequenceService --> ReplayBuffer
    SessionController --> FlushScheduler
    SessionController --> SessionGraceSweeper
    SnapshotScheduler --> FlushScheduler
    FlushScheduler --> DiagramRepository
    FlushScheduler --> MetricRegistry
    CanvasUI --> OrderedBuffer
    CanvasUI --> UndoManager
    EditorUI --> YjsGateway
    WorkspaceUI --> DiagramEditorController
"""

SEQ_REALTIME = """
sequenceDiagram
    autonumber
    participant EC as EditorClient
    participant YS as YjsSidecar
    participant AZ as AuthzCallback
    participant LDS as LiveDocumentStore
    participant LK as PerDiagramLock
    participant SQ as SequenceService
    participant RB as ReplayBuffer
    participant BG as BroadcastGateway
    participant FS as FlushScheduler
    participant DB as DiagramRepository
    participant MT as MetricRegistry

    EC->>YS: Yjs update (field-set MOVE x,y)
    YS->>AZ: authorize(userId, diagramId)
    AZ-->>YS: role Editor or Owner
    alt unauthorized
        YS-->>EC: rejection (no seq, no broadcast)
        AZ->>MT: increment authzRejected
    else authorized
        YS->>LK: acquire(diagramId)
        YS->>LDS: apply(update)
        YS->>SQ: next(diagramId)
        SQ->>RB: append(serverSeq, update)
        YS->>BG: broadcast(serverSeq, clientId, update)
        BG-->>EC: ordered remote update
        YS->>LK: release(diagramId)
        LDS->>FS: markDirty(diagramId)
        FS->>DB: debounce flush with @Version
        DB-->>FS: committed or OptimisticLockException
        FS->>MT: record flush lag and duration
    end
"""

SEQ_RECONNECT = """
sequenceDiagram
    autonumber
    participant EC as EditorClient
    participant RC as ReconnectController
    participant YS as YjsSidecar
    participant RB as ReplayBuffer
    participant LDS as LiveDocumentStore
    participant SL as SnapshotLoader
    participant OB as OrderedBuffer
    participant QT as QueuedTransactionStore

    EC->>RC: transport disconnected
    RC->>RC: exponential backoff
    RC->>YS: JOIN clientId, lastSeq
    YS->>LDS: getOrLoad(diagramId)
    alt ring buffer covers lastSeq
        YS->>RB: since(lastSeq)
        RB-->>YS: ordered transactions
        YS-->>RC: REPLAY transactions
    else history unavailable
        YS->>SL: load snapshot and serverSeq
        SL-->>YS: full state
        YS-->>RC: RESYNC_FULL_STATE
    end
    RC->>OB: reset(expectedSeq)
    RC->>EC: apply replay or snapshot
    RC->>QT: drain queued local transactions
    QT-->>YS: send only after handshake
    RC-->>EC: connected
"""

SEQ_RESTORE = """
sequenceDiagram
    autonumber
    participant OUI as OwnerUI
    participant VC as VersionController
    participant AC as AccessController
    participant VR as VersionRepository
    participant LDS as LiveDocumentStore
    participant LK as PerDiagramLock
    participant SQ as SequenceService
    participant BG as BroadcastGateway
    participant DR as DiagramRepository
    participant MT as MetricRegistry

    OUI->>VC: restore(versionId)
    VC->>AC: requireOwner(userId, diagramId)
    AC-->>VC: authorized
    VC->>VR: loadSnapshot(versionId)
    VR-->>VC: snapshot, serverSeq
    VC->>LK: acquire(diagramId)
    VC->>VR: insert RESTORE version
    VC->>DR: update content and currentVersionId with @Version
    DR-->>VC: committed
    VC->>LDS: replaceAuthoritativeState(snapshot)
    VC->>SQ: next(diagramId)
    SQ->>BG: broadcast restore transaction
    BG-->>OUI: participants receive restored state
    VC->>LK: release(diagramId)
    VC->>MT: record restore outcome
    VC-->>OUI: restored as new version
"""

SEQ_FINAL_FLUSH = """
sequenceDiagram
    autonumber
    participant SW as SessionGraceSweeper
    participant FS as FlushScheduler
    participant LDS as LiveDocumentStore
    participant DR as DiagramRepository
    participant DV as DiagramVersion
    participant DS as DiagramSession
    participant YS as YjsSidecar
    participant MT as MetricRegistry

    SW->>DS: find ACTIVE session with 0 participants and grace expired
    SW->>FS: finalFlush(sessionId)
    FS->>LDS: acquire diagram and inspect dirty state
    alt dirty content remains
        FS->>DR: write Diagram.content with @Version
        DR-->>FS: committed
        FS->>DV: create FINAL_FLUSH if content changed
    else already clean
        FS->>MT: increment skippedFinalFlush
    end
    FS->>DS: clear tempSnapshot, set ENDED, endedAt
    SW->>YS: close session channels
    SW->>LDS: evict clean LiveDocument
    SW->>MT: record grace outcome
"""

DEPLOYMENT = """
flowchart TB
    subgraph DEVICE["User Device"]
    direction TB
        BROWSER["Browser<br/>React SPA<br/>Yjs client<br/>Awareness overlay"]
    end
    subgraph APPHOST["Application Host"]
    direction TB
        SPRING["Spring Boot JVM<br/>REST, STOMP, authz,<br/>FlushScheduler, sweeper"]
        SIDE["Node.js Sidecar<br/>Yjs sessions, lock,<br/>serverSeq, ring buffer"]
    end
    subgraph DBHOST["Database Host"]
        MYSQL[("MySQL 8<br/>six domain entities<br/>Flyway schema")]
    end
    subgraph MON["Observability"]
        PROM["Prometheus"]
    end

    BROWSER <-->|HTTPS and STOMP| SPRING
    BROWSER <-->|WebSocket binary Yjs and Awareness| SIDE
    SIDE <-->|authz callback and persist callback| SPRING
    SPRING -->|JDBC| MYSQL
    SIDE -->|persist callback| SPRING
    SPRING -->|Micrometer| PROM
    SIDE -->|metrics| PROM
"""

DATABASE = """
erDiagram
    USER {
        bigint userId PK
        varchar fullName
        varchar email UK
        varchar passwordHash
        datetime createdAt
    }
    DIAGRAM {
        bigint diagramId PK
        bigint ownerId FK
        varchar name
        text description
        varchar diagramType
        json content
        bigint currentVersionId FK
        bigint serverSeq
        bigint lastFlushedSeq
        datetime flushedAt
        bigint objectVersion "JPA @Version"
        datetime createdAt
        datetime updatedAt
    }
    DIAGRAM_VERSION {
        bigint versionId PK
        bigint diagramId FK
        int versionNumber
        json snapshot
        bigint createdBy FK
        varchar description
        bigint sessionId FK
        bigint serverSeq
        enum source "MANUAL, FINAL_FLUSH, RESTORE"
        datetime createdAt
    }
    DIAGRAM_SESSION {
        bigint sessionId PK
        bigint diagramId FK
        enum status "ACTIVE, ENDED"
        datetime startedAt
        datetime endedAt
        datetime lastActiveAt
        json tempSnapshot
        datetime lastSnapshotAt
        bigint lastSnapshotSeq
        bigint flushedSeq
        datetime flushedAt
        bigint activeDiagramId "generated, UNIQUE"
        bigint finalFlushSessionId "generated, UNIQUE"
    }
    SESSION_PARTICIPANT {
        bigint participantId PK
        bigint sessionId FK
        bigint userId FK
        enum role
        datetime joinedAt
        datetime leftAt
        enum connectionStatus
    }
    DIAGRAM_ACCESS {
        bigint accessId PK
        bigint diagramId FK
        bigint userId FK
        enum permission
        datetime grantedAt
    }

    USER ||--o{ DIAGRAM : owns
    DIAGRAM ||--o{ DIAGRAM_VERSION : has
    DIAGRAM ||--o{ DIAGRAM_SESSION : has
    DIAGRAM_SESSION ||--o{ SESSION_PARTICIPANT : contains
    USER ||--o{ SESSION_PARTICIPANT : joins
    DIAGRAM ||--o{ DIAGRAM_ACCESS : grants
    USER ||--o{ DIAGRAM_ACCESS : receives
    USER ||--o{ DIAGRAM_VERSION : creates
"""


def build():
    files = {
        "integrated-communication": INTEGRATED,
        "preliminary-architecture": PRELIMINARY,
        "improved-architecture": IMPROVED,
        "task-architecture": TASK,
        "components": COMPONENTS,
        "packages": PACKAGES,
        "design-classes": DESIGN_CLASSES,
        "design-sequence-UC-07-realtime": SEQ_REALTIME,
        "design-sequence-UC-10-reconnect": SEQ_RECONNECT,
        "design-sequence-UC-15-restore": SEQ_RESTORE,
        "design-sequence-final-flush": SEQ_FINAL_FLUSH,
        "deployment": DEPLOYMENT,
        "database-schema": DATABASE,
    }
    return [write(name, text) for name, text in files.items()]


if __name__ == "__main__":
    for path in build():
        print(path.relative_to(ROOT))
