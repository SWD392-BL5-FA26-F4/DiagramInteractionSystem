# DICS Diagrams

All diagrams follow the naming convention: `DICS-{Phase}-{Type}-{Number}.drawio`

## Phase A: Requirements

### Use Case Diagrams
- `DICS-A-UC-01.drawio` - Use Case Diagram (4 actors, 25 use cases)

### Business Process Diagrams (BPMN)
- `DICS-A-BP-01.drawio` - Create/Edit/AutoSave
- `DICS-A-BP-02.drawio` - Share & Access Control
- `DICS-A-BP-03.drawio` - Join-Collaborate-Leave/Reconnect
- `DICS-A-BP-04.drawio` - Version Snapshot & Restore
- `DICS-A-BP-05.drawio` - Discover/Open/Delete

## Phase B: Analysis

### Static Model (D2a series)
- `DICS-B-D2a-01.drawio` - Context Diagram (5 subsystems)
- `DICS-B-D2a-02.drawio` - Boundary Class Diagram (13 classes)
- `DICS-B-D2a-03.drawio` - Entity Class Diagram (6 core entities)
- `DICS-B-D2a-04.drawio` - Control Class Hierarchy
- `DICS-B-D2a-05.drawio` - Class Inventory (36 classes)

### Communication Diagrams (CD series) - v2 with guards
Core 12 (full detail):
- CD-04: Create Diagram
- CD-05: Open Diagram
- CD-09: Join Session
- CD-12: Edit Content
- CD-13: Collaborative Editing
- CD-14: Save Changes (AutoSave)
- CD-17: Create Snapshot
- CD-18: Share Diagram
- CD-19: Revoke Access
- CD-20: Delete Diagram
- CD-23: View History
- CD-24: Compare Versions
- CD-25: Restore Version

Standard 13 (summary level):
- CD-01: Register/Login
- CD-02: Logout
- CD-03: View Workspace
- CD-06: Close Diagram
- CD-07: Search Diagrams
- CD-08: View Details
- CD-10: Leave Session
- CD-11: Reconnect
- CD-15: View Participants
- CD-16: Update Presence
- CD-21: Export Diagram
- CD-22: Import Diagram

### Sequence Diagrams (SEQ series)
Companions to communication diagrams (same numbering)

### State Diagrams (STD series)
- STD-01: DiagramSession Lifecycle
- STD-02: SessionParticipant State
- STD-03: Synchronization Control
- STD-04: AutoSave/Flush State
- STD-05: Version Control State

### Activity Diagrams (ACT series)
- ACT-01: Diagram Creation Flow
- ACT-02: Join Session Flow
- ACT-03: Collaborative Editing Flow

## Phase C: Design

### Architecture
- `DICS-C-ARCH-01.drawio` - Preliminary Architecture
- `DICS-C-VP1-LOG.drawio` - Logical Viewpoint
- `DICS-C-VP2-PROC.drawio` - Process/Concurrency Viewpoint
- `DICS-C-VP3-DEP.drawio` - Deployment Viewpoint
- `DICS-C-VP4-DATA.drawio` - Data/Persistence Viewpoint

### Design Class Diagram
- `DICS-C-DCD-01.drawio` - Design Class Diagram (entities + runtime)

### Database
- `DICS-C-ERD-01.drawio` - Physical ERD (v1.2 schema)

### Evaluation
- `DICS-C-EVAL-01.drawio` - Design Evaluation Matrix
- `DICS-C-V2-01.drawio` - Improved Design v2

### Classification
- `DICS-C-PIMPSM-01.drawio` - PIM/PSM Classification

## Export Format

Each `.drawio` file should be exported to PNG:
- Single-page: `DICS-X-YY-NN.png`
- Multi-page: `DICS-X-YY-NN-p1.png`, `DICS-X-YY-NN-p2.png`, etc.
