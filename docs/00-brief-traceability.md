# Document 00: Brief & Traceability

**Project:** Diagram Interaction & Collaboration System (DICS)  
**Version:** 1.2  
**Last Updated:** 2024-12-16

## Document Control

| Item | Value |
|---|---|
| Document ID | DOC-00 |
| Status | Active |
| Owner | Project Team |
| Source of Truth | [DIS_Master_Project_Context.md](../DIS_Master_Project_Context.md) v1.2 |
| Implementation Plan | [plan.md](../plan.md) |

## Purpose

This document provides:
1. Brief item → section mapping across all project documents
2. Use case traceability across requirements, analysis, and design
3. Document ownership and responsibilities
4. Cross-reference matrix for BR, UC, CD, STD, and implementation artifacts

## Project Brief Summary

**Original Assignment:** Topic in [topic.md](../topic.md) — SWD392 COMET methodology (13 items, 3 phases)

**Key Clarification:** While the original topic mentions "interactive classroom system," the Master Context §14.1 explicitly defines the product as a **Diagram Interaction & Collaboration System**, NOT a classroom/course management system. All deliverables follow Master Context definitions.

**Core Concept:** Diagram-centric real-time collaboration platform inspired by draw.io

**Six Core Entities (Mandatory §14.16/19):**
- `User`
- `Diagram` (central entity)
- `DiagramVersion`
- `DiagramSession`
- `SessionParticipant`
- `DiagramAccess`

**Five Functional Modules:**
1. M1 — Diagram Editing
2. M2 — Diagram Storage
3. M3 — Sharing & Access Control
4. M4 — Real-time Collaboration
5. M5 — Version Management

## Document Map

| Doc # | Document | Sections | Key Artifacts | Owner |
|---|---|---|---|---|
| 00 | Brief & Traceability | This document | Traceability matrices, ownership | All |
| 01 | Business Requirements | Stakeholders, objectives, scope, BP-1 to BP-5 | BRD, BPMN diagrams, role matrix | Business Analyst |
| 02 | Software Requirements | UC-01 to UC-25, BR-01 to BR-37, NFR-01 to NFR-10, interfaces | SRS, UC diagrams, descriptions | Requirements Lead |
| 03 | Analysis Model | D2a-01 to D2a-05, CD-01 to CD-21 v2, STD-01 to STD-05, ACT-01 to ACT-03 | Static & dynamic models | System Analyst |
| 04 | Architecture & Design | Architecture viewpoints, ADR-01 to ADR-10, DCD-01, ERD-01, PIM/PSM | Design specifications | Architect |

## Traceability Matrix: BR → FR → UC → Interface → NFR

### Business Rules (BR-01 to BR-37)

| BR | Description | Traces To | Module |
|---|---|---|---|
| BR-01 | Every Diagram must have exactly one Owner | UC-04, UC-18 | M1, M3 |
| BR-02 | A User may own multiple Diagrams | UC-02, UC-03, UC-04 | M1, M2 |
| BR-03 | A Diagram may be shared with multiple Users | UC-18, UC-19 | M3 |
| BR-04 | Only authorized users can access private Diagrams | UC-05, UC-09, UC-18 | M3, M4 |
| BR-05 | Role hierarchy: Owner → Editor → Viewer → User | All UCs | All |
| BR-06 | Each higher role inherits all Use Cases of lower roles | All UCs | All |
| BR-07 | User is base role; Owner/Editor/Viewer are diagram-level | All UCs | All |
| BR-08 | Only Owners and Editors can modify content | UC-12, UC-13 | M1 |
| BR-09 | Viewers have read-only permissions | UC-06, UC-07 | M1 |
| BR-10 | A Diagram can have multiple historical versions | UC-23, UC-24, UC-25 | M5 |
| BR-11 | Historical versions must not be overwritten during restoration | UC-25 | M5 |
| BR-12 | Every collaboration session belongs to one Diagram | UC-09, UC-10 | M4 |
| BR-13 | Every SessionParticipant belongs to one User and one DiagramSession | UC-09 | M4 |
| BR-14 | Participant join and leave timestamps recorded | UC-09, UC-10 | M4 |
| BR-15 | Leaving session does not revoke diagram access | UC-10 | M4 |
| BR-16 | Changes synchronized to authorized connected users | UC-13 | M4 |
| BR-17 | Auto Save ≠ Version Snapshot (separate mechanisms) | UC-14, UC-17 | M2, M5 |
| BR-18 | Restoration creates a new historical version | UC-25 | M5 |
| BR-19 | Access permissions checked on server | All UCs | All |
| BR-20 | LiveDocument on RAM; DB via FlushScheduler only | UC-09, UC-13, UC-14 | M2, M4 |
| BR-21 | Transactions serialized per diagram; lock → authz → seq → broadcast | UC-13 | M4 |
| BR-22 | Server broadcasts only accepted transactions with serverSeq | UC-13 | M4 |
| BR-23 | DB writes check @Version with bounded retry | UC-14 | M2 |
| BR-24 | No whole-document autosave in realtime without version check | UC-14 | M2 |
| BR-25 | Editor minimizes changes by field in Yjs transaction | UC-12, UC-13 | M1, M4 |
| BR-26 | Receiver merges by field; rebase drag on remote updates | UC-13 | M4 |
| BR-27 | Undo/redo as inverse transaction owned by client | UC-12 | M1 |
| BR-28 | serverSeq monotonic per diagram, persisted | UC-13 | M4 |
| BR-29 | Client applies transactions in ordered buffer by serverSeq | UC-11, UC-13 | M4 |
| BR-30 | Reconnect handshake: JOIN → REPLAY or RESYNC_FULL_STATE | UC-11 | M4 |
| BR-31 | Cursor/drag ephemeral on separate channel (Awareness) | UC-07, UC-08 | M4 |
| BR-32 | Dirty/temp flush never creates DiagramVersion except FINAL_FLUSH | UC-14, UC-17 | M2, M5 |
| BR-33 | Membership checked once at subscribe, cached in RAM | UC-09 | M4 |
| BR-34 | Presence online-list from Yjs Awareness (single source of truth) | UC-08 | M4 |
| BR-35 | Drag streams ephemeral 30-60/s; commit transaction only on mouse-up | UC-12, UC-13 | M1, M4 |
| BR-36 | Remote cursor/ghost outside React state/SVG (rAF overlay) | UC-07, UC-08 | M4 |
| BR-37 | Temp snapshot must persist to DB; RAM-only forbidden | UC-14 | M2 |

