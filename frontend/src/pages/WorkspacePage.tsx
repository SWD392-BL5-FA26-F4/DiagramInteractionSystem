import { useCallback, useEffect, useState, type ChangeEvent, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  apiErrorMessage,
  createDiagram,
  deleteDiagram,
  fetchDiagramTypes,
  fetchMe,
  importDiagram,
  listDiagrams,
  logout,
  redeemShareToken,
  type DiagramSummary,
  type DiagramTypeDef,
} from '../api/client'
import { FALLBACK_TYPES } from '../editor/registry'
import { useAuthStore } from '../store/authStore'

const ROLE_BADGE_CLASSES: Record<string, string> = {
  OWNER: 'bg-amber-100 text-amber-800',
  EDITOR: 'bg-blue-100 text-blue-800',
  VIEWER: 'bg-slate-200 text-slate-700',
}

type WorkspaceTab = 'MINE' | 'SHARED'

function formatDate(value: string): string {
  const d = new Date(value)
  return Number.isNaN(d.getTime()) ? value : d.toLocaleString()
}

interface ParsedImport {
  content: string
  declaredType: string | null
}

/** Accepts a raw content object or a wrapper `{ content: string | object }`. */
function parseImportText(text: string): ParsedImport {
  const parsed: unknown = JSON.parse(text)
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw new Error('File does not contain a diagram object')
  }
  const obj = parsed as Record<string, unknown>
  const declaredType = typeof obj.diagramType === 'string' ? obj.diagramType : null
  if ('content' in obj) {
    const content = obj.content
    if (typeof content === 'string') return { content, declaredType }
    if (content && typeof content === 'object') return { content: JSON.stringify(content), declaredType }
    throw new Error('Wrapper "content" must be a string or an object')
  }
  return { content: JSON.stringify(obj), declaredType }
}

