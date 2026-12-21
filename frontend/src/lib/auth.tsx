import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { apiFetch, refreshAccessToken, setAccessToken, setSessionClearedHandler } from './api'
import type { SessionUser, TokenResponse } from './types'

interface AuthContextValue {
  user: SessionUser | null
  loading: boolean
  login: (email: string, password: string) => Promise<void>
  bootstrap: (payload: { companyName: string; ownerName: string; email: string; password: string }) => Promise<void>
  acceptInvite: (payload: { token: string; fullName?: string; password?: string }) => Promise<void>
  logout: () => Promise<void>
  hasPermission: (permission: string) => boolean
  refreshSession: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<SessionUser | null>(null)
  const [loading, setLoading] = useState(true)

  async function applySession(session: TokenResponse) {
    setAccessToken(session.accessToken)
    setUser(session.user)
  }

  async function refreshSession() {
    const token = await refreshAccessToken()
    if (!token) {
      setUser(null)
      return
    }
    const me = await apiFetch<SessionUser>('/auth/me')
    setUser(me)
  }

  useEffect(() => {
    setSessionClearedHandler(() => setUser(null))
    refreshSession()
      .catch(() => setUser(null))
      .finally(() => setLoading(false))
    return () => setSessionClearedHandler(null)
  }, [])

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      loading,
      async login(email, password) {
        const session = await apiFetch<TokenResponse>('/auth/login', {
          method: 'POST',
          body: JSON.stringify({ email, password }),
        })
        await applySession(session)
      },
      async bootstrap(payload) {
        const session = await apiFetch<TokenResponse>('/auth/bootstrap', {
          method: 'POST',
          body: JSON.stringify(payload),
        })
        await applySession(session)
      },
      async acceptInvite(payload) {
        const session = await apiFetch<TokenResponse>('/invitations/accept', {
          method: 'POST',
          body: JSON.stringify(payload),
        })
        await applySession(session)
      },
      async logout() {
        await apiFetch<null>('/auth/logout', { method: 'POST' })
        setAccessToken(null)
        setUser(null)
      },
      hasPermission(permission) {
        return Boolean(user?.permissions.includes(permission))
      },
      refreshSession,
    }),
    [user, loading],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth must be used within AuthProvider')
  }
  return context
}
