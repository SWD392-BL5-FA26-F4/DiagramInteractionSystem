import * as Y from 'yjs'
import { HocuspocusProvider } from '@hocuspocus/provider'
import type { Awareness } from 'y-protocols/awareness'
import type { DiagramContent, DiagramObject } from './types'
import { parseContent } from './types'

/**
 * Yjs collaboration adapter (master v1.2 §9, BR-26..BR-37).
 *
 * Transport: binary WebSocket to the Node sidecar (Hocuspocus) carrying Yjs
 * sync + Awareness. The sidecar owns the Y.Doc, assigns `serverSeq` under a
 * per-diagram lock, and debounces persistence back to Spring Boot.
 *
 * Content model: each diagram object is a `Y.Map` under the root `objects`
 * map, keyed by object id. Ops are field-minimized:
 *   - CREATE sets the whole new object map;
 *   - MOVE sets only `{x, y}`;
 *   - text/style/size edits set only the changed fields (`style.fill` etc.
 *     are flattened keys inside the per-object map);
 *   - DELETE removes the map entry. Object ids are never reused in a session.
 *
 * Ordering: the sidecar reports the authoritative `serverSeq` per accepted
 * transaction via stateless frames (`SEQ`, `REPLAY`, `RESYNC_FULL_STATE`).
 * This adapter keeps an ordered buffer: remote updates are applied only in
 * seq order; a gap triggers REQUEST_REPLAY (or JOIN on reconnect), and a
 * resync replaces the doc from the snapshot. Local ops made offline are
 * queued by the provider and flushed only after the handshake (sync).
 *
 * Drag: while dragging, the local ghost position streams ephemerally via
 * Awareness (`drag` state, 30-60/s); the committed position is exactly one
 * sequenced MOVE transaction on drop. Remote ops touching the dragged object
 * rebase the drag origin (local delta preserved); a remote delete cancels it.
 *
 * Undo/redo: per-object inverse field-sets owned by the client-of-author
 * (BR-29), sent as new transactions with new seqs — never a whole-array
 * snapshot. Stacks are cleared on leave.
 */

export const OBJECTS_ROOT = 'objects'
export const VIEWPORT_ROOT = 'viewport'
const LOCAL_ORIGIN = 'local'

export interface PresenceUser {
  userId: string
  name: string | null
  role: string | null
  clientId: number
}

export interface RemoteCursorPos {
  userId: string
  name: string | null
  x: number
  y: number
  ts: number
}

export interface RemoteDragPos {
  userId: string
  name: string | null
  objectId: string
  x: number
  y: number
  ts: number
}

export interface CollabCallbacks {
  /** Full content projection changed (local or remote). */
  onContent: (content: DiagramContent) => void
  /** Authoritative serverSeq advanced (local SEQ acks + replay/resync). */
  onServerSeq: (serverSeq: number, lastFlushedSeq: number) => void
  /** Presence list changed (Awareness is the online-list truth, BR-34). */
  onPresence: (users: PresenceUser[]) => void
  /** Ephemeral cursor moved (content coords). */
  onCursor: (cursor: RemoteCursorPos) => void
  /** Ephemeral drag ghost moved (content coords of the dragged object). */
  onDragGhost: (drag: RemoteDragPos) => void
  /** Connection state for the toolbar indicator. */
  onStatus: (status: 'connecting' | 'connected' | 'disconnected') => void
  /** Remote delete hit the object we are dragging (drag cancelled, BR-27). */
  onDragCancelled: (objectId: string) => void
  /** Remote op touched the object we are dragging: rebase origin (BR-27). */
  onDragRebase: (objectId: string, x: number, y: number) => void
}

interface UndoEntry {
  /** Target object for field-level inverses (CREATE/DELETE use the object fields). */
  objectId: string | null
  /** Field -> previous value (null = field did not exist). */
  fields: Record<string, unknown | null>
  /** Field -> forward value re-applied on redo (null = delete field). */
  forwardFields: Record<string, unknown | null>
  /** Full previous object (DELETE undo recreates it). */
  priorObject: DiagramObject | null
  /** Full new object (CREATE undo deletes it; redo recreates it). */
  createdObject: DiagramObject | null
  deleted: boolean
}

interface BufferedTxn {
  seq: number
  update: Uint8Array
}

