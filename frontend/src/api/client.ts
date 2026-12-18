import type { ApiResponse } from '@/api/types/common'

/** 登录态失效提示：跳转登录页前暂存，登录页一次性展示 */
const LOGIN_NOTICE_KEY = 'dayixia_login_notice'

/** 登录态失效响应码：40101-未登录或凭证无效，40102-登录已过期，40105-登录已失效，40106-续期凭据无效 */
const AUTH_INVALID_CODES: readonly number[] = [40101, 40102, 40105, 40106]

/** 续期入口（相对 /api）：绕过统一出口，避免续期请求自身失效时递归续期 */
const REFRESH_PATH = '/auth/refresh'

/** 跨站校验：服务端下发校验 Cookie，写请求回传同名请求头 */
const CSRF_COOKIE_NAME = 'XSRF-TOKEN'
const CSRF_HEADER_NAME = 'X-XSRF-TOKEN'
const WRITE_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE'])

/** 请求超时：后端无响应时不让界面一直等下去 */
const REQUEST_TIMEOUT_MS = 15_000

/** 导入请求超时：远程下载 + 解压解析可能超过一分钟，单独放宽 */
export const IMPORT_TIMEOUT_MS = 180_000

/** 接口错误：code 为业务响应码，message 为可直接展示的文案 */
export class ApiError extends Error {
  readonly code: number

  constructor(code: number, msg: string) {
    super(msg)
    this.name = 'ApiError'
    this.code = code
  }
}

/** 本页生命周期内是否确认过登录态：仅此时才在失效时提示，避免匿名访问被误提示 */
let sessionConfirmed = false

/** 进行中的续期：并发失效的请求共用同一次结果，避免放大写入与重放判定 */
let renewing: Promise<boolean> | null = null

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

/** 登录态失效：跳转登录页，仅回跳站内路径 */
function redirectToLogin(notice: string): void {
  if (window.location.pathname === '/login') return
  if (notice) sessionStorage.setItem(LOGIN_NOTICE_KEY, notice)
  const redirect = `${window.location.pathname}${window.location.search}`
  window.location.assign(`/login?redirect=${encodeURIComponent(redirect)}`)
}

/** 读取 Cookie 值：前端只读跨站校验值，两类令牌都是 HttpOnly 不可读 */
function readCookie(name: string): string | null {
  const prefix = `${name}=`
  for (const entry of document.cookie.split(';')) {
    const trimmed = entry.trim()
    if (trimmed.startsWith(prefix)) return decodeURIComponent(trimmed.slice(prefix.length))
  }
  return null
}

/** 写请求附带跨站校验头：取值来自服务端下发的校验 Cookie */
function applyCsrfHeader(headers: Headers, method: string): void {
  if (!WRITE_METHODS.has(method)) return
  const token = readCookie(CSRF_COOKIE_NAME)
  if (token) headers.set(CSRF_HEADER_NAME, token)
}

function isTimeoutError(error: unknown): boolean {
  return error instanceof DOMException && (error.name === 'TimeoutError' || error.name === 'AbortError')
}

/**
 * 发出请求并解析统一响应结构；网络、超时与解析异常转为可展示文案。
 *
 * <p>标准超时信号覆盖响应头与响应体读取，流式接口不得复用本 JSON 请求出口。
 */
async function send<T>(path: string, init?: RequestInit, timeoutMs = REQUEST_TIMEOUT_MS): Promise<ApiResponse<T>> {
  const method = (init?.method ?? 'GET').toUpperCase()
  const headers = new Headers(init?.headers)
  applyCsrfHeader(headers, method)
  if (init?.body !== undefined && !(init.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }

  const signal = timeoutMs > 0 ? AbortSignal.timeout(timeoutMs) : undefined
  let response: Response
  try {
    // 令牌都在 HttpOnly Cookie 中，凭据随同源请求自动携带，页面脚本不接触令牌
    response = await fetch(`/api${path}`, {
      ...init,
      method,
      headers,
      credentials: 'include',
      signal: signal ?? null,
    })
  } catch (error) {
    if (isTimeoutError(error)) {
      throw new ApiError(-1, '请求超时，请稍后重试')
    }
    throw new ApiError(-1, '网络异常，请稍后重试')
  }

  try {
    return (await response.json()) as ApiResponse<T>
  } catch (error) {
    if (isTimeoutError(error)) {
      throw new ApiError(-1, '请求超时，请稍后重试')
    }
    throw new ApiError(-1, '服务响应异常，请稍后重试')
  }
}

/** 静默续期：并发调用共用同一次结果，结束后允许下一轮续期 */
function renewSession(): Promise<boolean> {
  renewing ??= postRefresh().finally(() => {
    renewing = null
  })
  return renewing
}

async function postRefresh(): Promise<boolean> {
  try {
    const payload = await send<unknown>(REFRESH_PATH, { method: 'POST' })
    return payload.code === 0
  } catch {
    // 续期成功与否由调用方统一处理：失败不抛出，避免打断原请求的错误路径
    return false
  }
}

/** 单次请求的附加选项 */
interface RequestOptions {
  /** 跳过登录态失效时自动跳转登录页；用于启动探活等允许匿名失败的请求 */
  suppressLoginRedirect?: boolean
}

/** 收尾：清理登录态提示并按需跳转登录页，最后抛出可展示异常 */
function expireSession(code: number, notice: string, suppressLoginRedirect = false): never {
  const shouldNotify = sessionConfirmed
  sessionConfirmed = false
  if (!suppressLoginRedirect) {
    redirectToLogin(shouldNotify ? notice : '')
  }
  throw new ApiError(code, notice)
}

function resolve<T>(payload: ApiResponse<T>): T {
  if (payload.code !== 0) throw new ApiError(payload.code, payload.msg)
  sessionConfirmed = true
  return payload.data
}

/**
 * 统一请求出口：携带同源凭据、注入跨站校验头、解析统一响应结构、拦截登录态失效。
 *
 * <p>访问令牌失效时先串行续期一次再重放原请求（并发请求共用同一次续期）；
 * 续期失败即跳转登录页，禁止再次续期。返回统一响应中的 data，失败抛 ApiError。
 * 耗时较长的请求可传入 timeoutMs 覆盖 15 秒默认值。
 */
export async function request<T>(
  path: string,
  init?: RequestInit,
  timeoutMs = REQUEST_TIMEOUT_MS,
  options?: RequestOptions,
): Promise<T> {
  const payload = await send<T>(path, init, timeoutMs)
  if (!AUTH_INVALID_CODES.includes(payload.code)) return resolve(payload)

  const suppressLoginRedirect = options?.suppressLoginRedirect ?? false
  if (path !== REFRESH_PATH && (await renewSession())) {
    const retried = await send<T>(path, init, timeoutMs)
    if (!AUTH_INVALID_CODES.includes(retried.code)) return resolve(retried)
    expireSession(retried.code, retried.msg, suppressLoginRedirect)
  }
  expireSession(payload.code, payload.msg, suppressLoginRedirect)
}
