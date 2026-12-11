/**
 * 渠道管理出入参类型，字段严格对应 docs/hld/渠道管理-后端/05-API文档.md。
 *
 * 渠道类型由服务端类型目录下发，前端不维护类型枚举：展示名、账号标识正则、
 * 凭证字段与是否可管理都从描述符读取，新增类型不需要改前端。
 */

import type { EnabledStatus } from '@/api/types/common'

/** 渠道扩展参数：JSON 对象，值允许字符串/数字/布尔/对象/数组 */
export type ChannelExtParams = Record<string, unknown>

/** 凭证为字段名到字符串值的对象，字段由渠道类型描述符声明 */
export type ChannelCredential = Record<string, string>

/** 凭证字段定义（API 文档 2.1） */
export interface ChannelCredentialField {
  key: string
  label: string
  required: boolean
  maxLength: number
}

/** 渠道类型描述（API 文档 2.1） */
export interface ChannelTypeDescriptor {
  /** 类型编码，如 PLATFORM / QQ */
  type: string
  displayName: string
  builtIn: boolean
  /** 是否允许管理端创建 / 编辑 / 删除 */
  manageable: boolean
  credentialRequired: boolean
  accountKeyPattern: string
  credentialFields: ChannelCredentialField[]
}

/** 渠道账号（API 文档 2.2 / 2.3） */
export interface ChannelAccount {
  id: number
  channelType: string
  accountKey: string
  displayName: string
  status: EnabledStatus
  sort: number
  builtIn: boolean
  manageable: boolean
  /** 只返回是否配置凭证，不返回明文、密文或脱敏片段 */
  credentialConfigured: boolean
  extParams: ChannelExtParams
  bound: boolean
  /** 未绑定为 null */
  boundAgentId: number | null
  /** 未绑定为 null */
  boundAgentName: string | null
  createTime: string
  updateTime: string
}

/** 渠道账号分页查询参数（API 文档 2.2） */
export interface ChannelAccountPageQuery {
  page: number
  size: number
  /** 省略表示全部类型 */
  channelType?: string
  status?: EnabledStatus
  /** 账号标识或展示名关键字，最长 64 */
  keyword?: string
}

/** 渠道账号分页返回（API 文档 2.2） */
export interface ChannelAccountPageResult {
  total: number
  page: number
  size: number
  list: ChannelAccount[]
}

/** 新建渠道账号入参（API 文档 2.4） */
export interface ChannelAccountCreatePayload {
  channelType: string
  accountKey: string
  /** 为空时服务端回落账号标识 */
  displayName?: string
  credential?: ChannelCredential
  extParams?: ChannelExtParams
  sort?: number
}

/** 编辑渠道账号入参（API 文档 2.5）：省略 credential 表示保持原凭证 */
export interface ChannelAccountUpdatePayload {
  displayName?: string
  credential?: ChannelCredential
  /** 省略表示不修改，`{}` 表示清空，对象表示整体替换 */
  extParams?: ChannelExtParams
  sort?: number
}

/** 绑定 / 解绑智能体入参（API 文档 2.8） */
export interface ChannelAccountBindingPayload {
  /** true 绑定 / 改绑；false 解绑 */
  bound: boolean
  /** bound=true 时必填 */
  agentId?: number
}
