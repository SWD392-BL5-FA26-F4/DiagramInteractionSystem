# Brief Traceability

This page maps each item of the [project brief](brief/project-brief.md) to the section that answers it. The documents follow industry structures:

| Document | Structure | Brief items |
|---|---|---|
| [01 Business Requirements](01-business-requirements.md) | Business requirements document | 1, 2 |
| [02 Software Requirements Specification](02-software-requirements.md) | ISO/IEC/IEEE 29148 SRS | 3, 4, 5, 6 |
| [03 Analysis Model](03-analysis-model.md) | COMET analysis model | 7 |
| [04 Architecture and Detailed Design](04-architecture-design.md) | ISO/IEC/IEEE 42010 architecture description | 8–13 |

## Item map

| Brief item | Section | Diagrams |
|---|---|---|
| 1. Business requirement document | [01 · Business objectives](01-business-requirements.md#3-business-objectives), [Business requirements](01-business-requirements.md#6-business-requirements) | — |
| 2. Business process workflow | [01 · Business process](01-business-requirements.md#5-business-process) | [business-process](../diagrams/requirements/business-process.png) |
| 3. Use case diagram | [02 · 3.1](02-software-requirements.md#31-use-case-diagram-and-owners) | [use-case](../diagrams/requirements/use-case.png) |
| 4. Use case descriptions | [02 · 3.2](02-software-requirements.md#32-use-case-specifications) | — |
| 5. Product interfaces | [02 · 3.4](02-software-requirements.md#34-external-interfaces) | — |
| 6. Non-functional and quality requirements | [02 · 3.5](02-software-requirements.md#35-non-functional-requirements) | — |
| 7.a.1 Context, external and boundary classes | [03 · 2.1](03-analysis-model.md#21-context-and-system-boundary) | [context](../diagrams/analysis/context.png), [external-boundary-classes](../diagrams/analysis/external-boundary-classes.png) |
| 7.a.2 Entity classes | [03 · 2.2](03-analysis-model.md#22-entity-classes) | [entity-classes](../diagrams/analysis/entity-classes.png) |
| 7.a.3 Control class hierarchy | [03 · 2.3](03-analysis-model.md#23-control-class-hierarchy) | [control-classes](../diagrams/analysis/control-classes.png) |
| 7.b.1 Communication diagrams | [03 · 3](03-analysis-model.md#3-dynamic-model) | [UC-01](../diagrams/analysis/communication/UC-01-access-workspace-search.png) · [UC-02](../diagrams/analysis/communication/UC-02-create-diagram.png) · [UC-03](../diagrams/analysis/communication/UC-03-open-view-diagram.png) · [UC-04](../diagrams/analysis/communication/UC-04-follow-live-updates-presence.png) · [UC-05](../diagrams/analysis/communication/UC-05-edit-diagram-content.png) · [UC-06](../diagrams/analysis/communication/UC-06-join-collaboration-session.png) · [UC-07](../diagrams/analysis/communication/UC-07-collaborate-real-time.png) · [UC-08](../diagrams/analysis/communication/UC-08-undo-redo-edit.png) · [UC-09](../diagrams/analysis/communication/UC-09-leave-collaboration-session.png) · [UC-10](../diagrams/analysis/communication/UC-10-reconnect-resynchronize.png) · [UC-11](../diagrams/analysis/communication/UC-11-share-manage-access.png) · [UC-12](../diagrams/analysis/communication/UC-12-delete-diagram.png) · [UC-13](../diagrams/analysis/communication/UC-13-create-version-snapshot.png) · [UC-14](../diagrams/analysis/communication/UC-14-view-version-history.png) · [UC-15](../diagrams/analysis/communication/UC-15-restore-diagram-version.png) · [UC-16](../diagrams/analysis/communication/UC-16-manage-collaboration-session.png) |
| 7.b.2 Statecharts | [03 · 4](03-analysis-model.md#4-state-dependent-control) | [DiagramSession](../diagrams/analysis/state/diagram-session.png) · [SessionParticipant](../diagrams/analysis/state/session-participant.png) · [Synchronization](../diagrams/analysis/state/synchronization.png) · [FlushScheduler](../diagrams/analysis/state/flush-scheduler.png) |
| 7.c Activity diagrams | [03 · 5](03-analysis-model.md#5-activity-model) | [creation](../diagrams/analysis/activity/diagram-creation.png) · [joining](../diagrams/analysis/activity/joining.png) · [editing](../diagrams/analysis/activity/collaborative-editing.png) · [restoration](../diagrams/analysis/activity/version-restoration.png) |
| 8. Integrated communication, preliminary architecture | [04 · 1](04-architecture-design.md#1-from-communication-diagrams-to-architecture) | [integrated-communication](../diagrams/design/integrated-communication.png), [preliminary-architecture](../diagrams/design/preliminary-architecture.png) |
| 9. Design decisions and transformations | [04 · 2](04-architecture-design.md#2-design-decisions-and-transformations) | [design-classes](../diagrams/design/design-classes.png) |
| 10. Evaluation and improved design | [04 · 3](04-architecture-design.md#3-design-evaluation-and-improved-architecture), [Concurrent tasks](04-architecture-design.md#concurrent-tasks) | [improved-architecture](../diagrams/design/improved-architecture.png), [task-architecture](../diagrams/design/task-architecture.png) |
| 11. Architecture views (≥3) | [04 · 4](04-architecture-design.md#4-architecture-views) | [components](../diagrams/design/components.png), [packages](../diagrams/design/packages.png), [realtime sequence](../diagrams/design/design-sequence-UC-07-realtime.png), [reconnect sequence](../diagrams/design/design-sequence-UC-10-reconnect.png), [restore sequence](../diagrams/design/design-sequence-UC-15-restore.png), [final flush sequence](../diagrams/design/design-sequence-final-flush.png), [deployment](../diagrams/design/deployment.png) |
| 12. Detailed class specifications | [04 · 5](04-architecture-design.md#5-detailed-class-specifications), [6 Database design](04-architecture-design.md#6-database-design) | [database-schema](../diagrams/design/database-schema.png) |
| 13. PIM and PSM grouping | [04 · 7](04-architecture-design.md#7-pim-and-psm-grouping) | — |

## Use case traceability

Each row links a use case to its business requirements, business rules, analysis algorithms and analysis diagrams.

| Use case | Requirements and rules | Algorithms | Analysis and diagrams |
|---|---|---|---|
| [UC-01](02-software-requirements.md#uc-01-access-workspace-and-search-diagrams)<br>Access Workspace and Search | BRQ-01<br>BR-04, 07 | F-01, F-02 | [03 · UC-01](03-analysis-model.md#uc-01-access-workspace-and-search-diagrams)<br>[Sequence](../diagrams/analysis/sequence/UC-01-access-workspace-search.png) · [Communication](../diagrams/analysis/communication/UC-01-access-workspace-search.png) |
| [UC-02](02-software-requirements.md#uc-02-create-diagram)<br>Create Diagram | BRQ-02<br>BR-01, 02, 19 | F-01, F-02 | [03 · UC-02](03-analysis-model.md#uc-02-create-diagram)<br>[Sequence](../diagrams/analysis/sequence/UC-02-create-diagram.png) · [Communication](../diagrams/analysis/communication/UC-02-create-diagram.png) |
| [UC-03](02-software-requirements.md#uc-03-open-and-view-diagram)<br>Open and View Diagram | BRQ-03<br>BR-04, 05, 09, 19 | F-01, F-02 | [03 · UC-03](03-analysis-model.md#uc-03-open-and-view-diagram)<br>[Sequence](../diagrams/analysis/sequence/UC-03-open-view-diagram.png) · [Communication](../diagrams/analysis/communication/UC-03-open-view-diagram.png) |
| [UC-04](02-software-requirements.md#uc-04-follow-live-updates-and-presence)<br>Follow Live Updates and Presence | BRQ-04<br>BR-16, 29, 30, 34 | F-06, F-07 | [03 · UC-04](03-analysis-model.md#uc-04-follow-live-updates-and-presence)<br>[Sequence](../diagrams/analysis/sequence/UC-04-follow-live-updates-presence.png) · [Communication](../diagrams/analysis/communication/UC-04-follow-live-updates-presence.png) |
| [UC-05](02-software-requirements.md#uc-05-edit-diagram-content)<br>Edit Diagram Content | BRQ-04, 05<br>BR-08, 19, 25, 26 | F-04, F-05 | [03 · UC-05](03-analysis-model.md#uc-05-edit-diagram-content)<br>[Sequence](../diagrams/analysis/sequence/UC-05-edit-diagram-content.png) · [Communication](../diagrams/analysis/communication/UC-05-edit-diagram-content.png) |
| [UC-06](02-software-requirements.md#uc-06-join-collaboration-session)<br>Join Collaboration Session | BRQ-05<br>BR-12, 13, 14, 19, 33 | F-03, F-07 | [03 · UC-06](03-analysis-model.md#uc-06-join-collaboration-session)<br>[Sequence](../diagrams/analysis/sequence/UC-06-join-collaboration-session.png) · [Communication](../diagrams/analysis/communication/UC-06-join-collaboration-session.png) |
| [UC-07](02-software-requirements.md#uc-07-collaborate-in-real-time)<br>Collaborate in Real Time | BRQ-04, 06<br>BR-16, 21, 22, 26, 28, 29 | F-04, F-05, F-06 | [03 · UC-07](03-analysis-model.md#uc-07-collaborate-in-real-time)<br>[Sequence](../diagrams/analysis/sequence/UC-07-collaborate-real-time.png) · [Communication](../diagrams/analysis/communication/UC-07-collaborate-real-time.png) |
| [UC-08](02-software-requirements.md#uc-08-undo-and-redo-edit)<br>Undo and Redo Edit | BRQ-04<br>BR-27, 28 | F-05 | [03 · UC-08](03-analysis-model.md#uc-08-undo-and-redo-edit)<br>[Sequence](../diagrams/analysis/sequence/UC-08-undo-redo-edit.png) · [Communication](../diagrams/analysis/communication/UC-08-undo-redo-edit.png) |
| [UC-09](02-software-requirements.md#uc-09-leave-collaboration-session)<br>Leave Collaboration Session | BRQ-05, 09<br>BR-14, 15, 20, 32 | F-08, F-10 | [03 · UC-09](03-analysis-model.md#uc-09-leave-collaboration-session)<br>[Sequence](../diagrams/analysis/sequence/UC-09-leave-collaboration-session.png) · [Communication](../diagrams/analysis/communication/UC-09-leave-collaboration-session.png) |
| [UC-10](02-software-requirements.md#uc-10-reconnect-and-resynchronize)<br>Reconnect and Resynchronize | BRQ-04<br>BR-29, 30, NFR-06 | F-07 | [03 · UC-10](03-analysis-model.md#uc-10-reconnect-and-resynchronize)<br>[Sequence](../diagrams/analysis/sequence/UC-10-reconnect-resynchronize.png) · [Communication](../diagrams/analysis/communication/UC-10-reconnect-resynchronize.png) |
| [UC-11](02-software-requirements.md#uc-11-share-diagram-and-manage-access)<br>Share Diagram and Manage Access | BRQ-03<br>BR-03, 04, 05, 19 | F-02, F-12 | [03 · UC-11](03-analysis-model.md#uc-11-share-diagram-and-manage-access)<br>[Sequence](../diagrams/analysis/sequence/UC-11-share-manage-access.png) · [Communication](../diagrams/analysis/communication/UC-11-share-manage-access.png) |
| [UC-12](02-software-requirements.md#uc-12-delete-diagram)<br>Delete Diagram | BRQ-01, 05<br>BR-01, 19 | F-09, F-10 | [03 · UC-12](03-analysis-model.md#uc-12-delete-diagram)<br>[Sequence](../diagrams/analysis/sequence/UC-12-delete-diagram.png) · [Communication](../diagrams/analysis/communication/UC-12-delete-diagram.png) |
| [UC-13](02-software-requirements.md#uc-13-create-version-snapshot)<br>Create Version Snapshot | BRQ-07<br>BR-10, 17 | F-02, F-11 | [03 · UC-13](03-analysis-model.md#uc-13-create-version-snapshot)<br>[Sequence](../diagrams/analysis/sequence/UC-13-create-version-snapshot.png) · [Communication](../diagrams/analysis/communication/UC-13-create-version-snapshot.png) |
| [UC-14](02-software-requirements.md#uc-14-view-version-history)<br>View Version History | BRQ-07<br>BR-10, 19 | F-02 | [03 · UC-14](03-analysis-model.md#uc-14-view-version-history)<br>[Sequence](../diagrams/analysis/sequence/UC-14-view-version-history.png) · [Communication](../diagrams/analysis/communication/UC-14-view-version-history.png) |
| [UC-15](02-software-requirements.md#uc-15-restore-diagram-version)<br>Restore Diagram Version | BRQ-08<br>BR-11, 18, 24 | F-11 | [03 · UC-15](03-analysis-model.md#uc-15-restore-diagram-version)<br>[Sequence](../diagrams/analysis/sequence/UC-15-restore-diagram-version.png) · [Communication](../diagrams/analysis/communication/UC-15-restore-diagram-version.png) |
| [UC-16](02-software-requirements.md#uc-16-manage-collaboration-session)<br>Manage Collaboration Session | BRQ-05, 09<br>BR-12, 14, 19, 32 | F-03, F-10 | [03 · UC-16](03-analysis-model.md#uc-16-manage-collaboration-session)<br>[Sequence](../diagrams/analysis/sequence/UC-16-manage-collaboration-session.png) · [Communication](../diagrams/analysis/communication/UC-16-manage-collaboration-session.png) |

## Use case ownership

The table below is a suggested allocation across five members (M1–M5). Replace the member labels with real names once the team confirms them; every use case must keep its specification, sequence diagram and communication diagram together.

| Slot | Member | Use cases |
|---|---|---|
| M1 | Unassigned | UC-01, UC-02, UC-03 |
| M2 | Unassigned | UC-04, UC-05, UC-06 |
| M3 | Unassigned | UC-07, UC-08, UC-09 |
| M4 | Unassigned | UC-10, UC-11, UC-12 |
| M5 | Unassigned | UC-13, UC-14, UC-15, UC-16 |