/** Flatten a DiagramObject into per-field entries (nested style expanded). */
export function flattenObject(obj: DiagramObject): Map<string, unknown> {
  const out = new Map<string, unknown>()
  for (const [k, v] of Object.entries(obj as unknown as Record<string, unknown>)) {
    if (k === 'style' && v && typeof v === 'object' && !Array.isArray(v)) {
      for (const [sk, sv] of Object.entries(v as Record<string, unknown>)) {
        out.set(`style.${sk}`, sv)
      }
    } else {
      out.set(k, v)
    }
  }
  return out;
}

/** Rebuild a DiagramObject from flattened Y.Map entries. */
export function unflattenObject(id: string, fields: Map<string, unknown>): DiagramObject {
  const obj: Record<string, unknown> = { id }
  const style: Record<string, unknown> = {}
  let hasStyle = false
  for (const [k, v] of fields.entries()) {
    if (k === 'id') continue
    if (k.startsWith('style.')) {
      style[k.slice('style.'.length)] = v
      hasStyle = true
    } else {
      obj[k] = v
    }
  }
  if (hasStyle) obj['style'] = style
  return obj as unknown as DiagramObject
}

/** Project the Y.Doc into the editor's DiagramContent (normalized). */
export function projectContent(doc: Y.Doc, fallbackType: string): DiagramContent {
  const root = doc.getMap<Y.Map<unknown>>(OBJECTS_ROOT)
  const objects: DiagramObject[] = []
  root.forEach((map, id) => {
    const fields = new Map<string, unknown>()
    map.forEach((v, k) => fields.set(k, v))
    objects.push(unflattenObject(id, fields))
  })
  objects.sort((a, b) => a.id.localeCompare(b.id))
  const vpMap = doc.getMap<unknown>(VIEWPORT_ROOT)
  const meta = doc.getMap<unknown>('meta')
  const json = JSON.stringify({
    schemaVersion: typeof meta.get('schemaVersion') === 'number' ? meta.get('schemaVersion') : 1,
    diagramType: typeof meta.get('diagramType') === 'string' ? meta.get('diagramType') : fallbackType,
    objects,
    viewport: {
      x: typeof vpMap.get('x') === 'number' ? vpMap.get('x') : 0,
      y: typeof vpMap.get('y') === 'number' ? vpMap.get('y') : 0,
      zoom: typeof vpMap.get('zoom') === 'number' ? vpMap.get('zoom') : 1,
    },
  })
  return parseContent(json, fallbackType)
}

export class YjsCollabAdapter {
  readonly doc = new Y.Doc()
  private provider: HocuspocusProvider | null = null
  private readonly callbacks: CollabCallbacks
  private readonly diagramId: string
  private readonly fallbackType: string
  private lastAppliedSeq = 0
  private lastFlushedSeq = 0
  private readonly orderedBuffer = new Map<number, BufferedTxn>()
  private readonly seenSeqs = new Set<number>()
  private synced = false
  private closed = false
  private lastCursorSentAt = 0
  private lastDragSentAt = 0
  /** Object the local user is currently dragging (for rebase/cancel, BR-27). */
  private draggingObjectId: string | null = null
  private readonly undoStack: UndoEntry[] = []
  private readonly redoStack: UndoEntry[] = []
  private suppressHistory = false

  constructor(diagramId: string, fallbackType: string, callbacks: CollabCallbacks) {
    this.diagramId = diagramId
    this.fallbackType = fallbackType
    this.callbacks = callbacks
    this.doc.on('update', this.handleDocUpdate)
    this.doc.on('destroy', () => {
      /* provider destroy handled in close() */
    })
  }

  // --------------------------------------------------------------------------
  // Connection lifecycle
  // --------------------------------------------------------------------------

  connect(url: string, token: string | null): void {
    this.callbacks.onStatus('connecting')
    this.provider = new HocuspocusProvider({
      url,
      name: this.diagramId,
      document: this.doc,
      token: token ?? undefined,
      onStatus: ({ status }) => {
        if (status === 'connected') this.callbacks.onStatus('connected')
        else if (status === 'disconnected') this.callbacks.onStatus('disconnected')
      },
      onSynced: () => {
        this.synced = true
        // JOIN handshake: tell the sidecar where we left off.
        this.sendStateless({ type: 'JOIN', lastSeq: this.lastAppliedSeq })
        this.emitContent()
      },
      onMessage: ({ event }) => {
        this.handleServerMessage(typeof event.data === 'string' ? event.data : '')
      },
      onAwarenessUpdate: () => this.handleAwareness(),
    })
    const awareness = this.provider.awareness as Awareness
    awareness.on('change', () => this.handleAwareness())
    void awareness
  }

