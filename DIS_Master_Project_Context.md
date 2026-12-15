# MASTER PROJECT CONTEXT

# DIAGRAM INTERACTION SYSTEM (DIS)

**Document Type:** System Context / Project Foundation\
**Version:** 1.1\
**Project Category:** Web-based Collaborative Diagram Editor\
**Core Concept:** Diagram-centric Real-time Collaboration Platform



---



# 1. PROJECT OVERVIEW

## 1.1. Project Vision

The project aims to develop a web-based Diagram Interaction & Collaboration System (DICS), a collaborative diagram editing platform inspired by tools such as draw\.io (diagrams.net).

The system allows users to create, edit, save, store, share, and collaborate on diagrams in real time.

The most important aspect of the system is not classroom management, project management, or user management. Its primary purpose is to provide an interactive environment where users can work together on the same diagram.

The central entity of the entire system is **Diagram**.

Users interact with diagrams through individual editing or real-time collaborative sessions.

The platform must support:

- Creating and editing diagrams.
- Saving and storing diagrams.
- Sharing diagrams with other users.
- Allowing multiple users to participate in the same diagram.
- Real-time synchronization of editing operations.
- Tracking collaboration participants.
- Managing diagram versions and editing history.
- Comparing and restoring previous diagram versions.
- Supporting multiple diagram types with an extensible architecture.

## 1.2. Product Direction

The system is a combination of:

1. A diagram editor similar to draw\.io.
2. An online diagram storage platform.
3. A diagram-sharing platform.
4. A real-time collaborative editing environment.
5. A diagram version-control system.

These capabilities must be integrated into one unified application.

The product should be simple and focused rather than becoming a large enterprise management platform.



---



# 2. SYSTEM SCOPE

## 2.1. Core Functional Modules

The system consists of five primary functional modules.

### Module 1: Diagram Editing

Responsible for creating and editing diagrams.

Main capabilities:

- Create a new diagram.
- Select diagram type.
- Add shapes and objects to the canvas.
- Move, resize, rotate, and delete objects.
- Edit text and object properties.
- Connect objects using connectors and relationships.
- Customize colors, borders, fonts, and styles.
- Zoom and navigate the canvas.
- Undo and redo operations.
- Import and export diagrams.

### Module 2: Diagram Storage

Responsible for storing and retrieving diagrams.

Main capabilities:

- Save diagrams.
- Automatically save modifications.
- Load existing diagrams.
- Update diagram content.
- View diagrams owned by the current user.
- Search diagrams.
- Delete diagrams.
- Preserve diagram data in an editable structured format.

The system must distinguish between the current diagram content and historical diagram snapshots.

### Module 3: Diagram Sharing & Access Control

Responsible for sharing diagrams with other users.

Main capabilities:

- Share diagrams with other users.
- Generate shareable links.
- Invite users to access diagrams.
- Assign access permissions.
- Revoke access.
- Allow authorized users to open shared diagrams.

The access-control model contains four roles arranged in an inheritance hierarchy:

**Owner → Editor → Viewer → User**

Each higher role inherits all Use Cases and permissions of the role immediately below it, then adds its own capabilities.

- **User (base role):** General authenticated system user. Can access the application, view and search diagrams they are authorized to discover, create a new diagram, and manage their own basic account/session.
- **Viewer:** Inherits all User Use Cases and can additionally open and view a diagram shared with them, view permitted participants, and follow real-time updates. Cannot modify diagram content.
- **Editor:** Inherits all Viewer and User Use Cases and can additionally modify diagram content, participate in real-time editing, and save changes. Cannot manage sharing permissions or ownership.
- **Owner:** Inherits all Editor, Viewer, and User Use Cases and can additionally manage the diagram, delete it, share it, invite users, grant/revoke access, manage permissions, and manage/restore versions and collaboration sessions.

The hierarchy describes cumulative capabilities. A role higher in the hierarchy can perform the Use Cases of every lower role.

Owner, Editor, and Viewer are diagram-level roles assigned to a User for a particular Diagram. User is the base system-level role held by every authenticated account. A user can therefore be Owner of one Diagram, Editor of another, and Viewer of a third.