### Use Cases (UC-01 to UC-25) → Actors

| UC | Use Case | Actor (Lowest) | Module | Key BR | Interfaces |
|---|---|---|---|---|---|
| UC-01 | Manage Basic Account & Session | User | Basic | BR-19 | UI-01, COM-01 |
| UC-02 | View Accessible Diagram Workspace/List | User | M2 | BR-02, BR-04 | UI-02, COM-01 |
| UC-03 | Search Diagrams | User | M2 | BR-04 | UI-02, COM-01 |
| UC-04 | Create New Diagram | User | M1 | BR-01, BR-02 | UI-03, COM-01 |
| UC-05 | Open Diagram | User | M1, M2 | BR-04, BR-20 | UI-04, COM-01 |
| UC-06 | View Shared Diagram Read-Only | Viewer | M1 | BR-09 | UI-04 |
| UC-07 | Follow Real-Time Diagram Updates | Viewer | M4 | BR-16, BR-31, BR-36 | UI-04, COM-02 |
| UC-08 | View Participants, Presence & Cursors | Viewer | M4 | BR-33, BR-34 | UI-05, COM-02 |
| UC-09 | Join Collaboration Session | Viewer | M4 | BR-04, BR-12-14, BR-20, BR-30, BR-33 | UI-05, COM-02 |
| UC-10 | Leave Collaboration Session | Viewer | M4 | BR-14, BR-15 | UI-05, COM-02 |
| UC-11 | Reconnect & Resynchronize State | Viewer | M4 | BR-29, BR-30, NFR-06 | COM-02 |
| UC-12 | Edit Diagram Content | Editor | M1 | BR-08, BR-25, BR-27, BR-35 | UI-04, COM-02 |
| UC-13 | Participate in Real-Time Collaborative Editing | Editor | M1, M4 | BR-16, BR-21-22, BR-25-26, BR-28-29 | UI-04, COM-02 |
| UC-14 | Save Diagram Changes | Editor | M2 | BR-17, BR-20, BR-23-24, BR-32, BR-37 | UI-04, COM-01 |
| UC-15 | Import Diagram | Editor | M1 | BR-24 | UI-08, COM-01 |
| UC-16 | Export Diagram | Editor | M1 | — | UI-08, COM-01 |
| UC-17 | Create Version Snapshot | Editor | M5 | BR-17, BR-32 | UI-07, COM-01 |
| UC-18 | Share Diagram — Invite & Grant Access | Owner | M3 | BR-01, BR-03-04 | UI-06, COM-01 |
| UC-19 | Change or Revoke Access Permissions | Owner | M3 | BR-19 | UI-06, COM-01 |
| UC-20 | Delete Diagram | Owner | M2 | BR-01 | UI-02, COM-01 |
| UC-21 | Manage Diagram Settings | Owner | M3 | — | UI-06, COM-01 |
| UC-22 | Manage Collaboration Sessions & Participant Access | Owner | M4 | — | UI-05, COM-01 |
| UC-23 | View Version History & Details | Editor | M5 | BR-10 | UI-07, COM-01 |
| UC-24 | Compare Two Versions | Editor | M5 | BR-10 | UI-07, COM-01 |
| UC-25 | Restore Previous Version | Owner | M5 | BR-11, BR-18 | UI-07, COM-01 |

