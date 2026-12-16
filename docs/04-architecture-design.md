# Document 04: Architecture & Design

**Project:** Diagram Interaction & Collaboration System (DICS)  
**Version:** 1.2  
**Last Updated:** 2024-12-16

## 1. Introduction

### 1.1 Purpose

This document presents the design model for DICS, covering architectural viewpoints, design class diagram, entity-relationship diagram, architectural decision records, and detailed class specifications. It represents Phase C design deliverables per COMET methodology.

### 1.2 Scope

**Phase C Design Modeling** (Items 8-13):
- **Item 8:** Preliminary architecture integration
- **Item 9:** Architectural decisions + DCD-01 + ERD-01
- **Item 10:** Design evaluation + improved design v2
- **Item 11:** Architecture viewpoints (Logical, Process, Deployment, Data)
- **Item 12:** Detailed class specifications
- **Item 13:** PIM/PSM classification

### 1.3 References

- [DIS_Master_Project_Context.md](../DIS_Master_Project_Context.md) v1.2 — §8-9 (collaboration mechanics), §12 (architecture), §13 (design requirements)
- [plan.md](../plan.md) — Items 8-13, §8 Phase C details
- [03-analysis-model.md](03-analysis-model.md) — Analysis classes, CDs, STDs
- [02-software-requirements.md](02-software-requirements.md) — NFRs, quality attributes

---

## 2. Architectural Overview (Item 8)

### 2.1 Architecture Style

**Primary:** Modular Monolith with Collaboration Sidecar

**Rationale:**
- v1 single-instance deployment (§12.6 scale-out gate not yet met)
- Clear module boundaries (M1-M5) within monolith
- Separation of concerns: Spring Boot handles auth/REST/DB/flush; Node.js sidecar handles Yjs CRDT + real-time sync
- Avoids premature microservices complexity while maintaining modularity

### 2.2 High-Level Components

```
┌─────────────────────────────────────────────────────────────┐
│                      Browser Client                          │
│  (React 18, Yjs client, WebSocket, REST client, STOMP)     │
└────────────┬────────────────────────────┬───────────────────┘
             │                            │
        WSS (binary)                 HTTPS (REST)
        Yjs sync +                   CRUD/sharing/
        Awareness                    version ops
             │                            │
             v                            v
┌────────────────────────┐    ┌──────────────────────────────┐
│  Collaboration Sidecar │◄───┤   Spring Boot Backend        │
│  (Node.js + Hocuspocus)│    │   (Modular Monolith)         │
│  - Y.Doc LiveDocument  │    │   - REST API                 │
│  - Per-diagram lock    │    │   - Authentication           │
│  - serverSeq assign    │    │   - Authorization (authz     │
│  - Ring-buffer         │    │     callback to sidecar)     │
│  - Broadcast in-lock   │    │   - Persistence (JPA)        │
│  - Awareness ephemeral │    │   - FlushScheduler (single   │
│                        │    │     writer)                  │
│                        │    │   - Modules M1-M5            │
└────────────────────────┘    └────────┬─────────────────────┘
                                       │
                                  JDBC/Flyway
                                       │
                                       v
                              ┌─────────────────┐
                              │   MySQL 8.0+    │
                              │  (6 core tables)│
                              └─────────────────┘
```

### 2.3 Key Architectural Decisions (ADRs)

Detailed ADRs appear in §4. Summary:

| ADR | Decision | Rationale |
|-----|----------|-----------|
| ADR-01 | Yjs CRDT for field-level merge | Automatic conflict resolution, proven library |
| ADR-02 | Node.js sidecar for Yjs + Spring for auth/DB | Yjs ecosystem in Node.js; Spring for robust auth/transactions |
| ADR-03 | Single-writer flush on server | Prevents race conditions on `Diagram.content` writes |
| ADR-04 | Per-diagram lock (not global) | Concurrent editing on different diagrams (BR-16) |
| ADR-05 | serverSeq for total order | Gap detection, replay, resync after Yjs merge |
| ADR-06 | Ring-buffer for recent transactions | Efficient REPLAY on reconnect (bounded memory) |
| ADR-07 | Grace period 2 minutes | Balance responsiveness vs. unnecessary snapshots |
| ADR-08 | Flyway migrations with dedupe-before-UNIQUE | Safe schema evolution, prevents duplicate-key on rollout |
| ADR-09 | Ephemeral Awareness channel separate from durable | 0 DB queries for cursor, optimized for 30-60 FPS |
| ADR-10 | Generated unique `activeDiagramId` column | Enforces exactly-one-Active-session at DB level (DEC-06) |

---

## 3. Design Class Diagram (DCD-01, Item 9)

### 3.1 DCD-01 Overview

**Diagram:** `diagrams/design/classes/DICS-C-DCD-01-Design.drawio`

**Extends analysis model (D2a-05) with:**
- **6 core entity classes** (unchanged from analysis)
- **Runtime design classes** (§13.4 permitted exceptions):
  - `FlushScheduler` (single writer, coordinates dirty/temp/final flush)
  - `LiveDocument` (RAM-resident Y.Doc wrapper)
  - `RingBuffer<Transaction>` (bounded FIFO for REPLAY)
  - `MembershipCache` (RAM: (diagramId, userId) → role)
  - `DiagramTypeRegistry` (already in analysis as control, now detailed)
- **Control classes** from analysis (canonical names from GATE-B1)
- **Boundary classes** from analysis
- **Service layer interfaces** for testability

**Key Design Patterns:**
- **Facade:** `DiagramControllerFacade` as single entry point
- **Strategy:** `DiagramTypeRegistry` with pluggable type handlers
- **Observer:** Awareness broadcasts presence/cursor updates
- **Singleton:** `FlushScheduler` per diagram (managed by sidecar)
- **Repository:** Spring Data JPA repositories for entities

### 3.2 Runtime Classes (§13.4 Exceptions)

These classes exist only at design/implementation level, NOT as domain entities:

**FlushScheduler (per diagram):**
- Replaces analysis-phase `AutoSaveService` as the actual implementer
- Coordinates three flush layers:
  - Dirty flush: 250-1000ms debounce → serialize Y.Doc → write `Diagram.content` with @Version
  - Temp snapshot: every 5s → write `DiagramSession.tempSnapshot` column
  - Final flush: on grace expiry → write + optionally create DiagramVersion(FINAL_FLUSH)
- Single writer guarantee: only one FlushScheduler instance per diagram
- Attributes: `diagramId`, `isDirty`, `lastFlushTime`, `lastSnapshotTime`, `debounceTimer`, `snapshotTimer`
- Operations: `markDirty()`, `scheduleDirtyFlush()`, `scheduleTempSnapshot()`, `executeFinalFlush()`

**LiveDocument:**
- Wrapper for Yjs Y.Doc in RAM
- Lifetime: created on first join (or first edit for individual), evicted on session Ended
- Attributes: `diagramId`, `yDoc` (Y.Doc instance), `serverSeq` (current), `createdAt`, `lastAccessedAt`
- Operations: `applyTransaction()`, `serialize()`, `seedFromSnapshot()`

**RingBuffer<Transaction>:**
- Bounded FIFO buffer for recent transactions (sizing PROPOSAL: 1000 ops or 10 min retention)
- Enables REPLAY on reconnect without full resync
- Attributes: `capacity`, `transactions[]`, `head`, `tail`, `minSeq`, `maxSeq`
- Operations: `append(transaction, serverSeq)`, `getRange(fromSeq, toSeq)`, `contains(seq)`, `evictOld()`

