import { ErrorCode } from '@/api/types/common'
import {
  MessageStatus,
  PlatformNoticeType,
  SessionStatus,
  SkillInvalidReason,
} from '@/api/types/project'

/**
 * 会话与消息的展示口径：会话状态文案、消息通知类型、限制与格式化辅助集中在这里，
 * 会话栏、对话区、消息渲染与工作台共用。
 */

export const SESSION_STATUS_LABELS: Record<SessionStatus, string> = {
  [SessionStatus.Active]: '进行中',
  [SessionStatus.History]: '历史',
}

/** 会话列表项里的小标签文案 */
export const SESSION_TAG_LABELS: Record<SessionStatus, string> = {
  [SessionStatus.Active]: '进行中',
  [SessionStatus.History]: '只读',
}

/** 对话头部 / 历史提示使用的状态文案 */
export const SESSION_CHAT_TAG_LABELS: Record<SessionStatus, string> = {
  [SessionStatus.Active]: '进行中',
  [SessionStatus.History]: '历史 · 只读',
}

export const SKILL_INVALID_REASON_LABELS: Record<SkillInvalidReason, string> = {
  [SkillInvalidReason.SkillDisabled]: '技能已停用',
  [SkillInvalidReason.SkillDeleted]: '技能已删除',
  [SkillInvalidReason.AgentUnmounted]: '已解除智能体挂载',
  [SkillInvalidReason.VersionExpired]: '版本已过期',
}

export const NOTICE_TYPE_LABELS: Record<PlatformNoticeType, string> = {
  [PlatformNoticeType.ChatFailed]: '对话失败',
  [PlatformNoticeType.AgentChanged]: '执行者已切换',
  [PlatformNoticeType.DefaultModelChanged]: '默认模型已变更',
  [PlatformNoticeType.SkillInvalidated]: '技能已失效',
}

/** 单项目未删除会话上限 50 个 */
export const SESSION_LIMIT = 50
/** 消息历史每页条数（接口上限 100） */
export const MESSAGE_PAGE_SIZE = 50
export const SESSION_TITLE_MAX_LENGTH = 100

/** 用户消息 UTF-8 编码上限 32KB，与后端 40015 口径一致 */
export const MESSAGE_MAX_BYTES = 32 * 1024

/** 消息气泡时间：yyyy-MM-dd HH:mm:ss → HH:mm */
export function formatClock(value: string): string {
  if (!value) return ''
  return value.length >= 16 ? value.slice(11, 16) : value
}

/** 按 UTF-8 编码计算字节数：消息长度限制与中文场景必须按字节而不是字符数 */
export function utf8ByteLength(text: string): number {
  return new TextEncoder().encode(text).length
}

/** 失败消息兜底错误码 / 文案 */
export const DEFAULT_CHAT_FAILED_CODE = ErrorCode.ChatFailed
export const DEFAULT_CHAT_FAILED_MESSAGE = '对话生成失败'

/** 消息是否为失败提示 */
export function isFailedMessage(status: MessageStatus, noticeType: string): boolean {
  return status === MessageStatus.Failed || noticeType === PlatformNoticeType.ChatFailed
}
