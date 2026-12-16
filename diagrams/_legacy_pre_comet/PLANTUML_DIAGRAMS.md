# DICS PlantUML Diagrams - Summary

**Created:** December 2024  
**Project:** Diagram Interaction & Collaboration System (DICS) v1.2  
**Format:** PlantUML text files for UML diagram generation

## Overview

This document catalogs the PlantUML diagrams created for the DICS project following COMET methodology. These diagrams support the complete software development lifecycle from requirements through design.

## Diagram Inventory

### Phase A: Requirements (2 diagrams)

| File | Type | Description |
|------|------|-------------|
| `diagrams/requirements/use-case.puml` | Use Case | 25 use cases, 4 actors (User, Viewer, Editor, Owner), role hierarchy |

### Phase B: Analysis (8 diagrams)

#### Static Model
| File | Type | Description |
|------|------|-------------|
| `diagrams/analysis/classes/DICS-B-D2a-03-entity-classes.puml` | Class | 6 core entities with attributes, methods, and relationships |

#### Dynamic Model - Sequence Diagrams
| File | Type | Description |
|------|------|-------------|
| `diagrams/analysis/sequence/DICS-B-SEQ-04-create-diagram.puml` | Sequence | UC-04: Create Diagram flow |
| `diagrams/analysis/sequence/DICS-B-SEQ-09-join-session.puml` | Sequence | UC-09: Join Session with handshake |
| `diagrams/analysis/sequence/DICS-B-SEQ-13-collaborative-editing.puml` | Sequence | UC-13: Real-time collaborative editing with Yjs |
| `diagrams/analysis/sequence/DICS-B-SEQ-25-restore-version.puml` | Sequence | UC-25: Restore Version (creates new version) |

#### State Diagrams
| File | Type | Description |
|------|------|-------------|
| `diagrams/analysis/state/DICS-B-STD-01-session-lifecycle.puml` | State | DiagramSession lifecycle (ACTIVE → GRACE_PERIOD → ENDED) |
| `diagrams/analysis/state/DICS-B-STD-05-version-control.puml` | State | Version control rules, AutoSave ≠ Version |

#### Activity Diagrams
| File | Type | Description |
|------|------|-------------|
| `diagrams/analysis/activity/DICS-B-ACT-03-collaborative-editing.puml` | Activity | End-to-end collaborative editing flow with three-layer flush |

### Phase C: Design (3 diagrams)

| File | Type | Description |
|------|------|-------------|
| `diagrams/design/architecture/DICS-C-ARCH-01-components.puml` | Component | Logical architecture with layered structure |
| `diagrams/design/database/DICS-C-ERD-01-physical-schema.puml` | ERD | MySQL physical schema with 6 tables |
| `diagrams/design/deployment/DICS-C-DEP-01-deployment.puml` | Deployment | Three-tier deployment: Browser, App Server + Sidecar, Database |

## Total: 13 PlantUML Diagrams

- **Requirements:** 1 diagram
- **Analysis:** 8 diagrams (1 class, 4 sequence, 2 state, 1 activity)
- **Design:** 3 diagrams (1 component, 1 ERD, 1 deployment)

## Key Design Principles Illustrated

The diagrams visualize these v1.2 architecture principles:

1. **LiveDocument on RAM** - Yjs Y.Doc held in Node.js sidecar memory
2. **Single Writer** - FlushScheduler is the only writer to persisted state
3. **Three-layer Flush** - Dirty (250-1000ms), Temp (5s), Final (grace end)
4. **Sequence Authority** - `serverSeq` per diagram for total ordering
5. **Ephemeral Channels** - Cursor/presence via Yjs Awareness (no DB)
6. **Grace Period** - 2 minutes after last participant leaves
7. **Version Rules** - Only 3 sources create versions: MANUAL, FINAL_FLUSH, RESTORE

## Generating PNG Images

### Prerequisites

Install PlantUML:

```bash
# Ubuntu/Debian
sudo apt-get install plantuml

# MacOS
brew install plantuml

# Or download JAR from https://plantuml.com/download
```

### Generate All Diagrams

```bash
# Make script executable
chmod +x generate-diagrams.sh

# Generate all PNG files
./generate-diagrams.sh
```

This will create PNG files alongside each `.puml` file with the same name.

### Generate Individual Diagram

```bash
plantuml -tpng diagrams/requirements/use-case.puml
# Creates: diagrams/requirements/use-case.png
```

### Generate with Different Formats

```bash
# SVG (scalable)
plantuml -tsvg diagrams/requirements/use-case.puml

# PDF
plantuml -tpdf diagrams/requirements/use-case.puml

# ASCII art (for text documentation)
plantuml -ttxt diagrams/requirements/use-case.puml
```

## Integration with Documentation

### Markdown Reference Format

After generating PNGs, reference them in documentation:

```markdown
### Use Case Diagram

![DICS Use Case Diagram](../diagrams/requirements/use-case.png)

Figure 1. Use case diagram showing 4 actors and 25 use cases. 
[Open PlantUML source](../diagrams/requirements/use-case.puml)
```

### Documentation Files to Update

Update these files with generated diagram references:

1. **README.md** - Project overview with architecture diagrams
2. **docs/02-software-requirements.md** - Use case diagram
3. **docs/03-analysis-model.md** - Entity classes, sequence, state, activity
4. **docs/04-architecture-design.md** - Component, deployment, ERD

## PlantUML Syntax Features Used