**MembershipCache:**
- RAM cache: `(diagramId, userId) → {role, connected, checkedAt}`
- Checked once at subscribe (BR-33), not per operation
- Evicted on revoke/downgrade (DEC-09)
- Operations: `put(diagramId, userId, role)`, `get(diagramId, userId)`, `evict(diagramId, userId)`, `isConnected()`

### 3.3 Control Class Details (Canonical from GATE-B1)

**Key control classes with operations:**

**AccessService:**
- `shareDiagram(diagramId, inviteeUserId, permission)`
- `grantAccess(diagramId, userId, permission)`
- `changePermission(accessId, newPermission)`
- `revokeAccess(accessId)`
- `generateShareLink(diagramId, permission, expiry)`
- `redeemShareLink(token, userId)`
- `evictMembership(userId, diagramId)` → calls `MembershipCache.evict()`
- `forceDisconnectParticipant(userId, sessionId)` → calls `CollaborationService`

**PermissionChecker:**
- `canAccess(userId, diagramId) → boolean`
- `canEdit(userId, diagramId) → boolean`
- `canShare(userId, diagramId) → boolean`
- `canRestore(userId, diagramId) → boolean`
- `isOwner(userId, diagramId) → boolean`
- `resolveEffectiveRole(userId, diagramId) → Role` (cumulative Owner→Editor→Viewer→User)
- `checkMembershipAtSubscribe(userId, diagramId)` → cache in `MembershipCache`
- `assertAuthorized(userId, diagramId, operation)` → throws UnauthorizedException

**CollaborationService:**
- `getOrCreateActiveSession(diagramId) → DiagramSession` (DEC-06: exactly one Active including grace)
- `joinSession(diagramId, userId) → SessionParticipant`
- `leaveSession(sessionId, userId)`
- `onGraceExpired(sessionId)` → triggers `FlushScheduler.executeFinalFlush()`
- `forceEndSession(sessionId)` → Owner via UC-22

**SynchronizationService:**
- `authorizeOnceAtSubscribe(userId, diagramId)` → via `PermissionChecker`, cache in `MembershipCache`
- `applyFieldSetUnderLock(diagramId, fieldSet) → serverSeq`
- `assignServerSeq(diagramId) → long` (monotonic per diagram)
- `appendToRingBuffer(diagramId, transaction, serverSeq)`
- `broadcastInLock(diagramId, transaction, serverSeq)` → before lock release
- `handleJoinHandshake(clientId, lastSeq) → ReplayResponse | ResyncResponse`
- `handleGap(clientId, lastSeq)` → `REQUEST_REPLAY`
- `resolveConflict(op1, op2)` → Yjs CRDT merge by field

**VersionService:**
- `createSnapshot(diagramId, userId, description) → DiagramVersion` (source=MANUAL)
- `createPolicySnapshot(diagramId) → DiagramVersion` (source=MANUAL, timer/milestone)
- `createFinalFlushVersionIfChanged(diagramId, sessionId, lastEditorUserId) → DiagramVersion | null` (source=FINAL_FLUSH, max 1)
- `listHistory(diagramId) → List<DiagramVersion>`
- `getVersionDetail(versionId) → DiagramVersion`
- `compare(versionId1, versionId2) → DiffResult`
- `restoreAsNewVersion(versionId, userId) → DiagramVersion` (source=RESTORE, BR-18)

**DiagramStorageService:**
- `save(diagram)`
- `load(diagramId) → Diagram` (cold-load: content + overlay tempSnapshot if needed, seed serverSeq)
- `searchOwnedAndGranted(userId) → List<DiagramSummary>` (DEC-05)
- `deleteDiagram(diagramId)` (Owner only, force flush if Active)

---

## 4. Entity-Relationship Diagram (ERD-01, Item 9)

### 4.1 ERD-01 Physical Schema

**Diagram:** `diagrams/design/database/DICS-C-ERD-01-Physical.drawio`

**Tables (6 core entities):**

#### 4.1.1 User
```sql
CREATE TABLE User (
    userId BIGINT AUTO_INCREMENT PRIMARY KEY,
    fullName VARCHAR(255) NOT NULL,
    email VARCHAR(255) UNIQUE NOT NULL,
    passwordHash VARCHAR(255) NOT NULL,
    createdAt TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_email (email)
);
```

#### 4.1.2 Diagram
```sql
CREATE TABLE Diagram (
    diagramId BIGINT AUTO_INCREMENT PRIMARY KEY,
    ownerId BIGINT NOT NULL,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    diagramType VARCHAR(50) NOT NULL,
    content JSON NOT NULL,
    currentVersionId BIGINT,
    createdAt TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updatedAt TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    serverSeq BIGINT DEFAULT 0 NOT NULL,
    lastFlushedSeq BIGINT DEFAULT 0 NOT NULL,
    flushedAt TIMESTAMP,
    objectVersion INT DEFAULT 0 NOT NULL, -- @Version for optimistic locking
    
    FOREIGN KEY (ownerId) REFERENCES User(userId) ON DELETE CASCADE,
    FOREIGN KEY (currentVersionId) REFERENCES DiagramVersion(versionId) ON DELETE SET NULL,
    
    INDEX idx_owner (ownerId),
    INDEX idx_type (diagramType),
    INDEX idx_updated (updatedAt)
);
```

#### 4.1.3 DiagramVersion
```sql
CREATE TABLE DiagramVersion (
    versionId BIGINT AUTO_INCREMENT PRIMARY KEY,
    diagramId BIGINT NOT NULL,
    versionNumber INT NOT NULL,
    snapshot JSON NOT NULL,
    createdBy BIGINT NOT NULL,
    description TEXT,
    createdAt TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    sessionId BIGINT,
    serverSeq BIGINT,
    source ENUM('MANUAL', 'FINAL_FLUSH', 'RESTORE') NOT NULL,
    
    FOREIGN KEY (diagramId) REFERENCES Diagram(diagramId) ON DELETE CASCADE,
    FOREIGN KEY (createdBy) REFERENCES User(userId),
    FOREIGN KEY (sessionId) REFERENCES DiagramSession(sessionId) ON DELETE SET NULL,
    
    UNIQUE KEY uk_diagram_version (diagramId, versionNumber),
    INDEX idx_diagram (diagramId),
    INDEX idx_created (createdAt)
);
```

#### 4.1.4 DiagramSession
```sql
CREATE TABLE DiagramSession (
    sessionId BIGINT AUTO_INCREMENT PRIMARY KEY,
    diagramId BIGINT NOT NULL,
    status ENUM('Created', 'Active', 'Ended') NOT NULL,
    startedAt TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    endedAt TIMESTAMP,
    lastActiveAt TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    tempSnapshot JSON,
    lastSnapshotAt TIMESTAMP,
    lastSnapshotSeq BIGINT,
    flushedSeq BIGINT DEFAULT 0,
    flushedAt TIMESTAMP,
    activeDiagramId BIGINT AS (CASE WHEN status = 'Active' THEN diagramId ELSE NULL END) STORED,
    finalFlushSessionId BIGINT AS (sessionId) STORED,
    
    FOREIGN KEY (diagramId) REFERENCES Diagram(diagramId) ON DELETE CASCADE,
    
    UNIQUE KEY uk_active_diagram (activeDiagramId), -- Enforces exactly one Active session per diagram (DEC-06)
    INDEX idx_diagram (diagramId),
    INDEX idx_status (status),
    INDEX idx_last_active (lastActiveAt)
);
```

