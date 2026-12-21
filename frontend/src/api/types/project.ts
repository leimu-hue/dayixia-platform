/**
 * 项目与会话管理出入参类型，字段严格对应
 * docs/hld/项目与会话管理-后端/05-API文档.md。
 */

/** 项目初始内容来源：空白 / 上传压缩包 / GitHub 公开仓库 */
export const InitSource = {
  Blank: 'BLANK',
  Zip: 'ZIP',
  Github: 'GITHUB',
} as const

export type InitSource = (typeof InitSource)[keyof typeof InitSource]

/** 项目初始内容状态：导入中 / 已就绪 / 导入失败 */
export const InitStatus = {
  Importing: 'IMPORTING',
  Ready: 'READY',
  Failed: 'FAILED',
} as const

export type InitStatus = (typeof InitStatus)[keyof typeof InitStatus]

/** 会话状态：进行中（唯一）/ 历史只读 */
export const SessionStatus = {
  Active: 'ACTIVE',
  History: 'HISTORY',
} as const

export type SessionStatus = (typeof SessionStatus)[keyof typeof SessionStatus]

/** 平台消息类型 */
export const MessageType = {
  UserInput: 'USER_INPUT',
  ModelOutput: 'MODEL_OUTPUT',
  ToolResult: 'TOOL_RESULT',
  PlatformNotice: 'PLATFORM_NOTICE',
} as const

export type MessageType = (typeof MessageType)[keyof typeof MessageType]

/** 消息状态：生成中 / 成功 / 失败 */
export const MessageStatus = {
  Streaming: 'STREAMING',
  Success: 'SUCCESS',
  Failed: 'FAILED',
} as const

export type MessageStatus = (typeof MessageStatus)[keyof typeof MessageStatus]

/** 项目文件节点类型 */
export const FileNodeType = {
  File: 'FILE',
  Dir: 'DIR',
} as const

export type FileNodeType = (typeof FileNodeType)[keyof typeof FileNodeType]

/**
 * 已知平台通知子类型。
 *
 * noticeType 为可扩展代码，接口字段仍保留为 string，未知值按普通平台通知展示。
 */
export const PlatformNoticeType = {
  ChatFailed: 'CHAT_FAILED',
  AgentChanged: 'AGENT_CHANGED',
  DefaultModelChanged: 'DEFAULT_MODEL_CHANGED',
  SkillInvalidated: 'SKILL_INVALIDATED',
} as const

export type PlatformNoticeType =
  (typeof PlatformNoticeType)[keyof typeof PlatformNoticeType]

/** 技能冻结失效原因 */
export const SkillInvalidReason = {
  SkillDisabled: 'SKILL_DISABLED',
  SkillDeleted: 'SKILL_DELETED',
  AgentUnmounted: 'AGENT_UNMOUNTED',
  VersionExpired: 'VERSION_EXPIRED',
} as const

export type SkillInvalidReason =
  (typeof SkillInvalidReason)[keyof typeof SkillInvalidReason]

/** 平台通知结构化数据：非通知消息为空对象 */
export interface MessageNoticeData {
  skillId?: number
  skillName?: string
  versionId?: number
  revision?: number
  reason?: string
  message?: string
}

/** 项目可用入口渠道选项 */
export interface ProjectChannelOption {
  id: number
  channelType: string
  accountKey: string
  displayName: string
  isDefault: boolean
}

/** 项目摘要（API 文档 2.1） */
export interface ProjectSummary {
  id: number
  name: string
  description: string
  initStatus: InitStatus
  initSource: InitSource
  sessionCount: number
  createTime: string
  updateTime: string
}

/** 项目详情（API 文档 2.2、2.5、2.6、2.8） */
export interface ProjectDetail {
  id: number
  name: string
  description: string
  initSource: InitSource
  initStatus: InitStatus
  sessionCount: number
  activeSessionId: number | null
  initErrorCode: number
  initError: string
  createTime: string
  updateTime: string
}

/** 我的项目分页查询参数（API 文档 2.1） */
export interface ProjectPageQuery {
  page: number
  size: number
  keyword?: string
}

