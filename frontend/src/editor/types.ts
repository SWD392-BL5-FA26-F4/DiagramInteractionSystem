export interface DiagramObjStyle {
  fill: string
  stroke: string
  fontSize: number
}

export interface DiagramObject {
  id: string
  kind: string
  shapeType: string
  connectorKind?: string | null
  x: number
  y: number
  width: number
  height: number
  rotation: number
  text: string
  style: DiagramObjStyle
  properties?: Record<string, string>
  sourceId?: string | null
  targetId?: string | null
}

export interface DiagramContent {
  schemaVersion: number
  diagramType: string
  objects: DiagramObject[]
  viewport: { x: number; y: number; zoom: number }
}

export function newId(): string {
  const c = globalThis.crypto as Crypto | undefined
  if (c && typeof c.randomUUID === 'function') return c.randomUUID()
  // Fallback for non-secure contexts / older browsers.
  return 'obj-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 10)
}

export function createEmptyContent(diagramType: string): DiagramContent {
  return {
    schemaVersion: 1,
    diagramType,
    objects: [],
    viewport: { x: 0, y: 0, zoom: 1 },
  }
}

const DEFAULT_STYLE: DiagramObjStyle = { fill: '#ffffff', stroke: '#334155', fontSize: 14 }

function isRecord(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null && !Array.isArray(v)
}

function num(v: unknown, fallback: number): number {
  return typeof v === 'number' && Number.isFinite(v) ? v : fallback
}

function str(v: unknown, fallback: string): string {
  return typeof v === 'string' ? v : fallback
}

function normalizeObject(raw: unknown, index: number): DiagramObject | null {
  if (!isRecord(raw)) return null
  const styleRaw = isRecord(raw.style) ? raw.style : null
  const propsRaw = isRecord(raw.properties) ? raw.properties : null
  const properties: Record<string, string> | undefined = propsRaw
    ? Object.fromEntries(
        Object.entries(propsRaw).map(([k, v]) => [k, typeof v === 'string' ? v : String(v ?? '')]),
      )
    : undefined
  const obj: DiagramObject = {
    id: str(raw.id, `obj-${index}`),
    kind: str(raw.kind, 'SHAPE'),
    shapeType: str(raw.shapeType, 'RECTANGLE'),
    connectorKind: typeof raw.connectorKind === 'string' ? raw.connectorKind : null,
    x: num(raw.x, 0),
    y: num(raw.y, 0),
    width: num(raw.width, 160),
    height: num(raw.height, 80),
    rotation: num(raw.rotation, 0),
    text: str(raw.text, ''),
    style: {
      fill: str(styleRaw?.fill, DEFAULT_STYLE.fill),
      stroke: str(styleRaw?.stroke, DEFAULT_STYLE.stroke),
      fontSize: num(styleRaw?.fontSize, DEFAULT_STYLE.fontSize),
    },
    properties,
    sourceId: typeof raw.sourceId === 'string' ? raw.sourceId : null,
    targetId: typeof raw.targetId === 'string' ? raw.targetId : null,
  }
  return obj
}

/** Safe parser: never throws. Normalizes missing fields; on any error returns empty content. */
export function parseContent(json: string, fallbackType?: string): DiagramContent {
  const fallback = createEmptyContent(fallbackType ?? '')
  if (!json || !json.trim()) return fallback
  try {
    const parsed: unknown = JSON.parse(json)
    if (!isRecord(parsed)) return fallback
    const rawObjects = Array.isArray(parsed.objects) ? parsed.objects : []
    const objects: DiagramObject[] = []
    rawObjects.forEach((raw, i) => {
      const obj = normalizeObject(raw, i)
      if (obj) objects.push(obj)
    })
    const vp = isRecord(parsed.viewport) ? parsed.viewport : null
    return {
      schemaVersion: num(parsed.schemaVersion, 1),
      diagramType: str(parsed.diagramType, fallbackType ?? ''),
      objects,
      viewport: {
        x: num(vp?.x, 0),
        y: num(vp?.y, 0),
        zoom: num(vp?.zoom, 1) || 1,
      },
    }
  } catch {
    return fallback
  }
}

export function serializeContent(c: DiagramContent): string {
  return JSON.stringify(c)
}
