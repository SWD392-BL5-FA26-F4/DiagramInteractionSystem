# DICS Mermaid Diagrams - Complete Catalog

**Created:** December 2024  
**Project:** Diagram Interaction & Collaboration System (DICS) v1.2  
**Format:** Mermaid diagrams with conversion to Draw.io

## ✅ Completed Mermaid Diagrams

### Phase A: Requirements (1 diagram)

| File | Type | Description | Status |
|------|------|-------------|--------|
| `diagrams/requirements/DICS-A-UC-01.mmd` | Use Case | 25 use cases, 4 actors with role hierarchy | ✅ Created |

### Phase B: Analysis (5 diagrams)

#### Static Model
| File | Type | Description | Status |
|------|------|-------------|--------|
| `diagrams/analysis/classes/DICS-B-D2a-03-entity-classes.mmd` | Class | 6 core entities with relationships | ✅ Created |

#### Dynamic Model - Sequence Diagrams
| File | Type | Description | Status |
|------|------|-------------|--------|
| `diagrams/analysis/sequence/DICS-B-SEQ-09-join-session.mmd` | Sequence | UC-09: Join Session with handshake | ✅ Created |
| `diagrams/analysis/sequence/DICS-B-SEQ-13-collaborative-editing.mmd` | Sequence | UC-13: Real-time collaborative editing | ✅ Created |

#### State Diagrams
| File | Type | Description | Status |
|------|------|-------------|--------|
| `diagrams/analysis/state/DICS-B-STD-01-session-lifecycle.mmd` | State | DiagramSession lifecycle (ACTIVE → GRACE_PERIOD → ENDED) | ✅ Created |
| `diagrams/analysis/state/DICS-B-STD-05-version-control.mmd` | State | Version control rules, AutoSave ≠ Version | ✅ Created |

### Phase C: Design (2 diagrams)

| File | Type | Description | Status |
|------|------|-------------|--------|
| `diagrams/design/database/DICS-C-ERD-01-physical-schema.mmd` | ERD | MySQL physical schema with 6 tables | ✅ Created |
| `diagrams/design/deployment/DICS-C-DEP-01-deployment.mmd` | Deployment | Three-tier: Browser, App Server + Sidecar, Database | ✅ Created |

## 📊 Total: 8 Mermaid Diagrams Created

## 🔄 Conversion Workflow: Mermaid → PNG → Draw.io

### Step 1: Render Mermaid to PNG

#### Option A: Using Mermaid CLI (Recommended)

```bash
# Install Mermaid CLI
npm install -g @mermaid-js/mermaid-cli

# Linux/Mac
chmod +x render-mermaid.sh
./render-mermaid.sh

# Windows
render-mermaid.bat
```

This will generate PNG files for all `.mmd` files:
- `DICS-A-UC-01.mmd` → `DICS-A-UC-01.png`
- `DICS-B-D2a-03-entity-classes.mmd` → `DICS-B-D2a-03-entity-classes.png`
- etc.

#### Option B: Using Mermaid Live Editor

1. Go to https://mermaid.live/
2. Copy content from `.mmd` file
3. Paste into editor
4. Click "Actions" → "PNG" or "SVG"
5. Save with same filename

### Step 2: Import PNG to Draw.io

**Method 1: PNG as Background (Quick)**

1. Open Draw.io Desktop
2. File → Import → Select PNG file
3. Place on canvas as background reference
4. Draw over it with Draw.io shapes
5. Delete background when done
6. File → Save As → `.drawio`

**Method 2: Recreate in Draw.io (Better Quality)**

1. Open PNG in image viewer (reference)
2. Open Draw.io Desktop
3. Use UML shape library
4. Recreate diagram following PNG layout
5. Match colors and structure
6. File → Save As → `.drawio`

### Step 3: Export Draw.io to PNG