**Migration Note (ADR-08, mandatory):**
Before adding `uk_active_diagram` UNIQUE constraint, Flyway migration MUST:
1. Deduplicate: For each `diagramId` with >1 Active session, keep one canonical row (e.g., most recent `startedAt`), mark others as `Ended`
2. THEN add UNIQUE constraint
3. Never use `ddl-auto=update` (use Flyway explicit DDL)

**Explanation:**
- `activeDiagramId` is a generated column: `CASE WHEN status='Active' THEN diagramId ELSE NULL END`
- When status is Active, `activeDiagramId = diagramId`; when Ended, it's NULL
- UNIQUE constraint on `activeDiagramId` allows multiple NULL values (Ended sessions) but only one non-NULL per `diagramId`
- This enforces DEC-06 at database level (exactly one Active session per diagram, including grace period)

**finalFlushSessionId:**
- Generated column equal to `sessionId`
- UNIQUE constraint (not shown above for brevity; add separately if needed) prevents duplicate FINAL_FLUSH versions
- When grace expires and final flush creates DiagramVersion(source=FINAL_FLUSH), it stores this sessionId
- If sweeper/timer reruns idempotently, duplicate insert fails on UNIQUE → safe

#### 4.1.5 SessionParticipant
```sql
CREATE TABLE SessionParticipant (
    participantId BIGINT AUTO_INCREMENT PRIMARY KEY,
    sessionId BIGINT NOT NULL,
    userId BIGINT NOT NULL,
    role ENUM('Owner', 'Editor', 'Viewer') NOT NULL, -- Snapshot at join time (DEC-09)
    joinedAt TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    leftAt TIMESTAMP,
    connectionStatus ENUM('Joined', 'Connected', 'Disconnected', 'Left') NOT NULL,
    
    FOREIGN KEY (sessionId) REFERENCES DiagramSession(sessionId) ON DELETE CASCADE,
    FOREIGN KEY (userId) REFERENCES User(userId) ON DELETE CASCADE,
    
    INDEX idx_session (sessionId),
    INDEX idx_user (userId),
    INDEX idx_status (connectionStatus)
);
```

#### 4.1.6 DiagramAccess
```sql
CREATE TABLE DiagramAccess (
    accessId BIGINT AUTO_INCREMENT PRIMARY KEY,
    diagramId BIGINT NOT NULL,
    userId BIGINT NOT NULL,
    permission ENUM('Viewer', 'Editor') NOT NULL,
    grantedAt TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    
    FOREIGN KEY (diagramId) REFERENCES Diagram(diagramId) ON DELETE CASCADE,
    FOREIGN KEY (userId) REFERENCES User(userId) ON DELETE CASCADE,
    
    UNIQUE KEY uk_diagram_user (diagramId, userId), -- One access record per user per diagram
    INDEX idx_diagram (diagramId),
    INDEX idx_user (userId)
);
```

**Note:** Owner does NOT have a `DiagramAccess` row (§5.6, redundant with `Diagram.ownerId`).

### 4.2 Flyway Migration Strategy (ADR-08)

**Version control:** Schema changes managed by Flyway migrations in `src/main/resources/db/migration/`

**Naming:** `V{version}__{description}.sql`, e.g., `V001__Initial_Schema.sql`, `V002__Add_ServerSeq_Columns.sql`

**Key Migrations:**

**V001__Initial_Schema.sql:**
- Create 6 core tables
- Basic indexes
- FK constraints

**V002__Add_Collaboration_Columns.sql:**
- Add `Diagram.serverSeq`, `lastFlushedSeq`, `flushedAt`, `objectVersion`
- Add `DiagramSession.tempSnapshot`, `lastSnapshotAt`, `lastSnapshotSeq`, `flushedSeq`, `flushedAt`
- Add `DiagramVersion.sessionId`, `serverSeq`, `source`

**V003__Add_Active_Diagram_Unique.sql (Critical, ADR-08):**
```sql
-- Step 1: Deduplicate Active sessions (keep most recent per diagram)
UPDATE DiagramSession ds1
SET status = 'Ended', endedAt = NOW()
WHERE status = 'Active'
  AND EXISTS (
      SELECT 1 FROM DiagramSession ds2
      WHERE ds2.diagramId = ds1.diagramId
        AND ds2.status = 'Active'
        AND ds2.startedAt > ds1.startedAt
  );

-- Step 2: Add generated column
ALTER TABLE DiagramSession
ADD COLUMN activeDiagramId BIGINT AS (CASE WHEN status = 'Active' THEN diagramId ELSE NULL END) STORED;

-- Step 3: Add UNIQUE constraint
ALTER TABLE DiagramSession
ADD UNIQUE KEY uk_active_diagram (activeDiagramId);
```

**V004__Add_Final_Flush_Session_Unique.sql:**
```sql
ALTER TABLE DiagramSession
ADD COLUMN finalFlushSessionId BIGINT AS (sessionId) STORED;

-- Note: If strict UNIQUE needed, add:
-- ALTER TABLE DiagramVersion
-- ADD UNIQUE KEY uk_final_flush_session (finalFlushSessionId)
-- WHERE source = 'FINAL_FLUSH';
-- (MySQL 8.0.13+ supports functional indexes)
```

**Never use `spring.jpa.hibernate.ddl-auto=update`** — all schema changes via explicit Flyway migrations.

---

## 5. Architectural Decision Records (Item 9)

### ADR-01: Yjs CRDT for Conflict-Free Merge

**Status:** Accepted (v1.2 CONFIRMED)

**Context:**
- Need automatic conflict resolution for concurrent edits (NFR-10)
- Two editors moving same shape simultaneously
- Two editors editing different fields of same object

**Decision:** Use Yjs CRDT library for field-level merge.

**Consequences:**
- ✅ Automatic merge for different fields on same object (both kept)
- ✅ Deterministic CRDT resolution for same-field conflicts
- ✅ Proven library with active ecosystem
- ✅ Rebase support for drag operations
- ⚠️ Requires Node.js (Yjs ecosystem primarily JS/TS)
- ⚠️ Adds serverSeq on top of Yjs for total order (gap detection, replay)

**Alternatives Considered:**
- Operational Transform (OT): More complex, less proven for general structured data
- Last-write-wins: Loses concurrent updates
- Server-side locking only: Blocks during network lag

---

### ADR-02: Node.js Sidecar for Yjs + Spring Boot for Auth/DB

**Status:** Accepted (v1.2 CONFIRMED)

**Context:**
- Yjs ecosystem and best-performing implementations in Node.js/JavaScript
- Spring Boot mature for auth, transactions, JPA, business logic
- Need real-time WebSocket handling + robust CRUD/REST

**Decision:**
- **Collaboration Sidecar:** Node.js with Hocuspocus (or y-websocket) for Yjs sync
  - Holds LiveDocument (Y.Doc) on RAM
  - Handles WebSocket binary (Yjs protocol)
  - Applies transactions under per-diagram lock
  - Assigns serverSeq
  - Broadcasts before lock release
  - Manages Awareness (ephemeral presence/cursor)
- **Spring Boot Backend:** Auth, REST, DB, flush scheduling
  - Authz callback: Sidecar calls Spring REST endpoint `PermissionChecker.canEdit()` before accepting transaction
  - FlushScheduler (single writer) coordinates dirty/temp/final flush
  - Owns JPA repositories, Flyway migrations
  - Provides CRUD APIs for diagrams, sharing, versions