export default function WorkspacePage() {
  const navigate = useNavigate()
  const user = useAuthStore((s) => s.user)
  const setUser = useAuthStore((s) => s.setUser)
  const clear = useAuthStore((s) => s.clear)

  const [types, setTypes] = useState<DiagramTypeDef[]>(FALLBACK_TYPES)
  const [diagrams, setDiagrams] = useState<DiagramSummary[]>([])
  const [activeTab, setActiveTab] = useState<WorkspaceTab>('MINE')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [joinCode, setJoinCode] = useState('')
  const [joining, setJoining] = useState(false)
  const [joinNotice, setJoinNotice] = useState<string | null>(null)

  const [searchInput, setSearchInput] = useState('')
  const [debouncedSearch, setDebouncedSearch] = useState('')

  const [showCreate, setShowCreate] = useState(false)
  const [newName, setNewName] = useState('')
  const [newDescription, setNewDescription] = useState('')
  const [createType, setCreateType] = useState('')
  const [creating, setCreating] = useState(false)

  const [importType, setImportType] = useState('')
  const [importing, setImporting] = useState(false)

  useEffect(() => {
    if (!user) void fetchMe().then(setUser).catch(() => undefined)
  }, [user, setUser])

  // Load diagram types once; fall back to the offline registry on error.
  useEffect(() => {
    let cancelled = false
    void (async () => {
      try {
        const fetched = await fetchDiagramTypes()
        const list = fetched && fetched.length > 0 ? fetched : FALLBACK_TYPES
        if (cancelled) return
        setTypes(list)
        const first = list[0]?.typeId ?? ''
        setCreateType((prev) => prev || first)
        setImportType((prev) => prev || first)
      } catch {
        if (cancelled) return
        setTypes(FALLBACK_TYPES)
        const first = FALLBACK_TYPES[0]?.typeId ?? ''
        setCreateType((prev) => prev || first)
        setImportType((prev) => prev || first)
      }
    })()
    return () => {
      cancelled = true
    }
  }, [])

  // Debounce the search box (300ms).
  useEffect(() => {
    const timer = setTimeout(() => setDebouncedSearch(searchInput.trim()), 300)
    return () => clearTimeout(timer)
  }, [searchInput])

  const loadDiagrams = useCallback(async (search: string) => {
    setLoading(true)
    setError(null)
    try {
      const list = await listDiagrams(search || undefined)
      setDiagrams(list)
    } catch (err) {
      setError(apiErrorMessage(err, 'Failed to load diagrams'))
      setDiagrams([])
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadDiagrams(debouncedSearch)
  }, [debouncedSearch, loadDiagrams])

  const onLogout = useCallback(async () => {
    await logout()
    clear()
    navigate('/login', { replace: true })
  }, [clear, navigate])

  async function onCreate(e: FormEvent) {
    e.preventDefault()
    const name = newName.trim()
    if (!name) return
    const diagramType = createType || types[0]?.typeId || FALLBACK_TYPES[0]!.typeId
    setCreating(true)
    setError(null)
    try {
      const created = await createDiagram({ name, description: newDescription.trim(), diagramType })
      navigate(`/diagrams/${created.diagramId}`)
    } catch (err) {
      setError(apiErrorMessage(err, 'Failed to create diagram'))
      setCreating(false)
    }
  }

  async function onImportFile(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file) return
    setImporting(true)
    setError(null)
    try {
      const text = await file.text()
      let parsed: ParsedImport
      try {
        parsed = parseImportText(text)
      } catch {
        throw new Error('Could not parse the selected file as a diagram JSON')
      }
      const supported =
        parsed.declaredType && types.some((t) => t.typeId === parsed.declaredType)
          ? parsed.declaredType
          : null
      const diagramType = supported || importType || types[0]?.typeId || FALLBACK_TYPES[0]!.typeId
      const baseName = file.name.replace(/\.[^/.]+$/, '').trim()
      const created = await importDiagram({
        name: baseName || 'Imported diagram',
        description: '',
        diagramType,
        content: parsed.content,
      })
      navigate(`/diagrams/${created.diagramId}`)
    } catch (err) {
      setError(apiErrorMessage(err, 'Failed to import diagram'))
      setImporting(false)
    }
  }

  async function onDelete(diagram: DiagramSummary) {
    if (!window.confirm(`Delete diagram "${diagram.name}"? This cannot be undone.`)) return
    setError(null)
    try {
      await deleteDiagram(diagram.diagramId)
      await loadDiagrams(debouncedSearch)
    } catch (err) {
      setError(apiErrorMessage(err, 'Failed to delete diagram'))
    }
  }

  async function onJoinByCode(e: FormEvent) {
    e.preventDefault()
    const code = joinCode.trim()
    if (!code) return
    setJoining(true)
    setError(null)
    setJoinNotice(null)
    try {
      const result = await redeemShareToken(code)
      setJoinCode('')
      setActiveTab('SHARED')
      setJoinNotice(`Invite redeemed with ${result.myRole} access.`)
      await loadDiagrams(debouncedSearch)
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not redeem invite code'))
    } finally {
      setJoining(false)
    }
  }

  const typeNameById = new Map(types.map((t) => [t.typeId, t.name]))
  const myDiagrams = diagrams.filter((d) => d.myRole === 'OWNER')
  const sharedDiagrams = diagrams.filter((d) => d.myRole !== 'OWNER')
  const visibleDiagrams = activeTab === 'MINE' ? myDiagrams : sharedDiagrams

  return (
    <main className="mx-auto max-w-5xl p-6">
      <header className="flex items-center justify-between">
        <h1 className="text-xl font-semibold">Diagram Interaction System</h1>
        <div className="flex items-center gap-3 text-sm">
          <span>{user?.fullName ?? user?.email ?? ''}</span>
          <button className="rounded border px-3 py-1" onClick={onLogout} type="button">
            Logout
          </button>
        </div>
      </header>

      {error && (
        <p className="mt-4 rounded border border-red-300 bg-red-50 px-3 py-2 text-sm text-red-700" role="alert">
          {error}
        </p>
      )}
      {joinNotice && (
        <p className="mt-4 rounded border border-emerald-300 bg-emerald-50 px-3 py-2 text-sm text-emerald-700" role="status">
          {joinNotice}
        </p>
      )}

      <section className="mt-6 flex flex-wrap items-center gap-3">
        <input
          className="w-full max-w-sm rounded border bg-white px-3 py-2 text-sm"
          type="search"
          placeholder="Search diagrams..."
          value={searchInput}
          onChange={(e) => setSearchInput(e.target.value)}
          aria-label="Search diagrams"
        />
        <button
          className="rounded bg-slate-900 px-3 py-2 text-sm text-white"
          type="button"
          onClick={() => setShowCreate((v) => !v)}
        >
          {showCreate ? 'Cancel' : 'New diagram'}
        </button>
        <label className="flex items-center gap-2 text-sm">
          <span className="text-slate-600">Import type:</span>
          <select
            className="rounded border bg-white px-2 py-2 text-sm"
            value={importType}
            onChange={(e) => setImportType(e.target.value)}
          >
            {types.map((t) => (
              <option key={t.typeId} value={t.typeId}>
                {t.name}
              </option>
            ))}
          </select>
        </label>
        <label className="text-sm">
          <span className="sr-only">Import diagram JSON</span>
          <input
            className="block text-sm"
            type="file"
            accept=".json,application/json"
            disabled={importing}
            onChange={onImportFile}
          />
        </label>
        <form className="flex items-center gap-2" onSubmit={onJoinByCode}>
          <input
            className="rounded border bg-white px-3 py-2 text-sm"
            placeholder="Invite code"
            value={joinCode}
            onChange={(e) => setJoinCode(e.target.value)}
            aria-label="Invite code"
          />
          <button
            className="rounded border border-slate-300 px-3 py-2 text-sm disabled:opacity-50"
            type="submit"
            disabled={joining || !joinCode.trim()}
          >
            {joining ? 'Joining…' : 'Join'}
          </button>
        </form>
        {importing && <span className="text-sm text-slate-600">Importing…</span>}
      </section>

      {showCreate && (
        <form onSubmit={onCreate} className="mt-4 space-y-3 rounded bg-white p-4 shadow">
          <h2 className="text-base font-semibold">Create diagram</h2>
          <label className="block text-sm">
            Name
            <input
              className="mt-1 w-full rounded border px-3 py-2"
              type="text"
              required
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
            />
          </label>
          <label className="block text-sm">
            Description
            <textarea
              className="mt-1 w-full rounded border px-3 py-2"
              rows={2}
              value={newDescription}
              onChange={(e) => setNewDescription(e.target.value)}
            />
          </label>
          <label className="block text-sm">
            Diagram type
            <select
              className="mt-1 w-full rounded border bg-white px-3 py-2"
              value={createType}
              onChange={(e) => setCreateType(e.target.value)}
            >
              {types.map((t) => (
                <option key={t.typeId} value={t.typeId}>
                  {t.name}
                </option>
              ))}
            </select>
          </label>
          <button
            disabled={creating}
            className="rounded bg-slate-900 px-4 py-2 text-sm text-white disabled:opacity-50"
            type="submit"
          >
            {creating ? 'Creating…' : 'Create diagram'}
          </button>
        </form>
      )}

      <div className="mt-6 flex gap-1 border-b border-slate-200" role="tablist" aria-label="Workspace diagrams">
        <button
          className={`px-4 py-2 text-sm font-medium ${activeTab === 'MINE' ? 'border-b-2 border-slate-900 text-slate-900' : 'text-slate-500'}`}
          type="button"
          role="tab"
          aria-selected={activeTab === 'MINE'}
          onClick={() => setActiveTab('MINE')}
        >
          My diagrams ({myDiagrams.length})
        </button>
        <button
          className={`px-4 py-2 text-sm font-medium ${activeTab === 'SHARED' ? 'border-b-2 border-slate-900 text-slate-900' : 'text-slate-500'}`}
          type="button"
          role="tab"
          aria-selected={activeTab === 'SHARED'}
          onClick={() => setActiveTab('SHARED')}
        >
          Shared with me ({sharedDiagrams.length})
        </button>
      </div>

      <section className="mt-4">
        {loading ? (
          <p className="text-sm text-slate-600">Loading diagrams…</p>
        ) : visibleDiagrams.length === 0 ? (
          <p className="rounded bg-white p-6 text-center text-sm text-slate-600 shadow">
            {activeTab === 'MINE'
              ? 'No owned diagrams found. Create a new diagram or import one to get started.'
              : 'No shared diagrams yet. Open a share link or enter an invite code.'}
          </p>
        ) : (
          <ul className="grid gap-3 sm:grid-cols-2">
            {visibleDiagrams.map((d) => (
              <li key={d.diagramId} className="rounded bg-white p-4 shadow">
                <div className="flex items-start justify-between gap-2">
                  <h3 className="font-medium">{d.name}</h3>
                  <span
                    className={`shrink-0 rounded px-2 py-0.5 text-xs font-medium ${
                      ROLE_BADGE_CLASSES[d.myRole] ?? 'bg-slate-200 text-slate-700'
                    }`}
                  >
                    {d.myRole}
                  </span>
                </div>
                {d.description && <p className="mt-1 text-sm text-slate-600">{d.description}</p>}
                <div className="mt-2 flex flex-wrap items-center gap-2 text-xs">
                  <span className="rounded bg-slate-100 px-2 py-0.5 text-slate-700">
                    {typeNameById.get(d.diagramType) ?? d.diagramType}
                  </span>
                  <span className="text-slate-500">Updated {formatDate(d.updatedAt)}</span>
                </div>
                <div className="mt-3 flex items-center gap-2">
                  <Link
                    className="rounded bg-slate-900 px-3 py-1.5 text-sm text-white"
                    to={`/diagrams/${d.diagramId}`}
                  >
                    Open
                  </Link>
                  {d.myRole === 'OWNER' && (
                    <button
                      className="rounded border border-red-300 px-3 py-1.5 text-sm text-red-700"
                      type="button"
                      onClick={() => void onDelete(d)}
                    >
                      Delete
                    </button>
                  )}
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>
    </main>
  )
}
