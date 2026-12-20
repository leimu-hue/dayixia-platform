import { describe, expect, it } from 'vitest'
import { MessageStatus, PlatformNoticeType } from '@/api/types/project'
import {
  formatClock,
  isFailedMessage,
  utf8ByteLength,
} from '@/components/session/constants'

describe('会话与消息展示常量', () => {
  it('格式化消息气泡时间', () => {
    expect(formatClock('2026-12-14 10:31:22')).toBe('10:31')
    expect(formatClock('')).toBe('')
  })

  it('按 UTF-8 字节数计算消息长度', () => {
    expect(utf8ByteLength('abc')).toBe(3)
    expect(utf8ByteLength('你好')).toBe(6)
  })

  it('失败消息包含 FAILED 状态与 CHAT_FAILED 通知', () => {
    expect(isFailedMessage(MessageStatus.Failed, '')).toBe(true)
    expect(isFailedMessage(MessageStatus.Success, PlatformNoticeType.ChatFailed)).toBe(true)
    expect(isFailedMessage(MessageStatus.Success, PlatformNoticeType.AgentChanged)).toBe(false)
  })
})
