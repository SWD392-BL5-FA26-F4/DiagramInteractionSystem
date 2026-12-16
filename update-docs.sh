#!/bin/bash
# Update DICS documentation with diagram links

echo "=== Updating DICS Documentation with Diagram Links ==="
echo ""

# Backup original files
echo "Creating backups..."
cp docs/02-software-requirements.md docs/02-software-requirements.md.backup
cp docs/03-analysis-model.md docs/03-analysis-model.md.backup
cp docs/04-architecture-design.md docs/04-architecture-design.md.backup
echo "✓ Backups created"
echo ""

echo "Updating documentation files..."

# Update 02-software-requirements.md
cat >> docs/02-software-requirements.md << 'EOF'

### Use Case Diagram

![DICS Use Case Diagram](../diagrams/requirements/DICS-A-UC-01.png)

**Figure 1.** Use case diagram showing 4 actors and 25 use cases with role hierarchy.
[View Mermaid source](../diagrams/requirements/DICS-A-UC-01.mmd)

EOF

echo "✓ Updated docs/02-software-requirements.md"

# Update 03-analysis-model.md
cat >> docs/03-analysis-model.md << 'EOF'

## Diagrams

### Entity Class Diagram

![Entity Class Diagram](../diagrams/analysis/classes/DICS-B-D2a-03-entity-classes.png)

**Figure 2.** Entity class diagram showing 6 core entities with attributes, methods, and relationships.
[View Mermaid source](../diagrams/analysis/classes/DICS-B-D2a-03-entity-classes.mmd)

### Sequence Diagrams

#### UC-09: Join Session

![Join Session Sequence](../diagrams/analysis/sequence/DICS-B-SEQ-09-join-session.png)

**Figure 3.** Join Session sequence diagram with handshake protocol.
[View Mermaid source](../diagrams/analysis/sequence/DICS-B-SEQ-09-join-session.mmd)

#### UC-13: Collaborative Editing

![Collaborative Editing Sequence](../diagrams/analysis/sequence/DICS-B-SEQ-13-collaborative-editing.png)

**Figure 4.** Collaborative editing sequence showing three-layer flush.
[View Mermaid source](../diagrams/analysis/sequence/DICS-B-SEQ-13-collaborative-editing.mmd)

### State Diagrams

#### DiagramSession Lifecycle

![Session Lifecycle State](../diagrams/analysis/state/DICS-B-STD-01-session-lifecycle.png)

**Figure 5.** DiagramSession lifecycle with grace period transitions.
[View Mermaid source](../diagrams/analysis/state/DICS-B-STD-01-session-lifecycle.mmd)

#### Version Control State

![Version Control State](../diagrams/analysis/state/DICS-B-STD-05-version-control.png)

**Figure 6.** Version control state showing AutoSave ≠ Version rule.
[View Mermaid source](../diagrams/analysis/state/DICS-B-STD-05-version-control.mmd)

EOF

echo "✓ Updated docs/03-analysis-model.md"

# Update 04-architecture-design.md
cat >> docs/04-architecture-design.md << 'EOF'

## Architecture Diagrams

### Deployment View

![Deployment Diagram](../diagrams/design/deployment/DICS-C-DEP-01-deployment.png)

**Figure 7.** Three-tier deployment: Browser, Application Server (Spring Boot + Yjs Sidecar), and MySQL Database.
[View Mermaid source](../diagrams/design/deployment/DICS-C-DEP-01-deployment.mmd)

### Database Design

![Physical ERD](../diagrams/design/database/DICS-C-ERD-01-physical-schema.png)

**Figure 8.** Physical ERD showing MySQL 8.0+ schema with 6 tables and relationships.
[View Mermaid source](../diagrams/design/database/DICS-C-ERD-01-physical-schema.mmd)

EOF

echo "✓ Updated docs/04-architecture-design.md"

echo ""
echo "=== Documentation Update Complete ==="
echo ""
echo "Files updated:"
echo "  - docs/02-software-requirements.md"
echo "  - docs/03-analysis-model.md"
echo "  - docs/04-architecture-design.md"
echo ""
echo "Backups saved with .backup extension"
echo ""
echo "Next steps:"
echo "1. Run: ./render-mermaid.sh (to generate PNG files)"
echo "2. Review updated documentation"
echo "3. Commit changes: git add docs/ diagrams/"

exit 0