  close(): void {
    this.closed = true
    this.undoStack.length = 0
    this.redoStack.length = 0
    this.draggingObjectId = null
    try {
      this.provider?.destroy()
    } catch {
      /* ignore */
    }
    this.provider = null
    this.doc.destroy()
  }

  isSynced(): boolean {
    return this.synced
  }

  getServerSeq(): number {
    return this.lastAppliedSeq
  }

  getLastFlushedSeq(): number {
    return this.lastFlushedSeq
  }

  // --------------------------------------------------------------------------
  // Local mutations (field-minimized)
  // --------------------------------------------------------------------------

  /** CREATE: set the whole new object map. */
  createObject(obj: DiagramObject): void {
    const root = this.objectsRoot()
    if (root.has(obj.id)) return // ids never reused; ignore duplicates
    this.doc.transact(() => {
      const map = new Y.Map<unknown>()
      for (const [k, v] of flattenObject(obj)) map.set(k, v)
      root.set(obj.id, map)
    }, LOCAL_ORIGIN)
    this.pushUndo({ objectId: obj.id, fields: {}, forwardFields: {}, priorObject: null, createdObject: clone(obj), deleted: false })
  }

  /** MOVE: set only x/y. */
  moveObject(objectId: string, x: number, y: number): void {
    const map = this.objectsRoot().get(objectId)
    if (!map) return
    const prevX = map.get('x')
    const prevY = map.get('y')
    if (prevX === x && prevY === y) return
    this.doc.transact(() => {
      map.set('x', x)
      map.set('y', y)
    }, LOCAL_ORIGIN)
    this.pushUndo({
      objectId,
      fields: { x: prevX ?? null, y: prevY ?? null },
      forwardFields: { x, y },
      priorObject: null,
      createdObject: null,
      deleted: false,
    })
  }

  /** PATCH: set only the changed fields (flattened keys, null deletes a field). */
  patchObject(objectId: string, fields: Record<string, unknown>): void {
    const map = this.objectsRoot().get(objectId)
    if (!map) return
    const prev: Record<string, unknown | null> = {}
    let changed = false
    for (const [k, v] of Object.entries(fields)) {
      if (k === 'id') continue
      const current = map.get(k)
      if (current !== v) {
        prev[k] = current === undefined ? null : current
        changed = true
      }
    }
    if (!changed) return
    this.doc.transact(() => {
      for (const [k, v] of Object.entries(fields)) {
        if (k === 'id') continue
        if (v === null || v === undefined) map.delete(k)
        else map.set(k, v)
      }
    }, LOCAL_ORIGIN)
    const forward: Record<string, unknown | null> = {}
    for (const [k, v] of Object.entries(fields)) {
      if (k === 'id') continue
      forward[k] = v === undefined ? null : v
    }
    this.pushUndo({ objectId, fields: prev, forwardFields: forward, priorObject: null, createdObject: null, deleted: false })
  }

  /** DELETE: remove the object (undoable via priorObject snapshot of this one object). */
  deleteObject(objectId: string): void {
    const root = this.objectsRoot()
    const map = root.get(objectId)
    if (!map) return
    const fields = new Map<string, unknown>()
    map.forEach((v, k) => fields.set(k, v))
    const prior = unflattenObject(objectId, fields)
    this.doc.transact(() => root.delete(objectId), LOCAL_ORIGIN)
    this.pushUndo({ objectId, fields: {}, forwardFields: {}, priorObject: prior, createdObject: null, deleted: true })
  }

  /** Replace viewport (local view state; synced so peers share framing). */
  setViewport(x: number, y: number, zoom: number): void {
    const vp = this.doc.getMap<unknown>(VIEWPORT_ROOT)
    this.doc.transact(() => {
      vp.set('x', x)
      vp.set('y', y)
      vp.set('zoom', zoom)
    }, LOCAL_ORIGIN)
  }

  /** Seed the doc from a cold-load content string (first paint before sync). */
  seedFromContentJson(contentJson: string): void {
    if (this.objectsRoot().size > 0) return
    const parsed = parseContent(contentJson, this.fallbackType)
    this.doc.transact(() => {
      const root = this.objectsRoot()
      for (const obj of parsed.objects) {
        const map = new Y.Map<unknown>()
        for (const [k, v] of flattenObject(obj)) map.set(k, v)
        root.set(obj.id, map)
      }
      const vp = this.doc.getMap<unknown>(VIEWPORT_ROOT)
      vp.set('x', parsed.viewport.x)
      vp.set('y', parsed.viewport.y)
      vp.set('zoom', parsed.viewport.zoom)
      const meta = this.doc.getMap<unknown>('meta')
      meta.set('schemaVersion', parsed.schemaVersion)
      meta.set('diagramType', parsed.diagramType)
    }, LOCAL_ORIGIN)
  }

