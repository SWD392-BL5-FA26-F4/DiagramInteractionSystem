import axios from 'axios'
import type { AxiosResponse } from 'axios'

export const TOKEN_KEY = 'accessToken'

export function getToken(): string | null {
  try {
    return localStorage.getItem(TOKEN_KEY)
  } catch {
    return null
  }
}

export function setToken(token: string | null): void {
  try {
    if (token) localStorage.setItem(TOKEN_KEY, token)
    else localStorage.removeItem(TOKEN_KEY)
  } catch {
    /* storage unavailable (privacy mode) - token just won't persist */
  }
}

export const api = axios.create({ baseURL: '' })

api.interceptors.request.use((config) => {
  const token = getToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status as number | undefined
    const url = String(error?.config?.url ?? '')
    const isAuthEndpoint = url.startsWith('/api/auth/')
    if (status === 401 && !isAuthEndpoint) {
      setToken(null)
      if (window.location.pathname !== '/login') window.location.assign('/login')
    }
    return Promise.reject(error)
  },
)

/** Envelope returned by the backend for every business endpoint. */
interface ApiEnvelope<T> {
  success: boolean
  data: T
  message?: string
}

/**
 * Unwraps a backend envelope `{success, data, message}`:
 * returns `data` on success, throws `Error(message)` when `success === false`.
 * Falls back to the raw body when no envelope is present (defensive).
 */
async function unwrap<T>(promise: Promise<AxiosResponse<ApiEnvelope<T>>>): Promise<T> {
  const { data } = await promise
  if (data && typeof data === 'object' && 'success' in data) {
    if (!data.success) throw new Error(data.message || 'Request failed')
    return data.data
  }
  return data as unknown as T
}

// ---------------------------------------------------------------------------
// Auth
// ---------------------------------------------------------------------------

export interface AuthUser {
  userId: string
  fullName: string
  email: string
  createdAt?: string
}

/** Backend auth payload is normalized here: accepts `accessToken` or `token`. */
export interface AuthResponse {
  accessToken?: string
  token?: string
  user?: AuthUser
}

/** Shape returned by `/api/users/me` (`userId` already matches AuthUser). */
interface UserDto {
  userId: string
  fullName: string
  email: string
  createdAt?: string
}

export function normalizeAuth(res: AuthResponse): { token: string; user: AuthUser | null } {
  return { token: res.accessToken ?? res.token ?? '', user: res.user ?? null }
}

export async function login(email: string, password: string): Promise<{ token: string; user: AuthUser | null }> {
  const data = await unwrap<AuthResponse>(api.post<ApiEnvelope<AuthResponse>>('/api/auth/login', { email, password }))
  return normalizeAuth(data)
}

export async function register(
  fullName: string,
  email: string,
  password: string,
): Promise<{ token: string; user: AuthUser | null }> {
  const data = await unwrap<AuthResponse>(
    api.post<ApiEnvelope<AuthResponse>>('/api/auth/register', { fullName, email, password }),
  )
  return normalizeAuth(data)
}

export async function fetchMe(): Promise<AuthUser> {
  const dto = await unwrap<UserDto>(api.get<ApiEnvelope<UserDto>>('/api/users/me'))
  return { userId: dto.userId, fullName: dto.fullName, email: dto.email, createdAt: dto.createdAt }
}

export async function logout(): Promise<void> {
  try {
    await api.post('/api/auth/logout')
  } catch {
    /* stateless JWT: client-side discard is sufficient */
  }
}

export async function forgotPassword(email: string): Promise<void> {
  await unwrap<unknown>(api.post<ApiEnvelope<unknown>>('/api/auth/password/forgot', { email }))
}

export async function resetPassword(email: string, code: string, newPassword: string): Promise<void> {
  await unwrap<unknown>(api.post<ApiEnvelope<unknown>>('/api/auth/password/reset', { email, code, newPassword }))
}

