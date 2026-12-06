/**
 * 用户模块出入参类型，字段严格对应 docs/hld/用户模块-后端/05-API文档.md。
 */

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

/** 修改个人资料入参（API 文档 2.5） */
export interface UpdateProfilePayload {
  nickname: string
  avatar: string
}

/** 上传头像返回（API 文档 2.9） */
export interface UploadAvatarResult {
  url: string
}