  // --------------------------------------------------------------------------
  // Drag lifecycle (BR-27/35)
  // --------------------------------------------------------------------------

  beginDrag(objectId: string): void {
    this.draggingObjectId = objectId
  }

  /** Ephemeral ghost stream while dragging (Awareness, ~30-60/s, never sequenced). */
  streamDragGhost(objectId: string, x: number, y: number): void {
    const now = Date.now()
    if (now - this.lastDragSentAt < 16) return
    this.lastDragSentAt = now
    this.setLocalAwareness({ drag: { objectId, x, y, ts: now } })
  }

  endDrag(objectId: string, x: number, y: number): void {
    this.draggingObjectId = null
    this.setLocalAwareness({ drag: null, cursor: null })
    this.moveObject(objectId, x, y)
  }

  cancelDrag(): void {
    this.draggingObjectId = null
    this.setLocalAwareness({ drag: null })
  }

  // --------------------------------------------------------------------------
  // Ephemeral cursor (Awareness, coalesced; never persisted)
  // --------------------------------------------------------------------------

  streamCursor(x: number, y: number): void {
    const now = Date.now()
    if (now - this.lastCursorSentAt < 16) return
    this.lastCursorSentAt = now
    this.setLocalAwareness({ cursor: { x, y, ts: now } })
  }

  setPresence(userId: string, name: string | null, role: string | null): void {
    this.setLocalAwareness({ user: { userId, name, role } })
  }

  // --------------------------------------------------------------------------
  // Undo / redo: inverse field-set transactions (BR-29)
  // --------------------------------------------------------------------------

  undo(): boolean {
    const entry = this.undoStack.pop()
    if (!entry) return false
    this.suppressHistory = true
    try {
      this.applyInverse(entry, 'undo')
    } finally {
      this.suppressHistory = false
    }
    this.redoStack.push(entry)
    return true
  }

  redo(): boolean {
    const entry = this.redoStack.pop()
    if (!entry) return false
    this.suppressHistory = true
    try {
      this.applyInverse(entry, 'redo')
    } finally {
      this.suppressHistory = false
    }
    this.undoStack.push(entry)
    return true
  }

  canUndo(): boolean {
    return this.undoStack.length > 0
  }

  canRedo(): boolean {
    return this.redoStack.length > 0
  }

  clearHistory(): void {
    this.undoStack.length = 0
    this.redoStack.length = 0
  }

  // --------------------------------------------------------------------------
  // Restore (UC-25): ask the sidecar to reseed from a version snapshot.
  // The REST call creates the RESTORE version row; the sidecar then broadcasts
  // STATE_RESTORED so every client converges (BR-18 preserved server-side).
  // --------------------------------------------------------------------------

  requestRestore(contentJson: string): void {
    this.sendStateless({ type: 'RESTORE_STATE', content: contentJson })
  }

  // --------------------------------------------------------------------------
  // Internals
  // --------------------------------------------------------------------------

  private objectsRoot(): Y.Map<Y.Map<unknown>> {
    return this.doc.getMap<Y.Map<unknown>>(OBJECTS_ROOT)
  }

  private pushUndo(entry: UndoEntry): void {
    if (this.suppressHistory) return
    this.undoStack.push(entry)
    if (this.undoStack.length > 50) this.undoStack.shift()
    this.redoStack.length = 0
  }

  private applyInverse(entry: UndoEntry, direction: 'undo' | 'redo'): void {
    const root = this.objectsRoot()
    // CREATE undo = delete; DELETE undo = recreate prior; field undo = restore prev values.
    if (entry.createdObject) {
      if (direction === 'undo') {
        this.doc.transact(() => root.delete(entry.createdObject!.id), LOCAL_ORIGIN)
      } else {
        this.createObjectRaw(entry.createdObject)
      }
      return
    }
    if (entry.deleted && entry.priorObject) {
      if (direction === 'undo') {
        this.createObjectRaw(entry.priorObject)
      } else {
        this.doc.transact(() => root.delete(entry.priorObject!.id), LOCAL_ORIGIN)
      }
      return
    }
    const objectId = entry.objectId
    if (!objectId) return
    const map = root.get(objectId)
    if (!map) return
    const fields = direction === 'undo' ? entry.fields : entry.forwardFields
    this.doc.transact(() => {
      for (const [k, v] of Object.entries(fields)) {
        if (v === null) map.delete(k)
        else map.set(k, v)
      }
    }, LOCAL_ORIGIN)
  }