export function apiErrorMessage(error: unknown, fallback = 'Request failed'): string {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as { message?: string; error?: string } | undefined
    return data?.message ?? data?.error ?? error.message ?? fallback
  }
  return error instanceof Error ? error.message : fallback
}

// ---------------------------------------------------------------------------
// Diagram types / diagrams
// ---------------------------------------------------------------------------

export interface DiagramTypeDef {
  typeId: string
  name: string
  description: string
  supportedShapes: string[]
  supportedConnectors: string[]
  defaultShapeType: string
  defaultConnectorKind: string
  allowSelfLoop: boolean
}

export interface DiagramSummary {
  diagramId: string
  name: string
  description: string
  diagramType: string
  ownerId: string
  myRole: string
  allowEditorSnapshot: boolean
  allowEditorRestore: boolean
  currentVersionId: string | null
  createdAt: string
  updatedAt: string
}

export interface DiagramDetail extends DiagramSummary {
  content: string
  shareToken: string | null
  sharePermission: string | null
  shareExpiresAt: string | null
  isOwner: boolean
  /** Authoritative monotonic sequence (master v1.2 §7.3). */
  serverSeq: number
  /** Last seq persisted to DB by FlushScheduler. */
  lastFlushedSeq: number
  /** JPA @Version guard for whole-content checkpoints. */
  objectVersion: number | null
}

export interface AccessEntry {
  accessId: string
  diagramId: string
  userId: string | null
  fullName: string
  email: string
  permission: string
  grantedAt: string
  status: 'ACTIVE' | 'PENDING' | 'ACCEPTED' | 'REVOKED'
}

export interface ShareLink {
  token: string
  permission: string
  expiresAt: string
  sharePath: string
}

export interface RedeemResult {
  diagramId: string
  permission: string
  myRole: string
}

export interface VersionSummary {
  versionId: string
  diagramId: string
  versionNumber: number
  description: string
  createdBy: string
  createdByName: string
  createdAt: string
  /** MANUAL | FINAL_FLUSH | RESTORE (master v1.2 §5.4). */
  source?: string
  sessionId?: string | null
  serverSeq?: number
}

export interface VersionDetail extends VersionSummary {
  snapshot: string
}

export interface ChangedObject {
  objectId: string
  before: unknown
  after: unknown
  changedFields: string[]
}

export interface CompareResult {
  from: VersionSummary
  to: VersionSummary
  addedObjectIds: string[]
  removedObjectIds: string[]
  changed: ChangedObject[]
  sameSchemaVersion: boolean
}

export interface Participant {
  participantId: string
  sessionId: string
  userId: string
  fullName: string
  role: string
  connectionStatus: string
  joinedAt: string
  leftAt: string | null
}

export interface SessionInfo {
  sessionId: string
  diagramId: string
  status: string
  startedAt: string
  endedAt: string | null
  participants: Participant[]
}

export interface ExportData {
  diagramId: string
  name: string
  diagramType: string
  content: string
}

export function fetchDiagramTypes(): Promise<DiagramTypeDef[]> {
  return unwrap<DiagramTypeDef[]>(api.get<ApiEnvelope<DiagramTypeDef[]>>('/api/diagram-types'))
}

export function fetchDiagramType(id: string): Promise<DiagramTypeDef> {
  return unwrap<DiagramTypeDef>(api.get<ApiEnvelope<DiagramTypeDef>>(`/api/diagram-types/${encodeURIComponent(id)}`))
}

export function listDiagrams(search?: string): Promise<DiagramSummary[]> {
  return unwrap<DiagramSummary[]>(
    api.get<ApiEnvelope<DiagramSummary[]>>('/api/diagrams', { params: search ? { search } : undefined }),
  )
}

export function createDiagram(payload: {
  name: string
  description: string
  diagramType: string
}): Promise<DiagramDetail> {
  return unwrap<DiagramDetail>(api.post<ApiEnvelope<DiagramDetail>>('/api/diagrams', payload))
}

