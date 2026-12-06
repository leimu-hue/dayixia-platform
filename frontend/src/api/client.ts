import type { ApiResponse } from '@/api/types/common'

const TOKEN_STORAGE_KEY = 'dayixia_access_token'
/** 登录态失效提示：跳转登录页前暂存，登录页一次性展示 */
const LOGIN_NOTICE_KEY = 'dayixia_login_notice'

/** 登录态失效响应码：40101-未登录或凭证无效，40102-登录已过期 */
const AUTH_EXPIRED_CODES: readonly number[] = [40101, 40102]

/** 接口错误：code 为业务响应码，message 为可直接展示的文案 */
export class ApiError extends Error {
  readonly code: number

  constructor(code: number, msg: string) {
    super(msg)
    this.name = 'ApiError'
    this.code = code
  }
}

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_STORAGE_KEY)
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_STORAGE_KEY, token)
}

/** 清除本地令牌，幂等；登出与登录态失效拦截复用同一清理入口 */
export function clearToken(): void {
  localStorage.removeItem(TOKEN_STORAGE_KEY)
}

/** 读取并清除登录页一次性提示（登录态失效原因） */
export function takeLoginNotice(): string | null {
  const notice = sessionStorage.getItem(LOGIN_NOTICE_KEY)
  sessionStorage.removeItem(LOGIN_NOTICE_KEY)
  return notice
}

/** 把异常转换为可展示文案：ApiError 的 message 即后端返回文案 */
export function apiErrorMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : '操作失败，请稍后重试'
}

/** 登录态失效：清令牌并跳转登录页，仅回跳站内路径 */
function redirectToLogin(notice: string): void {
  if (window.location.pathname === '/login') return
  if (notice) sessionStorage.setItem(LOGIN_NOTICE_KEY, notice)
  const redirect = `${window.location.pathname}${window.location.search}`
  window.location.assign(`/login?redirect=${encodeURIComponent(redirect)}`)
}

/** 请求超时：后端无响应时不让界面一直等下去 */
const REQUEST_TIMEOUT_MS = 15_000

/**
 * 统一请求出口：注入 Bearer 令牌、解析统一响应结构、拦截登录态失效。
 * 返回统一响应中的 data；失败抛 ApiError（message 为可展示文案）。
 */
export async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const headers = new Headers(init?.headers)
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  if (init?.body !== undefined && !(init.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }

  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS)
  let response: Response
  try {
    response = await fetch(`/api${path}`, { ...init, headers, signal: controller.signal })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      throw new ApiError(-1, '请求超时，请稍后重试')
    }
    throw new ApiError(-1, '网络异常，请稍后重试')
  } finally {
    clearTimeout(timer)
  }

  let payload: ApiResponse<T>
  try {
    payload = await response.json()
  } catch {
    throw new ApiError(-1, '服务响应异常，请稍后重试')
  }

  if (AUTH_EXPIRED_CODES.includes(payload.code)) {
    clearToken()
    redirectToLogin(payload.msg)
    throw new ApiError(payload.code, payload.msg)
  }
  if (payload.code !== 0) throw new ApiError(payload.code, payload.msg)
  return payload.data
}
