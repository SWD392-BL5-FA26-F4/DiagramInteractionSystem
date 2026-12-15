import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  apiErrorMessage,
  changeAccess,
  compareVersions,
  createShareLink,
  createSnapshot,
  deleteShareLink,
  exportDiagram,
  fetchDiagramTypes,
  getDiagram,
  getToken,
  getVersion,
  grantAccess,
  joinSession,
  leaveSession,
  listAccess,
  listVersions,
  restoreVersion,
  revokeAccess,
  saveDiagramContent,
  updateDiagram,
  updateDiagramSettings,
} from '../api/client'
import type {
  AccessEntry,
  CompareResult,
  DiagramDetail,
  DiagramTypeDef,
  Participant,
  ShareLink,
  VersionSummary,
} from '../api/client'
import { FALLBACK_TYPES, SHAPE_META, shapeLabel } from '../editor/registry'
import { newId, parseContent, serializeContent } from '../editor/types'
import type { DiagramContent, DiagramObject } from '../editor/types'
import { StompClient } from '../editor/stompClient'
import DiagramCanvas from '../editor/DiagramCanvas'
import type { RemoteCursor as CanvasCursor } from '../editor/DiagramCanvas'
import { useAuthStore } from '../store/authStore'

type Tab = 'inspector' | 'share' | 'versions' | 'people'

interface RemoteCursorState extends CanvasCursor {
  ts: number
  clientId?: string
}

interface OpPayload {
  opId: string
  clientId: string
  type: 'UPSERT_OBJECT' | 'DELETE_OBJECT' | 'MOVE_OBJECT'
  objectId: string
  object?: DiagramObject
  x?: number
  y?: number
}

function cloneObjects(objs: DiagramObject[]): DiagramObject[] {
  return JSON.parse(JSON.stringify(objs)) as DiagramObject[]
}

function isRecord(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null && !Array.isArray(v)
}

function normalizeRemoteObject(raw: unknown): DiagramObject | null {
  if (!isRecord(raw) || typeof raw.id !== 'string') return null
  const style = isRecord(raw.style) ? raw.style : {}
  return {
    id: raw.id,
    kind: typeof raw.kind === 'string' ? raw.kind : 'SHAPE',
    shapeType: typeof raw.shapeType === 'string' ? raw.shapeType : 'RECTANGLE',
    connectorKind: typeof raw.connectorKind === 'string' ? raw.connectorKind : null,
    x: typeof raw.x === 'number' ? raw.x : 0,
    y: typeof raw.y === 'number' ? raw.y : 0,
    width: typeof raw.width === 'number' ? raw.width : 160,
    height: typeof raw.height === 'number' ? raw.height : 80,
    rotation: typeof raw.rotation === 'number' ? raw.rotation : 0,
    text: typeof raw.text === 'string' ? raw.text : '',
    style: {
      fill: typeof style.fill === 'string' ? style.fill : '#ffffff',
      stroke: typeof style.stroke === 'string' ? style.stroke : '#334155',
      fontSize: typeof style.fontSize === 'number' ? style.fontSize : 14,
    },
    properties: isRecord(raw.properties)
      ? (Object.fromEntries(
          Object.entries(raw.properties).map(([k, v]) => [k, typeof v === 'string' ? v : String(v ?? '')]),
        ) as Record<string, string>)
      : undefined,
    sourceId: typeof raw.sourceId === 'string' ? raw.sourceId : null,
    targetId: typeof raw.targetId === 'string' ? raw.targetId : null,
  }
}

function downloadBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export default function DiagramEditorPage() {
  const { diagramId } = useParams<{ diagramId: string }>()
  const currentUser = useAuthStore((s) => s.user)
  const meId = currentUser?.userId ?? null

  const [detail, setDetail] = useState<DiagramDetail | null>(null)
  const [content, setContent] = useState<DiagramContent>(() => parseContent('', ''))
  const [loading, setLoading] = useState(true)
  const [errorBanner, setErrorBanner] = useState<string | null>(null)
  const [saveStatus, setSaveStatus] = useState<string>('')
  const [nameInput, setNameInput] = useState('')
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const [connectMode, setConnectMode] = useState(false)
  const [connectHint, setConnectHint] = useState<string | null>(null)
  const [tab, setTab] = useState<Tab>('inspector')
  const [participants, setParticipants] = useState<Participant[]>([])
  const [remoteCursors, setRemoteCursors] = useState<RemoteCursorState[]>([])
  const [types, setTypes] = useState<DiagramTypeDef[]>(FALLBACK_TYPES)
  const [historyCounts, setHistoryCounts] = useState<{ undo: number; redo: number }>({ undo: 0, redo: 0 })
  const [accessList, setAccessList] = useState<AccessEntry[]>([])
  const [grantEmail, setGrantEmail] = useState('')
  const [grantPermission, setGrantPermission] = useState('VIEWER')
  const [sharePermission, setSharePermission] = useState('VIEWER')
  const [shareLink, setShareLink] = useState<ShareLink | null>(null)
  const [versions, setVersions] = useState<VersionSummary[]>([])
  const [snapshotDesc, setSnapshotDesc] = useState('')
  const [compareFrom, setCompareFrom] = useState('')
  const [compareTo, setCompareTo] = useState('')
  const [compareResult, setCompareResult] = useState<CompareResult | null>(null)
  const [previewContent, setPreviewContent] = useState<DiagramContent | null>(null)
  const [previewLabel, setPreviewLabel] = useState('')
  const [stompConnected, setStompConnected] = useState(false)

  const clientId = useMemo(() => newId(), [])
  const contentRef = useRef<DiagramContent>(content)
  const detailRef = useRef<DiagramDetail | null>(null)
  const meRef = useRef<string | null>(meId)
  const stompRef = useRef<StompClient | null>(null)
  const autosaveTimer = useRef<ReturnType<typeof setTimeout> | null>(null)
  const historyRef = useRef<{ undo: DiagramObject[][]; redo: DiagramObject[][] }>({ undo: [], redo: [] })
  const sentOpIdsRef = useRef<Set<string>>(new Set())
  const addCounterRef = useRef(0)
  const svgRef = useRef<SVGSVGElement | null>(null)
  const fileInputRef = useRef<HTMLInputElement | null>(null)
  const cursorThrottleRef = useRef(0)
  const remoteCursorMapRef = useRef<Map<string, RemoteCursorState>>(new Map())
  const pendingSourceRef = useRef<string | null>(null)

  useEffect(() => {
    meRef.current = meId
  }, [meId])
  useEffect(() => {
    detailRef.current = detail
  }, [detail])
  useEffect(() => {
    contentRef.current = content
  }, [content])

  // --- derived ---
  const myRole = detail?.myRole ?? ''
  const isOwner = Boolean(detail?.isOwner) || myRole === 'OWNER'
  const editable = myRole === 'EDITOR' || myRole === 'OWNER'
  const isViewer = myRole === 'VIEWER'
  const canSnapshot = editable && (isOwner || Boolean(detail?.allowEditorSnapshot))
  const canRestore = editable && (isOwner || Boolean(detail?.allowEditorRestore))
  const typeDef = useMemo(() => {
    const t = detail?.diagramType ?? content.diagramType
    return types.find((x) => x.typeId === t) ?? FALLBACK_TYPES.find((x) => x.typeId === t) ?? FALLBACK_TYPES[0]
  }, [types, detail?.diagramType, content.diagramType])

  const selectedObject = useMemo(
    () => content.objects.find((o) => o.id === selectedId) ?? null,
    [content.objects, selectedId],
  )

  // --- core state helpers ---
  function updateContent(next: DiagramContent) {
    contentRef.current = next
    setContent(next)
  }

  function bumpHistory() {
    setHistoryCounts({ undo: historyRef.current.undo.length, redo: historyRef.current.redo.length })
  }

  function pushHistoryPrev() {
    historyRef.current.undo.push(cloneObjects(contentRef.current.objects))
    if (historyRef.current.undo.length > 50) historyRef.current.undo.shift()
    historyRef.current.redo = []
    bumpHistory()
  }

  function scheduleAutosave() {
    if (!diagramId) return
    if (autosaveTimer.current) clearTimeout(autosaveTimer.current)
    autosaveTimer.current = setTimeout(() => {
      setSaveStatus('Saving...')
      saveDiagramContent(diagramId, serializeContent(contentRef.current))
        .then((saved) => {
          setDetail(saved)
          setSaveStatus(`Saved ${new Date().toLocaleTimeString()}`)
        })
        .catch((err) => {
          setSaveStatus('Error saving')
          setErrorBanner(apiErrorMessage(err, 'Failed to save diagram'))
        })
    }, 900)
  }

  function sendOp(type: OpPayload['type'], objectId: string, object?: DiagramObject, x?: number, y?: number) {
    if (!diagramId) return
    const op: OpPayload = { opId: newId(), clientId, type, objectId }
    if (object) op.object = object
    if (x !== undefined) op.x = x
    if (y !== undefined) op.y = y
    sentOpIdsRef.current.add(op.opId)
    if (sentOpIdsRef.current.size > 500) {
      const first = sentOpIdsRef.current.values().next().value as string | undefined
      if (first) sentOpIdsRef.current.delete(first)
    }
    const client = stompRef.current
    if (client?.isConnected()) client.send(`/app/diagrams/${diagramId}/ops`, op)
  }

  function sendDiff(prev: DiagramObject[], next: DiagramObject[]) {
    const prevById = new Map(prev.map((o) => [o.id, o]))
    const nextIds = new Set(next.map((o) => o.id))
    for (const o of next) {
      const before = prevById.get(o.id)
      if (!before || JSON.stringify(before) !== JSON.stringify(o)) sendOp('UPSERT_OBJECT', o.id, o)
    }
    for (const o of prev) {
      if (!nextIds.has(o.id)) sendOp('DELETE_OBJECT', o.id)
    }
  }

  /** Local commit: history + state + autosave + ops diff. */
  function commitObjects(nextObjects: DiagramObject[]) {
    const prev = contentRef.current.objects
    pushHistoryPrev()
    updateContent({ ...contentRef.current, objects: nextObjects })
    scheduleAutosave()
    sendDiff(prev, nextObjects)
  }

  function commitContent(next: DiagramContent) {
    const prev = contentRef.current.objects
    pushHistoryPrev()
    updateContent(next)
    scheduleAutosave()
    sendDiff(prev, next.objects)
  }

  /** Live (drag/inspector) update without history; autosave + op optional. */
  function liveUpdate(nextObjects: DiagramObject[], opts?: { autosave?: boolean; sendUpsert?: DiagramObject }) {
    updateContent({ ...contentRef.current, objects: nextObjects })
    if (opts?.autosave) scheduleAutosave()
    if (opts?.sendUpsert) sendOp('UPSERT_OBJECT', opts.sendUpsert.id, opts.sendUpsert)
  }

  // --- load diagram ---
  useEffect(() => {
    if (!diagramId) return
    let cancelled = false
    setLoading(true)
    setErrorBanner(null)
    getDiagram(diagramId)
      .then((d) => {
        if (cancelled) return
        setDetail(d)
        setNameInput(d.name)
        updateContent(parseContent(d.content, d.diagramType))
        setLoading(false)
        if (d.myRole !== 'VIEWER') {
          listVersions(diagramId)
            .then((vs) => {
              if (cancelled) return
              setVersions(vs)
              if (vs.length > 0) {
                setCompareFrom(vs[0].versionId)
                setCompareTo(vs[0].versionId)
              }
            })
            .catch(() => {
              /* versions forbidden / unavailable - note shown via role */
            })
        }
        if (d.isOwner || d.myRole === 'OWNER') {
          listAccess(diagramId)
            .then((list) => {
              if (!cancelled) setAccessList(list)
            })
            .catch(() => undefined)
        }
      })
      .catch((err) => {
        if (cancelled) return
        setLoading(false)
        setErrorBanner(apiErrorMessage(err, 'Failed to load diagram'))
      })
    fetchDiagramTypes()
      .then((list) => {
        if (!cancelled && Array.isArray(list) && list.length > 0) setTypes(list)
      })
      .catch(() => undefined)
    return () => {
      cancelled = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [diagramId])

  // reload access when share tab opened (owner)
  useEffect(() => {
    if (tab !== 'share' || !diagramId || !isOwner) return
    listAccess(diagramId)
      .then(setAccessList)
      .catch((err) => setErrorBanner(apiErrorMessage(err, 'Failed to load access list')))
  }, [tab, diagramId, isOwner])

  // prune remote cursors older than 4s
  useEffect(() => {
    const timer = window.setInterval(() => {
      const now = Date.now()
      let changed = false
      remoteCursorMapRef.current.forEach((c, k) => {
        if (now - c.ts > 4000) {
          remoteCursorMapRef.current.delete(k)
          changed = true
        }
      })
      if (changed) setRemoteCursors(Array.from(remoteCursorMapRef.current.values()))
    }, 1000)
    return () => window.clearInterval(timer)
  }, [])

  // --- realtime collaboration ---
  useEffect(() => {
    if (!diagramId || !detail) return
    let cancelled = false
    let client: StompClient | null = null

    const applyRemoteObject = (raw: unknown) => {
      const obj = normalizeRemoteObject(raw)
      if (!obj) return
      const objs = contentRef.current.objects
      const idx = objs.findIndex((o) => o.id === obj.id)
      const next = idx >= 0 ? objs.map((o) => (o.id === obj.id ? obj : o)) : [...objs, obj]
      updateContent({ ...contentRef.current, objects: next })
    }

    const handleOps = (body: string) => {
      let parsed: unknown
      try {
        parsed = JSON.parse(body)
      } catch {
        return
      }
      if (!isRecord(parsed)) return
      const sender = typeof parsed.senderUserId === 'string' ? parsed.senderUserId : null
      const opId = typeof parsed.opId === 'string' ? parsed.opId : null
      if (opId && sentOpIdsRef.current.has(opId)) return
      if (sender && meRef.current && sender === meRef.current) return
      const type = typeof parsed.type === 'string' ? parsed.type : ''
      if (type === 'UPSERT_OBJECT') {
        applyRemoteObject(parsed.object)
      } else if (type === 'DELETE_OBJECT') {
        const oid = typeof parsed.objectId === 'string' ? parsed.objectId : null
        if (oid) {
          updateContent({
            ...contentRef.current,
            objects: contentRef.current.objects.filter((o) => o.id !== oid),
          })
        }
      } else if (type === 'MOVE_OBJECT') {
        const oid = typeof parsed.objectId === 'string' ? parsed.objectId : null
        const objRaw = parsed.object
        if (oid && isRecord(objRaw)) {
          applyRemoteObject(objRaw)
        } else if (oid && typeof parsed.x === 'number' && typeof parsed.y === 'number') {
          updateContent({
            ...contentRef.current,
            objects: contentRef.current.objects.map((o) =>
              o.id === oid ? { ...o, x: parsed.x as number, y: parsed.y as number } : o,
            ),
          })
        }
      }
    }

    const handlePresence = (body: string) => {
      try {
        const parsed: unknown = JSON.parse(body)
        const list = Array.isArray(parsed)
          ? parsed
          : isRecord(parsed) && Array.isArray(parsed.participants)
            ? parsed.participants
            : null
        if (list) setParticipants(list as Participant[])
      } catch {
        /* ignore malformed presence */
      }
    }

    const handleCursors = (body: string) => {
      try {
        const parsed: unknown = JSON.parse(body)
        if (!isRecord(parsed)) return
        const userId = typeof parsed.userId === 'string' ? parsed.userId : null
        const cid = typeof parsed.clientId === 'string' ? parsed.clientId : null
        if (!userId || cid === clientId) return
        if (meRef.current && userId === meRef.current) return
        if (typeof parsed.x !== 'number' || typeof parsed.y !== 'number') return
        const entry: RemoteCursorState = {
          userId,
          name: typeof parsed.name === 'string' ? parsed.name : undefined,
          x: parsed.x,
          y: parsed.y,
          clientId: cid ?? undefined,
          ts: Date.now(),
        }
        remoteCursorMapRef.current.set(userId, entry)
        setRemoteCursors(Array.from(remoteCursorMapRef.current.values()))
      } catch {
        /* ignore */
      }
    }

    const handleSystem = (body: string) => {
      try {
        const parsed: unknown = JSON.parse(body)
        if (!isRecord(parsed)) return
        if (parsed.type === 'STATE_RESTORED' && typeof parsed.content === 'string') {
          updateContent(parseContent(parsed.content, detailRef.current?.diagramType ?? ''))
        } else if (parsed.type === 'ACCESS_REVOKED') {
          const uid = typeof parsed.userId === 'string' ? parsed.userId : null
          if (uid && meRef.current && uid === meRef.current) {
            setErrorBanner('Your access to this diagram was revoked.')
          } else {
            setErrorBanner('A collaborator’s access was revoked.')
          }
        } else if (parsed.type === 'ERROR') {
          const msg = typeof parsed.message === 'string' ? parsed.message : 'Realtime error'
          setErrorBanner(msg)
        }
      } catch {
        /* ignore */
      }
    }

    const start = async () => {
      try {
        await joinSession(diagramId)
      } catch {
        /* best effort */
      }
      const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
      const wsUrl = `${protocol}//${window.location.host}/ws`
      client = new StompClient(wsUrl, getToken())
      stompRef.current = client
      client.subscribe(`/topic/diagrams/${diagramId}/ops`, (m) => handleOps(m.body))
      client.subscribe(`/topic/diagrams/${diagramId}/presence`, (m) => handlePresence(m.body))
      client.subscribe(`/topic/diagrams/${diagramId}/cursors`, (m) => handleCursors(m.body))
      client.subscribe(`/topic/diagrams/${diagramId}/system`, (m) => handleSystem(m.body))
      client.onDisconnect = () => {
        if (!cancelled) setStompConnected(false)
      }
      try {
        await client.connect()
        if (cancelled) return
        setStompConnected(true)
        client.send(`/app/diagrams/${diagramId}/join`, { clientId })
      } catch {
        if (!cancelled) setStompConnected(false)
      }
    }
    void start()

    return () => {
      cancelled = true
      if (autosaveTimer.current) clearTimeout(autosaveTimer.current)
      const c = client ?? stompRef.current
      if (c) {
        try {
          if (c.isConnected()) c.send(`/app/diagrams/${diagramId}/leave`, { clientId })
        } catch {
          /* ignore */
        }
        c.disconnect()
      }
      stompRef.current = null
      void leaveSession(diagramId).catch(() => undefined)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [diagramId, detail ? detail.diagramId : null])

  // --- local object handlers ---
  function handleObjectChange(obj: DiagramObject) {
    const prev = contentRef.current.objects
    const before = prev.find((o) => o.id === obj.id)
    if (before && JSON.stringify(before) === JSON.stringify(obj)) return
    const next = prev.map((o) => (o.id === obj.id ? obj : o))
    pushHistoryPrev()
    updateContent({ ...contentRef.current, objects: next })
    scheduleAutosave()
    // Drag/resize ends are moves when size unchanged; upsert covers both safely:
    // send MOVE_OBJECT for position-only changes, UPSERT otherwise.
    if (before && before.width === obj.width && before.height === obj.height) {
      sendOp('MOVE_OBJECT', obj.id, obj, obj.x, obj.y)
    } else {
      sendOp('UPSERT_OBJECT', obj.id, obj)
    }
  }

  function handleObjectDragMove(obj: DiagramObject) {
    const next = contentRef.current.objects.map((o) => (o.id === obj.id ? obj : o))
    updateContent({ ...contentRef.current, objects: next })
  }

  function handleCursorMove(pos: { x: number; y: number }) {
    if (!diagramId || !stompRef.current?.isConnected()) return
    const now = Date.now()
    if (now - cursorThrottleRef.current < 80) return
    cursorThrottleRef.current = now
    stompRef.current.send(`/app/diagrams/${diagramId}/cursor`, {
      clientId,
      userId: meRef.current,
      x: pos.x,
      y: pos.y,
    })
  }

  function handleConnectPick(id: string) {
    if (!pendingSourceRef.current) {
      pendingSourceRef.current = id
      setConnectHint('Source selected — now click the target shape.')
      return
    }
    const sourceId = pendingSourceRef.current
    pendingSourceRef.current = null
    if (sourceId === id) {
      setConnectHint('Self-loop ignored — pick a different target, or toggle Connect off.')
      return
    }
    const objs = contentRef.current.objects
    const src = objs.find((o) => o.id === sourceId)
    const tgt = objs.find((o) => o.id === id)
    const connector: DiagramObject = {
      id: newId(),
      kind: 'CONNECTOR',
      shapeType: 'CONNECTOR',
      connectorKind: typeDef?.defaultConnectorKind ?? 'DIRECTED',
      x: src ? src.x + src.width / 2 : 0,
      y: src ? src.y + src.height / 2 : 0,
      width: 0,
      height: 0,
      rotation: 0,
      text: '',
      style: { fill: '#ffffff', stroke: '#334155', fontSize: 12 },
      sourceId,
      targetId: tgt ? tgt.id : id,
    }
    commitObjects([...objs, connector])
    setConnectMode(false)
    setConnectHint(null)
    setSelectedId(connector.id)
  }

  function toggleConnectMode() {
    if (!editable) return
    setConnectMode((v) => !v)
    pendingSourceRef.current = null
    setConnectHint(null)
  }

  function addShape(code: string) {
    if (!editable) return
    addCounterRef.current += 1
    const n = addCounterRef.current
    const meta = SHAPE_META[code]
    const width = meta?.width ?? 160
    const height = meta?.height ?? 80
    const obj: DiagramObject = {
      id: newId(),
      kind: 'SHAPE',
      shapeType: code,
      connectorKind: null,
      x: 120 + ((n * 36) % 480),
      y: 100 + ((n * 44) % 360),
      width,
      height,
      rotation: 0,
      text: code === 'TEXT' ? '' : shapeLabel(code),
      style: { fill: '#ffffff', stroke: '#334155', fontSize: 14 },
      sourceId: null,
      targetId: null,
    }
    commitObjects([...contentRef.current.objects, obj])
    setSelectedId(obj.id)
  }

  function deleteSelected() {
    if (!editable || !selectedId) return
    commitObjects(contentRef.current.objects.filter((o) => o.id !== selectedId))
    setSelectedId(null)
  }

  function updateSelected(patch: Partial<DiagramObject>, stylePatch?: Partial<DiagramObject['style']>) {
    if (!editable || !selectedObject) return
    const updated: DiagramObject = {
      ...selectedObject,
      ...patch,
      style: { ...selectedObject.style, ...(stylePatch ?? {}) },
    }
    liveUpdate(
      contentRef.current.objects.map((o) => (o.id === updated.id ? updated : o)),
      { autosave: true, sendUpsert: updated },
    )
  }

  function doUndo() {
    if (historyRef.current.undo.length === 0) return
    const current = cloneObjects(contentRef.current.objects)
    const target = historyRef.current.undo.pop() as DiagramObject[]
    historyRef.current.redo.push(current)
    bumpHistory()
    updateContent({ ...contentRef.current, objects: target })
    scheduleAutosave()
    sendDiff(current, target)
  }

  function doRedo() {
    if (historyRef.current.redo.length === 0) return
    const current = cloneObjects(contentRef.current.objects)
    const target = historyRef.current.redo.pop() as DiagramObject[]
    historyRef.current.undo.push(current)
    bumpHistory()
    updateContent({ ...contentRef.current, objects: target })
    scheduleAutosave()
    sendDiff(current, target)
  }

  function setZoom(zoom: number) {
    const clamped = Math.min(2.5, Math.max(0.25, Math.round(zoom * 100) / 100))
    updateContent({
      ...contentRef.current,
      viewport: { ...contentRef.current.viewport, zoom: clamped },
    })
  }

  // --- name ---
  async function commitName() {
    if (!diagramId || !detail || !isOwner) return
    const name = nameInput.trim()
    if (!name || name === detail.name) {
      setNameInput(detail.name)
      return
    }
    try {
      const saved = await updateDiagram(diagramId, { name, description: detail.description ?? '' })
      setDetail(saved)
      setNameInput(saved.name)
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to update diagram name'))
    }
  }

  // --- export / import ---
  async function handleExportJson() {
    if (!diagramId) return
    try {
      const data = await exportDiagram(diagramId)
      const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' })
      downloadBlob(blob, `${(data.name || 'diagram').replace(/\s+/g, '-').toLowerCase()}.json`)
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Export failed'))
    }
  }

  function handleExportPng() {
    const svg = svgRef.current
    if (!svg) {
      setErrorBanner('Canvas is not ready for PNG export.')
      return
    }
    try {
      const xml = new XMLSerializer().serializeToString(svg)
      const svgBlob = new Blob([xml], { type: 'image/svg+xml;charset=utf-8' })
      const url = URL.createObjectURL(svgBlob)
      const img = new Image()
      img.onload = () => {
        try {
          const canvas = document.createElement('canvas')
          const scale = 2
          canvas.width = 1600 * scale
          canvas.height = 1000 * scale
          const ctx = canvas.getContext('2d')
          if (!ctx) throw new Error('Canvas 2D context unavailable')
          ctx.fillStyle = '#ffffff'
          ctx.fillRect(0, 0, canvas.width, canvas.height)
          ctx.drawImage(img, 0, 0, canvas.width, canvas.height)
          URL.revokeObjectURL(url)
          canvas.toBlob((blob) => {
            if (blob) downloadBlob(blob, 'diagram.png')
          }, 'image/png')
        } catch (err) {
          setErrorBanner(apiErrorMessage(err, 'PNG export failed'))
        }
      }
      img.onerror = () => {
        URL.revokeObjectURL(url)
        setErrorBanner('PNG export failed: could not render SVG.')
      }
      img.src = url
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'PNG export failed'))
    }
  }

  async function handleImportFile(file: File) {
    if (!editable) {
      setErrorBanner('You need editor access to import.')
      return
    }
    try {
      const text = await file.text()
      const parsed: unknown = JSON.parse(text)
      let contentJson: string | null = null
      if (isRecord(parsed)) {
        if (typeof parsed.content === 'string') {
          contentJson = parsed.content
        } else if (Array.isArray(parsed.objects)) {
          contentJson = JSON.stringify(parsed)
        } else if (isRecord(parsed.data)) {
          const d = parsed.data
          if (typeof d.content === 'string') contentJson = d.content
          else if (Array.isArray(d.objects)) contentJson = JSON.stringify(d)
        }
      }
      if (!contentJson) throw new Error('Invalid diagram JSON: no objects found.')
      const check: unknown = JSON.parse(contentJson)
      if (!isRecord(check) || !Array.isArray(check.objects)) throw new Error('Invalid diagram JSON: objects missing.')
      const next = parseContent(contentJson, detail?.diagramType ?? '')
      commitContent(next)
      setSelectedId(null)
      setErrorBanner(null)
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Import failed'))
    }
  }

  // --- access / share ---
  async function reloadAccess() {
    if (!diagramId) return
    try {
      setAccessList(await listAccess(diagramId))
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to load access list'))
    }
  }

  async function handleGrant() {
    if (!diagramId || !grantEmail.trim()) return
    try {
      await grantAccess(diagramId, grantEmail.trim(), grantPermission)
      setGrantEmail('')
      await reloadAccess()
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to grant access'))
    }
  }

  async function handleChangeAccess(accessId: string, permission: string) {
    if (!diagramId) return
    try {
      await changeAccess(diagramId, accessId, permission)
      await reloadAccess()
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to change access'))
    }
  }

  async function handleRevoke(accessId: string) {
    if (!diagramId) return
    try {
      await revokeAccess(diagramId, accessId)
      await reloadAccess()
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to revoke access'))
    }
  }

  async function handleCreateShareLink() {
    if (!diagramId) return
    try {
      const link = await createShareLink(diagramId, sharePermission)
      setShareLink(link)
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to create share link'))
    }
  }

  async function handleDeleteShareLink() {
    if (!diagramId) return
    try {
      await deleteShareLink(diagramId)
      setShareLink(null)
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to revoke share link'))
    }
  }

  function shareUrl(): string {
    if (!shareLink) return ''
    if (shareLink.sharePath) {
      return shareLink.sharePath.startsWith('http')
        ? shareLink.sharePath
        : `${window.location.origin}${shareLink.sharePath.startsWith('/') ? '' : '/'}${shareLink.sharePath}`
    }
    return `${window.location.origin}/share/${shareLink.token}`
  }

  async function handleCopyShare() {
    try {
      await navigator.clipboard.writeText(shareUrl())
    } catch {
      setErrorBanner('Copy failed — select the link and copy manually.')
    }
  }

  // --- versions ---
  async function reloadVersions() {
    if (!diagramId) return
    try {
      const vs = await listVersions(diagramId)
      setVersions(vs)
      if (vs.length > 0) {
        setCompareFrom((cur) => cur || vs[0].versionId)
        setCompareTo((cur) => cur || vs[0].versionId)
      }
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to load versions'))
    }
  }

  async function handleSnapshot() {
    if (!diagramId) return
    try {
      await createSnapshot(diagramId, snapshotDesc || undefined)
      setSnapshotDesc('')
      await reloadVersions()
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to create snapshot'))
    }
  }

  async function handlePreview(v: VersionSummary) {
    if (!diagramId) return
    try {
      const vd = await getVersion(diagramId, v.versionId)
      setPreviewContent(parseContent(vd.snapshot, detail?.diagramType ?? ''))
      setPreviewLabel(`Version ${v.versionNumber}${v.description ? ` — ${v.description}` : ''}`)
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to load version preview'))
    }
  }

  async function handleRestore(v: VersionSummary) {
    if (!diagramId) return
    const ok = window.confirm(
      `Restore version ${v.versionNumber}? This changes the current diagram and creates a new version.`,
    )
    if (!ok) return
    try {
      await restoreVersion(diagramId, v.versionId)
      const fresh = await getDiagram(diagramId)
      setDetail(fresh)
      pushHistoryPrev()
      updateContent(parseContent(fresh.content, fresh.diagramType))
      scheduleAutosave()
      await reloadVersions()
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Restore failed'))
    }
  }

  async function handleCompare() {
    if (!diagramId || !compareFrom || !compareTo) return
    try {
      setCompareResult(await compareVersions(diagramId, compareFrom, compareTo))
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Compare failed'))
    }
  }

  async function handleSettings(patch: { allowEditorSnapshot?: boolean; allowEditorRestore?: boolean }) {
    if (!diagramId) return
    try {
      const saved = await updateDiagramSettings(diagramId, patch)
      setDetail(saved)
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to update settings'))
    }
  }

  const shapes = typeDef?.supportedShapes ?? []
  const connectorKinds = typeDef?.supportedConnectors ?? []

  if (loading) {
    return (
      <main className="flex min-h-screen items-center justify-center p-6">
        <p className="text-sm text-slate-600">Loading diagram…</p>
      </main>
    )
  }

  if (!detail) {
    return (
      <main className="flex min-h-screen flex-col items-center justify-center gap-3 p-6">
        <p className="text-sm text-red-600">{errorBanner ?? 'Diagram not found.'}</p>
        <Link className="text-sm underline" to="/workspace">
          Back to workspace
        </Link>
      </main>
    )
  }

  return (
    <main className="flex min-h-screen flex-col bg-slate-50">
      {/* Toolbar */}
      <header className="flex flex-wrap items-center gap-2 border-b border-slate-200 bg-white px-4 py-2">
        <Link className="text-sm underline" to="/workspace">
          ← Back
        </Link>
        {isOwner ? (
          <input
            className="w-56 rounded border border-slate-300 px-2 py-1 text-sm font-semibold"
            value={nameInput}
            onChange={(e) => setNameInput(e.target.value)}
            onBlur={() => void commitName()}
            onKeyDown={(e) => {
              if (e.key === 'Enter') (e.target as HTMLInputElement).blur()
            }}
            aria-label="Diagram name"
          />
        ) : (
          <span className="text-base font-semibold">{detail.name}</span>
        )}
        <span className="rounded bg-slate-100 px-2 py-0.5 text-xs">{detail.diagramType}</span>
        <span className="rounded bg-blue-50 px-2 py-0.5 text-xs text-blue-700">Role: {myRole}</span>
        <span className={`text-xs ${stompConnected ? 'text-emerald-600' : 'text-amber-600'}`}>
          {stompConnected ? '● Live' : '○ Realtime offline'}
        </span>
        <span className="text-xs text-slate-500">{saveStatus}</span>
        <div className="ml-auto flex flex-wrap items-center gap-1.5">
          <button type="button" className="rounded border px-2 py-1 text-xs" onClick={() => setZoom((content.viewport.zoom ?? 1) - 0.25)}>
            Zoom −
          </button>
          <span className="text-xs">{Math.round((content.viewport.zoom ?? 1) * 100)}%</span>
          <button type="button" className="rounded border px-2 py-1 text-xs" onClick={() => setZoom((content.viewport.zoom ?? 1) + 0.25)}>
            Zoom +
          </button>
          <button type="button" className="rounded border px-2 py-1 text-xs" onClick={() => setZoom(1)}>
            Reset zoom
          </button>
          <button
            type="button"
            className="rounded border px-2 py-1 text-xs disabled:opacity-40"
            disabled={!editable || historyCounts.undo === 0}
            onClick={doUndo}
          >
            Undo
          </button>
          <button
            type="button"
            className="rounded border px-2 py-1 text-xs disabled:opacity-40"
            disabled={!editable || historyCounts.redo === 0}
            onClick={doRedo}
          >
            Redo
          </button>
          <button
            type="button"
            className={`rounded px-2 py-1 text-xs text-white disabled:opacity-40 ${connectMode ? 'bg-blue-600' : 'bg-slate-700'}`}
            disabled={!editable}
            onClick={toggleConnectMode}
          >
            Connect
          </button>
          <button
            type="button"
            className="rounded border px-2 py-1 text-xs disabled:opacity-40"
            disabled={!editable || !selectedId}
            onClick={deleteSelected}
          >
            Delete selected
          </button>
          <button type="button" className="rounded border px-2 py-1 text-xs" onClick={() => void handleExportJson()}>
            Export JSON
          </button>
          <button type="button" className="rounded border px-2 py-1 text-xs" onClick={handleExportPng}>
            Export PNG
          </button>
          <button
            type="button"
            className="rounded border px-2 py-1 text-xs disabled:opacity-40"
            disabled={!editable}
            onClick={() => fileInputRef.current?.click()}
          >
            Import JSON
          </button>
          <input
            ref={fileInputRef}
            type="file"
            accept="application/json,.json"
            className="hidden"
            onChange={(e) => {
              const f = e.target.files?.[0]
              if (f) void handleImportFile(f)
              e.target.value = ''
            }}
          />
        </div>
      </header>

      {isViewer ? (
        <div className="bg-amber-50 px-4 py-1.5 text-xs text-amber-800">You have view-only access to this diagram.</div>
      ) : null}
      {errorBanner ? (
        <div className="flex items-center justify-between bg-red-50 px-4 py-1.5 text-xs text-red-700">
          <span>{errorBanner}</span>
          <button type="button" className="underline" onClick={() => setErrorBanner(null)}>
            Dismiss
          </button>
        </div>
      ) : null}
      {connectMode ? (
        <div className="bg-blue-50 px-4 py-1.5 text-xs text-blue-800">
          {connectHint ?? 'Connect mode: click source shape, then target shape.'}
        </div>
      ) : null}

      <div className="flex flex-1 flex-col lg:flex-row">
        {/* Palette */}
        <aside className="w-full shrink-0 border-b border-slate-200 bg-white p-3 lg:w-44 lg:border-b-0 lg:border-r">
          <h2 className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Shapes</h2>
          {editable ? (
            <div className="flex flex-wrap gap-1.5 lg:flex-col">
              {shapes.map((code) => (
                <button
                  key={code}
                  type="button"
                  className="rounded border border-slate-300 px-2 py-1.5 text-left text-xs hover:bg-slate-50"
                  onClick={() => addShape(code)}
                >
                  {shapeLabel(code)}
                </button>
              ))}
              {shapes.length === 0 ? <p className="text-xs text-slate-500">No shapes for this type.</p> : null}
            </div>
          ) : (
            <p className="text-xs text-slate-500">View-only — shape palette is disabled.</p>
          )}
          <p className="mt-3 text-[11px] leading-relaxed text-slate-400">
            Drag shapes to move, drag the blue handle to resize. Use Connect to link shapes.
          </p>
        </aside>

        {/* Canvas + preview */}
        <section className="min-w-0 flex-1 p-3">
          {previewContent ? (
            <div className="mb-3 rounded border border-blue-200 bg-white p-2">
              <div className="mb-1 flex items-center justify-between">
                <span className="text-xs font-semibold text-blue-800">Preview: {previewLabel}</span>
                <button
                  type="button"
                  className="rounded border px-2 py-0.5 text-xs"
                  onClick={() => {
                    setPreviewContent(null)
                    setPreviewLabel('')
                  }}
                >
                  Close preview
                </button>
              </div>
              <DiagramCanvas
                content={previewContent}
                editable={false}
                selectedId={null}
                onSelect={() => undefined}
                onObjectChange={() => undefined}
              />
            </div>
          ) : null}
          <div className="overflow-hidden rounded border border-slate-200 bg-white">
            <DiagramCanvas
              content={content}
              editable={editable}
              selectedId={selectedId}
              onSelect={setSelectedId}
              onObjectChange={handleObjectChange}
              onObjectDragMove={handleObjectDragMove}
              onCanvasClick={() => undefined}
              remoteCursors={remoteCursors}
              connectMode={connectMode}
              onConnectPick={handleConnectPick}
              svgRef={svgRef}
              onCursorMove={handleCursorMove}
            />
          </div>
        </section>

        {/* Right sidebar */}
        <aside className="w-full shrink-0 border-t border-slate-200 bg-white lg:w-80 lg:border-l lg:border-t-0">
          <div className="flex border-b border-slate-200 text-xs">
            {(['inspector', 'share', 'versions', 'people'] as Tab[]).map((t) => (
              <button
                key={t}
                type="button"
                className={`flex-1 px-2 py-2 font-medium capitalize ${tab === t ? 'bg-slate-100 text-slate-900' : 'text-slate-500'}`}
                onClick={() => setTab(t)}
              >
                {t}
              </button>
            ))}
          </div>

          <div className="max-h-[720px] overflow-y-auto p-3">
            {tab === 'inspector' ? (
              <InspectorPanel
                obj={selectedObject}
                editable={editable}
                isOwner={isOwner}
                detail={detail}
                connectorKinds={connectorKinds}
                onUpdate={updateSelected}
                onDelete={deleteSelected}
                onSettings={(patch) => void handleSettings(patch)}
              />
            ) : tab === 'people' ? (
              <div>
                <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  People here now ({participants.length})
                </h3>
                {participants.length === 0 ? (
                  <p className="text-xs text-slate-500">No presence info yet. Realtime may be offline.</p>
                ) : (
                  <ul className="space-y-1.5">
                    {participants.map((p) => (
                      <li key={p.participantId || p.sessionId + p.userId} className="flex items-center gap-2 rounded border border-slate-100 px-2 py-1.5">
                        <span className="text-xs font-medium">
                          {p.fullName || p.userId.slice(0, 8)}
                          {p.userId && meId && p.userId === meId ? ' (you)' : ''}
                        </span>
                        <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] uppercase">{p.role}</span>
                        <span className="ml-auto text-[10px] text-slate-400">{p.connectionStatus}</span>
                      </li>
                    ))}
                  </ul>
                )}
                <p className="mt-2 text-[11px] text-slate-400">Live presence via realtime channel. Orange dots on the canvas are collaborators’ cursors.</p>
              </div>
            ) : tab === 'share' ? (
              <div className="space-y-4">
                <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Sharing</h3>
                {!isOwner ? (
                  <p className="text-xs text-slate-600">
                    Only the diagram owner can manage sharing. You have <strong>{myRole}</strong> access.
                  </p>
                ) : (
                  <>
                    <div>
                      <h4 className="mb-1 text-xs font-medium">Grant access by email</h4>
                      <div className="flex gap-1.5">
                        <input
                          className="min-w-0 flex-1 rounded border px-2 py-1 text-xs"
                          placeholder="colleague@example.com"
                          value={grantEmail}
                          onChange={(e) => setGrantEmail(e.target.value)}
                        />
                        <select
                          className="rounded border px-1 py-1 text-xs"
                          value={grantPermission}
                          onChange={(e) => setGrantPermission(e.target.value)}
                        >
                          <option>VIEWER</option>
                          <option>EDITOR</option>
                        </select>
                        <button type="button" className="rounded bg-blue-600 px-2 py-1 text-xs text-white" onClick={() => void handleGrant()}>
                          Grant
                        </button>
                      </div>
                    </div>
                    <div>
                      <h4 className="mb-1 text-xs font-medium">Existing access</h4>
                      {accessList.length === 0 ? (
                        <p className="text-xs text-slate-500">No shared users yet.</p>
                      ) : (
                        <ul className="space-y-1.5">
                          {accessList.map((a) => (
                            <li key={a.accessId} className="rounded border border-slate-100 px-2 py-1.5 text-xs">
                              <div className="font-medium">{a.fullName || a.email}</div>
                              <div className="text-slate-500">{a.email}</div>
                              <div className="mt-1 flex items-center gap-1.5">
                                <select
                                  className="rounded border px-1 py-0.5 text-xs"
                                  value={a.permission}
                                  onChange={(e) => void handleChangeAccess(a.accessId, e.target.value)}
                                >
                                  <option>VIEWER</option>
                                  <option>EDITOR</option>
                                </select>
                                <button
                                  type="button"
                                  className="rounded border border-red-200 px-1.5 py-0.5 text-red-600"
                                  onClick={() => void handleRevoke(a.accessId)}
                                >
                                  Revoke
                                </button>
                              </div>
                            </li>
                          ))}
                        </ul>
                      )}
                    </div>
                    <div>
                      <h4 className="mb-1 text-xs font-medium">Share link</h4>
                      <div className="flex gap-1.5">
                        <select
                          className="rounded border px-1 py-1 text-xs"
                          value={sharePermission}
                          onChange={(e) => setSharePermission(e.target.value)}
                        >
                          <option>VIEWER</option>
                          <option>EDITOR</option>
                        </select>
                        <button type="button" className="rounded bg-slate-700 px-2 py-1 text-xs text-white" onClick={() => void handleCreateShareLink()}>
                          Create link
                        </button>
                      </div>
                      {shareLink ? (
                        <div className="mt-2 space-y-1.5">
                          <input className="w-full rounded border px-2 py-1 text-xs" readOnly value={shareUrl()} />
                          <div className="flex gap-1.5">
                            <button type="button" className="rounded border px-2 py-1 text-xs" onClick={() => void handleCopyShare()}>
                              Copy link
                            </button>
                            <button type="button" className="rounded border border-red-200 px-2 py-1 text-xs text-red-600" onClick={() => void handleDeleteShareLink()}>
                              Revoke link
                            </button>
                          </div>
                          <p className="text-[11px] text-slate-400">Permission: {shareLink.permission}</p>
                        </div>
                      ) : detail.shareToken ? (
                        <p className="mt-1 text-[11px] text-slate-400">A link already exists ({detail.sharePermission ?? ''}). Create a new one to replace it.</p>
                      ) : null}
                    </div>
                  </>
                )}
              </div>
            ) : (
              <div className="space-y-4">
                <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Versions</h3>
                {isViewer ? (
                  <p className="text-xs text-slate-600">Viewers cannot access version history (DEC-02). Ask an editor or the owner.</p>
                ) : (
                  <>
                    {canSnapshot ? (
                      <div>
                        <div className="flex gap-1.5">
                          <input
                            className="min-w-0 flex-1 rounded border px-2 py-1 text-xs"
                            placeholder="Snapshot description (optional)"
                            value={snapshotDesc}
                            onChange={(e) => setSnapshotDesc(e.target.value)}
                          />
                          <button type="button" className="rounded bg-blue-600 px-2 py-1 text-xs text-white" onClick={() => void handleSnapshot()}>
                            Create snapshot
                          </button>
                        </div>
                      </div>
                    ) : (
                      <p className="text-xs text-slate-500">Snapshots are disabled for editors on this diagram (owner setting).</p>
                    )}

                    {versions.length === 0 ? (
                      <p className="text-xs text-slate-500">No versions yet.</p>
                    ) : (
                      <ul className="space-y-1.5">
                        {versions.map((v) => (
                          <li key={v.versionId} className="rounded border border-slate-100 px-2 py-1.5 text-xs">
                            <div className="font-medium">v{v.versionNumber}</div>
                            <div className="text-slate-500">
                              {v.createdByName || v.createdBy} · {new Date(v.createdAt).toLocaleString()}
                            </div>
                            {v.description ? <div className="text-slate-600">{v.description}</div> : null}
                            <div className="mt-1 flex gap-1.5">
                              <button type="button" className="rounded border px-1.5 py-0.5" onClick={() => void handlePreview(v)}>
                                Preview
                              </button>
                              {canRestore ? (
                                <button type="button" className="rounded border border-amber-200 px-1.5 py-0.5 text-amber-700" onClick={() => void handleRestore(v)}>
                                  Restore
                                </button>
                              ) : null}
                            </div>
                          </li>
                        ))}
                      </ul>
                    )}

                    {versions.length > 0 ? (
                      <div>
                        <h4 className="mb-1 text-xs font-medium">Compare versions</h4>
                        <div className="flex flex-wrap items-center gap-1.5">
                          <select className="rounded border px-1 py-1 text-xs" value={compareFrom} onChange={(e) => setCompareFrom(e.target.value)}>
                            {versions.map((v) => (
                              <option key={v.versionId} value={v.versionId}>
                                v{v.versionNumber}
                              </option>
                            ))}
                          </select>
                          <span className="text-xs">→</span>
                          <select className="rounded border px-1 py-1 text-xs" value={compareTo} onChange={(e) => setCompareTo(e.target.value)}>
                            {versions.map((v) => (
                              <option key={v.versionId} value={v.versionId}>
                                v{v.versionNumber}
                              </option>
                            ))}
                          </select>
                          <button type="button" className="rounded border px-2 py-1 text-xs" onClick={() => void handleCompare()}>
                            Compare
                          </button>
                        </div>
                        {compareResult ? (
                          <div className="mt-2 rounded bg-slate-50 p-2 text-[11px] leading-relaxed">
                            <div>
                              Added ({compareResult.addedObjectIds.length}): {compareResult.addedObjectIds.join(', ') || '—'}
                            </div>
                            <div>
                              Removed ({compareResult.removedObjectIds.length}): {compareResult.removedObjectIds.join(', ') || '—'}
                            </div>
                            <div>Changed ({compareResult.changed.length})</div>
                            <ul className="list-inside list-disc">
                              {compareResult.changed.map((c) => (
                                <li key={c.objectId}>
                                  {c.objectId}: {c.changedFields.join(', ')}
                                </li>
                              ))}
                            </ul>
                            <div className="text-slate-500">
                              {compareResult.sameSchemaVersion ? 'Same schema version.' : 'Different schema versions.'}
                            </div>
                          </div>
                        ) : null}
                      </div>
                    ) : null}
                  </>
                )}
              </div>
            )}
          </div>
        </aside>
      </div>
    </main>
  )
}

function InspectorPanel(props: {
  obj: DiagramObject | null
  editable: boolean
  isOwner: boolean
  detail: DiagramDetail
  connectorKinds: string[]
  onUpdate: (patch: Partial<DiagramObject>, stylePatch?: Partial<DiagramObject['style']>) => void
  onDelete: () => void
  onSettings: (patch: { allowEditorSnapshot?: boolean; allowEditorRestore?: boolean }) => void
}) {
  const { obj, editable, isOwner, detail, connectorKinds, onUpdate, onDelete, onSettings } = props
  const num = (v: string) => {
    const n = Number(v)
    return Number.isFinite(n) ? n : 0
  }
  const labelCls = 'block text-[11px] font-medium text-slate-500'
  const inputCls = 'w-full rounded border border-slate-300 px-1.5 py-1 text-xs disabled:opacity-50'

  return (
    <div className="space-y-3">
      <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Inspector</h3>
      {!obj ? (
        <p className="text-xs text-slate-500">Select a shape or connector on the canvas to edit its properties.</p>
      ) : obj.kind === 'CONNECTOR' ? (
        <div className="space-y-2">
          <p className="text-xs font-medium">Connector</p>
          <div>
            <label className={labelCls}>Text</label>
            <textarea
              className={inputCls}
              rows={2}
              disabled={!editable}
              value={obj.text}
              onChange={(e) => onUpdate({ text: e.target.value })}
            />
          </div>
          <div>
            <label className={labelCls}>Source ID (read-only)</label>
            <input className={inputCls} readOnly value={obj.sourceId ?? ''} />
          </div>
          <div>
            <label className={labelCls}>Target ID (read-only)</label>
            <input className={inputCls} readOnly value={obj.targetId ?? ''} />
          </div>
          <div>
            <label className={labelCls}>Connector kind</label>
            <select
              className={inputCls}
              disabled={!editable}
              value={obj.connectorKind ?? ''}
              onChange={(e) => onUpdate({ connectorKind: e.target.value || null })}
            >
              {connectorKinds.map((k) => (
                <option key={k} value={k}>
                  {k}
                </option>
              ))}
              {obj.connectorKind && !connectorKinds.includes(obj.connectorKind) ? (
                <option value={obj.connectorKind}>{obj.connectorKind}</option>
              ) : null}
            </select>
          </div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className={labelCls}>Stroke</label>
              <input
                type="color"
                className={inputCls}
                disabled={!editable}
                value={obj.style.stroke}
                onChange={(e) => onUpdate({}, { stroke: e.target.value })}
              />
            </div>
            <div>
              <label className={labelCls}>Font size</label>
              <input
                type="number"
                className={inputCls}
                disabled={!editable}
                value={obj.style.fontSize}
                onChange={(e) => onUpdate({}, { fontSize: num(e.target.value) })}
              />
            </div>
          </div>
        </div>
      ) : (
        <div className="space-y-2">
          <p className="text-xs font-medium">
            {shapeLabel(obj.shapeType)} <span className="font-normal text-slate-400">({obj.id.slice(0, 8)})</span>
          </p>
          <div>
            <label className={labelCls}>Text</label>
            <textarea
              className={inputCls}
              rows={2}
              disabled={!editable}
              value={obj.text}
              onChange={(e) => onUpdate({ text: e.target.value })}
            />
          </div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className={labelCls}>X</label>
              <input type="number" className={inputCls} disabled={!editable} value={obj.x} onChange={(e) => onUpdate({ x: num(e.target.value) })} />
            </div>
            <div>
              <label className={labelCls}>Y</label>
              <input type="number" className={inputCls} disabled={!editable} value={obj.y} onChange={(e) => onUpdate({ y: num(e.target.value) })} />
            </div>
            <div>
              <label className={labelCls}>Width</label>
              <input type="number" className={inputCls} disabled={!editable} value={obj.width} onChange={(e) => onUpdate({ width: Math.max(20, num(e.target.value)) })} />
            </div>
            <div>
              <label className={labelCls}>Height</label>
              <input type="number" className={inputCls} disabled={!editable} value={obj.height} onChange={(e) => onUpdate({ height: Math.max(20, num(e.target.value)) })} />
            </div>
          </div>
          <div>
            <label className={labelCls}>Rotation ({obj.rotation}°)</label>
            <input
              type="range"
              className="w-full"
              disabled={!editable}
              min={-180}
              max={180}
              value={obj.rotation}
              onChange={(e) => onUpdate({ rotation: num(e.target.value) })}
            />
            <input type="number" className={inputCls} disabled={!editable} value={obj.rotation} onChange={(e) => onUpdate({ rotation: num(e.target.value) })} />
          </div>
          <div className="grid grid-cols-3 gap-2">
            <div>
              <label className={labelCls}>Fill</label>
              <input type="color" className={inputCls} disabled={!editable} value={obj.style.fill} onChange={(e) => onUpdate({}, { fill: e.target.value })} />
            </div>
            <div>
              <label className={labelCls}>Stroke</label>
              <input type="color" className={inputCls} disabled={!editable} value={obj.style.stroke} onChange={(e) => onUpdate({}, { stroke: e.target.value })} />
            </div>
            <div>
              <label className={labelCls}>Font size</label>
              <input type="number" className={inputCls} disabled={!editable} value={obj.style.fontSize} onChange={(e) => onUpdate({}, { fontSize: num(e.target.value) })} />
            </div>
          </div>
        </div>
      )}
      {obj && editable ? (
        <button type="button" className="rounded border border-red-200 px-2 py-1 text-xs text-red-600" onClick={onDelete}>
          Delete selected
        </button>
      ) : null}

      <div className="border-t border-slate-100 pt-3">
        <h4 className="mb-1 text-xs font-medium">Diagram settings</h4>
        <p className="mb-1 text-[11px] text-slate-400">
          Type: {detail.diagramType} · Role: {detail.myRole}
        </p>
        {isOwner ? (
          <div className="space-y-1.5 text-xs">
            <label className="flex items-center gap-2">
              <input
                type="checkbox"
                checked={Boolean(detail.allowEditorSnapshot)}
                onChange={(e) => onSettings({ allowEditorSnapshot: e.target.checked })}
              />
              Allow editors to create snapshots
            </label>
            <label className="flex items-center gap-2">
              <input
                type="checkbox"
                checked={Boolean(detail.allowEditorRestore)}
                onChange={(e) => onSettings({ allowEditorRestore: e.target.checked })}
              />
              Allow editors to restore versions
            </label>
          </div>
        ) : (
          <p className="text-[11px] text-slate-400">Only the owner can change these settings.</p>
        )}
      </div>
    </div>
  )
}
