/**
 * react-query 缓存键常量：queryKey 统一按 [领域, 资源, ...] 组织。
 * 固定前缀集中在这里，查询与失效都从同一份常量派生，避免拼写或单复数漂移导致失效落空。
 */

/** 顶层领域名 */
export const CACHE_DOMAIN = {
  Auth: 'auth',
  Admin: 'admin-users',
  Ai: 'ai',
  Messages: 'messages',
  Project: 'projects',
  AdminProject: 'admin-projects',
} as const

/** auth 领域缓存前缀 */
export const AUTH_CACHE_PREFIX = {
  me: [CACHE_DOMAIN.Auth, 'me'] as const,
} as const

/** ai 领域缓存前缀 */
export const AI_CACHE_PREFIX = {
  tools: [CACHE_DOMAIN.Ai, 'tools'] as const,
  agents: [CACHE_DOMAIN.Ai, 'agents'] as const,
  agentList: [CACHE_DOMAIN.Ai, 'agents', 'list'] as const,
  agentDetail: [CACHE_DOMAIN.Ai, 'agents', 'detail'] as const,
  agentBindingOptions: [CACHE_DOMAIN.Ai, 'agents', 'binding-options'] as const,
  channels: [CACHE_DOMAIN.Ai, 'channels'] as const,
  channelTypes: [CACHE_DOMAIN.Ai, 'channel-types'] as const,
  channelAccounts: [CACHE_DOMAIN.Ai, 'channel-accounts'] as const,
  models: [CACHE_DOMAIN.Ai, 'models'] as const,
  skills: [CACHE_DOMAIN.Ai, 'skills'] as const,
  skillVersions: [CACHE_DOMAIN.Ai, 'skill-versions'] as const,
  skillBatches: [CACHE_DOMAIN.Ai, 'skill-batches'] as const,
} as const

/** 管理端用户缓存前缀 */
export const ADMIN_USER_CACHE_PREFIX = {
  list: [CACHE_DOMAIN.Admin] as const,
} as const

/** 平台消息缓存前缀 */
export const MESSAGE_CACHE_PREFIX = {
  unreadCount: [CACHE_DOMAIN.Messages, 'unread-count'] as const,
  list: [CACHE_DOMAIN.Messages, 'list'] as const,
} as const

/** 用户项目与会话缓存前缀：all 用于项目新增 / 删除后的整体失效 */
export const PROJECT_CACHE_PREFIX = {
  all: [CACHE_DOMAIN.Project] as const,
  channels: [CACHE_DOMAIN.Project, 'channels'] as const,
  list: [CACHE_DOMAIN.Project, 'list'] as const,
  detail: [CACHE_DOMAIN.Project, 'detail'] as const,
  sessions: [CACHE_DOMAIN.Project, 'sessions'] as const,
  messages: [CACHE_DOMAIN.Project, 'messages'] as const,
  files: [CACHE_DOMAIN.Project, 'files'] as const,
  textPreview: [CACHE_DOMAIN.Project, 'text-preview'] as const,
} as const

/** 管理端项目只读缓存前缀 */
export const ADMIN_PROJECT_CACHE_PREFIX = {
  list: [CACHE_DOMAIN.AdminProject, 'list'] as const,
  detail: [CACHE_DOMAIN.AdminProject, 'detail'] as const,
} as const

/** 具体查询键构造：详情挂在资源前缀下，失效时直接使用上面的前缀 */
export const cacheKey = {
  authMe: AUTH_CACHE_PREFIX.me,

  adminUsers: (query: unknown) => [...ADMIN_USER_CACHE_PREFIX.list, query] as const,

  messageUnreadCount: MESSAGE_CACHE_PREFIX.unreadCount,
  messageList: MESSAGE_CACHE_PREFIX.list,

  projectChannels: PROJECT_CACHE_PREFIX.channels,
  projects: (query: unknown) => [...PROJECT_CACHE_PREFIX.list, query] as const,
  projectDetail: (projectId: number) => [...PROJECT_CACHE_PREFIX.detail, projectId] as const,
  projectSessions: (projectId: number) =>
    [...PROJECT_CACHE_PREFIX.sessions, projectId] as const,
  projectMessages: (projectId: number, sessionId: number) =>
    [...PROJECT_CACHE_PREFIX.messages, projectId, sessionId] as const,
  projectFiles: (projectId: number, path: string) =>
    [...PROJECT_CACHE_PREFIX.files, projectId, path] as const,
  projectTextPreview: (projectId: number, path: string) =>
    [...PROJECT_CACHE_PREFIX.textPreview, projectId, path] as const,

  adminProjects: (query: unknown) => [...ADMIN_PROJECT_CACHE_PREFIX.list, query] as const,
  adminProjectDetail: (projectId: number) =>
    [...ADMIN_PROJECT_CACHE_PREFIX.detail, projectId] as const,

  tools: AI_CACHE_PREFIX.tools,
  agentList: (query: unknown) => [...AI_CACHE_PREFIX.agentList, query] as const,
  agentDetail: (agentId: number) => [...AI_CACHE_PREFIX.agentDetail, agentId] as const,
  agentBindingOptions: AI_CACHE_PREFIX.agentBindingOptions,

  channels: AI_CACHE_PREFIX.channels,
  channelTypes: AI_CACHE_PREFIX.channelTypes,
  channelAccounts: (query: unknown) => [...AI_CACHE_PREFIX.channelAccounts, query] as const,

  models: (channelId: number, query: unknown) =>
    [...AI_CACHE_PREFIX.models, channelId, query] as const,
  modelPicker: (page: number, search: string) =>
    [...AI_CACHE_PREFIX.models, 'agent-picker', page, search] as const,

  skills: (query: unknown) => [...AI_CACHE_PREFIX.skills, query] as const,
  skillPicker: (page: number, search: string) =>
    [...AI_CACHE_PREFIX.skills, 'agent-picker', page, search] as const,
  skillDetail: (skillId: number) => [...AI_CACHE_PREFIX.skills, skillId, 'detail'] as const,
  skillResource: (skillId: number, path: string) =>
    [...AI_CACHE_PREFIX.skills, skillId, 'resource', path] as const,

  skillVersions: (skillId: number, page: number, size: number, status = 'ALL') =>
    [...AI_CACHE_PREFIX.skillVersions, skillId, page, size, status] as const,
  skillVersionsBySkill: (skillId: number) => [...AI_CACHE_PREFIX.skillVersions, skillId] as const,
  skillVersionDetail: (skillId: number, versionId: number) =>
    [...AI_CACHE_PREFIX.skillVersions, skillId, 'detail', versionId] as const,
  skillVersionResource: (skillId: number, versionId: number, path: string) =>
    [...AI_CACHE_PREFIX.skillVersions, skillId, 'detail', versionId, 'resource', path] as const,
  skillVersionCompare: (skillId: number, versionId: number, baseVersionId?: number) =>
    [...AI_CACHE_PREFIX.skillVersions, skillId, 'compare', versionId, baseVersionId] as const,

  skillBatches: AI_CACHE_PREFIX.skillBatches,
} as const