export function getDiagram(id: string): Promise<DiagramDetail> {
  return unwrap<DiagramDetail>(api.get<ApiEnvelope<DiagramDetail>>(`/api/diagrams/${encodeURIComponent(id)}`))
}

export function updateDiagram(
  id: string,
  payload: { name: string; description: string },
): Promise<DiagramDetail> {
  return unwrap<DiagramDetail>(api.put<ApiEnvelope<DiagramDetail>>(`/api/diagrams/${encodeURIComponent(id)}`, payload))
}

/**
 * Whole-content checkpoint (NON-realtime path only, master §7.4): must carry
 * expectedVersion + expectedServerSeq; mismatch -> 409. Banned while a session
 * is ACTIVE — realtime edits go through the Yjs sidecar instead.
 */
export function saveDiagramContentChecked(
  id: string,
  content: string,
  expectedVersion: number | null,
  expectedServerSeq: number | null,
): Promise<DiagramDetail> {
  return unwrap<DiagramDetail>(
    api.put<ApiEnvelope<DiagramDetail>>(`/api/diagrams/${encodeURIComponent(id)}/content`, {
      content,
      expectedVersion,
      expectedServerSeq,
    }),
  )
}

/** @deprecated Whole-doc writes without a version check are rejected (409) while ACTIVE. */
export function saveDiagramContent(id: string, content: string): Promise<DiagramDetail> {
  return saveDiagramContentChecked(id, content, null, null)
}

export async function deleteDiagram(id: string): Promise<void> {
  await unwrap<unknown>(api.delete<ApiEnvelope<unknown>>(`/api/diagrams/${encodeURIComponent(id)}`))
}

export function importDiagram(payload: {
  name: string
  description: string
  diagramType: string
  content: string
}): Promise<DiagramDetail> {
  return unwrap<DiagramDetail>(api.post<ApiEnvelope<DiagramDetail>>('/api/diagrams/import', payload))
}

export function exportDiagram(id: string): Promise<ExportData> {
  return unwrap<ExportData>(
    api.get<ApiEnvelope<ExportData>>(`/api/diagrams/${encodeURIComponent(id)}/export`, {
      params: { format: 'JSON' },
    }),
  )
}

export function updateDiagramSettings(
  id: string,
  payload: { allowEditorSnapshot?: boolean; allowEditorRestore?: boolean },
): Promise<DiagramDetail> {
  return unwrap<DiagramDetail>(
    api.patch<ApiEnvelope<DiagramDetail>>(`/api/diagrams/${encodeURIComponent(id)}/settings`, payload),
  )
}

// ---------------------------------------------------------------------------
// Sharing / access
// ---------------------------------------------------------------------------

export function listAccess(id: string): Promise<AccessEntry[]> {
  return unwrap<AccessEntry[]>(api.get<ApiEnvelope<AccessEntry[]>>(`/api/diagrams/${encodeURIComponent(id)}/access`))
}

export function grantAccess(id: string, email: string, permission: string): Promise<AccessEntry> {
  return unwrap<AccessEntry>(
    api.post<ApiEnvelope<AccessEntry>>(`/api/diagrams/${encodeURIComponent(id)}/access`, { email, permission }),
  )
}

export function changeAccess(id: string, accessId: string, permission: string): Promise<AccessEntry> {
  return unwrap<AccessEntry>(
    api.put<ApiEnvelope<AccessEntry>>(
      `/api/diagrams/${encodeURIComponent(id)}/access/${encodeURIComponent(accessId)}`,
      { permission },
    ),
  )
}

export async function revokeAccess(id: string, accessId: string): Promise<void> {
  await unwrap<unknown>(
    api.delete<ApiEnvelope<unknown>>(
      `/api/diagrams/${encodeURIComponent(id)}/access/${encodeURIComponent(accessId)}`,
    ),
  )
}