**Transport:**
- Client ↔ Sidecar: WSS binary (Hocuspocus/y-websocket) for Yjs sync + Awareness
- Client ↔ Spring: HTTPS REST for CRUD/sharing/version + STOMP WebSocket for flush/status notifications ONLY (not for edit operations)
- Sidecar ↔ Spring: HTTP REST callback for authz (`canEdit()`)

**Consequences:**
- ✅ Leverage best-of-breed: Yjs in Node.js, enterprise logic in Spring
- ✅ Clear separation: sidecar = real-time sync, Spring = auth + persistence
- ✅ Co-deployable in v1 (single-instance, same host/network)
- ⚠️ Two runtimes to manage (JVM + Node.js)
- ⚠️ Authz callback adds latency (~1-5ms local network, cached membership mitigates)

**Alternatives Considered:**
- Yjs in JVM (Kotlin/Java port): Immature, less ecosystem support
- Socket.IO: Not Yjs-native, would need custom protocol layer
- Spring WebFlux for real-time: Possible but Yjs ecosystem still Node.js-centric

---

### ADR-03: Single-Writer Flush on Server (FlushScheduler)

**Status:** Accepted (v1.2 CONFIRMED)

**Context:**
- Multiple clients cannot write `Diagram.content` simultaneously (race conditions)
- Need consistent flush of LiveDocument → DB
- Three flush layers: dirty, temp snapshot, final

**Decision:**
- Exactly one `FlushScheduler` instance per diagram (managed by sidecar or coordinator)
- FlushScheduler is the ONLY writer of:
  - `Diagram.content` (dirty flush)
  - `DiagramSession.tempSnapshot` (temp snapshot)
  - Final flush + optionally `DiagramVersion(FINAL_FLUSH)`
- Clients do NOT write whole content during Active session
- Checkpoint writes outside real-time (import, manual save when not Active) also go through FlushScheduler with `expectedVersion` + `expectedServerSeq` (BR-24)

**Consequences:**
- ✅ No race conditions on writes
- ✅ @Version optimistic locking with bounded retry
- ✅ Clear ownership
- ⚠️ Flush bottleneck per diagram (acceptable for v1 scale; debounce mitigates)
- ⚠️ Client cannot force immediate flush (debounce introduces lag up to 1s)

**Alternatives Considered:**
- Client writes directly: Race conditions, lost updates
- Distributed lock (Redis): Adds dependency, overkill for v1 single-instance

---

### ADR-04: Per-Diagram Lock (Not Global)

**Status:** Accepted (v1.2 CONFIRMED, BR-21)

**Context:**
- Need to prevent race during: apply transaction → assign serverSeq → broadcast
- Concurrent edits on DIFFERENT diagrams must not block each other (BR-16)

**Decision:**
- Lock granularity: one lock per `diagramId`
- Lock scope: `applyFieldSetUnderLock()` acquires lock, applies to Y.Doc, assigns seq, broadcasts, then releases
- Broadcast happens BEFORE lock release (BR-21, BR-22)

**Consequences:**
- ✅ Concurrent editing on different diagrams (scalability)
- ✅ Total order per diagram (serverSeq monotonic)
- ✅ No gap in seq within diagram
- ⚠️ Lock contention if many editors on SAME diagram (acceptable for v1 expected load)

**Alternatives Considered:**
- Global lock: Serializes all diagrams (bad for BR-16)
- No lock: Race conditions, seq gaps, broadcast out-of-order

---

### ADR-05: serverSeq for Total Order

**Status:** Accepted (v1.2 CONFIRMED, BR-28)

**Context:**
- Yjs CRDT provides causality but not total order
- Need gap detection for reconnect (missing transactions)
- Need replay mechanism (REPLAY from ring-buffer)

**Decision:**
- Assign monotonic `serverSeq` per diagram to each accepted transaction (1 transaction = 1 seq)
- Persist `Diagram.serverSeq` (current max)
- Client ordered-buffer: apply transaction only when `seq == lastApplied + 1` (BR-29)
- Gap detected → `REQUEST_REPLAY`

**Consequences:**
- ✅ Gap detection (receiver knows when seq jumps)
- ✅ Replay window (see ADR-06)
- ✅ Deduplication (by serverSeq + transactionId)
- ⚠️ Adds complexity on top of Yjs (necessary for reliability)

**Alternatives Considered:**
- Yjs vector clocks only: No total order, harder to detect gaps across clients
- Lamport timestamps: More complex, overkill for single-diagram scope

---

### ADR-06: Ring-Buffer for Recent Transactions

**Status:** Accepted (v1.2 CONFIRMED)

**Context:**
- Need efficient REPLAY on reconnect (UC-11)
- Cannot store all transactions forever (memory)
- Balance memory vs. resync frequency

**Decision:**
- Bounded ring-buffer in RAM (per diagram)
- Sizing PROPOSAL: 1000 transactions OR 10 minutes retention (whichever first)
- When client reconnects with `lastSeq`:
  - If `lastSeq` in buffer bounds: REPLAY transactions `(lastSeq, currentSeq]`
  - Else: RESYNC_FULL_STATE (serialize current Y.Doc)

**Consequences:**
- ✅ Fast reconnect for typical disconnections (<10 min, <1000 ops)
- ✅ Bounded memory per diagram
- ⚠️ Long disconnection → full resync (acceptable tradeoff)
- ⚠️ Buffer sizing affects resync frequency (tune in production)

**Alternatives Considered:**
- Persist all transactions: Unbounded storage
- No replay, always resync: Poor UX for brief disconnects

---

### ADR-07: Grace Period 2 Minutes

**Status:** Accepted (v1.2 CONFIRMED, DEC-06)

**Context:**
- Last participant leaves session
- Immediate session end → unnecessary version creation on brief leave/rejoin
- Too long grace → LiveDocument lingers in RAM, delays cleanup

**Decision:**
- 2-minute grace period after last participant leaves
- Session remains Active during grace
- LiveDocument kept on RAM
- Rejoin within grace: reuses session, no new row, no version
- Grace expiry: final flush + max 1 DiagramVersion(FINAL_FLUSH) if content changed + session Ended + evict

**Consequences:**
- ✅ Smooth rejoin experience (common for browser refresh, brief network blip)
- ✅ Avoids spurious version creation
- ⚠️ 2-minute delay for cleanup (acceptable for v1 scale)
- ⚠️ LiveDocument memory held during grace (bounded by concurrent sessions count)

**Alternatives Considered:**
- 0 grace (immediate end): Poor UX, many unnecessary versions
- 5+ minutes: Too much memory, delays feedback

---

### ADR-08: Flyway Migrations with Dedupe-Before-UNIQUE

**Status:** Accepted (v1.2 CONFIRMED)

**Context:**
- Need `activeDiagramId` UNIQUE constraint to enforce DEC-06 at DB level
- Cannot add UNIQUE if duplicate Active sessions already exist
- Schema evolution during rolling deployment

**Decision:**
- All schema changes via Flyway explicit migrations
- For `uk_active_diagram` constraint:
  1. Deduplicate: Mark old duplicate Active sessions as Ended (keep most recent per diagram)
  2. Add generated column `activeDiagramId`
  3. Add UNIQUE constraint
- Never use `spring.jpa.hibernate.ddl-auto=update` (manual Flyway only)

**Consequences:**
- ✅ Safe rollout (dedupe before constraint)
- ✅ Idempotent migrations
- ✅ Version-controlled schema
- ⚠️ Requires discipline (no ad-hoc schema changes)

**Alternatives Considered:**
- `ddl-auto=update`: Unsafe, can fail mid-rollout if duplicates exist
- Application-level constraint only: Race conditions possible

---