  private createObjectRaw(obj: DiagramObject): void {
    const root = this.objectsRoot()
    this.doc.transact(() => {
      const map = new Y.Map<unknown>()
      for (const [k, v] of flattenObject(obj)) map.set(k, v)
      root.set(obj.id, map)
    }, LOCAL_ORIGIN)
  }

  private handleDocUpdate = (update: Uint8Array, origin: unknown) => {
    void origin
    void update
    // Local updates already moved state; remote updates arrive via SEQ/replay
    // ordering below. Either way, re-project and notify React (throttled by
    // the caller via rAF in the page; here we emit directly on change).
    this.emitContent()
  }

  private emitContent(): void {
    if (this.closed) return
    this.callbacks.onContent(projectContent(this.doc, this.fallbackType))
  }

  private setLocalAwareness(patch: Record<string, unknown>): void {
    const awareness = this.provider?.awareness as Awareness | undefined
    if (!awareness) return
    const current = awareness.getLocalState() ?? {}
    awareness.setLocalState({ ...current, ...patch })
  }

  private sendStateless(payload: Record<string, unknown>): void {
    try {
      this.provider?.sendStateless(JSON.stringify(payload))
    } catch {
      /* offline: provider queues sync; stateless frames are best-effort */
    }
  }

  private handleServerMessage(raw: string): void {
    let msg: Record<string, unknown>
    try {
      msg = JSON.parse(raw) as Record<string, unknown>
    } catch {
      return
    }
    const type = typeof msg.type === 'string' ? msg.type : ''
    const serverSeq = typeof msg.serverSeq === 'number' ? msg.serverSeq : null

    if (type === 'SEQ' && serverSeq !== null) {
      this.lastAppliedSeq = Math.max(this.lastAppliedSeq, serverSeq)
      this.seenSeqs.add(serverSeq)
      this.callbacks.onServerSeq(this.lastAppliedSeq, this.lastFlushedSeq)
      this.drainOrderedBuffer()
      return
    }

    if (type === 'FLUSHED' && serverSeq !== null) {
      const flushed = typeof msg.lastFlushedSeq === 'number' ? msg.lastFlushedSeq : serverSeq
      this.lastFlushedSeq = Math.max(this.lastFlushedSeq, flushed)
      this.callbacks.onServerSeq(this.lastAppliedSeq, this.lastFlushedSeq)
      return
    }

    if (type === 'REPLAY') {
      const ops = Array.isArray(msg.ops) ? (msg.ops as Array<Record<string, unknown>>) : []
      for (const op of ops) {
        const seq = typeof op.serverSeq === 'number' ? op.serverSeq : null
        const updateB64 = typeof op.update === 'string' ? op.update : null
        if (seq === null || !updateB64) continue
        if (this.seenSeqs.has(seq)) continue
        this.orderedBuffer.set(seq, { seq, update: base64ToBytes(updateB64) })
      }
      this.drainOrderedBuffer(true)
      return
    }

    if (type === 'RESYNC_FULL_STATE' || type === 'STATE_RESTORED') {
      const content = typeof msg.content === 'string' ? msg.content : null
      if (content) {
        this.applyFullResync(content)
      }
      if (serverSeq !== null) {
        this.lastAppliedSeq = Math.max(this.lastAppliedSeq, serverSeq)
        this.callbacks.onServerSeq(this.lastAppliedSeq, this.lastFlushedSeq)
      }
      return
    }
  }

  /** Apply buffered remote updates strictly in seq order; gap -> REQUEST_REPLAY. */
  private drainOrderedBuffer(forceReplayRequest = false): void {
    let progressed = true
    while (progressed) {
      progressed = false
      const next = this.orderedBuffer.get(this.lastAppliedSeq + 1)
      if (next) {
        this.orderedBuffer.delete(next.seq)
        this.applyRemoteUpdate(next.update)
        this.lastAppliedSeq = next.seq
        this.seenSeqs.add(next.seq)
        this.callbacks.onServerSeq(this.lastAppliedSeq, this.lastFlushedSeq)
        progressed = true
      }
    }
    const hasGap = this.orderedBuffer.size > 0
    if (hasGap) {
      // Missing seq(s): ask the sidecar to replay from lastAppliedSeq.
      this.sendStateless({ type: 'REQUEST_REPLAY', lastSeq: this.lastAppliedSeq })
    } else if (forceReplayRequest && this.lastAppliedSeq > 0) {
      // Replay applied cleanly; nothing to request.
    }
  }

