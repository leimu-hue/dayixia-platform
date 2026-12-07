import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import {
  fetchMe,
  login as postLogin,
  logout as postLogout,
  register as postRegister,
} from '@/api/auth'
import type { UserInfo } from '@/api/types/user'

/** 登录态：loading-启动恢复中，authenticated-已登录，anonymous-未登录 */
type AuthStatus = 'loading' | 'authenticated' | 'anonymous'

interface AuthContextValue {
  user: UserInfo | null
  status: AuthStatus
  /** 登录成功后写入用户信息（令牌由服务端写入 HttpOnly Cookie） */
  login: (account: string, password: string) => Promise<void>
  /** 注册成功即自动登录 */
  register: (username: string, email: string, password: string) => Promise<void>
  /** 登出：服务端失败不阻断本地清理 */
  logout: () => Promise<void>
  /** 用接口返回的最新用户信息刷新登录态 */
  applyUser: (user: UserInfo) => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserInfo | null>(null)
  // 令牌只存在于 HttpOnly Cookie，无法从脚本判断是否登录，启动时以「查询当前用户」探测
  const [status, setStatus] = useState<AuthStatus>('loading')

  // 启动恢复：查询当前用户信息，失败视为未登录
  useEffect(() => {
    let cancelled = false
    fetchMe()
      .then((me) => {
        if (cancelled) return
        setUser(me)
        setStatus('authenticated')
      })
      .catch(() => {
        if (cancelled) return
        setUser(null)
        setStatus('anonymous')
      })
    return () => {
      cancelled = true
    }
  }, [])

  const login = async (account: string, password: string) => {
    const result = await postLogin(account, password)
    setUser(result.user)
    setStatus('authenticated')
  }

  const register = async (username: string, email: string, password: string) => {
    const result = await postRegister(username, email, password)
    setUser(result.user)
    setStatus('authenticated')
  }

  const logout = async () => {
    try {
      await postLogout()
    } catch (error) {
      // 失败不阻断本地登出
      console.warn('logout request failed:', error)
    }
    setUser(null)
    setStatus('anonymous')
  }

  const applyUser = (next: UserInfo) => {
    setUser(next)
    setStatus('authenticated')
  }

  return (
    <AuthContext.Provider value={{ user, status, login, register, logout, applyUser }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext)
  if (!value) throw new Error('useAuth must be used within AuthProvider')
  return value
}