When a User creates a Diagram, that user becomes its Owner.

### Module 4: Real-time Collaboration

Responsible for allowing multiple users to interact with the same diagram simultaneously.

Main capabilities:

- Join a diagram.
- Leave a diagram.
- Create or join a collaboration session.
- Display currently connected participants.
- Display participant cursors.
- Synchronize editing operations.
- Update diagram content across connected clients.
- Track participant connection status.
- Manage participant permissions.
- Recover and synchronize state after reconnection.

The system must support both:

**Individual Editing Mode**

- One user works on a diagram independently.
- Changes are saved to persistent storage.

**Collaborative Editing Mode**

- Multiple users work on the same diagram.
- Changes are synchronized in real time.
- Each participant sees updates made by other participants.
- Conflicting modifications must be handled safely.

### Module 5: Version Management

Responsible for managing diagram editing history.

Main capabilities:

- Automatically save current diagram content.
- Create version snapshots.
- View version history.
- View version details.
- Identify who created a version.
- Record version creation timestamps.
- Compare two versions.
- Restore a previous version.
- Preserve historical versions after restoration.

Version restoration must not overwrite or delete historical records.

Restoring an old version must create a new version based on the selected historical snapshot.



---



# 3. DIAGRAM TYPES AND EXTENSIBILITY

The system must support multiple diagram types.

Initial supported types include:

- UML Use Case Diagram.
- UML Class Diagram.
- UML Activity Diagram.
- UML Sequence Diagram.
- Entity Relationship Diagram (ERD).
- Flowchart.
- Mind Map.
- Network Diagram.

The system must not be hardcoded to support only these diagram types.

It should implement an extensible architecture using a Diagram Type Registry or equivalent plugin-based design.

Each diagram type may define:

- Type identifier.
- Type name.
- Supported shapes.
- Supported connectors.
- Shape properties.
- Connection rules.
- Validation rules.
- Import/export behavior.
- Rendering configuration.

New diagram types should be added without redesigning the entire diagram editor.



---



# 4. ACTORS AND ROLE INHERITANCE MODEL

The system has four related actors/roles:

- User
- Viewer
- Editor
- Owner

The role hierarchy is:

**Owner —|> Editor —|> Viewer —|> User**

This is an actor generalization hierarchy for Use Case modeling. Owner is the most privileged specialized actor; User is the general/base actor.

## 4.1. User (Base Role)

User represents any authenticated person using the application.

Base Use Cases:

- Access the application.
- View the user's accessible diagram list/workspace.
- Search diagrams the user is authorized to discover.
- Create a new diagram.
- Open diagrams for which the user has access.
- Manage basic account/session actions.

When a User creates a Diagram, the creator becomes that Diagram's Owner.

## 4.2. Viewer

Viewer is a User who has been granted read-only access to a particular Diagram.

Viewer inherits all User Use Cases and adds:

- Open a shared diagram.
- View diagram content.
- View other participants when presence visibility is permitted.
- Follow real-time diagram updates.

Restrictions:

- Cannot modify diagram content.
- Cannot create, update, or delete diagram versions.
- Cannot change sharing settings or access permissions.

## 4.3. Editor

Editor is a Viewer who has been granted editing access to a particular Diagram.

Editor inherits all Viewer and User Use Cases and adds:

- Edit diagram content.
- Add, modify, move, resize, and delete diagram objects.
- Participate in real-time collaborative editing.
- Save diagram changes.
- Use undo and redo for editing operations.
- Create a version snapshot if the configured policy allows Editors to do so.

Restrictions:

- Cannot transfer ownership.
- Cannot grant, revoke, or change another user's access.
- Cannot delete the Diagram.
- Cannot restore a historical version unless the Owner explicitly enables that capability.

## 4.4. Owner

Owner is the User who owns a particular Diagram.

Owner inherits all Editor, Viewer, and User Use Cases and adds:

- Delete the Diagram.
- Share the Diagram.
- Invite other users.
- Grant, change, and revoke diagram access.
- Manage the Diagram's access permissions.
- View and manage version history.
- Restore a previous version.
- Manage collaboration sessions and participant access.
- Manage diagram-level settings.