  private applyRemoteUpdate(update: Uint8Array): void {
    const before = this.snapshotObjectIds()
    const touched = new Set<string>()
    Y.applyUpdate(this.doc, update, 'remote')
    this.objectsRoot().forEach((map, id) => {
      touched.add(id)
      void map
    })
    // Drag interactions (BR-27): remote delete cancels, remote move rebases.
    if (this.draggingObjectId) {
      const dragged = this.draggingObjectId
      if (before.has(dragged) && !this.objectsRoot().has(dragged)) {
        this.callbacks.onDragCancelled(dragged)
        this.draggingObjectId = null
      } else if (this.objectsRoot().has(dragged)) {
        const map = this.objectsRoot().get(dragged)
        const x = map?.get('x')
        const y = map?.get('y')
        if (typeof x === 'number' && typeof y === 'number') {
          this.callbacks.onDragRebase(dragged, x, y)
        }
      }
    }
    void touched
  }

  private snapshotObjectIds(): Set<string> {
    const ids = new Set<string>()
    this.objectsRoot().forEach((_v, k) => ids.add(k))
    return ids
  }

  private applyFullResync(contentJson: string): void {
    const parsed = parseContent(contentJson, this.fallbackType)
    this.doc.transact(() => {
      const root = this.objectsRoot()
      for (const key of [...root.keys()]) root.delete(key)
      for (const obj of parsed.objects) {
        const map = new Y.Map<unknown>()
        for (const [k, v] of flattenObject(obj)) map.set(k, v)
        root.set(obj.id, map)
      }
      const vp = this.doc.getMap<unknown>(VIEWPORT_ROOT)
      vp.set('x', parsed.viewport.x)
      vp.set('y', parsed.viewport.y)
      vp.set('zoom', parsed.viewport.zoom)
    }, 'resync')
    this.emitContent()
  }

  private handleAwareness(): void {
    const awareness = this.provider?.awareness as Awareness | undefined
    if (!awareness) return
    const states = awareness.getStates()
    const myClientId = awareness.clientID
    const users: PresenceUser[] = []
    states.forEach((state, clientId) => {
      if (clientId === myClientId) return
      const s = (state ?? {}) as Record<string, unknown>
      const user = (s['user'] ?? {}) as Record<string, unknown>
      const userId = typeof user['userId'] === 'string' ? (user['userId'] as string) : null
      if (userId) {
        users.push({
          userId,
          name: typeof user['name'] === 'string' ? (user['name'] as string) : null,
          role: typeof user['role'] === 'string' ? (user['role'] as string) : null,
          clientId,
        })
      }
      const cursor = s['cursor'] as Record<string, unknown> | null | undefined
      if (cursor && typeof cursor['x'] === 'number' && typeof cursor['y'] === 'number' && userId) {
        this.callbacks.onCursor({
          userId,
          name: typeof user['name'] === 'string' ? (user['name'] as string) : null,
          x: cursor['x'] as number,
          y: cursor['y'] as number,
          ts: typeof cursor['ts'] === 'number' ? (cursor['ts'] as number) : Date.now(),
        })
      }
      const drag = s['drag'] as Record<string, unknown> | null | undefined
      if (drag && typeof drag['objectId'] === 'string' && typeof drag['x'] === 'number' && typeof drag['y'] === 'number' && userId) {
        this.callbacks.onDragGhost({
          userId,
          name: typeof user['name'] === 'string' ? (user['name'] as string) : null,
          objectId: drag['objectId'] as string,
          x: drag['x'] as number,
          y: drag['y'] as number,
          ts: typeof drag['ts'] === 'number' ? (drag['ts'] as number) : Date.now(),
        })
      }
    })
    this.callbacks.onPresence(users)
  }
}

function clone<T>(v: T): T {
  return JSON.parse(JSON.stringify(v)) as T
}

function base64ToBytes(b64: string): Uint8Array {
  const binary = atob(b64)
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i)
  return bytes
}
