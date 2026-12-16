# DICS Diagrams - Draw.io Creation Guide

This guide helps you create Draw.io diagrams for DICS based on the PlantUML specifications.

## Quick Start

### Option 1: Use Draw.io Desktop (Recommended)

1. **Download Draw.io Desktop**: https://github.com/jgraph/drawio-desktop/releases
2. **Open template files** from `diagrams/templates/`
3. **Follow specifications** in PlantUML files
4. **Export as PNG** with naming convention

### Option 2: Use Draw.io Online

1. Go to https://app.diagrams.net/
2. Create new diagram
3. File → Save As → Download as `.drawio`
4. Place in appropriate folder

## Diagram Priority List

Create diagrams in this order for maximum documentation value:

### Critical (Create First)
1. ✅ **Use Case Diagram** - `diagrams/requirements/DICS-A-UC-01.drawio`
2. ✅ **Entity Class Diagram** - `diagrams/analysis/classes/DICS-B-D2a-03.drawio`
3. ✅ **Deployment Diagram** - `diagrams/design/deployment/DICS-C-DEP-01.drawio`
4. ✅ **ERD (Database)** - `diagrams/design/database/DICS-C-ERD-01.drawio`

### High Priority
5. **Session Lifecycle State** - `diagrams/analysis/state/DICS-B-STD-01.drawio`
6. **Join Session Sequence** - `diagrams/analysis/sequence/DICS-B-SEQ-09.drawio`
7. **Collaborative Editing Sequence** - `diagrams/analysis/sequence/DICS-B-SEQ-13.drawio`
8. **Component Architecture** - `diagrams/design/architecture/DICS-C-ARCH-01.drawio`

### Medium Priority
9-13. Remaining sequence, state, and activity diagrams

## Draw.io Tips for Each Diagram Type

### Use Case Diagrams
- Use **UML** shape library (More Shapes → Software → UML)
- Actors: Stick figures
- Use Cases: Ovals
- System Boundary: Rectangle
- Relationships: Lines with arrows

### Class Diagrams
- Use **UML** shape library
- Classes: 3-compartment rectangles
- Attributes: `+ public, - private, # protected`
- Relationships: Lines with specific arrows (inheritance, association, composition)

### Sequence Diagrams
- Use **UML** shape library
- Lifelines: Rectangles at top
- Activation boxes: Thin vertical rectangles
- Messages: Horizontal arrows with labels

### State Diagrams
- Use **UML** shape library
- States: Rounded rectangles
- Initial: Filled circle
- Final: Filled circle with ring
- Transitions: Arrows with guards and actions

### ERD Diagrams
- Use **Entity Relation** shape library
- Tables: Rectangles with rows
- Primary keys: 🔑 icon or underline
- Foreign keys: Different color
- Relationships: Crow's foot notation

### Deployment Diagrams
- Use **UML** shape library
- Nodes: 3D boxes
- Components: Rectangles
- Connections: Lines

## Export Settings

When exporting to PNG from Draw.io:

1. **File → Export as → PNG**
2. Settings:
   - ✅ Selection Only (if needed)
   - ✅ Transparent Background
   - Zoom: 100%
   - Border Width: 10px
3. Save with same name as `.drawio` file

## Naming Convention

Format: `DICS-{Phase}-{Type}-{Number}.drawio`

Examples:
- `DICS-A-UC-01.drawio` → `DICS-A-UC-01.png`
- `DICS-B-SEQ-09.drawio` → `DICS-B-SEQ-09.png`
- `DICS-C-ERD-01.drawio` → `DICS-C-ERD-01.png`

## Linking to Documentation

After creating PNGs, update these files:

### docs/02-software-requirements.md
```markdown
### 3.1 Use Case Diagram

![DICS Use Case Diagram](../diagrams/requirements/DICS-A-UC-01.png)

Figure 1. Use case diagram showing 4 actors and 25 use cases. [Open diagram](../diagrams/requirements/DICS-A-UC-01.drawio)
```

### docs/03-analysis-model.md
```markdown
### Entity Classes

![Entity Class Diagram](../diagrams/analysis/classes/DICS-B-D2a-03.png)

Figure 3. Entity classes, attributes and relationships. [Open diagram](../diagrams/analysis/classes/DICS-B-D2a-03.drawio)
```

### docs/04-architecture-design.md
```markdown
### Deployment View

![Deployment Diagram](../diagrams/design/deployment/DICS-C-DEP-01.png)

Figure 12. Browser, application server and database server. [Open diagram](../diagrams/design/deployment/DICS-C-DEP-01.drawio)
```

## PlantUML as Reference

Each PlantUML file (`.puml`) contains the specification. Use it as reference:

1. Open `.puml` file in text editor
2. Read the structure, entities, relationships
3. Recreate visually in Draw.io
4. Match colors, notes, and layout

## Automated Alternative (If Draw.io Desktop Installed)

If you have Draw.io desktop with CLI, you can export programmatically:

```bash
# Export single diagram
draw.io --export --format png --output diagram.png diagram.drawio

# Export all diagrams
find diagrams -name "*.drawio" -exec draw.io --export --format png --output {}.png {} \;
```

## Color Palette (Match PlantUML)

Use these colors for consistency:

- **Actor**: #2E86AB (Blue)
- **Boundary**: #F18F01 (Orange)
- **Control**: #A23B72 (Purple)
- **Entity**: #C73E1D (Red)
- **Sidecar**: #6A4C93 (Dark Purple)

## Checklist for Each Diagram

Before considering a diagram complete:

- [ ] Matches PlantUML specification structure
- [ ] All entities/actors/components present
- [ ] Relationships correctly shown
- [ ] Notes explain key concepts
- [ ] Colors match defined palette
- [ ] Exported as PNG with same name
- [ ] Referenced in documentation
- [ ] `.drawio` and `.png` both committed

## Need Help?

Refer to PlantUML files for content:
- `diagrams/PLANTUML_DIAGRAMS.md` - Full catalog
- `diagrams/**/*.puml` - Individual specifications

---

**Note**: Creating all 25+ diagrams manually in Draw.io is time-intensive. Focus on the **Critical** and **High Priority** diagrams first (8 total) for a complete minimum documentation set.
