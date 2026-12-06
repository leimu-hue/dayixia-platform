import type { UserInfo } from '@/api/types/user'

/**
 * 认证模块出入参类型，字段严格对应 docs/hld/用户模块-后端/05-API文档.md。
 */

/** 注册 / 登录返回（API 文档 2.1、2.2） */
export interface LoginResult {
  accessToken: string
  tokenType: string
  /** 有效期（秒） */
  expiresIn: number
  user: UserInfo
}
