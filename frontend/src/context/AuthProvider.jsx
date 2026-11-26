import { useCallback, useEffect, useMemo, useState } from 'react'
import { authApi } from '../api'
import { SESSION_EXPIRED_EVENT, TOKEN_KEY, USER_KEY } from '../api/axiosClient'
import { AuthContext } from './contexts'

function readSession() {
  const token = localStorage.getItem(TOKEN_KEY)
  try {
    const user = JSON.parse(localStorage.getItem(USER_KEY) || 'null')
    return token && user ? { token, user } : { token: null, user: null }
  } catch {
    return { token: null, user: null }
  }
}

function persist(auth) {
  localStorage.setItem(TOKEN_KEY, auth.accessToken)
  localStorage.setItem(USER_KEY, JSON.stringify(auth.user))
  return { token: auth.accessToken, user: auth.user }
}

export default function AuthProvider({ children }) {
  const [session, setSession] = useState(readSession)

  const clear = useCallback(() => {
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
    setSession({ token: null, user: null })
  }, [])

  useEffect(() => {
    window.addEventListener(SESSION_EXPIRED_EVENT, clear)
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, clear)
  }, [clear])

  const login = useCallback(async (credentials) => {
    setSession(persist(await authApi.login(credentials)))
  }, [])

  const register = useCallback(async (details) => {
    setSession(persist(await authApi.register(details)))
  }, [])

  /** Carts work for guests: obtain a guest token on first use if nobody is signed in. */
  const ensureSession = useCallback(async () => {
    if (localStorage.getItem(TOKEN_KEY)) return
    setSession(persist(await authApi.guest()))
  }, [])

  const value = useMemo(
    () => ({
      token: session.token,
      user: session.user,
      isRegistered: session.user?.role === 'REGISTERED',
      login,
      register,
      logout: clear,
      ensureSession,
    }),
    [session, login, register, clear, ensureSession],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
