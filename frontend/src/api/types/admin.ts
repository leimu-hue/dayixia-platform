import type { UserRole, UserStatus } from '@/api/types/user'

/**
 * 管理端用户管理出入参类型，字段严格对应 docs/apis/用户模块.md。
 */

/** 用户列表查询参数（API 文档 2.10） */
export interface UserPageQuery {
  page: number
  size: number
  /** 用户 ID 精确筛选，不传不限 */
  id?: number
  keyword?: string
  /** 账号状态：0-禁用，1-正常，2-待审核，3-已驳回；不传查全部 */
  status?: UserStatus
}

/** 用户列表行（API 文档 2.10） */
export interface AdminUserItem {
  id: number
  username: string
  email: string
  nickname: string
  avatar: string
  role: UserRole
  /** 账号状态：0-禁用，1-正常，2-待审核，3-已驳回 */
  status: UserStatus
  /** 最近一次审核驳回原因；非已驳回状态或未驳回为空串 */
  rejectReason: string
  /** 最近登录时间，yyyy-MM-dd HH:mm:ss */
  lastLoginTime: string
  /** 创建时间，yyyy-MM-dd HH:mm:ss */
  createTime: string
}

/** 用户列表返回（API 文档 2.10） */
export interface UserPageResult {
  total: number
  page: number
  size: number
  list: AdminUserItem[]
}
