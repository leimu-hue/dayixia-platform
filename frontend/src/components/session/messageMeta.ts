import type { MessageVO } from '@/api/types/project'
import { PlatformNoticeType, SkillInvalidReason } from '@/api/types/project'
import {
  formatClock,
  NOTICE_TYPE_LABELS,
  SKILL_INVALID_REASON_LABELS,
} from '@/components/session/constants'

/** 用户消息底部的身份与时间 */
export function userMessageMeta(message: MessageVO): string {
  return `你 · ${formatClock(message.createTime)}`
}

/** 模型回复底部的执行者、模型、工具、token 与时间 */
export function modelMessageMeta(message: MessageVO): string {
  const parts: string[] = []
  if (message.agentName) parts.push(message.agentName)
  if (message.modelName) parts.push(message.modelName)
  if (message.toolCalls.length > 0) {
    parts.push(`工具 ${message.toolCalls.map((call) => call.name).join('、')}`)
  }
  if (message.tokenCount > 0) parts.push(`${message.tokenCount} tokens`)
  parts.push(formatClock(message.createTime))
  return parts.join(' · ')
}

/** 工具结果底部的类型、技能版本与时间 */
export function toolResultMeta(message: MessageVO): string {
  const skillMeta = message.skillName
    ? `技能 ${message.skillName}${message.skillRevision > 0 ? ` · 版本 ${message.skillRevision}` : ''}`
    : ''
  return ['工具结果', skillMeta, formatClock(message.createTime)].filter(Boolean).join(' · ')
}

/** 已知通知类型取文案，未知类型按普通平台通知展示 */
export function noticeTypeLabel(noticeType: string): string {
  if (Object.hasOwn(NOTICE_TYPE_LABELS, noticeType)) {
    return NOTICE_TYPE_LABELS[noticeType as PlatformNoticeType]
  }
  return '平台通知'
}

/** 技能失效原因文案；未知原因原样展示 */
export function skillInvalidReasonLabel(reason: string | undefined): string | undefined {
  if (!reason) return undefined
  if (Object.hasOwn(SKILL_INVALID_REASON_LABELS, reason)) {
    return SKILL_INVALID_REASON_LABELS[reason as SkillInvalidReason]
  }
  return reason
}
