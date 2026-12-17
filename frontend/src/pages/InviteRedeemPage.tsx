import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { apiErrorMessage, redeemInvitation } from '../api/client'
import { loginPath, registerPath } from '../navigation/returnTo'
import { useAuthStore } from '../store/authStore'

export default function InviteRedeemPage() {
  const { token } = useParams<{ token: string }>()
  const navigate = useNavigate()
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const autoRedeemAttempted = useRef(false)
  const returnTo = token ? `/invite/${token}` : '/workspace'

  async function onRedeem() {
    if (!token) return
    setBusy(true)
    setError(null)
    try {
      const result = await redeemInvitation(token)
      navigate(`/diagrams/${result.diagramId}`)
    } catch (err) {
      setError(apiErrorMessage(err, 'Failed to accept invitation'))
      setBusy(false)
    }
  }

  useEffect(() => {
    if (!isAuthenticated || !token || autoRedeemAttempted.current) return
    autoRedeemAttempted.current = true
    void onRedeem()
  }, [isAuthenticated, token])

  return (
    <main className="flex min-h-screen items-center justify-center bg-slate-100 p-4">
      <div className="w-full max-w-sm space-y-4 rounded bg-white p-6 text-center shadow">
        <h1 className="text-xl font-semibold">Diagram invitation</h1>
        {error && (
          <p className="rounded border border-red-300 bg-red-50 px-3 py-2 text-sm text-red-700" role="alert">
            {error}
          </p>
        )}
        {isAuthenticated ? (
          <>
            <p className="text-sm text-slate-600">Accept this invitation to add the diagram to your workspace.</p>
            <button
              className="w-full rounded bg-slate-900 px-4 py-2 text-white disabled:opacity-50"
              type="button"
              disabled={busy || !token}
              onClick={() => void onRedeem()}
            >
              {busy ? 'Accepting…' : 'Accept invitation'}
            </button>
          </>
        ) : (
          <>
            <p className="text-sm text-slate-600">Sign in or register with the invited email address to accept.</p>
            <p className="text-sm">
              <Link className="underline" to={loginPath(returnTo)}>Go to login</Link>{' '}
              or <Link className="underline" to={registerPath(returnTo)}>register</Link>
            </p>
          </>
        )}
      </div>
    </main>
  )
}