### ADR-09: Ephemeral Awareness Channel Separate from Durable

**Status:** Accepted (v1.2 CONFIRMED, BR-31, BR-34, BR-36)

**Context:**
- Cursor/drag updates at 30-60 FPS
- Cannot afford DB write per cursor move (NFR-01)
- Presence/cursor is transient (lossy acceptable)

**Decision:**
- **Ephemeral channel:** Yjs Awareness over same WebSocket (or separate channel)
  - Cursor position, drag ghost, presence status
  - No serverSeq, no DB persistence, no flush, no replay
  - Coalesced at client via requestAnimationFrame (rAF)
  - Latest-wins, dropped packets acceptable
  - Server handler: 0 DB queries (BR-36)
- **Durable channel:** Yjs sync for content edits
  - Has serverSeq, persisted via flush, replay on reconnect
- **Rendering:** Remote cursor via DOM overlay + `transform: translate3d()`, outside React/SVG (NFR-01)
- **Commit:** Drag ghost streams ephemeral; transaction with serverSeq created ONLY on mouse release (BR-31)
- **Online list single source:** Yjs Awareness (BR-34), not from `SessionParticipant` table

**Consequences:**
- ✅ 0 DB load for cursor (critical for NFR-01)
- ✅ Smooth 60 FPS rendering
- ✅ Separation of concerns
- ⚠️ Cursor position lost on disconnect (acceptable, re-sent on reconnect)

**Alternatives Considered:**
- Persist cursor to DB: NFR-01 impossible (DB bottleneck)
- Cursor through durable channel: Unnecessary reliability overhead

---

### ADR-10: Generated Unique activeDiagramId Column

**Status:** Accepted (v1.2 CONFIRMED, DEC-06)

**Context:**
- Need database-level enforcement of "exactly one Active session per diagram"
- Application-level check alone has race window
- MySQL does not support filtered unique indexes easily pre-8.0.13

**Decision:**
- Add generated column: `activeDiagramId BIGINT AS (CASE WHEN status='Active' THEN diagramId ELSE NULL END) STORED`
- Add UNIQUE constraint on `activeDiagramId`
- When status=Active: `activeDiagramId = diagramId` (unique)
- When status=Ended: `activeDiagramId = NULL` (many NULLs allowed in UNIQUE)
- Attempt to create second Active session for same diagram → duplicate key error → application retries reusing existing

**Consequences:**
- ✅ Database enforces constraint (no race)
- ✅ Works in MySQL 5.7+ (generated columns supported)
- ✅ Aligns with DEC-06 (exactly one Active including grace)
- ⚠️ Adds computed column (minor storage/index overhead)

**Alternatives Considered:**
- Application-level only: Race condition possible
- Trigger-based: More complex, harder to test
- CHECK constraint: MySQL < 8.0.16 does not enforce

---

## 6. Architecture Viewpoints (Item 11)

### 6.1 VP1-LOG: Logical Viewpoint

**Diagram:** `diagrams/design/architecture/DICS-C-VP1-Logical.drawio`

**Purpose:** Show software modules, subsystems, and logical dependencies.

**Key Elements:**
- 5 modules (M1-M5) with control classes
- Collaboration Sidecar as external component (logical separation from monolith)
- Authz callback: Sidecar → Spring `PermissionChecker`
- Flush delegation: Sidecar `FlushScheduler` → Spring `DiagramStorageService`
- Cross-cutting: `PermissionChecker` used by all modules

**Module Dependencies:**
```
M1 Editing → M2 Storage, M4 Collaboration (via SyncService)
M2 Storage → Persistence layer
M3 Sharing → M2 Storage (diagrams), Auth
M4 Collaboration → M2 Storage (sessions), M3 (PermissionChecker)
M5 Version → M2 Storage, M4 Collaboration (restore via LiveDocument)
```

---

### 6.2 VP2-PROC: Process/Concurrency Viewpoint

**Diagram:** `diagrams/design/architecture/DICS-C-VP2-Process.drawio`

**Purpose:** Show concurrency, synchronization, and process flow.

**Key Processes:**

**Process 1: Collaborative Edit with Lock/Seq/Broadcast**
1. Editor client creates Yjs transaction
2. Send to Sidecar via WebSocket binary
3. **Acquire per-diagram lock**
4. Authz callback → Spring (checks RAM cache)
5. Apply transaction to Y.Doc (Yjs merge)
6. Assign serverSeq (monotonic)
7. Append to ring-buffer
8. **Broadcast before releasing lock** (BR-21)
9. Release lock
10. Async: mark dirty → FlushScheduler

**Process 2: JOIN Handshake (Reconnect)**
1. Client sends `JOIN {clientId, lastSeq}`
2. Sidecar checks: session Active? lastSeq in ring-buffer?
3. If yes: REPLAY {transactions (lastSeq, currentSeq]}
4. If no: RESYNC_FULL_STATE {snapshot, currentServerSeq}
5. Client applies, marks ready

**Process 3: Flush Scheduling (Three Layers)**
- **Thread 1 (Dirty Flush):** Debounce timer → serialize Y.Doc → write `Diagram.content` with @Version → retry on conflict
- **Thread 2 (Temp Snapshot):** 5-second timer → serialize Y.Doc → write `DiagramSession.tempSnapshot`
- **Thread 3 (Grace Timer):** On last leave, start 2-min timer → if not canceled, final flush + create DiagramVersion(FINAL_FLUSH) if changed + evict

**Process 4: Ephemeral Awareness (Separate)**
- Cursor move → Awareness publish (no DB, no lock, coalesced rAF)
- Receiver: render via DOM transform (outside React)

**Concurrency Controls:**
- Per-diagram lock: serializes edits within one diagram
- Different diagrams: fully concurrent (BR-16)
- @Version optimistic lock: prevents flush conflicts

---

### 6.3 VP3-DEP: Deployment/Physical Viewpoint

**Diagram:** `diagrams/design/architecture/DICS-C-VP3-Deployment.drawio`

**Purpose:** Show physical deployment, nodes, protocols.

**v1 Single-Instance Deployment:**

```
┌─────────────────────────────────────────────────────────┐
│                   User Workstation                       │
│  - Modern Browser (Chrome 90+, Firefox 88+, Safari 14+) │
│  - React 18 App                                          │
│  - Yjs client library                                    │
│  - WebSocket client (y-websocket/Hocuspocus)            │
│  - REST client (Axios/Fetch)                             │
│  - STOMP client (SockJS)                                 │
└────────────┬───────────────────────────┬────────────────┘
             │                           │
        WSS (binary)                 HTTPS (REST)
        Yjs sync                     + WSS (STOMP)
             │                           │
             v                           v
┌────────────────────────────────────────────────────────┐
│              Application Server (Single VM/Container)   │
│                                                         │
│  ┌──────────────────────┐  ┌────────────────────────┐ │
│  │ Collaboration Sidecar│  │  Spring Boot App       │ │
│  │ (Node.js 18+)        │  │  (Java 17+)            │ │
│  │ Port: 1234           │  │  Port: 8080            │ │
│  │ - Hocuspocus         │◄─┤  - REST API            │ │
│  │ - Y.Doc LiveDocuments│  │  - STOMP notifications │ │
│  │ - Ring-buffers       │  │  - Spring Data JPA     │ │
│  │ - FlushScheduler     │  │  - Flyway migrations   │ │
│  │ - Awareness          │  │  - PermissionChecker   │ │
│  └──────────────────────┘  └──────────┬─────────────┘ │
│          Authz callback ───────────────┘               │
│          (HTTP REST)                                   │
└────────────────────────────┬───────────────────────────┘
                             │
                        JDBC (port 3306)
                             │
                             v
                   ┌──────────────────┐
                   │   MySQL 8.0+     │
                   │   (Database VM)  │
                   │   - 6 core tables│
                   │   - Flyway schema│
                   └──────────────────┘
```

