@echo off
REM Update DICS documentation with diagram links

echo ====================================
echo Updating DICS Documentation
echo ====================================
echo.

REM Create backups
echo Creating backups...
copy docs\02-software-requirements.md docs\02-software-requirements.md.backup >nul
copy docs\03-analysis-model.md docs\03-analysis-model.md.backup >nul
copy docs\04-architecture-design.md docs\04-architecture-design.md.backup >nul
echo [OK] Backups created
echo.

echo Updating documentation files...

REM Update 02-software-requirements.md
(
echo.
echo ### Use Case Diagram
echo.
echo ![DICS Use Case Diagram](../diagrams/requirements/DICS-A-UC-01.png^)
echo.
echo **Figure 1.** Use case diagram showing 4 actors and 25 use cases with role hierarchy.
echo [View Mermaid source](../diagrams/requirements/DICS-A-UC-01.mmd^)
echo.
) >> docs\02-software-requirements.md

echo [OK] Updated docs/02-software-requirements.md

REM Update 03-analysis-model.md
(
echo.
echo ## Diagrams
echo.
echo ### Entity Class Diagram
echo.
echo ![Entity Class Diagram](../diagrams/analysis/classes/DICS-B-D2a-03-entity-classes.png^)
echo.
echo **Figure 2.** Entity class diagram showing 6 core entities with attributes, methods, and relationships.
echo [View Mermaid source](../diagrams/analysis/classes/DICS-B-D2a-03-entity-classes.mmd^)
echo.
echo ### Sequence Diagrams
echo.
echo #### UC-09: Join Session
echo.
echo ![Join Session Sequence](../diagrams/analysis/sequence/DICS-B-SEQ-09-join-session.png^)
echo.
echo **Figure 3.** Join Session sequence diagram with handshake protocol.
echo [View Mermaid source](../diagrams/analysis/sequence/DICS-B-SEQ-09-join-session.mmd^)
echo.
echo #### UC-13: Collaborative Editing
echo.
echo ![Collaborative Editing Sequence](../diagrams/analysis/sequence/DICS-B-SEQ-13-collaborative-editing.png^)
echo.
echo **Figure 4.** Collaborative editing sequence showing three-layer flush.
echo [View Mermaid source](../diagrams/analysis/sequence/DICS-B-SEQ-13-collaborative-editing.mmd^)
echo.
echo ### State Diagrams
echo.
echo #### DiagramSession Lifecycle
echo.
echo ![Session Lifecycle State](../diagrams/analysis/state/DICS-B-STD-01-session-lifecycle.png^)
echo.
echo **Figure 5.** DiagramSession lifecycle with grace period transitions.
echo [View Mermaid source](../diagrams/analysis/state/DICS-B-STD-01-session-lifecycle.mmd^)
echo.
echo #### Version Control State
echo.
echo ![Version Control State](../diagrams/analysis/state/DICS-B-STD-05-version-control.png^)
echo.
echo **Figure 6.** Version control state showing AutoSave ≠ Version rule.
echo [View Mermaid source](../diagrams/analysis/state/DICS-B-STD-05-version-control.mmd^)
echo.
) >> docs\03-analysis-model.md

echo [OK] Updated docs/03-analysis-model.md

REM Update 04-architecture-design.md
(
echo.
echo ## Architecture Diagrams
echo.
echo ### Deployment View
echo.
echo ![Deployment Diagram](../diagrams/design/deployment/DICS-C-DEP-01-deployment.png^)
echo.
echo **Figure 7.** Three-tier deployment: Browser, Application Server (Spring Boot + Yjs Sidecar^), and MySQL Database.
echo [View Mermaid source](../diagrams/design/deployment/DICS-C-DEP-01-deployment.mmd^)
echo.
echo ### Database Design
echo.
echo ![Physical ERD](../diagrams/design/database/DICS-C-ERD-01-physical-schema.png^)
echo.
echo **Figure 8.** Physical ERD showing MySQL 8.0+ schema with 6 tables and relationships.
echo [View Mermaid source](../diagrams/design/database/DICS-C-ERD-01-physical-schema.mmd^)
echo.
) >> docs\04-architecture-design.md

echo [OK] Updated docs/04-architecture-design.md

echo.
echo ====================================
echo Documentation Update Complete!
echo ====================================
echo.
echo Files updated:
echo   - docs/02-software-requirements.md
echo   - docs/03-analysis-model.md
echo   - docs/04-architecture-design.md
echo.
echo Backups saved with .backup extension
echo.
echo Next steps:
echo 1. Run: render-mermaid.bat (to generate PNG files)
echo 2. Review updated documentation
echo 3. Commit changes: git add docs/ diagrams/
echo.
pause
