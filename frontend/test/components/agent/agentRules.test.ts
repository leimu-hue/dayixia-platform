import { describe, expect, it } from 'vitest'

import {
  compactionPromptValidationError,
  compactionValidationError,
} from '@/components/agent/agentRules'

const base = {
  triggerType: 'TOKEN_COUNT',
  triggerValue: 24000,
  compactionMode: 'WINDOW',
  windowSize: 40,
  compactionPrompt: '',
}

describe('compactionValidationError', () => {
  it('未启用压缩时不做校验', () => {
    expect(
      compactionValidationError(
        { ...base, triggerType: null, triggerValue: 0, windowSize: 0 },
        null,
      ),
    ).toBeNull()
  })

  it('token 阈值与窗口条数必须为正整数', () => {
    expect(compactionValidationError({ ...base, triggerValue: 0 }, 262144)).not.toBeNull()
    expect(compactionValidationError({ ...base, windowSize: 0 }, 262144)).not.toBeNull()
    expect(compactionValidationError(base, 262144)).toBeNull()
  })

  it('上下文百分比范围 1–100 且要求默认模型最大上下文有效', () => {
    const percent = { ...base, triggerType: 'CONTEXT_PERCENT', triggerValue: 80 }
    expect(compactionValidationError({ ...percent, triggerValue: 0 }, 262144)).not.toBeNull()
    expect(compactionValidationError({ ...percent, triggerValue: 101 }, 262144)).not.toBeNull()
    expect(compactionValidationError(percent, 262144)).toBeNull()
    expect(compactionValidationError(percent, 0)).toBe('请先配置默认模型最大上下文')
  })

  it('模型摘要不要求保留窗口条数', () => {
    const summary = { ...base, compactionMode: 'MODEL_SUMMARY', windowSize: 0, compactionPrompt: '请总结' }
    expect(compactionValidationError(summary, 262144)).toBeNull()
  })

  it('模型摘要必须填写压缩提示词', () => {
    const summary = { ...base, compactionMode: 'MODEL_SUMMARY', compactionPrompt: '   ' }
    expect(compactionValidationError(summary, 262144)).toBe('模型压缩必须填写压缩提示词')
    expect(
      compactionValidationError({ ...summary, compactionPrompt: '请总结对话' }, 262144),
    ).toBeNull()
  })
})

describe('compactionPromptValidationError', () => {
  it('按 UTF-8 16KB 限制提示词长度', () => {
    expect(compactionPromptValidationError('a'.repeat(16384))).toBeNull()
    expect(compactionPromptValidationError('中文'.repeat(2731))).not.toBeNull()
  })
})
