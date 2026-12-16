# DIS Diagram Artifacts

Each diagram has three artifacts with the same stem:

- `.mmd`: Mermaid source generated from the COMET model in `tools/comet/`.
- `.drawio`: editable Draw.io XML converted from Mermaid.
- `.png`: Mermaid export embedded in `docs/` through a caption and an `[Open image](...)` line.

## Structure

| Group | Count | Content |
|---|---:|---|
| `requirements/` | 2 | Use case diagram, BPMN business process |
| `analysis/` (static) | 4 | Context, entity classes, boundary classes, control hierarchy |
| `analysis/sequence/` | 16 | Sequence diagrams for UC-01..UC-16 |
| `analysis/communication/` | 16 | Communication diagrams for UC-01..UC-16 |
| `analysis/state/` | 4 | DiagramSession, SessionParticipant, Synchronization, FlushScheduler |
| `analysis/activity/` | 4 | Creation, joining, collaborative editing, restoration |
| `design/` | 13 | Architecture, components, packages, classes, design sequences, deployment, ERD |

Total: **59 diagrams**.

Artifacts from before the COMET restructuring are preserved in `diagrams/_legacy_pre_comet/`; nothing was deleted.

## Regeneration

Requirements: Node.js and Python 3. Install Mermaid CLI temporarily in the workspace:

```powershell
npm install --no-audit --no-fund @mermaid-js/mermaid-cli
```

Generate Mermaid, convert Draw.io, export PNG and validate:

```powershell
python tools/comet/build_all_mermaid.py
python tools/comet/mermaid_to_drawio.py
python tools/comet/render_png.py
python tools/comet/validate_drawio.py
python tools/comet/check_docs.py
```

`tools/comet/puppeteer-config.json` contains the no-sandbox Chromium configuration used by the current Windows/CI environment.