import { create } from 'zustand'
import { getToken, setToken, type AuthUser } from '../api/client'

interface AuthState {
  token: string | null
  user: AuthUser | null
  isAuthenticated: boolean
  setSession: (token: string, user: AuthUser | null) => void
  setUser: (user: AuthUser | null) => void
  clear: () => void
}

export const useAuthStore = create<AuthState>((set) => ({
  token: getToken(),
  user: null,
  isAuthenticated: Boolean(getToken()),
  setSession: (token, user) => {
    setToken(token || null)
    set({ token: token || null, user, isAuthenticated: Boolean(token) })
  },
  setUser: (user) => set({ user }),
  clear: () => {
    setToken(null)
    set({ token: null, user: null, isAuthenticated: false })
  },
}))
