import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { authApi, userApi } from '../api/auth'
import { onUnauthorized, tokenStore } from '../api/client'

const AuthContext = createContext(null)

/**
 * Session state. On load, a stored token is checked against GET /users/me, so an expired or revoked
 * token never shows a "logged-in" UI. status: 'loading' | 'authenticated' | 'anonymous'
 */
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [status, setStatus] = useState(() => (tokenStore.get() ? 'loading' : 'anonymous'))

  useEffect(() => {
    if (!tokenStore.get()) return
    let cancelled = false
    userApi
      .me()
      .then((u) => {
        if (!cancelled) {
          setUser(u)
          setStatus('authenticated')
        }
      })
      .catch(() => {
        if (!cancelled) {
          tokenStore.clear()
          setStatus('anonymous')
        }
      })
    return () => {
      cancelled = true
    }
  }, [])

  // Any 401 from the API (e.g. the token expired mid-session) signs the user out.
  useEffect(
    () =>
      onUnauthorized(() => {
        setUser(null)
        setStatus('anonymous')
      }),
    [],
  )

  const acceptSession = useCallback(({ token, user: u }) => {
    tokenStore.set(token)
    setUser(u)
    setStatus('authenticated')
    return u
  }, [])

  const login = useCallback((credentials) => authApi.login(credentials).then(acceptSession), [acceptSession])
  const register = useCallback((details) => authApi.register(details).then(acceptSession), [acceptSession])

  const logout = useCallback(() => {
    tokenStore.clear()
    setUser(null)
    setStatus('anonymous')
  }, [])

  const value = useMemo(
    () => ({
      user,
      status,
      isAuthenticated: status === 'authenticated',
      login,
      register,
      logout,
      setUser,
      acceptSession,
    }),
    [user, status, login, register, logout, acceptSession],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>')
  return ctx
}
