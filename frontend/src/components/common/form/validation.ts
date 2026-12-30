/** 登录、注册与修改密码共用的密码复杂度口径 */
export const PASSWORD_PATTERN = /^(?=.*[A-Za-z])(?=.*\d)[\S]{8,64}$/
export const PASSWORD_RULE_MESSAGE = '密码为 8–64 位，需同时包含字母与数字'
export const PASSWORD_MISMATCH_MESSAGE = '两次输入的密码不一致'

/** 确认密码是否与密码一致：确认框留空由必填规则处理 */
export function isPasswordConfirmed(
  password: string | undefined,
  confirm: string | undefined,
): boolean {
  return !confirm || confirm === password
}
