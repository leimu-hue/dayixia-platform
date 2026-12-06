import { request } from '@/api/client'
import type { LoginResult } from '@/api/types/auth'
import type { UserInfo } from '@/api/types/user'

/** 注册（2.1）：成功即签发访问令牌，注册后自动登录 */
export function register(username: string, email: string, password: string): Promise<LoginResult> {
  return request<LoginResult>('/auth/register', {
    method: 'POST',
    body: JSON.stringify({ username, email, password }),
  })
}

/** 登录（2.2）：登录标识为用户名或邮箱 */
export function login(account: string, password: string): Promise<LoginResult> {
  return request<LoginResult>('/auth/login', {
    method: 'POST',
    body: JSON.stringify({ account, password }),
  })
}

/** 登出（2.3）：令牌为无状态凭证，客户端收到响应后自行丢弃 */
export function logout(): Promise<null> {
  return request<null>('/auth/logout', { method: 'POST' })
}

/** 查询当前登录用户信息（2.4） */
export function fetchMe(): Promise<UserInfo> {
  return request<UserInfo>('/user/me')
}