### Color Scheme
- **ACTOR_COLOR** `#2E86AB` - Actors in sequence diagrams
- **BOUNDARY_COLOR** `#F18F01` - UI boundaries
- **CONTROL_COLOR** `#A23B72` - Control classes
- **ENTITY_COLOR** `#C73E1D` - Entity classes
- **SIDECAR_COLOR** `#6A4C93` - Yjs sidecar components

### Stereotypes
- `<<Actor>>`, `<<boundary>>`, `<<control>>`, `<<entity>>` - COMET classifications
- `<<PK>>`, `<<FK>>` - Database keys
- `<<table>>`, `<<schema>>` - Database elements

### Relationships
- `-->` - Association, message flow
- `--|>` - Generalization (inheritance)
- `||--o{` - One-to-many (ERD)
- `*` - Composition

## Diagrams Still Needed (Optional)

These diagrams would complete the full COMET specification but are not critical:

### Phase A: Requirements
- Business process diagrams (BPMN) - 5 diagrams
  - BP-01: Create/Edit/AutoSave
  - BP-02: Share & Access Control
  - BP-03: Join-Collaborate-Leave/Reconnect
  - BP-04: Version Snapshot & Restore
  - BP-05: Discover/Open/Delete

### Phase B: Analysis
- **Static Model:**
  - D2a-01: Context Diagram (5 subsystems)
  - D2a-02: Boundary Class Diagram (13 classes)
  - D2a-04: Control Class Hierarchy
  - D2a-05: Class Inventory (36 classes)

- **Communication Diagrams (25 total):**
  - Core 12 with full detail (CD-04, CD-05, CD-09, CD-12, CD-13, CD-14, CD-17, CD-18, CD-19, CD-20, CD-23, CD-24, CD-25)
  - Standard 13 with summary level (CD-01 to CD-03, CD-06 to CD-08, CD-10, CD-11, CD-15, CD-16, CD-21, CD-22)

- **Remaining Sequence Diagrams:**
  - 21 more use cases (UC-01 to UC-25, minus the 4 created)

- **State Diagrams:**
  - STD-02: SessionParticipant State
  - STD-03: Synchronization Control
  - STD-04: AutoSave/Flush State

- **Activity Diagrams:**
  - ACT-01: Diagram Creation Flow
  - ACT-02: Join Session Flow

### Phase C: Design
- **Architecture Views:**
  - VP1-LOG: Logical Viewpoint (packages)
  - VP2-PROC: Process/Concurrency Viewpoint
  - VP3-DEP: Alternative deployment views
  - VP4-DATA: Data/Persistence Viewpoint

- **Design Class Diagram:**
  - DCD-01: Complete design classes (entities + runtime)

- **Evaluation:**
  - EVAL-01: Design Evaluation Matrix
  - V2-01: Improved Design v2

- **Classification:**
  - PIMPSM-01: PIM/PSM Classification

## Best Practices

### PlantUML Style Guidelines

1. **Use color definitions** - Define colors at top of file
2. **Add descriptive notes** - Explain key concepts on diagrams
3. **Keep diagrams focused** - One concept per diagram
4. **Use meaningful names** - Match domain terminology
5. **Add legends** - Explain symbols and conventions

### File Naming Convention

Format: `DICS-{Phase}-{Type}-{Number}-{description}.puml`

- **Phase:** A (Requirements), B (Analysis), C (Design)
- **Type:** UC (Use Case), SEQ (Sequence), STD (State), ACT (Activity), CD (Communication), ERD, DEP, ARCH
- **Number:** Sequential or use case number
- **Description:** Short kebab-case name

Examples:
- `DICS-A-UC-01-use-case.puml`
- `DICS-B-SEQ-13-collaborative-editing.puml`
- `DICS-C-ERD-01-physical-schema.puml`

## References

- **PlantUML Official:** https://plantuml.com
- **PlantUML Language Reference:** https://plantuml.com/guide
- **COMET Methodology:** Hassan Gomaa, Software Modeling & Design
- **UML 2.5.1 Specification:** https://www.omg.org/spec/UML/2.5.1/
- **DICS Master Context:** `DIS_Master_Project_Context.md` v1.2

## Maintenance

### Updating Diagrams

1. Edit `.puml` source file
2. Regenerate PNG: `plantuml -tpng <file>.puml`
3. Commit both `.puml` and `.png` to version control
4. Update documentation references if structure changed

### Version Control

- **Track both:** `.puml` (source) and `.png` (generated)
- `.puml` is source of truth (text, diffable)
- `.png` for convenience (immediate viewing)
- Consider `.gitattributes` for binary handling

### Quality Checks

Before committing diagrams:

1. ✓ Diagram renders without errors
2. ✓ Colors and styling consistent
3. ✓ Notes explain key concepts
4. ✓ Terminology matches Master Context
5. ✓ File naming follows convention
6. ✓ Referenced in documentation

## Status

**Current Status:** 13 core PlantUML diagrams created

**Coverage:**
- ✓ Use case diagram (complete)
- ✓ Entity class diagram (6 core entities)
- ✓ Key sequence diagrams (4 of 25 use cases)
- ✓ State diagrams (2 of 5)
- ✓ Activity diagram (collaborative editing)
- ✓ Component architecture
- ✓ Physical ERD
- ✓ Deployment diagram

**Next Steps:**
1. Run `generate-diagrams.sh` to create PNG files
2. Update documentation files with diagram references
3. Optionally create remaining diagrams as needed
4. Add diagrams to presentation materials

---

**Document Version:** 1.0  
**Last Updated:** 2024-12-16  
**Maintained by:** SWD392 Team
