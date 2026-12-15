import type { DiagramTypeDef } from '../api/client'

export const SHAPE_META: Record<string, { label: string; width: number; height: number }> = {
  RECTANGLE: { label: 'Rectangle', width: 160, height: 80 },
  ROUNDED_RECTANGLE: { label: 'Rounded rectangle', width: 160, height: 80 },
  ELLIPSE: { label: 'Ellipse', width: 160, height: 90 },
  DIAMOND: { label: 'Diamond', width: 160, height: 100 },
  TEXT: { label: 'Text', width: 160, height: 50 },
  DOCUMENT: { label: 'Document', width: 140, height: 100 },
  DATABASE: { label: 'Database', width: 140, height: 100 },
  ACTOR: { label: 'Actor', width: 80, height: 110 },
}

export function shapeLabel(code: string): string {
  const meta = SHAPE_META[code]
  if (meta) return meta.label
  return code
    .toLowerCase()
    .split('_')
    .map((w) => (w ? w[0].toUpperCase() + w.slice(1) : w))
    .join(' ')
}

/**
 * Offline fallback mirroring the backend registry (8 types).
 * Same typeIds/shapes as the server so the editor works before
 * `GET /api/diagram-types` resolves (and if it fails).
 * Connector kinds are plain strings: DIRECTED, UNDIRECTED, ASSOCIATION, INHERITANCE, DEPENDENCY.
 */
export const FALLBACK_TYPES: DiagramTypeDef[] = [
  {
    typeId: 'USE_CASE_DIAGRAM',
    name: 'Use Case Diagram',
    description: 'UML use case diagram (actors, use cases, system boundary).',
    supportedShapes: ['ACTOR', 'ELLIPSE', 'RECTANGLE'],
    supportedConnectors: ['ASSOCIATION', 'DIRECTED'],
    defaultShapeType: 'ELLIPSE',
    defaultConnectorKind: 'ASSOCIATION',
    allowSelfLoop: false,
  },
  {
    typeId: 'CLASS_DIAGRAM',
    name: 'Class Diagram',
    description: 'UML class diagram (classes, attributes, operations, relationships).',
    supportedShapes: ['RECTANGLE', 'TEXT'],
    supportedConnectors: ['ASSOCIATION', 'DIRECTED', 'INHERITANCE', 'DEPENDENCY'],
    defaultShapeType: 'RECTANGLE',
    defaultConnectorKind: 'ASSOCIATION',
    allowSelfLoop: false,
  },
  {
    typeId: 'ACTIVITY_DIAGRAM',
    name: 'Activity Diagram',
    description: 'UML activity diagram (actions, decisions, start/end nodes).',
    supportedShapes: ['ROUNDED_RECTANGLE', 'DIAMOND', 'ELLIPSE'],
    supportedConnectors: ['DIRECTED'],
    defaultShapeType: 'ROUNDED_RECTANGLE',
    defaultConnectorKind: 'DIRECTED',
    allowSelfLoop: true,
  },
  {
    typeId: 'SEQUENCE_DIAGRAM',
    name: 'Sequence Diagram',
    description: 'UML sequence diagram (lifelines and messages).',
    supportedShapes: ['RECTANGLE', 'TEXT'],
    supportedConnectors: ['DIRECTED', 'UNDIRECTED'],
    defaultShapeType: 'RECTANGLE',
    defaultConnectorKind: 'DIRECTED',
    allowSelfLoop: true,
  },
  {
    typeId: 'ERD_DIAGRAM',
    name: 'ER Diagram',
    description: 'Entity-relationship diagram (entities and relationships).',
    supportedShapes: ['RECTANGLE', 'DIAMOND', 'ELLIPSE'],
    supportedConnectors: ['ASSOCIATION', 'DIRECTED'],
    defaultShapeType: 'RECTANGLE',
    defaultConnectorKind: 'ASSOCIATION',
    allowSelfLoop: false,
  },
  {
    typeId: 'FLOWCHART',
    name: 'Flowchart',
    description: 'Flowchart (process, decision, input/output, terminal).',
    supportedShapes: ['RECTANGLE', 'DIAMOND', 'DOCUMENT', 'ELLIPSE'],
    supportedConnectors: ['DIRECTED'],
    defaultShapeType: 'RECTANGLE',
    defaultConnectorKind: 'DIRECTED',
    allowSelfLoop: true,
  },
  {
    typeId: 'MIND_MAP',
    name: 'Mind Map',
    description: 'Mind map (central topic with radiating branches).',
    supportedShapes: ['ELLIPSE', 'ROUNDED_RECTANGLE', 'TEXT'],
    supportedConnectors: ['UNDIRECTED'],
    defaultShapeType: 'ELLIPSE',
    defaultConnectorKind: 'UNDIRECTED',
    allowSelfLoop: false,
  },
  {
    typeId: 'NETWORK_DIAGRAM',
    name: 'Network Diagram',
    description: 'Network diagram (nodes and connections).',
    supportedShapes: ['RECTANGLE', 'ELLIPSE', 'DATABASE', 'TEXT'],
    supportedConnectors: ['UNDIRECTED', 'DIRECTED'],
    defaultShapeType: 'RECTANGLE',
    defaultConnectorKind: 'UNDIRECTED',
    allowSelfLoop: true,
  },
]
