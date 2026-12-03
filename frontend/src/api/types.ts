/**
 * 用户模块出入参类型，字段严格对应 docs/hld/用户模块-后端/05-API文档.md。
 */

/** 统一响应结构（code 为 0 时 data 即业务数据） */
export interface ApiResponse<T> {
  code: number
  msg: string
  data: T
}

/** 角色：user-普通用户，admin-管理员 */
export type UserRole = 'user' | 'admin'

/** 当前用户信息（API 文档 2.4） */
export interface UserInfo {
  id: number
  username: string
  email: string
  nickname: string
  /** 头像 URL，空串表示未设置 */
  avatar: string
  role: UserRole
}

/** 注册 / 登录返回（API 文档 2.1、2.2） */
export interface LoginResult {
  accessToken: string
  tokenType: string
  /** 有效期（秒） */
  expiresIn: number
  user: UserInfo
}

/** 修改个人资料入参（API 文档 2.5） */
export interface UpdateProfilePayload {
  nickname: string
  avatar: string
}

/** 上传头像返回（API 文档 2.9） */
export interface UploadAvatarResult {
  url: string
}

/** 用户列表查询参数（API 文档 2.7） */
export interface UserPageQuery {
  page: number
  size: number
  keyword?: string
  /** 账号状态：0-禁用，1-正常；不传查全部 */
  status?: 0 | 1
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
  status: 0 | 1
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