export function createShareLink(id: string, permission: string, expiresInHours?: number): Promise<ShareLink> {
  return unwrap<ShareLink>(
    api.post<ApiEnvelope<ShareLink>>(`/api/diagrams/${encodeURIComponent(id)}/share-link`, {
      permission,
      ...(expiresInHours !== undefined ? { expiresInHours } : {}),
    }),
  )
}

export async function deleteShareLink(id: string): Promise<void> {
  await unwrap<unknown>(api.delete<ApiEnvelope<unknown>>(`/api/diagrams/${encodeURIComponent(id)}/share-link`))
}

export function redeemShareToken(token: string): Promise<RedeemResult> {
  return unwrap<RedeemResult>(api.post<ApiEnvelope<RedeemResult>>('/api/share/redeem', { token }))
}

export function redeemInvitation(token: string): Promise<RedeemResult> {
  return unwrap<RedeemResult>(api.post<ApiEnvelope<RedeemResult>>('/api/share/invitation', { token }))
}

// ---------------------------------------------------------------------------
// Versions
// ---------------------------------------------------------------------------

export function listVersions(id: string): Promise<VersionSummary[]> {
  return unwrap<VersionSummary[]>(
    api.get<ApiEnvelope<VersionSummary[]>>(`/api/diagrams/${encodeURIComponent(id)}/versions`),
  )
}

export function getVersion(id: string, versionId: string): Promise<VersionDetail> {
  return unwrap<VersionDetail>(
    api.get<ApiEnvelope<VersionDetail>>(
      `/api/diagrams/${encodeURIComponent(id)}/versions/${encodeURIComponent(versionId)}`,
    ),
  )
}

export function createSnapshot(id: string, description?: string): Promise<VersionSummary> {
  return unwrap<VersionSummary>(
    api.post<ApiEnvelope<VersionSummary>>(`/api/diagrams/${encodeURIComponent(id)}/versions`, { description }),
  )
}

export function compareVersions(id: string, from: string, to: string): Promise<CompareResult> {
  return unwrap<CompareResult>(
    api.get<ApiEnvelope<CompareResult>>(`/api/diagrams/${encodeURIComponent(id)}/versions/compare`, {
      params: { from, to },
    }),
  )
}

export function restoreVersion(id: string, versionId: string): Promise<VersionSummary> {
  return unwrap<VersionSummary>(
    api.post<ApiEnvelope<VersionSummary>>(
      `/api/diagrams/${encodeURIComponent(id)}/versions/${encodeURIComponent(versionId)}/restore`,
    ),
  )
}

// ---------------------------------------------------------------------------
// Collaboration sessions
// ---------------------------------------------------------------------------

/** Backend join payload (JoinResponse): session handle + authoritative seqs. */
export interface JoinResult {
  sessionId: string
  participantId: string
  role: string
  status: string
  serverSeq: number
  lastFlushedSeq: number
}

export function joinSession(id: string): Promise<JoinResult> {
  return unwrap<JoinResult>(api.post<ApiEnvelope<JoinResult>>(`/api/diagrams/${encodeURIComponent(id)}/sessions/join`))
}

export async function leaveSession(id: string): Promise<void> {
  await unwrap<unknown>(api.post<ApiEnvelope<unknown>>(`/api/diagrams/${encodeURIComponent(id)}/sessions/leave`))
}

export function getActiveSession(id: string): Promise<SessionInfo | null> {
  return unwrap<SessionInfo | null>(api.get<ApiEnvelope<SessionInfo | null>>(`/api/diagrams/${encodeURIComponent(id)}/sessions/active`))
}

export async function endSession(id: string): Promise<void> {
  await unwrap<unknown>(api.post<ApiEnvelope<unknown>>(`/api/diagrams/${encodeURIComponent(id)}/sessions/end`))
}

// ---------------------------------------------------------------------------
// Users
// ---------------------------------------------------------------------------

export function searchUsers(q: string): Promise<AuthUser[]> {
  return unwrap<AuthUser[]>(api.get<ApiEnvelope<AuthUser[]>>('/api/users/search', { params: { q } }))
}