Each Diagram must have exactly one Owner.

## 4.5. Role Assignment and Scope

- User is the base system-level role for every authenticated account.
- Viewer, Editor, and Owner are contextual roles assigned per Diagram.
- A user may hold different diagram-level roles on different Diagrams.
- For a given Diagram, a user has one effective highest role: Owner, Editor, Viewer, or base User access.
- The effective permissions are cumulative through inheritance; permissions must not be duplicated as unrelated role definitions.
- The Owner is represented by `Diagram.ownerId`. Other diagram-level grants are represented by `DiagramAccess`.
- A user without a DiagramAccess record may still access a Diagram if it is public or otherwise explicitly discoverable under the system's access policy; private access must always be validated.

Do not introduce Teacher, Student, Classroom Manager, or other business-specific actors.



---



# 5. CORE DOMAIN MODEL

The entire system must be designed around Diagram as the central business entity.

The recommended initial domain model contains six core entities.

## 5.1. User

Represents an application user.

Main attributes:

- userId
- fullName
- email
- passwordHash
- createdAt

Responsibilities:

- Identify users.
- Provide the base User role and common Use Cases.
- Own diagrams.
- Participate in collaboration sessions.
- Receive diagram access permissions.
- Create diagram versions.

## 5.2. Diagram

The central entity of the system.

Main attributes:

- diagramId
- ownerId
- name
- description
- diagramType
- content
- currentVersionId
- createdAt
- updatedAt

Responsibilities:

- Represent a diagram.
- Store current diagram content.
- Identify the diagram owner.
- Connect diagram versions.
- Connect collaboration sessions.
- Connect access permissions.

Diagram content should use a structured, editable data format such as JSON.

## 5.3. DiagramVersion

Represents a historical snapshot of a diagram.

Main attributes:

- versionId
- diagramId
- versionNumber
- snapshot
- createdBy
- description
- createdAt

Responsibilities:

- Preserve diagram snapshots.
- Record version creation information.
- Support version history.
- Support version comparison.
- Support restoration.

Each version belongs to exactly one Diagram.

## 5.4. DiagramSession

Represents a collaborative working session associated with a Diagram.

Main attributes:

- sessionId
- diagramId
- status
- startedAt
- endedAt

Responsibilities:

- Represent a collaboration session.
- Track session lifecycle.
- Associate participants with a particular diagram session.

A Diagram can have multiple historical sessions.

The system should prevent multiple conflicting active editing sessions from corrupting the same diagram. Multiple sessions may be supported when the synchronization architecture can maintain a consistent shared state.

## 5.5. SessionParticipant

Represents the participation of a User in a DiagramSession.

Main attributes:

- participantId
- sessionId
- userId
- role
- joinedAt
- leftAt
- connectionStatus

Responsibilities:

- Record who joined a session.
- Record when a user joined.
- Record when a user left.
- Record the user's session permission.
- Track participation history.

A User may participate in multiple sessions.

A Session may contain multiple participants.

Participation history should be preserved after a user leaves.

## 5.6. DiagramAccess

Represents the access permission granted to a User for a Diagram.

Main attributes:

- accessId
- diagramId
- userId
- permission
- grantedAt

Responsibilities:

- Associate users with diagrams.
- Store permission levels.
- Support sharing.
- Support permission changes.
- Support access revocation.

The Owner is the diagram owner and should not need a redundant DiagramAccess record unless the implementation has a specific reason.



---



# 6. CORE ENTITY RELATIONSHIPS

The initial cardinalities are:

1. User (1) — owns — (0..\*) Diagram.
2. Diagram (1) — has — (0..\*) DiagramVersion.
3. Diagram (1) — has — (0..\*) DiagramSession.
4. DiagramSession (1) — contains — (0..\*) SessionParticipant.
5. User (1) — participates in — (0..\*) SessionParticipant.
6. Diagram (1) — grants — (0..\*) DiagramAccess.
7. User (1) — receives — (0..\*) DiagramAccess.
8. User (1) — creates — (0..\*) DiagramVersion.

