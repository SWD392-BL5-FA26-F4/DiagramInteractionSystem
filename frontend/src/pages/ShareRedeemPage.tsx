import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { apiErrorMessage, redeemShareToken } from '../api/client'
import { useAuthStore } from '../store/authStore'

/** Redeeming a share link requires login (DEC-04); redemption is explicit (button), not automatic. */
export default function ShareRedeemPage() {
  const { token } = useParams<{ token: string }>()
  const navigate = useNavigate()
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function onRedeem() {
    if (!token) return
    setBusy(true)
    setError(null)
    try {
      const result = await redeemShareToken(token)
      navigate(`/diagrams/${result.diagramId}`)
    } catch (err) {
      setError(apiErrorMessage(err, 'Failed to redeem share link'))
      setBusy(false)
    }
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-slate-100 p-4">
      <div className="w-full max-w-sm space-y-4 rounded bg-white p-6 text-center shadow">
        <h1 className="text-xl font-semibold">Shared diagram</h1>
        {error && (
          <p className="rounded border border-red-300 bg-red-50 px-3 py-2 text-sm text-red-700" role="alert">
            {error}
          </p>
        )}
        {isAuthenticated ? (
          <>
            <p className="text-sm text-slate-600">
              Click below to request access to this shared diagram and open it.
            </p>
            <button
              className="w-full rounded bg-slate-900 px-4 py-2 text-white disabled:opacity-50"
              type="button"
              disabled={busy || !token}
              onClick={onRedeem}
            >
              {busy ? 'Redeeming…' : 'Redeem share link'}
            </button>
          </>
        ) : (
          <>
            <p className="text-sm text-slate-600">
              You need to log in to access this shared diagram. After logging in, come back to this link and redeem
              it.
            </p>
            <p className="text-sm">
              <Link className="underline" to="/login">
                Go to login
              </Link>{' '}
              or{' '}
              <Link className="underline" to="/register">
                register
              </Link>
            </p>
          </>
        )}
      </div>
    </main>
  )
}