### Communication Diagrams (CD-01 to CD-21) → State Diagrams

| CD | Communication Diagram | Related UC | State Impact |
|---|---|---|---|
| CD-01 | Create Diagram | UC-04 | None |
| CD-02 | View Accessible List & Search Diagrams | UC-02, UC-03 | None |
| CD-03 | Open Diagram & View Read-Only | UC-05, UC-06 | STD-03 (seed seq) |
| CD-04 | Edit Diagram Content | UC-12 | STD-03, STD-04 |
| CD-05 | Share Diagram — Invite, Grant & Redeem Share Link | UC-18 | STD-02 (if participant affected) |
| CD-06 | Change/Revoke Access | UC-19 | STD-02 (forced disconnect) |
| CD-07 | Join Collaboration Session | UC-09, UC-08 | STD-01, STD-02, STD-03 |
| CD-08 | Real-time Collaborative Editing & Sync | UC-13 | STD-03 |
| CD-09 | Presence & Remote Cursor | UC-08, UC-07 | STD-02 |
| CD-10 | Leave Collaboration Session | UC-10 | STD-01, STD-02 |
| CD-11 | Reconnect & Resync | UC-11 | STD-01, STD-02, STD-03 |
| CD-12 | AutoSave & Create Version Snapshot | UC-14, UC-17 | STD-04, STD-05 |
| CD-13 | View Version History | UC-23 | STD-05 (Idle→Viewing) |
| CD-14 | Compare Two Versions | UC-24 | STD-05 |
| CD-15 | Restore Version | UC-25 | STD-05, STD-03, STD-04 |
| CD-16 | Delete Diagram | UC-20 | STD-01 (force end session) |
| CD-17 | Import Diagram | UC-15 | STD-04 (Dirty→Flushing) |
| CD-18 | Export Diagram | UC-16 | None |
| CD-19 | Manage Settings & Session Admin | UC-21, UC-22 | STD-01, STD-02 |
| CD-20 | Basic Account/Session | UC-01 | None |
| CD-21 | Follow Real-Time Updates (Viewer) | UC-07 | STD-03 |

### State Diagrams (STD-01 to STD-05)

| STD | State Diagram | Controlling Service | Key States | Key BR |
|---|---|---|---|---|
| STD-01 | DiagramSession Lifecycle | CollaborationService | Created, Active (incl. GraceWaiting), Ended | BR-20, BR-32 |
| STD-02 | SessionParticipant Connection | SessionParticipantService | Joined, Connected, Disconnected, Left | BR-13-15, BR-33 |
| STD-03 | Synchronization State | SynchronizationService | Synchronized, Syncing, Buffering, GapDetected, Replaying, Resyncing, ConflictResolving | BR-21-22, BR-28-30 |
| STD-04 | AutoSave Flush | AutoSaveService (delegates to FlushScheduler) | Clean, Dirty, Flushing, SnapshotDue, FinalFlushing, Failed | BR-17, BR-20, BR-23-24, BR-32, BR-37 |
| STD-05 | Version/Restore Operations | VersionService | Idle, CreatingSnapshot, ViewingHistory, Comparing, Restoring, RestoreCompleted | BR-10-11, BR-17-18, BR-32 |

### Non-Functional Requirements (NFR-01 to NFR-10)

| NFR | Requirement | Verification | Relates To |
|---|---|---|---|
| NFR-01 | Responsive interaction | Profiler: cursor overlay mượt, không React rerender | BR-36, UI-04 |
| NFR-02 | Real-time updates <500ms (p95) | Load test 100 WS clients, E2E latency metrics | BR-21-22, §11.3 |
| NFR-03 | Multiple concurrent participants | Load test 100 WS clients | BR-16, §11.3 |
| NFR-04 | Authorized access only | Server-side permission checks | BR-04, BR-19 |
| NFR-05 | Preserve historical versions | Version list after restore | BR-11, BR-18 |
| NFR-06 | Recover from temporary network interruptions | Reconnect handshake test | BR-29-30, UC-11 |
| NFR-07 | Modern browsers | Browser compatibility matrix | UI-01 to UI-08 |
| NFR-08 | Extensible diagram types | DiagramTypeRegistry test | UC-04, M1 |
| NFR-09 | Structured editable storage | JSON round-trip test | M2 |
| NFR-10 | Consistency under concurrency | Concurrent same-object test | BR-21-22, BR-25-26 |

