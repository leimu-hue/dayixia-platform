/** 登录态失效提示：跳转登录页前暂存，登录页一次性展示 */
export const LOGIN_NOTICE_KEY = 'dayixia_login_notice'

/** 接口错误：code 为业务响应码，message 为可直接展示的文案 */
export class ApiError extends Error {
  readonly code: number

  constructor(code: number, msg: string) {
    super(msg)
    this.name = 'ApiError'
    this.code = code
  }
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
