import { request } from '@/api/client'
import type { LoginResult } from '@/api/types/auth'
import type { UserInfo } from '@/api/types/user'

/** 注册（2.1）：成功即签发双令牌并写入 Cookie，注册后自动登录 */
export function register(username: string, email: string, password: string): Promise<LoginResult> {
  return request<LoginResult>('/auth/register', {
    method: 'POST',
    body: JSON.stringify({ username, email, password }),
  })
}

/** 登录（2.2）：登录标识为用户名或邮箱，失败按账号与来源限流 */
export function login(account: string, password: string): Promise<LoginResult> {
  return request<LoginResult>('/auth/login', {
    method: 'POST',
    body: JSON.stringify({ account, password }),
  })
}

/** 登出（2.4）：服务端撤销令牌族并清除 Cookie，客户端丢弃登录态即可 */
export function logout(): Promise<null> {
  return request<null>('/auth/logout', { method: 'POST' })
}

/** 查询当前登录用户信息（2.5）：启动探活允许匿名失败，不能失败即跳登录页 */
export function fetchMe(): Promise<UserInfo> {
  return request<UserInfo>('/user/me', undefined, undefined, { suppressLoginRedirect: true })
}