**Network Protocols:**
- **Client → Sidecar:** WSS (WebSocket Secure) on port 1234, binary Yjs protocol
- **Client → Spring:** HTTPS REST on port 8080 (CRUD, sharing, version); WSS STOMP on port 8080/ws (flush notifications only)
- **Sidecar → Spring:** HTTP REST local (authz callback `canEdit()`)
- **Spring → MySQL:** JDBC on port 3306

**Scale-Out Gate (§12.6, NOT in v1):**
Multi-instance deployment requires:
1. Broker relay for Yjs sync across instances
2. serverSeq shared/leased coordination
3. Diagram ownership assignment (which instance handles which diagram)
4. Membership cache shared (Redis or similar)

v1 is explicitly single-instance; scale-out is future work.

---

### 6.4 VP4-DATA: Data/Persistence Viewpoint

**Diagram:** `diagrams/design/database/DICS-C-VP4-Data.drawio`

**Purpose:** Show data model, storage, and persistence patterns.

**Elements:**
- ERD-01 (6 core tables) — see §4
- Diagram content: JSON column (`Diagram.content`, `DiagramVersion.snapshot`, `DiagramSession.tempSnapshot`)
- Diagram Content Schema (§7) defines JSON structure
- Generated columns: `activeDiagramId`, `finalFlushSessionId`
- Indexes: by owner, by type, by updatedAt, by session, by diagram, by user
- FK cascades: Diagram delete → cascade to versions/sessions/access

**Persistence Patterns:**
- **Repository pattern:** Spring Data JPA repositories for each entity
- **Optimistic locking:** `@Version` on `Diagram.objectVersion`
- **Flyway migrations:** Version-controlled schema evolution
- **Cold-load overlay:** Load `Diagram.content`, if `DiagramSession.lastSnapshotSeq > Diagram.lastFlushedSeq`, overlay `tempSnapshot`, seed `serverSeq`
- **Single writer:** FlushScheduler only process writing to `Diagram.content`/`tempSnapshot`

**Data Flow:**
1. Client edit → Sidecar LiveDocument (RAM)
2. Dirty flush → Spring → DB `Diagram.content` (@Version)
3. Temp snapshot → Spring → DB `DiagramSession.tempSnapshot` (column, not DiagramVersion)
4. Final flush → Spring → DB `Diagram.content` + optionally `DiagramVersion(FINAL_FLUSH)`

---

## 7. Diagram Content Schema (Item 12)

### 7.1 JSON Structure

**Purpose:** Define structured, editable content format for diagrams (NFR-09).

**Schema:**
```json
{
  "schemaVersion": "1.0",
  "diagramType": "uml-class | flowchart | erd | ...",
  "metadata": {
    "lastModifiedBy": "userId",
    "lastModifiedAt": "timestamp"
  },
  "objects": [
    {
      "objectId": "uuid",
      "type": "shape | connector",
      "shapeType": "rectangle | circle | diamond | ...",
      "properties": {
        "x": 100,
        "y": 150,
        "width": 120,
        "height": 80,
        "rotation": 0,
        "text": "ClassName",
        "color": "#FFFFFF",
        "borderColor": "#000000",
        "borderWidth": 2,
        "font": "Arial",
        "fontSize": 12,
        "customFields": { ... }
      }
    },
    {
      "objectId": "uuid2",
      "type": "connector",
      "sourceId": "uuid",
      "targetId": "uuid3",
      "properties": {
        "lineType": "solid | dashed | dotted",
        "arrowStart": "none | arrow | diamond | ...",
        "arrowEnd": "arrow",
        "waypoints": [{\"x\": 50, \"y\": 60}, ...],
        "text": "association label",
        "color": "#000000"
      }
    }
  ],
  "canvas": {
    "width": 2000,
    "height": 2000,
    "zoom": 1.0,
    "panX": 0,
    "panY": 0
  }
}
```

**Field-Set Operations (BR-25):**
- **MOVE:** Update only `properties.x` and `properties.y`
- **TEXT:** Update only `properties.text`
- **STYLE:** Update only changed style fields (color, borderColor, etc.)
- **CREATE:** Set all fields of new object (new objectId, type, all properties)
- **DELETE:** Remove object from `objects[]` array (delete key on Y.Map)

**Yjs Representation:**
- `Y.Map` at root with key `"objects"` → `Y.Array` of `Y.Map` per object
- Each object is a `Y.Map` with keys: `objectId`, `type`, `shapeType`, `properties` (Y.Map)
- Field-set operation: set only changed keys within `properties` Y.Map
- Yjs CRDT merge: different keys → both kept; same key → deterministic CRDT resolution

**Validation Rules (per DiagramTypeRegistry):**
- UML Class: requires `shapeType` = "rectangle", `properties.text` has class name
- Flowchart: connector `lineType` defaults "solid", shape `shapeType` ∈ {rectangle, diamond, oval}
- ERD: connector must have `arrowStart` or `arrowEnd` for cardinality

---

## 8. Detailed Class Specifications (Item 12)

### 8.1 Entity Specifications

#### 8.1.1 Diagram
```java
@Entity
@Table(name = "Diagram")
public class Diagram {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long diagramId;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ownerId", nullable = false)
    private User owner;
    
    @Column(nullable = false)
    private String name;
    
    @Column(columnDefinition = "TEXT")
    private String description;
    
    @Column(nullable = false, length = 50)
    private String diagramType;
    
    @Column(nullable = false, columnDefinition = "JSON")
    private String content; // Serialized JSON
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "currentVersionId")
    private DiagramVersion currentVersion;
    
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
    
    @Column(nullable = false)
    private LocalDateTime updatedAt;
    
    @Column(nullable = false)
    private Long serverSeq = 0L;
    
    @Column(nullable = false)
    private Long lastFlushedSeq = 0L;
    
    private LocalDateTime flushedAt;
    
    @Version
    @Column(nullable = false)
    private Integer objectVersion = 0; // Optimistic locking
    
    // Getters, setters, equals, hashCode
}
```

#### 8.1.2 DiagramSession
```java
@Entity
@Table(name = "DiagramSession",
       uniqueConstraints = @UniqueConstraint(name = "uk_active_diagram", columnNames = "activeDiagramId"))
public class DiagramSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long sessionId;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "diagramId", nullable = false)
    private Diagram diagram;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SessionStatus status; // CREATED, ACTIVE, ENDED
    
    @Column(nullable = false, updatable = false)
    private LocalDateTime startedAt;
    
    private LocalDateTime endedAt;
    
    @Column(nullable = false)
    private LocalDateTime lastActiveAt;
    
    @Column(columnDefinition = "JSON")
    private String tempSnapshot; // Temp snapshot column (NOT DiagramVersion)
    
    private LocalDateTime lastSnapshotAt;
    
    private Long lastSnapshotSeq;
    
    private Long flushedSeq = 0L;
    
    private LocalDateTime flushedAt;
    
    @Column(insertable = false, updatable = false)
    @Generated(GenerationTime.ALWAYS) // Hibernate-specific
    private Long activeDiagramId; // Generated: CASE WHEN status='ACTIVE' THEN diagramId ELSE NULL
    
    @Column(insertable = false, updatable = false)
    @Generated(GenerationTime.ALWAYS)
    private Long finalFlushSessionId; // Generated: sessionId
    
    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL)
    private List<SessionParticipant> participants = new ArrayList<>();
    
    // Getters, setters
}
```