Important domain rules:

- Each Diagram has exactly one Owner.
- Each DiagramVersion belongs to exactly one Diagram.
- Each DiagramSession belongs to exactly one Diagram.
- Each SessionParticipant belongs to exactly one User and one DiagramSession.
- Each DiagramAccess belongs to exactly one User and one Diagram.
- A user must have valid access before joining a private collaboration session.

Avoid introducing unnecessary entities without a clear business requirement.



---



# 7. IMPORTANT DOMAIN DISTINCTIONS

The following concepts must never be confused or merged.

## 7.1. Diagram

Represents the actual diagram and its current editable content.

## 7.2. DiagramVersion

Represents a saved historical snapshot of Diagram content.

A version is not a collaboration session.

## 7.3. DiagramSession

Represents a period of collaborative work on a Diagram.

A session is not a diagram version.

## 7.4. SessionParticipant

Represents a User participating in a particular session.

It records participation history, not diagram ownership.

## 7.5. DiagramAccess

Represents a user's authorization to access a Diagram.

It is different from actual session participation.

A user can have permission to edit a diagram without currently participating in a session.

A user can leave a session while retaining access permission.



---



# 8. VERSION MANAGEMENT RULES

Version Management is one of the most important aspects of this project.

The system must distinguish between:

1. Current Diagram State.
2. Auto Save.
3. Version Snapshot.
4. Version Restoration.

## 8.1. Current Diagram State

The current content is the latest persisted state of the Diagram.

## 8.2. Auto Save

The system automatically persists modifications without requiring the user to manually save after every operation.

Auto Save does not necessarily create a new historical version after every editing operation.

## 8.3. Version Snapshot

A snapshot represents a consistent state of the Diagram at a particular checkpoint.

A new version can be created:

- Manually by a user with permission.
- Automatically after a configured interval.
- When a significant editing milestone is reached.
- When a restoration operation occurs.

The exact snapshot policy should be configurable.

## 8.4. Version Restoration

When restoring Version N:

1. Retrieve the selected version snapshot.
2. Verify the user's restoration permission.
3. Create a new version based on the selected snapshot.
4. Update the current Diagram content.
5. Preserve all previous versions.
6. Synchronize the restored state with active collaboration participants.

For example:

Version 1 → Version 2 → Version 3 → Version 4

If Version 2 is restored, the history becomes:

Version 1 → Version 2 → Version 3 → Version 4 → Version 5

Version 5 contains the restored content of Version 2.

Version 3 and Version 4 must remain accessible.



---



# 9. REAL-TIME COLLABORATION RULES

Real-time collaboration is a core feature, not an optional extension.

The system must support:

- Multiple participants editing one Diagram.
- Real-time operation synchronization.
- Participant presence.
- Cursor visualization.
- Permission validation.
- Connection and disconnection tracking.
- Reconnection and state recovery.
- Conflict resolution.

Every editing operation must be validated against the participant's permission.

The system must prevent Viewers from modifying diagram content.

The system must avoid lost updates when two or more users modify the same data concurrently.

The collaboration architecture may use:

- WebSocket or Socket.IO for communication.
- Yjs or another CRDT-based mechanism for concurrent state synchronization.
- Persistent snapshots for storage and recovery.

The final implementation should choose a synchronization strategy based on the actual diagram data model.



---



# 10. BUSINESS RULES

BR-01: Every Diagram must have exactly one Owner.

BR-02: A User may own multiple Diagrams.

BR-03: A Diagram may be shared with multiple Users.

BR-04: Only authorized users can access private Diagrams.

BR-05: The role hierarchy is Owner → Editor → Viewer → User.

BR-06: Each higher role inherits all Use Cases and permissions of the role immediately below it.

BR-07: User is the base system-level role; Viewer, Editor, and Owner are contextual roles assigned per Diagram.

BR-08: Only Owners and Editors can modify Diagram content.

BR-09: Viewers have read-only permissions.

BR-10: A Diagram can have multiple historical versions.

BR-11: Historical versions must not be overwritten during restoration.