```bash
# Using export script
export-diagrams.bat

# Or manually in Draw.io
# File → Export as → PNG
# Settings:
#   - Transparent Background: ✓
#   - Zoom: 100%
#   - Border Width: 10px
```

## 🎨 Color Palette (Match Mermaid)

Apply these colors when recreating in Draw.io:

```
Actor/Primary:   #2E86AB (Blue)
Boundary:        #F18F01 (Orange)
Control:         #A23B72 (Purple)
Entity:          #C73E1D (Red)
Sidecar:         #6A4C93 (Dark Purple)
Background:      #FFFFFF (White)
```

## 📝 Mermaid to Draw.io Shape Mapping

### Use Case Diagram
| Mermaid Element | Draw.io Shape |
|-----------------|---------------|
| `actor ((Name))` | UML → Actor (stick figure) |
| `UC[UC-01: Name]` | UML → Use Case (oval) |
| `subgraph "System"` | UML → System Boundary (rectangle) |
| `-->` | Line with arrow |
| `-.inherits.->` | Line with hollow triangle |

### Class Diagram
| Mermaid Element | Draw.io Shape |
|-----------------|---------------|
| `class Name` | UML → Class (3-compartment rectangle) |
| `+attribute` | Public attribute (green +) |
| `-attribute` | Private attribute (red -) |
| `#attribute` | Protected attribute (yellow #) |
| `"1" -- "0..*"` | Association with multiplicity |
| `<|--` | Inheritance (hollow triangle) |
| `*--` | Composition (filled diamond) |

### Sequence Diagram
| Mermaid Element | Draw.io Shape |
|-----------------|---------------|
| `actor Name` | UML → Actor |
| `participant Name` | UML → Lifeline |
| `activate` | UML → Activation box |
| `->>` | Synchronous message |
| `-->>` | Return message |
| `par` / `alt` | UML → Combined fragment |

### State Diagram
| Mermaid Element | Draw.io Shape |
|-----------------|---------------|
| `[*]` | UML → Initial state (filled circle) |
| `state Name` | UML → State (rounded rectangle) |
| `-->` | Transition (arrow with label) |
| `note right of` | UML → Note |

### ERD
| Mermaid Element | Draw.io Shape |
|-----------------|---------------|
| `ENTITY` | Entity Relation → Entity (rectangle) |
| `||--o{` | One-to-many (crow's foot) |
| `PK` | Primary key (key icon or underline) |
| `FK` | Foreign key (different color) |

## 🔗 Linking Diagrams to Documentation

After creating PNG files, update these documentation files:

### docs/02-software-requirements.md

```markdown
### 3.1 Use Case Diagram

![DICS Use Case Diagram](../diagrams/requirements/DICS-A-UC-01.png)

Figure 1. Use case diagram showing 4 actors and 25 use cases. 
[Open Mermaid source](../diagrams/requirements/DICS-A-UC-01.mmd) | 
[Open Draw.io](../diagrams/requirements/DICS-A-UC-01.drawio)
```

### docs/03-analysis-model.md

```markdown
### Entity Classes

![Entity Class Diagram](../diagrams/analysis/classes/DICS-B-D2a-03-entity-classes.png)

Figure 3. Entity classes, attributes and relationships. 
[Open Mermaid source](../diagrams/analysis/classes/DICS-B-D2a-03-entity-classes.mmd) | 
[Open Draw.io](../diagrams/analysis/classes/DICS-B-D2a-03.drawio)

### UC-09: Join Session

![Join Session Sequence](../diagrams/analysis/sequence/DICS-B-SEQ-09-join-session.png)

Figure 10. Join Session sequence with handshake. 
[Open Mermaid source](../diagrams/analysis/sequence/DICS-B-SEQ-09-join-session.mmd)

### DiagramSession Lifecycle

![Session Lifecycle State Diagram](../diagrams/analysis/state/DICS-B-STD-01-session-lifecycle.png)

Figure 15. DiagramSession state transitions. 
[Open Mermaid source](../diagrams/analysis/state/DICS-B-STD-01-session-lifecycle.mmd)
```

### docs/04-architecture-design.md

```markdown
### Database Design

![Physical ERD](../diagrams/design/database/DICS-C-ERD-01-physical-schema.png)

Figure 13. PostgreSQL tables, keys and constraints. 
[Open Mermaid source](../diagrams/design/database/DICS-C-ERD-01-physical-schema.mmd) | 
[Open Draw.io](../diagrams/design/database/DICS-C-ERD-01.drawio)

### Deployment View

![Deployment Diagram](../diagrams/design/deployment/DICS-C-DEP-01-deployment.png)

Figure 12. Browser, application server and database server. 
[Open Mermaid source](../diagrams/design/deployment/DICS-C-DEP-01-deployment.mmd) | 
[Open Draw.io](../diagrams/design/deployment/DICS-C-DEP-01.drawio)
```

## 🚀 Quick Start Workflow

1. **Render Mermaid → PNG**
   ```bash
   npm install -g @mermaid-js/mermaid-cli
   ./render-mermaid.sh  # or render-mermaid.bat on Windows
   ```

2. **View Generated PNGs**
   - Open PNG files in image viewer
   - Check if rendering is correct

3. **Create Draw.io versions (Optional)**
   - Import PNG as reference
   - Recreate with Draw.io shapes
   - Export as `.drawio` files

4. **Update Documentation**
   - Add `![alt](path/to/diagram.png)` in markdown
   - Add links to source files

5. **Commit All Files**
   ```bash
   git add diagrams/
   git add docs/
   git commit -m "Add DICS diagrams: Mermaid + PNG + Draw.io"
   ```

## ⚠️ Important Notes

### Mermaid Limitations

- Complex layouts may not render perfectly
- Some UML details not supported
- Use notes for additional context

### Draw.io Advantages

- Precise control over layout
- Better for presentations
- Editable by team without code

### Recommended Approach

1. **Use Mermaid for**: Version control, quick iteration, text-based collaboration
2. **Use Draw.io for**: Final polished diagrams, presentations, complex layouts
3. **Keep both**: Mermaid as source, Draw.io as presentation version

## 📋 Checklist

Before considering diagrams complete:

- [ ] All `.mmd` files render to PNG without errors
- [ ] PNGs are clear and readable (1920x1080 minimum)
- [ ] Colors match defined palette
- [ ] Draw.io versions created for critical diagrams (8 priority diagrams)
- [ ] All diagrams referenced in documentation
- [ ] Links work (relative paths correct)
- [ ] `.mmd`, `.png`, and `.drawio` files committed to git

## 🔧 Troubleshooting

### Mermaid CLI not rendering

```bash
# Check installation
mmdc --version

# Reinstall if needed
npm uninstall -g @mermaid-js/mermaid-cli
npm install -g @mermaid-js/mermaid-cli

# Test single file
mmdc -i diagrams/requirements/DICS-A-UC-01.mmd -o test.png
```

### PNG quality issues

Adjust render settings:
```bash
mmdc -i input.mmd -o output.png -w 2560 -H 1440 -s 2
# -w: width (default 800)
# -H: height (default 600)
# -s: scale (default 1)
```

### Draw.io export fails

- Check Draw.io Desktop version (latest recommended)
- Try manual export: File → Export as → PNG
- Verify file permissions in diagrams folder

## 📚 Additional Resources

- **Mermaid Documentation**: https://mermaid.js.org/
- **Mermaid Live Editor**: https://mermaid.live/
- **Draw.io Documentation**: https://www.diagrams.net/doc/
- **UML Reference**: https://www.omg.org/spec/UML/2.5.1/

---

**Status:** 8 Mermaid diagrams created, ready for rendering  
**Next Step:** Run `render-mermaid.sh` or `render-mermaid.bat`  
**Maintained by:** SWD392 Team