(Other entities similar; see ERD-01 for full DDL)

---

### 8.2 Control Service Specifications

#### 8.2.1 PermissionChecker
```java
@Service
public class PermissionChecker {
    @Autowired private DiagramRepository diagramRepository;
    @Autowired private DiagramAccessRepository accessRepository;
    @Autowired private MembershipCache membershipCache;
    
    /**
     * Resolve effective role for user on diagram (cumulative inheritance).
     * Owner > Editor > Viewer > User (no access).
     */
    public Role resolveEffectiveRole(Long userId, Long diagramId) {
        Diagram diagram = diagramRepository.findById(diagramId)
            .orElseThrow(() -> new DiagramNotFoundException(diagramId));
        
        if (diagram.getOwner().getUserId().equals(userId)) {
            return Role.OWNER;
        }
        
        Optional<DiagramAccess> access = accessRepository.findByDiagramIdAndUserId(diagramId, userId);
        if (access.isPresent()) {
            return access.get().getPermission() == Permission.EDITOR ? Role.EDITOR : Role.VIEWER;
        }
        
        return Role.USER; // No access
    }
    
    /**
     * Check if user can edit diagram.
     * Editor+ can edit (Viewer cannot, BR-08).
     */
    public boolean canEdit(Long userId, Long diagramId) {
        Role role = resolveEffectiveRole(userId, diagramId);
        return role == Role.OWNER || role == Role.EDITOR;
    }
    
    /**
     * Check membership once at subscribe, cache in RAM (BR-33).
     * Called by SynchronizationService on JOIN.
     */
    public void checkMembershipAtSubscribe(Long userId, Long diagramId) {
        Role role = resolveEffectiveRole(userId, diagramId);
        if (role == Role.USER) {
            throw new UnauthorizedException("No access to diagram");
        }
        membershipCache.put(diagramId, userId, role);
    }
    
    /**
     * Server-side check for every operation (BR-19).
     * Uses cached membership for performance.
     */
    public void assertAuthorized(Long userId, Long diagramId, Operation operation) {
        Role cached = membershipCache.get(diagramId, userId);
        if (cached == null) {
            // Fallback to DB if not cached
            cached = resolveEffectiveRole(userId, diagramId);
        }
        
        if (!hasPermission(cached, operation)) {
            throw new UnauthorizedException("Insufficient permission for " + operation);
        }
    }
    
    private boolean hasPermission(Role role, Operation operation) {
        switch (operation) {
            case READ: return role != Role.USER;
            case EDIT: return role == Role.OWNER || role == Role.EDITOR;
            case SHARE: return role == Role.OWNER;
            case DELETE: return role == Role.OWNER;
            case RESTORE: return role == Role.OWNER; // Or Editor with flag, see DEC-03
            default: return false;
        }
    }
}
```

#### 8.2.2 SynchronizationService
```java
@Service
public class SynchronizationService {
    @Autowired private PermissionChecker permissionChecker;
    @Autowired private LiveDocumentManager liveDocumentManager;
    @Autowired private RingBufferManager ringBufferManager;
    @Autowired private AutoSaveService autoSaveService;
    
    private final ConcurrentHashMap<Long, ReentrantLock> diagramLocks = new ConcurrentHashMap<>();
    
    /**
     * Apply field-set transaction under per-diagram lock (BR-21).
     * Returns serverSeq if successful, throws exception if rejected.
     */
    public long applyFieldSetUnderLock(Long diagramId, Long userId, YjsTransaction transaction) {
        ReentrantLock lock = diagramLocks.computeIfAbsent(diagramId, id -> new ReentrantLock());
        
        lock.lock();
        try {
            // 1. Authz callback (checks RAM cache, BR-33)
            permissionChecker.assertAuthorized(userId, diagramId, Operation.EDIT);
            
            // 2. Apply transaction to Y.Doc (Yjs CRDT merge by field, BR-26)
            LiveDocument liveDoc = liveDocumentManager.getOrLoad(diagramId);
            liveDoc.applyTransaction(transaction);
            
            // 3. Assign serverSeq (monotonic, BR-28)
            long serverSeq = liveDoc.incrementAndGetServerSeq();
            
            // 4. Append to ring-buffer
            ringBufferManager.append(diagramId, transaction, serverSeq);
            
            // 5. Broadcast BEFORE releasing lock (BR-21, BR-22)
            broadcastInLock(diagramId, transaction, serverSeq);
            
            // 6. After broadcast, outside lock: mark dirty (async)
            CompletableFuture.runAsync(() -> autoSaveService.markDirty(diagramId));
            
            return serverSeq;
            
        } catch (UnauthorizedException e) {
            // Rejected: no seq, no broadcast (BR-22)
            throw e;
        } finally {
            lock.unlock();
        }
    }
    
    /**
     * Broadcast transaction to all participants BEFORE lock release (BR-21).
     */
    private void broadcastInLock(Long diagramId, YjsTransaction transaction, long serverSeq) {
        // Send via WebSocket to all connected clients for this diagram
        websocketBroadcaster.send(diagramId, new BroadcastMessage(serverSeq, transaction));
    }
    
    /**
     * Handle JOIN handshake on reconnect (UC-11, BR-30).
     * Returns REPLAY or RESYNC_FULL_STATE.
     */
    public JoinResponse handleJoinHandshake(Long diagramId, String clientId, long lastSeq) {
        RingBuffer buffer = ringBufferManager.get(diagramId);
        LiveDocument liveDoc = liveDocumentManager.getIfPresent(diagramId);
        
        if (liveDoc != null && buffer.contains(lastSeq)) {
            // REPLAY: transactions (lastSeq, currentSeq]
            List<YjsTransaction> replay = buffer.getRange(lastSeq + 1, liveDoc.getServerSeq());
            return new ReplayResponse(replay);
        } else {
            // RESYNC_FULL_STATE
            byte[] snapshot = liveDoc != null ? liveDoc.serialize() : loadFromDB(diagramId);
            long currentSeq = liveDoc != null ? liveDoc.getServerSeq() : loadServerSeqFromDB(diagramId);
            return new ResyncResponse(snapshot, currentSeq);
        }
    }
}
```

(Other services follow similar pattern; see full specs in implementation phase)

---

## 9. PIM/PSM Classification (Item 13)

### 9.1 PIM (Platform-Independent Model)

**Analysis artifacts (Phase A/B):**
- Use Case Diagram (DICS-A-UC-01)
- Communication Diagrams (DICS-B-CD-01 to CD-21) — use neutral terms "Collaboration Sidecar", "Persistence Store"
- State Diagrams (DICS-B-STD-01 to STD-05)
- Activity Diagrams (DICS-B-ACT-01 to ACT-03)
- Entity Class Diagram (DICS-B-CLS-03-Entity) — 6 core entities, no product names
- Context Diagram (DICS-B-CLS-01-Context) — neutral external system labels

**Rationale:** These artifacts focus on WHAT the system does, not HOW it's implemented. Technology-agnostic.

---

### 9.2 PSM (Platform-Specific Model)

**Design artifacts (Phase C with product names):**
- Design Class Diagram (DICS-C-DCD-01-Design) — references Spring annotations, Yjs, Hocuspocus
- ERD-01 (DICS-C-ERD-01-Physical) — MySQL DDL, Flyway scripts
- Deployment Diagram (DICS-C-VP3-Deployment) — Node.js, Spring Boot, MySQL 8.0, React 18, specific ports
- ADRs (this document §5) — Yjs, Hocuspocus, y-websocket, Spring Data JPA, Flyway
- Class Specifications (§8) — Java code with Spring annotations, Hibernate