BR-12: Every collaboration session belongs to one Diagram.

BR-13: Every SessionParticipant belongs to one User and one DiagramSession.

BR-14: Participant join and leave timestamps should be recorded.

BR-15: Leaving a collaboration session must not automatically revoke diagram access.

BR-16: Changes made by participants must be synchronized to authorized connected users.

BR-17: Auto Save and Version Snapshot are separate mechanisms.

BR-18: A restoration operation creates a new historical version.

BR-19: Access permissions must be checked on the server, not only in the frontend.



---



# 11. NON-FUNCTIONAL REQUIREMENTS

NFR-01: The diagram editor should provide responsive interaction.

NFR-02: Real-time updates should have a target latency below 500ms under normal stable network conditions.

NFR-03: The system must support multiple concurrent editing participants.

NFR-04: Diagram data must be protected against unauthorized access.

NFR-05: The system must preserve historical diagram versions.

NFR-06: The system must recover from temporary network interruptions.

NFR-07: The diagram editor must support modern web browsers.

NFR-08: The architecture must allow new diagram types to be introduced.

NFR-09: Diagram storage must support structured, editable content.

NFR-10: The system must preserve consistency during concurrent modifications.

These are initial engineering targets and should be validated through performance and reliability testing.



---



# 12. TECHNICAL ARCHITECTURE

The recommended initial architecture is a Modular Monolith with real-time communication support.

## Frontend

Recommended:

- React
- TypeScript
- React Flow or Konva.js

Responsibilities:

- Diagram editor interface.
- Canvas rendering.
- Shape and connector manipulation.
- Version history interface.
- Collaboration participant interface.
- Real-time cursor visualization.

## Backend

Recommended:

- SpringBoot
- REST API
- WebSocket / Socket.IO

Core backend modules:

- Diagram Module.
- Diagram Storage Module.
- Diagram Sharing and Access Module.
- Collaboration Module.
- Version Management Module.

## Real-time Synchronization

Recommended:

- Socket.IO for transport.
- Yjs for collaborative state synchronization, if appropriate.

## Database

Recommended:

- MySQL.

Primary database entities:

- User.
- Diagram.
- DiagramVersion.
- DiagramSession.
- SessionParticipant.
- DiagramAccess.

## File and Snapshot Storage

Use database storage or object storage depending on snapshot size and performance requirements.

The architecture should remain simple enough to develop, test, and maintain as one application initially.

Microservices are not required for the first version.



---



# 13. UML DESIGN REQUIREMENTS

All UML models must be consistent with this project context.

The recommended diagrams are:

## 13.1. Context Modeling

Show:

- User.
- Diagram Interaction & Collaboration System.
- Diagram Editing.
- Diagram Storage.
- Diagram Sharing.
- Real-time Collaboration.
- Version Management.

## 13.2. Use Case Diagram

Model four actors using actor generalization:

**Owner —|> Editor —|> Viewer —|> User**

The hollow-triangle generalization arrow points from each specialized actor toward its parent/general actor.

Use Case inheritance must be cumulative:

- User: common application access, view/search accessible diagrams, create a diagram, and basic account/session actions.
- Viewer: inherits User Use Cases; adds read-only diagram viewing and following real-time updates.
- Editor: inherits Viewer Use Cases; adds diagram editing, collaborative editing, and saving changes.
- Owner: inherits Editor Use Cases; adds sharing, access/permission administration, diagram deletion, version management/restoration, and collaboration-session administration.

Do not duplicate inherited Use Cases under every actor. Associate each Use Case with the lowest role that is authorized to perform it; specialized actors inherit access through generalization.

Show the following functional groups:

- Diagram Editing.
- Diagram Sharing.
- Real-time Collaboration.
- Version Management.
- Diagram Storage.
- Basic User/Application Access.

Use Case authorization must remain consistent with the role hierarchy and server-side permission checks.

## 13.3. Entity Class Diagram

Use the six core entities:

- User.
- Diagram.
- DiagramVersion.
- DiagramSession.
- SessionParticipant.
- DiagramAccess.

