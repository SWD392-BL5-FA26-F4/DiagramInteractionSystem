export function safeReturnTo(value: string | null | undefined, fallback = '/workspace'): string {
  if (!value) return fallback
  return value.startsWith('/') && !value.startsWith('//') ? value : fallback
}

export function loginPath(returnTo?: string): string {
  return returnTo ? `/login?returnTo=${encodeURIComponent(returnTo)}` : '/login'
}

export function registerPath(returnTo?: string): string {
  return returnTo ? `/register?returnTo=${encodeURIComponent(returnTo)}` : '/register'
}
