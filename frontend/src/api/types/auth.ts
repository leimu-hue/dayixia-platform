import type { UserInfo } from '@/api/types/user'

/**
 * 认证模块出入参类型，字段严格对应 docs/hld/令牌治理-后端/05-API文档.md。
 */

/** 注册 / 登录 / 续期返回（API 文档 2.1、2.2、2.3）：令牌经 HttpOnly Cookie 下发，响应体只回用户资料 */
export interface LoginResult {
  user: UserInfo
}