Show relationships and cardinalities clearly.

Do not place foreign keys inside entity boxes if creating a conceptual Entity Class Diagram.

## 13.4. Design Class Diagram

May include additional implementation classes when needed:

- DiagramEditor.
- Canvas.
- DiagramObject.
- Shape.
- Connector.
- DiagramTypeRegistry.
- CollaborationService.
- VersionService.
- AccessService.
- SynchronizationService.

Keep domain entities separate from application services and UI components.

## 13.5. Sequence Diagrams

Prioritize:

1. Create and Edit Diagram.
2. Share Diagram.
3. Join Diagram.
4. Real-time Collaborative Editing.
5. Leave Collaboration Session.
6. Auto Save.
7. Create Version.
8. View Version History.
9. Restore Version.

## 13.6. Activity Diagrams

Prioritize:

- Diagram Creation.
- Joining a Collaboration Session.
- Collaborative Editing.
- Version Restoration.

## 13.7. ERD

Use the six core entities as the initial database foundation.

Represent foreign keys and constraints in the database model, even if they are omitted from the conceptual Entity Class Diagram.



---



# 14. STRICT PROJECT CONSTRAINTS

These constraints are mandatory for all future analysis and development.

1. The system is a Diagram Interaction & Collaboration System, not a Classroom Management System.
2. Diagram is the central entity and primary business object.
3. The system focuses on creating, editing, sharing, storing, and collaborating on diagrams.
4. Real-time collaboration is a core requirement.
5. Version management is a core requirement.
6. User participation in collaboration sessions must be explicitly modeled.
7. The role hierarchy is Owner → Editor → Viewer → User, with cumulative Use Case inheritance.
8. User is the base system-level role; Owner, Editor, and Viewer are diagram-level roles.
9. A user may have different diagram-level roles on different Diagrams.
10. The system must support both individual editing and collaborative editing.
11. The architecture must support multiple extensible diagram types.
12. Avoid unnecessary business modules and entities.
13. Do not introduce classroom, course, assignment, submission, grading, attendance, or notification-management modules.
14. Do not introduce Teacher or Student actors.
15. Do not introduce enterprise management features unless explicitly requested.
16. Do not merge Diagram, DiagramVersion, DiagramSession, and SessionParticipant into one entity.
17. Do not treat Auto Save as equivalent to creating a historical version.
18. Restoring a version must preserve historical records.
19. All UML diagrams, database models, and implementation designs must remain consistent with the six core domain entities.
20. If an additional entity or module is proposed, explain why it is necessary before adding it to the core model.



---



# 15. INSTRUCTIONS FOR AI ASSISTANTS

When assisting with this project:

- Always use this document as the primary system context.
- Understand the system as a diagram-centric collaborative application.
- Keep all designs within the defined scope.
- Prefer simple, maintainable, modular designs.
- Maintain consistency across SRS, Use Case Diagrams, Class Diagrams, ERD, Sequence Diagrams, and implementation architecture.
- Do not invent new requirements without identifying them as proposals.
- Distinguish confirmed requirements from optional recommendations.
- Use standard UML notation and correct relationship semantics.
- Explain entity relationships and cardinalities accurately.
- Use English naming conventions for technical entities, classes, attributes, methods, and identifiers.
- Use Vietnamese for explanations unless another language is requested.
- When generating diagrams, prioritize readability, correct relationships, and consistent naming over unnecessary complexity.
- When modifying an existing model, preserve previously established design decisions unless a change is explicitly requested.

## Final Product Definition

DICS is a web-based, diagram-centric interaction platform that enables users to create, edit, store, share, and collaboratively modify diagrams in real time.

Its core domain revolves around Diagram, with User ownership and access permissions, DiagramVersion for historical state management, DiagramSession for collaborative working sessions, and SessionParticipant for tracking user participation.

The ultimate goal is to provide a lightweight, extensible, and reliable collaborative diagram editor inspired by draw\.io, with particular emphasis on real-time interaction, sharing, and version management.

**Core principle: The system manages diagrams and interactions around diagrams, not classrooms, projects, or organizational workflows.**
