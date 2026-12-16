# Diagram Interaction System: Business Requirements

Use case traceability across documents: [00 · Use case traceability](00-brief-traceability.md#use-case-traceability).

## 1. Purpose and background

DIS provides a web environment where one person or many people can create, edit, save, share and manage the history of diagrams. The business problem is not user or organization management. It is making **Diagram** the central source of truth: who may view, who may edit, which changes have been synchronized, which state has been persisted, and which version can be restored.

The hardest concern is concurrent collaboration. Two Editors may modify the same object, a Viewer may be following the diagram, the network may drop between broadcast and flush, and an Owner may revoke access while a session is still open. The system must distinguish live RAM state from flushed database state without treating Auto Save as a Version Snapshot.

## 2. Stakeholders

| Stakeholder | Responsibility | Main concern |
|---|---|---|
| User | Authenticated person using the workspace | Find accessible Diagrams and create a new one quickly |
| Viewer | Person granted read access | View content, follow updates and presence without write access |
| Editor | Person granted edit access | Smooth editing without loss or overwrite during collaboration |
| Owner | Person who owns a Diagram | Control sharing, permissions, versions, sessions and deletion |
| Development team | Builds frontend, backend, sidecar and migrations | Consistent six-entity model, clear architecture, testability |
| Operations | Deploys, monitors and recovers the system | Metrics, load/fault tests, reconnect recovery |
| Security and audit | Reviews authorization and audit trails | Server-side checks, join/leave audit, no private-data leakage |
| Instructor/Evaluator | Reviews the academic deliverable | Complete COMET artifacts, valid UML, traceability and design rationale |

## 3. Business objectives

| ID | Objective | Acceptance criterion |
|---|---|---|
| BO-01 | Make Diagram the center | Every main module belongs to the Diagram lifecycle; no classroom/project module |
| BO-02 | Give each actor exactly the right authority | Owner has full control of their Diagram; Editor only edits content; Viewer only reads; User only accesses permitted resources |
| BO-03 | Collaborate without losing updates | Different fields converge; same-field conflicts follow Yjs; gaps are detected and replayed/resynced, never applied out of order |
| BO-04 | Separate persistence levels | RAM broadcast, dirty flush, temp snapshot and final flush/version are distinct concepts with separate metrics |
| BO-05 | Preserve history | Restore never deletes an old version; every restore creates a new RESTORE version |
| BO-06 | Extend diagram types | Add a new type through the registry without changing the editor core |
| BO-07 | Recover from network failure | Client reconnects with `JOIN{lastSeq}` and receives REPLAY or RESYNC_FULL_STATE before sending a new op |

## 4. Scope

**In scope:** create/open/view/edit/delete/search Diagram; share and authorize; real-time collaboration; presence/cursor; session management; version history and restore; the RAM/DB persistence and reconnect mechanisms behind them.

**Out of scope:** classroom, course, assignment, grading or attendance management; Teacher/Student actors; payments; calendars; enterprise administration; durable op-log in v1.2 (adding it requires an approved seventh-entity proposal).

## 5. Business process

1. **Individual create and edit.** A User opens the workspace, creates a Diagram or opens one they may access, selects a diagram type, and adds/moves/resizes/texts/styles/connects objects. The Editor sends field-level changes; the server authorizes them, applies them to the LiveDocument, assigns `serverSeq`, broadcasts, and lets `FlushScheduler` persist to the database asynchronously.
2. **Share and control access.** An Owner invites Users, grants Viewer/Editor access, changes or revokes it. The server verifies ownership, writes `DiagramAccess`, refreshes the membership cache and blocks ephemeral traffic from revoked users.
3. **Join and collaborate.** An Editor joins a session; the system reuses an ACTIVE session still in grace or creates a new one. The participant completes the `lastSeq` handshake, receives REPLAY/RESYNC, and only then sends new transactions.
4. **Leave and close.** When the last participant leaves, the session remains ACTIVE during a two-minute grace period. A rejoin cancels closure; otherwise final flush runs, at most one `FINAL_FLUSH` version is created if content changed, the temp snapshot is cleared, the session becomes ENDED and a clean LiveDocument is evicted.
5. **Manage versions.** An Owner views history, creates a manual snapshot or restores an older version. Restore creates a new RESTORE version, updates the current Diagram and broadcasts the restored state to active participants.

![DIS business process](../diagrams/requirements/business-process.png)

Figure 1. BPMN pool for the Diagram lifecycle: user/editor/owner, web client, Spring services, collaboration sidecar and persistence. [Open image](../diagrams/requirements/business-process.png).

## 6. Business requirements

| ID | Required business outcome | Use cases |
|---|---|---|
| BRQ-01 | Users only see Diagrams they own or may access; search is restricted by the same permission. | [UC-01](02-software-requirements.md#uc-01-access-workspace-and-search-diagrams), [UC-12](02-software-requirements.md#uc-12-delete-diagram) |
| BRQ-02 | Each Diagram has exactly one Owner; the creator becomes Owner; one User may create many Diagrams. | [UC-02](02-software-requirements.md#uc-02-create-diagram) |
| BRQ-03 | The Owner manages sharing and permissions per Diagram; authorization is enforced on the server. | [UC-03](02-software-requirements.md#uc-03-open-and-view-diagram), [UC-11](02-software-requirements.md#uc-11-share-diagram-and-manage-access) |
| BRQ-04 | Valid changes reach every authorized participant in `serverSeq` order; gaps trigger replay/resync. | [UC-04](02-software-requirements.md#uc-04-follow-live-updates-and-presence), [UC-05](02-software-requirements.md#uc-05-edit-diagram-content), [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time), [UC-08](02-software-requirements.md#uc-08-undo-and-redo-edit), [UC-10](02-software-requirements.md#uc-10-reconnect-and-resynchronize) |
| BRQ-05 | Sessions and participants are recorded truthfully; join/leave have timestamps; leaving does not revoke DiagramAccess. | [UC-06](02-software-requirements.md#uc-06-join-collaboration-session), [UC-09](02-software-requirements.md#uc-09-leave-collaboration-session), [UC-16](02-software-requirements.md#uc-16-manage-collaboration-session) |
| BRQ-06 | Conflicts merge per field through Yjs; an active drag is rebased or cancelled cleanly if its object was deleted remotely. | [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time) |
| BRQ-07 | Auto Save and Version Snapshot remain separate; version history is durable and viewable by the Owner. | [UC-13](02-software-requirements.md#uc-13-create-version-snapshot), [UC-14](02-software-requirements.md#uc-14-view-version-history) |
| BRQ-08 | Restore uses the selected snapshot but creates a new version and never mutates or deletes old versions. | [UC-15](02-software-requirements.md#uc-15-restore-diagram-version) |
| BRQ-09 | After the last participant leaves, a two-minute grace period decides closure; final flush creates at most one version when content changed. | [UC-09](02-software-requirements.md#uc-09-leave-collaboration-session), [UC-16](02-software-requirements.md#uc-16-manage-collaboration-session) |
| BRQ-10 | Viewers are read-only; only Editors/Owners may edit; effective authority is the highest cumulative role. | [UC-03](02-software-requirements.md#uc-03-open-and-view-diagram), [UC-05](02-software-requirements.md#uc-05-edit-diagram-content) |
| BRQ-11 | Cursor, drag and presence are ephemeral: no database, `serverSeq`, replay or flush. | [UC-04](02-software-requirements.md#uc-04-follow-live-updates-and-presence), [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time) |
| BRQ-12 | Every business change is attributable and authorized on the server. | All UCs |
| BRQ-13 | The system sustains 100 concurrent WebSocket clients with zero unrecovered gaps and zero lost transactions in the published load test. | [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time), [UC-10](02-software-requirements.md#uc-10-reconnect-and-resynchronize) |

## 7. References

- [DIS Master Project Context](../DIS_Master_Project_Context.md)
- [Project brief](brief/project-brief.md)
- [Software Requirements Specification](02-software-requirements.md)
- [Analysis Model](03-analysis-model.md)
- [Architecture and Detailed Design](04-architecture-design.md)