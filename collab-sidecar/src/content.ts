import * as Y from 'yjs';

/**
 * Canonical content schema shared with the frontend editor and Spring Boot:
 *   { schemaVersion, diagramType, objects: DiagramObject[], viewport }
 * In the Y.Doc each diagram object is a Y.Map under the root "objects" map,
 * keyed by object id. Fields are set per-field (MOVE only touches x/y) so
 * concurrent edits to different fields converge (master v1.2 §9.1, BR-26/27).
 *
 * Object shape (JSON):
 *   { id, kind, shapeType, connectorKind?, x, y, width, height, rotation,
 *     text, style: { fill, stroke, fontSize }, properties?, sourceId?, targetId? }
 * `style` is stored flattened as `style.fill` / `style.stroke` / `style.fontSize`
 * keys inside the per-object Y.Map so style edits are field-level too.
 */

export const OBJECTS_ROOT = 'objects';
export const VIEWPORT_ROOT = 'viewport';

/** A plain diagram object as stored in the JSON content string. */
export type DiagramObjectJson = Record<string, unknown> & { id: string };

export interface DiagramContentJson {
  schemaVersion: number;
  diagramType: string;
  objects: DiagramObjectJson[];
  viewport: { x: number; y: number; zoom: number };
}

/** Flatten a JSON object into per-field entries (nested style/properties expanded one level). */
export function flattenObject(obj: DiagramObjectJson): Map<string, unknown> {
  const out = new Map<string, unknown>();
  for (const [key, value] of Object.entries(obj)) {
    if (key === 'style' && value && typeof value === 'object' && !Array.isArray(value)) {
      for (const [sk, sv] of Object.entries(value as Record<string, unknown>)) {
        out.set(`style.${sk}`, sv);
      }
    } else {
      out.set(key, value);
    }
  }
  return out;
}

/** Rebuild the JSON object from its flattened Y.Map entries. */
export function unflattenObject(id: string, fields: Map<string, unknown>): DiagramObjectJson {
  const obj: Record<string, unknown> = { id };
  const style: Record<string, unknown> = {};
  let hasStyle = false;
  for (const [key, value] of fields.entries()) {
    if (key === 'id') continue;
    if (key.startsWith('style.')) {
      style[key.slice('style.'.length)] = value;
      hasStyle = true;
    } else {
      obj[key] = value;
    }
  }
  if (hasStyle) obj['style'] = style;
  return obj as DiagramObjectJson;
}

/** Seed a Y.Doc from a JSON content string (cold load). Idempotent: only fills missing data. */
export function seedDoc(doc: Y.Doc, contentJson: string | null | undefined): void {
  const root = doc.getMap<Y.Map<unknown>>(OBJECTS_ROOT);
  if (root.size > 0) return;
  if (!contentJson) return;
  let parsed: Partial<DiagramContentJson>;
  try {
    parsed = JSON.parse(contentJson) as Partial<DiagramContentJson>;
  } catch {
    return;
  }
  const objects = Array.isArray(parsed.objects) ? parsed.objects : [];
  doc.transact(() => {
    for (const obj of objects) {
      if (!obj || typeof obj !== 'object' || typeof (obj as DiagramObjectJson).id !== 'string') continue;
      const id = (obj as DiagramObjectJson).id;
      const map = new Y.Map<unknown>();
      for (const [k, v] of flattenObject(obj as DiagramObjectJson)) map.set(k, v);
      root.set(id, map);
    }
    const vp = doc.getMap<unknown>(VIEWPORT_ROOT);
    const viewport = parsed.viewport ?? { x: 0, y: 0, zoom: 1 };
    vp.set('x', viewport.x ?? 0);
    vp.set('y', viewport.y ?? 0);
    vp.set('zoom', viewport.zoom ?? 1);
    doc.getMap<unknown>('meta').set('schemaVersion', parsed.schemaVersion ?? 1);
    doc.getMap<unknown>('meta').set('diagramType', parsed.diagramType ?? 'GENERAL');
  }, 'seed');
}

/** Serialize the Y.Doc back to the JSON content string (persist / temp snapshot). */
export function serializeDoc(doc: Y.Doc): string {
  const root = doc.getMap<Y.Map<unknown>>(OBJECTS_ROOT);
  const objects: DiagramObjectJson[] = [];
  root.forEach((map, id) => {
    const fields = new Map<string, unknown>();
    map.forEach((v, k) => fields.set(k, v));
    objects.push(unflattenObject(id, fields));
  });
  // Stable order by id for hash comparisons.
  objects.sort((a, b) => a.id.localeCompare(b.id));
  const vpMap = doc.getMap<unknown>(VIEWPORT_ROOT);
  const meta = doc.getMap<unknown>('meta');
  const content: DiagramContentJson = {
    schemaVersion: typeof meta.get('schemaVersion') === 'number' ? (meta.get('schemaVersion') as number) : 1,
    diagramType: typeof meta.get('diagramType') === 'string' ? (meta.get('diagramType') as string) : 'GENERAL',
    objects,
    viewport: {
      x: typeof vpMap.get('x') === 'number' ? (vpMap.get('x') as number) : 0,
      y: typeof vpMap.get('y') === 'number' ? (vpMap.get('y') as number) : 0,
      zoom: typeof vpMap.get('zoom') === 'number' ? (vpMap.get('zoom') as number) : 1,
    },
  };
  return JSON.stringify(content);
}

/** Apply a field-level patch to one object map (MOVE = {x,y} only). Creates the map if absent. */
export function applyFieldPatch(
  doc: Y.Doc,
  objectId: string,
  fields: Record<string, unknown>,
  origin: unknown,
): void {
  const root = doc.getMap<Y.Map<unknown>>(OBJECTS_ROOT);
  doc.transact(() => {
    let map = root.get(objectId);
    if (!map) {
      map = new Y.Map<unknown>();
      map.set('id', objectId);
      root.set(objectId, map);
    }
    for (const [k, v] of Object.entries(fields)) {
      if (k === 'id' || v === undefined) continue;
      if (v === null) map.delete(k);
      else map.set(k, v);
    }
  }, origin);
}

/** Delete one object from the doc. */
export function deleteObject(doc: Y.Doc, objectId: string, origin: unknown): void {
  const root = doc.getMap<Y.Map<unknown>>(OBJECTS_ROOT);
  doc.transact(() => root.delete(objectId), origin);
}