## Document Ownership

| Role | Name/Team | Responsibility | Documents |
|---|---|---|---|
| Project Manager | TBD | Overall coordination, gates | All |
| Business Analyst | TBD | Requirements gathering, BRD | 01 |
| Requirements Lead | TBD | Use case modeling, SRS | 02 |
| System Analyst | TBD | Analysis models (static & dynamic) | 03 |
| Architect | TBD | Architecture viewpoints, design | 04 |
| Developer Lead | TBD | Implementation, consistency | Backend, Frontend |
| QA Lead | TBD | Testing, verification | Test plans, Load tests |

## Phase Gates

| Gate | Deliverables Required | Checklist | Owner |
|---|---|---|---|
| **GATE-A** (Phase A Exit) | T1.1-BRD to T1.7-TRACE | All BR-01 to BR-37 traced to ≥1 UC; no forbidden terms; UC-01 to UC-25 complete; DEC-01 to DEC-10 reflected | Requirements Lead |
| **GATE-B1** (Analysis Static) | D2a-01 to D2a-05 | Inventory frozen; all class names canonical; no orphans | System Analyst |
| **GATE-B2** (Analysis Dynamic) | CD-01 to CD-21 v2, STD-01 to STD-05 | All 25 UCs covered by CDs; all state impacts documented | System Analyst |
| **GATE-C** (Design Complete) | ARCH-01, DCD-01, ERD-01, VP1-VP4, EVAL-01, V2-01, PIMPSM-01 | ≥3 viewpoints; PIM/PSM classified; design v2 after evaluation | Architect |

## Cross-Reference: Diagrams ↔ Documents

| Diagram ID | Diagram Name | Phase | Document | Section |
|---|---|---|---|---|
| DICS-A-UC-01 | Use Case Diagram | A | 02 | §3 Use Cases |
| DICS-A-BP-01 to BP-05 | Business Process (BPMN) | A | 01 | §4 Business Processes |
| DICS-B-D2a-01 | Context Diagram | B | 03 | §2.1 Context |
| DICS-B-D2a-02 | Boundary Class Diagram | B | 03 | §2.2 Boundary |
| DICS-B-D2a-03 | Entity Class Diagram | B | 03 | §2.3 Entity |
| DICS-B-D2a-04 | Control Classes Hierarchy | B | 03 | §2.4 Control |
| DICS-B-CD-01 to CD-21 | Communication Diagrams v2 | B | 03 | §3 Dynamic Analysis |
| DICS-B-SEQ-01 to SEQ-20 | Sequence Diagrams | B | 03 | §3 (companions to CDs) |
| DICS-B-STD-01 to STD-05 | State Diagrams | B | 03 | §4 Statecharts |
| DICS-B-ACT-01 to ACT-03 | Activity Diagrams | B | 03 | §5 Activities |
| DICS-C-ARCH-01 | Preliminary Architecture | C | 04 | §2 Architecture |
| DICS-C-DCD-01 | Design Class Diagram | C | 04 | §3 Design Classes |
| DICS-C-ERD-01 | Physical ERD | C | 04 | §4 Database Schema |
| DICS-C-VP1-LOG | Logical Viewpoint | C | 04 | §5 Viewpoints |
| DICS-C-VP2-PROC | Process/Concurrency Viewpoint | C | 04 | §5 Viewpoints |
| DICS-C-VP3-DEP | Deployment Viewpoint | C | 04 | §5 Viewpoints |
| DICS-C-VP4-DATA | Data/Persistence Viewpoint | C | 04 | §5 Viewpoints |
| DICS-C-EVAL-01 | Design Evaluation Matrix | C | 04 | §6 Evaluation |
| DICS-C-V2-01 | Improved Design v2 | C | 04 | §7 Design v2 |
| DICS-C-PIMPSM-01 | PIM/PSM Classification | C | 04 | §8 PIM/PSM |

## Version History

| Version | Date | Changes | Author |
|---|---|---|---|
| 1.0 | 2024-12-15 | Initial traceability document | Team |
| 1.1 | 2024-12-16 | Updated for Master Context v1.2 (BR-20 to BR-37, ephemeral channel, grace period) | Team |
| 1.2 | 2024-12-16 | Complete traceability matrices for all phases | Team |

## References

- [DIS_Master_Project_Context.md](../DIS_Master_Project_Context.md) — v1.2 Source of Truth
- [plan.md](../plan.md) — COMET/UML Implementation Plan (Items 1-13)
- [topic.md](../topic.md) — SWD392 COMET Assignment
- [01-business-requirements.md](01-business-requirements.md)
- [02-software-requirements.md](02-software-requirements.md)
- [03-analysis-model.md](03-analysis-model.md)
- [04-architecture-design.md](04-architecture-design.md)
