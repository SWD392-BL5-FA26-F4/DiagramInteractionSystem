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
import { newId, parseContent } from '../editor/types'
import type { DiagramContent, DiagramObject } from '../editor/types'
import { StompClient } from '../editor/stompClient'
import { YjsCollabAdapter, flattenObject } from '../editor/yjsAdapter'
import type { PresenceUser } from '../editor/yjsAdapter'
import { createCursorStore } from '../editor/CursorOverlay'
import type { CursorStore } from '../editor/CursorOverlay'
import CursorOverlay from '../editor/CursorOverlay'
import DiagramCanvas from '../editor/DiagramCanvas'
import type { DragSession } from '../editor/DiagramCanvas'
import { useAuthStore } from '../store/authStore'

type Tab = 'inspector' | 'share' | 'versions' | 'people'

function isRecord(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null && !Array.isArray(v)
}

function downloadBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

function collabWsUrl(): string {
  const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  const configured = (import.meta.env.VITE_COLLAB_URL as string | undefined) ?? ''
  if (configured) return configured.replace(/\/$/, '')
  return `${proto}//${window.location.host}/collab`
}

/** Diff two object versions into flattened field-patch entries (style.* flattened). */
function diffFields(before: DiagramObject, after: DiagramObject): Record<string, unknown> {
  const a = flattenObject(before)
  const b = flattenObject(after)
  const out: Record<string, unknown> = {}
  const keys = new Set<string>([...a.keys(), ...b.keys()])
  for (const k of keys) {
    if (k === 'id') continue
    const av = a.get(k)
    const bv = b.get(k)
    if (av !== bv) out[k] = bv === undefined ? null : bv
  }
  return out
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
  const [presenceUsers, setPresenceUsers] = useState<PresenceUser[]>([])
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
  const [liveConnected, setLiveConnected] = useState(false)
  const [flushLag, setFlushLag] = useState<{ serverSeq: number; lastFlushedSeq: number }>({ serverSeq: 0, lastFlushedSeq: 0 })

  const contentRef = useRef<DiagramContent>(content)
  const detailRef = useRef<DiagramDetail | null>(null)
  const meRef = useRef<string | null>(meId)
  const adapterRef = useRef<YjsCollabAdapter | null>(null)
  const stompRef = useRef<StompClient | null>(null)
  const addCounterRef = useRef(0)
  const svgRef = useRef<SVGSVGElement | null>(null)
  const fileInputRef = useRef<HTMLInputElement | null>(null)
  const pendingSourceRef = useRef<string | null>(null)
  const dragSessionRef = useRef<DragSession | null>(null)
  const cursorStoreRef = useRef<CursorStore>(createCursorStore())
  const rafScheduledRef = useRef(false)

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

  function updateContent(next: DiagramContent) {
    contentRef.current = next
    setContent(next)
  }

  function bumpHistory() {
    const a = adapterRef.current
    setHistoryCounts({ undo: a?.canUndo() ? 1 : 0, redo: a?.canRedo() ? 1 : 0 })
  }

  /** Schedule a content projection update coalesced to the next animation frame. */
  function scheduleContentUpdate(next: DiagramContent) {
    contentRef.current = next
    if (rafScheduledRef.current) return
    rafScheduledRef.current = true
    requestAnimationFrame(() => {
      rafScheduledRef.current = false
      setContent(contentRef.current)
    })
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
        setFlushLag({ serverSeq: d.serverSeq ?? 0, lastFlushedSeq: d.lastFlushedSeq ?? 0 })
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
              /* versions forbidden / unavailable */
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

  // --- realtime: Yjs sidecar (primary) + STOMP /system (flush/status fallback) ---
  useEffect(() => {
    if (!diagramId || !detail) return
    let cancelled = false
    const fallbackType = detail.diagramType ?? ''
    const me = meRef.current
    const myName = currentUser?.fullName ?? null

    const adapter = new YjsCollabAdapter(diagramId, fallbackType, {
      onContent: (next) => {
        if (cancelled) return
        scheduleContentUpdate(next)
        bumpHistory()
      },
      onServerSeq: (serverSeq, lastFlushed) => {
        if (cancelled) return
        setFlushLag({ serverSeq, lastFlushedSeq: lastFlushed })
      },
      onPresence: (users) => {
        if (cancelled) return
        setPresenceUsers(users)
      },
      onCursor: (c) => {
        if (me && c.userId === me) return
        cursorStoreRef.current.cursors.set(c.userId, c)
      },
      onDragGhost: (d) => {
        if (me && d.userId === me) return
        cursorStoreRef.current.drags.set(d.userId, d)
      },
      onDragCancelled: (objectId) => {
        const session = dragSessionRef.current
        if (session && session.objectId === objectId) {
          session.cancelled = true
          dragSessionRef.current = null
        }
      },
      onDragRebase: (objectId, x, y) => {
        const session = dragSessionRef.current
        if (session && session.objectId === objectId && !session.cancelled) {
          session.originX = x
          session.originY = y
        }
      },
      onStatus: (status) => {
        if (!cancelled) setLiveConnected(status === 'connected')
      },
    })
    adapterRef.current = adapter
    // Cold paint from REST content; sidecar sync reconciles immediately after.
    adapter.seedFromContentJson(detail.content ?? '')
    void joinSession(diagramId)
      .then((joined) => {
        if (cancelled) return
        setFlushLag((cur) => ({
          serverSeq: Math.max(cur.serverSeq, joined.serverSeq ?? 0),
          lastFlushedSeq: Math.max(cur.lastFlushedSeq, joined.lastFlushedSeq ?? 0),
        }))
      })
      .catch(() => {
        /* best effort: sidecar authz is the hard gate */
      })
    adapter.setPresence(me ?? '', myName, myRole || detail.myRole)
    adapter.connect(collabWsUrl(), getToken())

    // STOMP stays for flush/status + access-revoked + STOMP-fallback restore.
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    const stomp = new StompClient(`${protocol}//${window.location.host}/ws`, getToken())
    stompRef.current = stomp
    stomp.subscribe(`/topic/diagrams/${diagramId}/system`, (m) => {
      try {
        const parsed: unknown = JSON.parse(m.body)
        if (!isRecord(parsed)) return
        if (parsed.type === 'FLUSHED' && typeof parsed.serverSeq === 'number') {
          const flushed = typeof parsed.lastFlushedSeq === 'number' ? (parsed.lastFlushedSeq as number) : 0
          setFlushLag({ serverSeq: parsed.serverSeq as number, lastFlushedSeq: flushed })
          setSaveStatus(`Saved ${new Date().toLocaleTimeString()}`)
        } else if (parsed.type === 'STATE_RESTORED' && typeof parsed.content === 'string') {
          // Sidecar restore normally arrives via Yjs; this is the STOMP fallback.
          scheduleContentUpdate(parseContent(parsed.content as string, fallbackType))
        } else if (parsed.type === 'ACCESS_REVOKED') {
          const uid = typeof parsed.userId === 'string' ? parsed.userId : null
          setErrorBanner(
            uid && me && uid === me
              ? 'Your access to this diagram was revoked.'
              : 'A collaborator’s access was revoked.',
          )
        } else if (parsed.type === 'ERROR') {
          const msg = typeof parsed.message === 'string' ? parsed.message : 'Realtime error'
          setErrorBanner(msg)
        }
      } catch {
        /* ignore */
      }
    })
    stomp.subscribe(`/topic/diagrams/${diagramId}/presence`, (m) => {
      try {
        const parsed: unknown = JSON.parse(m.body)
        const list = Array.isArray(parsed)
          ? parsed
          : isRecord(parsed) && Array.isArray(parsed.participants)
            ? parsed.participants
            : null
        if (list) setParticipants(list as Participant[])
      } catch {
        /* ignore */
      }
    })
    void stomp.connect().catch(() => undefined)

    return () => {
      cancelled = true
      adapter.clearHistory()
      adapter.close()
      if (adapterRef.current === adapter) adapterRef.current = null
      try {
        stomp.disconnect()
      } catch {
        /* ignore */
      }
      stompRef.current = null
      void leaveSession(diagramId).catch(() => undefined)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [diagramId, detail ? detail.diagramId : null])

  // --- local object handlers (field-minimized via adapter) ---
  function handleObjectChange(obj: DiagramObject) {
    const adapter = adapterRef.current
    const before = contentRef.current.objects.find((o) => o.id === obj.id)
    if (!before || !adapter) {
      // Not yet synced / unknown object: still update local projection.
      const next = contentRef.current.objects.map((o) => (o.id === obj.id ? obj : o))
      updateContent({ ...contentRef.current, objects: next })
      return
    }
    const fields = diffFields(before, obj)
    // MOVE-only fast path keeps the op exactly {x,y} (BR-26).
    const keys = Object.keys(fields)
    if (keys.length === 0) return
    if (keys.every((k) => k === 'x' || k === 'y')) {
      adapter.moveObject(obj.id, obj.x, obj.y)
    } else {
      adapter.patchObject(obj.id, fields)
    }
    bumpHistory()
  }

  function handleObjectDragMove(obj: DiagramObject) {
    // Local ghost only: update projection without committing a sequenced op.
    const next = contentRef.current.objects.map((o) => (o.id === obj.id ? obj : o))
    updateContent({ ...contentRef.current, objects: next })
  }

  function handleDragStart(obj: DiagramObject) {
    adapterRef.current?.beginDrag(obj.id)
  }

  function handleDragGhost(obj: DiagramObject) {
    adapterRef.current?.streamDragGhost(obj.id, obj.x, obj.y)
  }

  function handleDragEnd(obj: DiagramObject) {
    // Commit happens in handleObjectChange (single sequenced MOVE); just stop ghosting.
    adapterRef.current?.cancelDrag()
    void obj
  }

  function handleCursorMove(pos: { x: number; y: number }) {
    adapterRef.current?.streamCursor(pos.x, pos.y)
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
    adapterRef.current?.createObject(connector)
    bumpHistory()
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
    adapterRef.current?.createObject(obj)
    bumpHistory()
    setSelectedId(obj.id)
  }

  function deleteSelected() {
    if (!editable || !selectedId) return
    adapterRef.current?.deleteObject(selectedId)
    bumpHistory()
    setSelectedId(null)
  }

  function updateSelected(patch: Partial<DiagramObject>, stylePatch?: Partial<DiagramObject['style']>) {
    if (!editable || !selectedObject) return
    const updated: DiagramObject = {
      ...selectedObject,
      ...patch,
      style: { ...selectedObject.style, ...(stylePatch ?? {}) },
    }
    handleObjectChange(updated)
  }

  function doUndo() {
    if (adapterRef.current?.undo()) bumpHistory()
  }

  function doRedo() {
    if (adapterRef.current?.redo()) bumpHistory()
  }

  /** Full-local replace (import): diff against current objects via adapter ops. */
  function replaceAllObjects(next: DiagramContent) {
    const adapter = adapterRef.current
    const prev = contentRef.current.objects
    if (!adapter) {
      updateContent(next)
      return
    }
    const nextById = new Map(next.objects.map((o) => [o.id, o]))
    const prevById = new Map(prev.map((o) => [o.id, o]))
    for (const o of prev) {
      if (!nextById.has(o.id)) adapter.deleteObject(o.id)
    }
    for (const o of next.objects) {
      const before = prevById.get(o.id)
      if (!before) adapter.createObject(o)
      else {
        const fields = diffFields(before, o)
        if (Object.keys(fields).length > 0) adapter.patchObject(o.id, fields)
      }
    }
    adapter.setViewport(next.viewport.x, next.viewport.y, next.viewport.zoom)
    bumpHistory()
  }

  function setZoom(zoom: number) {
    const clamped = Math.min(2.5, Math.max(0.25, Math.round(zoom * 100) / 100))
    const vp = contentRef.current.viewport
    updateContent({ ...contentRef.current, viewport: { ...vp, zoom: clamped } })
    adapterRef.current?.setViewport(vp.x, vp.y, clamped)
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
      replaceAllObjects(parseContent(contentJson, detail?.diagramType ?? ''))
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
      setDetail(await getDiagram(diagramId))
    } catch (err) {
      setErrorBanner(apiErrorMessage(err, 'Failed to revoke share link'))
    }
  }

  function shareUrl(): string {
    if (!activeShareToken) return ''
    if (shareLink?.sharePath) {
      return shareLink.sharePath.startsWith('http')
        ? shareLink.sharePath
        : `${window.location.origin}${shareLink.sharePath.startsWith('/') ? '' : '/'}${shareLink.sharePath}`
    }
    return `${window.location.origin}/share/${activeShareToken}`
  }

  async function handleCopyShare() {
    try {
      await navigator.clipboard.writeText(shareUrl())
    } catch {
      setErrorBanner('Copy failed — select the link and copy manually.')
    }
  }

  async function handleCopyInviteCode() {
    if (!activeShareToken) return
    try {
      await navigator.clipboard.writeText(activeShareToken)
    } catch {
      setErrorBanner('Copy failed - select the code and copy manually.')
    }
  }

  const activeShareToken = shareLink?.token ?? detail?.shareToken ?? null
  const activeSharePermission = shareLink?.permission ?? detail?.sharePermission ?? null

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
      // BR-18: REST creates the new RESTORE version row; the sidecar then
      // reseeds the live doc and exposes STATE_RESTORED to everyone.
      const created = await restoreVersion(diagramId, v.versionId)
      const vd = await getVersion(diagramId, created.versionId)
      const fresh = await getDiagram(diagramId)
      setDetail(fresh)
      adapterRef.current?.requestRestore(vd.snapshot)
      adapterRef.current?.clearHistory()
      bumpHistory()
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
  const lag = Math.max(0, flushLag.serverSeq - flushLag.lastFlushedSeq)

  // Online list truth = Yjs Awareness (BR-34); REST participants are fallback/audit.
  const peopleList = (() => {
    const byUser = new Map<string, { key: string; name: string; role: string; status: string; isMe: boolean }>()
    for (const p of participants) {
      if (!p.userId) continue
      byUser.set(p.userId, {
        key: `rest:${p.userId}`,
        name: p.fullName || p.userId.slice(0, 8),
        role: p.role ?? '',
        status: p.connectionStatus ?? '',
        isMe: meId != null && p.userId === meId,
      })
    }
    for (const u of presenceUsers) {
      const prev = byUser.get(u.userId)
      byUser.set(u.userId, {
        key: `awareness:${u.clientId}`,
        name: u.name || prev?.name || u.userId.slice(0, 8),
        role: u.role || prev?.role || '',
        status: 'live',
        isMe: meId != null && u.userId === meId,
      })
    }
    if (meId && !byUser.has(meId)) {
      byUser.set(meId, {
        key: 'me',
        name: currentUser?.fullName || meId.slice(0, 8),
        role: myRole,
        status: liveConnected ? 'live' : '',
        isMe: true,
      })
    }
    return [...byUser.values()]
  })()

  /** Map content coords to overlay px (SVG viewBox -> rendered rect). */
  function toScreen(x: number, y: number): { x: number; y: number } | null {
    const svg = svgRef.current
    if (!svg) return null
    const rect = svg.getBoundingClientRect()
    const vp = contentRef.current.viewport
    const zoom = vp.zoom && vp.zoom > 0 ? vp.zoom : 1
    const viewW = 1200 / zoom
    const viewH = 750 / zoom
    // preserveAspectRatio="xMinYMid meet": uniform scale fits both axes.
    const scale = Math.min(rect.width / viewW, rect.height / viewH)
    const offsetX = (rect.width - viewW * scale) / 2
    const offsetY = (rect.height - viewH * scale) / 2
    return { x: offsetX + (x - vp.x) * scale, y: offsetY + (y - vp.y) * scale }
  }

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
        <span className={`text-xs ${liveConnected ? 'text-emerald-600' : 'text-amber-600'}`}>
          {liveConnected ? '● Live' : '○ Realtime offline'}
        </span>
        <span className="text-xs text-slate-500">
          {lag > 0 ? `Syncing… ${lag} pending` : saveStatus}
        </span>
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
          <div className="relative overflow-hidden rounded border border-slate-200 bg-white">
            <DiagramCanvas
              content={content}
              editable={editable}
              selectedId={selectedId}
              onSelect={setSelectedId}
              onObjectChange={handleObjectChange}
              onObjectDragMove={handleObjectDragMove}
              onDragStart={handleDragStart}
              onDragGhost={handleDragGhost}
              onDragEnd={handleDragEnd}
              dragSessionRef={dragSessionRef}
              onCanvasClick={() => undefined}
              connectMode={connectMode}
              onConnectPick={handleConnectPick}
              svgRef={svgRef}
              onCursorMove={handleCursorMove}
            />
            <CursorOverlay
              store={cursorStoreRef.current}
              toScreen={toScreen}
              viewportKey={`${content.viewport.x},${content.viewport.y},${content.viewport.zoom}`}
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
                  People here now ({peopleList.length})
                </h3>
                {peopleList.length === 0 ? (
                  <p className="text-xs text-slate-500">No presence info yet. Realtime may be offline.</p>
                ) : (
                  <ul className="space-y-1.5">
                    {peopleList.map((p) => (
                      <li key={p.key} className="flex items-center gap-2 rounded border border-slate-100 px-2 py-1.5">
                        <span className="text-xs font-medium">
                          {p.name}
                          {p.isMe ? ' (you)' : ''}
                        </span>
                        <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] uppercase">{p.role}</span>
                        <span className="ml-auto text-[10px] text-slate-400">{p.status}</span>
                      </li>
                    ))}
                  </ul>
                )}
                <p className="mt-2 text-[11px] text-slate-400">Live presence via Yjs Awareness. Colored dots on the canvas are collaborators’ cursors and drags.</p>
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
                      <p className="mt-1 text-[11px] text-slate-400">
                        They will receive a sharing email. Existing users get access immediately; new emails receive an invitation link.
                      </p>
                    </div>
                    <div>
                      <h4 className="mb-1 text-xs font-medium">Existing access</h4>
                      {accessList.length === 0 ? (
                        <p className="text-xs text-slate-500">No shared users yet.</p>
                      ) : (
                        <ul className="space-y-1.5">
                          {accessList.map((a) => (
                            <li key={a.accessId} className="rounded border border-slate-100 px-2 py-1.5 text-xs">
                              <div className="flex items-center justify-between gap-2">
                                <span className="font-medium">{a.fullName || a.email}</span>
                                <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] text-slate-600">{a.status}</span>
                              </div>
                              {a.fullName && <div className="text-slate-500">{a.email}</div>}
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
                      <h4 className="mb-1 text-xs font-medium">General invite link or code</h4>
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
                      <p className="mt-1 text-[11px] text-slate-400">
                        General invitations do not grant access until the recipient opens the link or enters the code.
                      </p>
                      {activeShareToken ? (
                        <div className="mt-2 space-y-1.5">
                          <input className="w-full rounded border px-2 py-1 text-xs" readOnly value={shareUrl()} />
                          <input className="w-full rounded border px-2 py-1 font-mono text-xs" readOnly value={activeShareToken} />
                          <div className="flex gap-1.5">
                            <button type="button" className="rounded border px-2 py-1 text-xs" onClick={() => void handleCopyShare()}>
                              Copy link
                            </button>
                            <button type="button" className="rounded border px-2 py-1 text-xs" onClick={() => void handleCopyInviteCode()}>
                              Copy code
                            </button>
                            <button type="button" className="rounded border border-red-200 px-1.5 py-0.5 text-red-600" onClick={() => void handleDeleteShareLink()}>
                              Revoke
                            </button>
                          </div>
                          <p className="text-[11px] text-slate-400">Permission: {activeSharePermission}</p>
                        </div>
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
                            <div className="font-medium">
                              v{v.versionNumber}
                              {v.source ? <span className="ml-1.5 rounded bg-slate-100 px-1 py-0.5 text-[10px] uppercase">{v.source.replace('_', ' ')}</span> : null}
                            </div>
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
