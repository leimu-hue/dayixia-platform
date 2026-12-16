import { useQuery, useQueryClient } from '@tanstack/react-query'
import { createContext, useContext, type ReactNode } from 'react'
import {
  fetchMe,
  login as postLogin,
  logout as postLogout,
  register as postRegister,
} from '@/api/auth'
import type { UserInfo } from '@/api/types/user'

/** 登录态：loading-启动恢复中，authenticated-已登录，anonymous-未登录 */
type AuthStatus = 'loading' | 'authenticated' | 'anonymous'

/** 认证当前用户查询键：对应「领域, 资源」组织方式 */
const AUTH_ME_QUERY_KEY = ['auth', 'me'] as const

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
  const queryClient = useQueryClient()
  // 令牌只存在于 HttpOnly Cookie，无法从脚本判断是否登录，启动时以「查询当前用户」探测
  const { data, isPending } = useQuery<UserInfo | null>({
    queryKey: AUTH_ME_QUERY_KEY,
    queryFn: fetchMe,
    retry: false,
  })
  const user = data ?? null
  const status: AuthStatus = isPending ? 'loading' : user ? 'authenticated' : 'anonymous'

  const login = async (account: string, password: string) => {
    const result = await postLogin(account, password)
    queryClient.setQueryData(AUTH_ME_QUERY_KEY, result.user)
  }

  const register = async (username: string, email: string, password: string) => {
    const result = await postRegister(username, email, password)
    queryClient.setQueryData(AUTH_ME_QUERY_KEY, result.user)
  }

  const logout = async () => {
    try {
      await postLogout()
    } catch (error) {
      // 失败不阻断本地登出
      console.warn('logout request failed:', error)
    }
    // 清理上一账号的业务查询缓存，保留认证查询并置空，避免切换账号短暂展示旧数据
    queryClient.removeQueries({
      predicate: (query) => !(query.queryKey[0] === 'auth' && query.queryKey[1] === 'me'),
    })
    queryClient.setQueryData(AUTH_ME_QUERY_KEY, null)
  }

  const applyUser = (next: UserInfo) => {
    queryClient.setQueryData(AUTH_ME_QUERY_KEY, next)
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
