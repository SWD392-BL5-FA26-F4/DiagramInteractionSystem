import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { fetchMe } from '../api/client'
import { safeReturnTo } from '../navigation/returnTo'
import { useAuthStore } from '../store/authStore'

export default function OAuthCallbackPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const setSession = useAuthStore((s) => s.setSession)
  const setUser = useAuthStore((s) => s.setUser)
  const [error, setError] = useState<string | null>(null)
  const handled = useRef(false)

  useEffect(() => {
    if (handled.current) return
    handled.current = true
    const oauthError = searchParams.get('error')
    const token = searchParams.get('token')
    const returnTo = safeReturnTo(searchParams.get('returnTo'))
    if (oauthError) {
      setError(oauthError)
      return
    }
    if (!token) {
      setError('Google sign-in did not return an access token.')
      return
    }
    setSession(token, null)
    void fetchMe()
      .then((user) => {
        setUser(user)
        navigate(returnTo, { replace: true })
      })
      .catch(() => setError('Could not load your account after Google sign-in.'))
  }, [navigate, searchParams, setSession, setUser])

  return (
    <main className="flex min-h-screen items-center justify-center bg-slate-100 p-4">
      <div className="w-full max-w-sm rounded bg-white p-6 text-center shadow">
        <h1 className="text-xl font-semibold">Google sign-in</h1>
        {error ? (
          <>
            <p className="mt-3 text-sm text-red-600" role="alert">{error}</p>
            <Link className="mt-4 inline-block underline" to="/login">Back to login</Link>
          </>
        ) : (
          <p className="mt-3 text-sm text-slate-600">Finishing sign-in…</p>
        )}
      </div>
    </main>
  )
}
