import type { EnabledStatus } from '@/api/types/common'
import type { UserRole } from '@/api/types/user'

/**
 * 管理端用户管理出入参类型，字段严格对应 docs/hld/用户模块-后端/05-API文档.md。
 */

/** 用户列表查询参数（API 文档 2.7） */
export interface UserPageQuery {
  page: number
  size: number
  keyword?: string
  /** 账号状态：0-禁用，1-正常；不传查全部 */
  status?: EnabledStatus
}

/** 用户列表行（API 文档 2.7） */
export interface AdminUserItem {
  id: number
  username: string
  email: string
  nickname: string
  avatar: string
  role: UserRole
  /** 账号状态：0-禁用，1-正常 */
  status: EnabledStatus
  /** 最近登录时间，yyyy-MM-dd HH:mm:ss */
  lastLoginTime: string
  /** 创建时间，yyyy-MM-dd HH:mm:ss */
  createTime: string
}

/** 用户列表返回（API 文档 2.7） */
export interface UserPageResult {
  total: number
  page: number
  size: number
  list: AdminUserItem[]
}