/** 我的项目分页返回（API 文档 2.1） */
export interface ProjectPageResult {
  total: number
  page: number
  size: number
  list: ProjectSummary[]
}

/** 创建空白 / 上传 zip 项目入参（API 文档 2.2、2.3） */
export interface ProjectCreatePayload {
  /** 省略或去空白后为空时由服务端使用「未命名项目」 */
  name?: string
  description?: string
  /** 入口渠道账号 ID，必填 */
  channelAccountId: number
}

/** GitHub 仓库创建项目入参（API 文档 2.4） */
export interface ProjectGithubPayload {
  /** https://github.com/{owner}/{repo}，允许末尾 / 与 .git */
  url: string
  name?: string
  description?: string
  /** 入口渠道账号 ID，必填 */
  channelAccountId: number
}

/** 修改项目入参（API 文档 2.6）：不传 description 保持原值，空串表示清空 */
export interface ProjectUpdatePayload {
  name: string
  description?: string
}

/** 项目内会话（API 文档 2.9、2.10、2.11、2.19） */
export interface ProjectSession {
  id: number
  title: string
  status: SessionStatus
  lastMessageAt: string | null
  createTime: string
  updateTime: string
}

/** 删除会话返回（API 文档 2.12） */
export interface SessionDeleteResult {
  activeSessionId: number
}

/** 消息中的工具调用（API 文档 2.13） */
export interface MessageToolCall {
  id: string
  name: string
  /** 调用参数 JSON 文本 */
  arguments: string
}

/** 会话消息（API 文档 2.13、2.14） */
export interface MessageVO {
  id: number
  type: MessageType
  noticeType: string
  noticeData: MessageNoticeData
  content: string
  status: MessageStatus
  toolName: string
  toolCalls: MessageToolCall[]
  agentName: string
  modelName: string
  tokenCount: number
  errorCode: number
  errorMessage: string
  skillId: number
  skillName: string
  skillVersionId: number
  skillRevision: number
  truncated: boolean
  createTime: string
}

/** 消息游标分页返回（API 文档 2.13） */
export interface MessagePage {
  list: MessageVO[]
  hasMore: boolean
  nextBeforeId: number | null
}

/** 消息游标分页查询参数（API 文档 2.13） */
export interface MessagePageQuery {
  beforeId?: number
  size?: number
}

/** 发送消息入参（API 文档 2.14） */
export interface SendMessagePayload {
  content: string
  clientMessageId?: string
}

/** 发送消息返回本轮新增消息（API 文档 2.14） */
export interface MessageSendResult {
  messages: MessageVO[]
}

/** 项目文件节点（API 文档 2.15） */
export interface FileNode {
  name: string
  path: string
  type: FileNodeType
  /** 文件字节数；目录为 0 */
  size: number
  modifiedAt: string
}

/** 文本预览返回（API 文档 2.16） */
export interface TextPreview {
  path: string
  content: string
  truncated: boolean
}

/** 管理端项目列表行（API 文档 2.18）：列表不含 initSource / initError */
export interface AdminProjectVO {
  id: number
  name: string
  ownerUserId: number
  ownerUsername: string
  initStatus: InitStatus
  sessionCount: number
  createTime: string
  updateTime: string
}

/** 管理端项目列表查询参数（API 文档 2.18） */
export interface AdminProjectPageQuery extends ProjectPageQuery {
  /** 属主用户 ID 精确筛选 */
  ownerUserId?: number
}

/** 管理端项目列表返回（API 文档 2.18） */
export interface AdminProjectPageResult {
  total: number
  page: number
  size: number
  list: AdminProjectVO[]
}

/** 项目属主信息（API 文档 2.19） */
export interface ProjectOwner {
  userId: number
  username: string
}

/** 管理端项目详情（API 文档 2.19） */
export interface AdminProjectDetail {
  id: number
  name: string
  description: string
  initSource: InitSource
  initStatus: InitStatus
  sessionCount: number
  createTime: string
  updateTime: string
  owner: ProjectOwner
  sessions: ProjectSession[]
}