**Technology Stack (PSM decisions):**
- **Frontend:** React 18, Yjs client, y-websocket/Hocuspocus client, Axios, SockJS/STOMP
- **Backend:** Spring Boot 3.2, Java 17, Spring Data JPA, Flyway
- **Sidecar:** Node.js 18+, Hocuspocus (or y-websocket server)
- **Database:** MySQL 8.0+
- **Transport:** HTTPS REST, WSS (WebSocket Secure)

**Rationale:** These artifacts specify concrete technologies, libraries, and implementation details chosen at design time (Item 9 ADRs, finalized at kickoff).

---

## 10. Design Evaluation (Item 10)

### 10.1 Evaluation Scenarios

**Scenario 1 (Q1: Real-Time Performance, NFR-02):**
- **Stimulus:** Editor moves shape
- **Response:** Other clients receive update
- **Measure:** E2E latency p95 < 500ms
- **Verification:** Load test with 100 WS clients (see §10.3)

**Scenario 2 (Q2: Security, NFR-04, BR-19):**
- **Stimulus:** Viewer sends edit operation
- **Response:** Server rejects at `PermissionChecker`, no state change
- **Measure:** 100% rejection rate
- **Verification:** Authz test suite (Viewer-write, non-Owner-share)

**Scenario 3 (Q3: Consistency, NFR-10, BR-26):**
- **Stimulus:** Two Editors move same shape simultaneously
- **Response:** Yjs merge (if different fields) or deterministic CRDT resolution (if same field)
- **Measure:** No lost updates, converged final state
- **Verification:** Concurrent same-object test

**Scenario 4 (Q4: Recoverability, NFR-06):**
- **Stimulus:** Network disconnect 30 seconds
- **Response:** Reconnect, REPLAY (if in ring-buffer) or RESYNC, no data loss
- **Measure:** All confirmed ops (serverSeq assigned) present after reconnect
- **Verification:** Fault test (kill connection, reconnect, diff state)

**Scenario 5 (Q5: Extensibility, NFR-08):**
- **Stimulus:** Add 9th diagram type (e.g., Gantt chart)
- **Response:** Register config in `DiagramTypeRegistry`, editor loads
- **Measure:** No change to editor core logic
- **Verification:** Plugin registration test

**Scenario 6 (Q6: Usability/Portability, NFR-07):**
- **Stimulus:** User accesses on Chrome, Firefox, Safari
- **Response:** Full functionality on all
- **Measure:** Cross-browser test pass rate
- **Verification:** Selenium/Playwright tests

### 10.2 Walkthrough Scenarios (§11.3-11.4)

**Walkthrough 1:** Create diagram → Editor A/B/C join → concurrent edits → verify merge (CD-01, CD-07, CD-08)

**Walkthrough 2:** Editor A editing → network disconnect → reconnect → REPLAY → verify no loss (CD-11)

**Walkthrough 3:** Editor A/B editing → last leaves → grace 2 min → no rejoin → final flush creates version (FINAL_FLUSH) → session Ended (CD-10, CD-12 Layer C)

**Walkthrough 4:** Editor A editing → Owner revokes A's access → A forced disconnect → A cannot reconnect (CD-06, DEC-09)

**Walkthrough 5:** Restore V2 between V1-V4 → creates V5, V3/V4 preserved (CD-15, BR-18)

**Walkthrough 6:** Viewer follows updates, moves cursor (smooth rAF), attempts edit → server rejects (CD-21, CD-09, BR-08)

**Walkthrough (7) Crash before flush:** Editor edits, dirty but not yet flushed → server crashes → LiveDocument lost → on restart, cold-load uses last flushed content + overlay tempSnapshot (5-sec lag max) → demonstrates temp snapshot utility

**Walkthrough (8) Grace rejoin:** A/B editing → both leave → within grace, A rejoins → session reused (no new row, no version) → demonstrates DEC-06 grace semantics

### 10.3 Load Test Requirements (§11.3, NFR-02)

**Test:** 100 WebSocket clients simultaneous
- Mix: 10 diagrams, 10 editors per diagram (or varied distribution)
- Operations: Move shape (high frequency), text edit (medium), create/delete (low)
- Cursor/drag: stream ephemeral 30-60/s per client
- At least 1 reconnect per client during test

**Metrics to collect:**
- **Broadcast latency (server):** Time from applyFieldSetUnderLock() entry to broadcast complete (target: <50ms p95)
- **End-to-end latency:** Time from client sends transaction to other clients render update (target: <500ms p95, NFR-02)
- **p50/p99 observations:** Report but do not commit as requirements (only p95 <500ms is committed)
- **Lock wait time:** Time spent waiting for per-diagram lock (should be low; high means contention)
- **@Version retry count:** Optimistic lock conflicts per flush (target: <5% retries)
- **Ring-buffer hit rate:** REPLAY vs RESYNC ratio on reconnect (target: >90% REPLAY for <10 min disconnect)
- **Cursor handler DB queries:** Must be 0 (verify with SQL log)

**Environment:** Specify instance type, network latency simulation, number of objects per diagram.

**Acceptance:** p95 E2E latency <500ms, no crashes, no data loss.

### 10.4 Fault Test Requirements (§11.4, NFR-06)

**Test Cases:**

**F1: Kill connection, reconnect within ring-buffer bound**
- Verify: REPLAY successful, no lost updates

**F2: Kill connection, reconnect after ring-buffer eviction**
- Verify: RESYNC_FULL_STATE successful, state matches

**F3: Server crash before flush (dirty on RAM)**
- Verify: On restart, cold-load with tempSnapshot overlay recovers within 5-second lag

**F4: Grace expiry (last participant left, 2 min pass, no rejoin)**
- Verify: Final flush creates max 1 DiagramVersion(FINAL_FLUSH) if changed, idempotent if sweeper reruns

**F5: Concurrent flush conflict (@Version)**
- Verify: Bounded retry succeeds, no lost data

### 10.5 Findings Log & Improvements

(To be filled during Item 10 evaluation phase)

**Example Finding:**
- **F-01:** Lock contention on highly concurrent diagrams (>20 editors) causes lag spikes
- **Severity:** Medium
- **Mitigation (Improved Design v2):** Add lock timeout with fallback queue; consider sharding per-object locks for large diagrams (future work)

**Improved Design v2:**
- Address findings from evaluation
- Change list documented per artifact
- Re-walkthrough critical scenarios
- Final version for Items 11-13

---

## 11. Summary

This document defines the DICS architecture and design, covering:
- Modular monolith + sidecar architecture
- 10 key architectural decisions (ADRs)
- Design class diagram with runtime classes
- Physical ERD with Flyway migrations
- 4 architecture viewpoints (Logical, Process, Deployment, Data)
- Diagram Content Schema (JSON)
- Detailed class specifications
- PIM/PSM classification
- Evaluation scenarios with load/fault testing requirements

**Next Steps:**
- Conduct load/fault testing (Item 10)
- Document findings and create improved design v2
- Finalize detailed class specs (Item 12)
- Implement per design

---

## 12. Approval

| Role | Name | Signature | Date |
|---|---|---|---|
| Architecture Lead | TBD | | |
| Design Lead | TBD | | |
| Technical Reviewer | TBD | | |

---

**End of Document 04**
