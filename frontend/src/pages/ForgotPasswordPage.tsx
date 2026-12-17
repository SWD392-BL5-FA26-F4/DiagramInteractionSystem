import { useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { apiErrorMessage, forgotPassword, resetPassword } from '../api/client'

export default function ForgotPasswordPage() {
  const [searchParams] = useSearchParams()
  const [email, setEmail] = useState(searchParams.get('email') ?? '')
  const [code, setCode] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [codeSent, setCodeSent] = useState(false)
  const [completed, setCompleted] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function onRequestCode(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await forgotPassword(email.trim())
      setCodeSent(true)
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not send the reset code'))
    } finally {
      setBusy(false)
    }
  }

  async function onResetPassword(e: FormEvent) {
    e.preventDefault()
    if (newPassword !== confirmPassword) {
      setError('New passwords do not match')
      return
    }
    setBusy(true)
    setError(null)
    try {
      await resetPassword(email.trim(), code.trim().toUpperCase(), newPassword)
      setCompleted(true)
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not reset the password'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-slate-100 p-4">
      <div className="w-full max-w-sm space-y-4 rounded bg-white p-6 shadow">
        <h1 className="text-xl font-semibold">Reset password</h1>
        {error && <p className="text-sm text-red-600" role="alert">{error}</p>}

        {completed ? (
          <div className="space-y-3 text-sm">
            <p className="text-emerald-700">Your password has been updated.</p>
            <Link className="inline-block underline" to="/login">Back to login</Link>
          </div>
        ) : (
          <>
            <form className="space-y-3" onSubmit={onRequestCode}>
              <label className="block text-sm">
                Account email
                <input
                  className="mt-1 w-full rounded border px-3 py-2"
                  type="email"
                  required
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                />
              </label>
              <button
                className="w-full rounded border border-slate-300 px-3 py-2 text-sm font-medium disabled:opacity-50"
                type="submit"
                disabled={busy}
              >
                {codeSent ? 'Send another code' : 'Send 6-character code'}
              </button>
            </form>

            {codeSent && (
              <form className="space-y-3 border-t border-slate-200 pt-4" onSubmit={onResetPassword}>
                <p className="text-sm text-slate-600">Enter the code sent to {email}.</p>
                <label className="block text-sm">
                  Reset code
                  <input
                    className="mt-1 w-full rounded border px-3 py-2 font-mono uppercase tracking-widest"
                    required
                    minLength={6}
                    maxLength={6}
                    value={code}
                    onChange={(e) => setCode(e.target.value)}
                  />
                </label>
                <label className="block text-sm">
                  New password
                  <input
                    className="mt-1 w-full rounded border px-3 py-2"
                    type="password"
                    required
                    minLength={6}
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                  />
                </label>
                <label className="block text-sm">
                  Confirm new password
                  <input
                    className="mt-1 w-full rounded border px-3 py-2"
                    type="password"
                    required
                    minLength={6}
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                  />
                </label>
                <button
                  className="w-full rounded bg-slate-900 px-3 py-2 text-sm text-white disabled:opacity-50"
                  type="submit"
                  disabled={busy}
                >
                  {busy ? 'Updating…' : 'Change password'}
                </button>
              </form>
            )}
          </>
        )}

        <p className="text-sm"><Link className="underline" to="/login">Back to login</Link></p>
      </div>
    </main>
  )
}
