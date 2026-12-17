import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { apiErrorMessage, login } from '../api/client'
import { useAuthStore } from '../store/authStore'
import { registerPath, safeReturnTo } from '../navigation/returnTo'

export default function LoginPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const returnTo = safeReturnTo(searchParams.get('returnTo'))
  const setSession = useAuthStore((s) => s.setSession)
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const { token, user } = await login(email.trim(), password)
      if (!token) throw new Error('Server did not return an access token')
      setSession(token, user)
      navigate(returnTo, { replace: true })
    } catch (err) {
      setError(apiErrorMessage(err, 'Invalid email or password'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-slate-100 p-4">
      <form onSubmit={onSubmit} className="w-full max-w-sm space-y-4 rounded bg-white p-6 shadow">
        <h1 className="text-xl font-semibold">Login</h1>
        {error && <p className="text-sm text-red-600">{error}</p>}
        <label className="block text-sm">
          Email
          <input
            className="mt-1 w-full rounded border px-3 py-2"
            type="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </label>
        <label className="block text-sm">
          Password
          <input
            className="mt-1 w-full rounded border px-3 py-2"
            type="password"
            required
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </label>
        <button
          disabled={busy}
          className="w-full rounded bg-slate-900 px-3 py-2 text-white disabled:opacity-50"
          type="submit"
        >
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
        <button
          className="w-full rounded border border-slate-300 bg-white px-3 py-2 font-medium text-slate-700 disabled:opacity-50"
          type="button"
          disabled={busy}
          onClick={() => window.location.assign(`/api/auth/google/start?returnTo=${encodeURIComponent(returnTo)}`)}
        >
          Continue with Google
        </button>
        <p className="text-center text-sm">
          <Link className="underline" to="/forgot-password">
            Forgot password?
          </Link>
        </p>
        <p className="text-sm">
          No account?{' '}
          <Link className="underline" to={registerPath(returnTo)}>
            Register
          </Link>
        </p>
      </form>
    </main>
  )
}
