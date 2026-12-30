import { describe, expect, it } from 'vitest'

import {
  CONTEXT_WINDOW_PRESETS,
  contextWindowTokensValidationError,
  DEFAULT_CONTEXT_WINDOW_TOKENS,
  formatContextWindowTokens,
  formatMaxTokens,
  hasTextOutput,
  isContextWindowPreset,
  MAX_CONTEXT_WINDOW_TOKENS,
} from '@/components/ai/modelRules'

describe('hasTextOutput', () => {
  it('未配置输出模态时视为不支持文本', () => {
    expect(hasTextOutput(undefined)).toBe(false)
    expect(hasTextOutput([])).toBe(false)
  })

  it('只含非文本模态时为 false', () => {
    expect(hasTextOutput(['IMAGE', 'AUDIO'])).toBe(false)
  })

  it('含 TEXT 时为 true', () => {
    expect(hasTextOutput(['TEXT'])).toBe(true)
    expect(hasTextOutput(['IMAGE', 'TEXT'])).toBe(true)
  })
})

describe('formatMaxTokens', () => {
  it('0 表示不指定上限，展示为默认', () => {
    expect(formatMaxTokens(0)).toBe('默认')
  })

  it('正数按字面展示', () => {
    expect(formatMaxTokens(1024)).toBe('1024')
  })
})

describe('contextWindowTokens rules', () => {
  it('默认值为 256K', () => {
    expect(DEFAULT_CONTEXT_WINDOW_TOKENS).toBe(262144)
  })

  it('接受 1 到 10000000 的正整数', () => {
    expect(contextWindowTokensValidationError(1)).toBeNull()
    expect(contextWindowTokensValidationError(DEFAULT_CONTEXT_WINDOW_TOKENS)).toBeNull()
    expect(contextWindowTokensValidationError(MAX_CONTEXT_WINDOW_TOKENS)).toBeNull()
  })

  it('拒绝空值、非正整数与超上限', () => {
    expect(contextWindowTokensValidationError(undefined)).not.toBeNull()
    expect(contextWindowTokensValidationError(0)).not.toBeNull()
    expect(contextWindowTokensValidationError(-1)).not.toBeNull()
    expect(contextWindowTokensValidationError(1.5)).not.toBeNull()
    expect(contextWindowTokensValidationError(MAX_CONTEXT_WINDOW_TOKENS + 1)).not.toBeNull()
  })

  it('常用档位包含默认 256K，自定义值不命中档位', () => {
    expect(CONTEXT_WINDOW_PRESETS.some((preset) => preset.value === 262144)).toBe(true)
    expect(isContextWindowPreset(262144)).toBe(true)
    expect(isContextWindowPreset(1048576)).toBe(true)
    expect(isContextWindowPreset(262145)).toBe(false)
    expect(isContextWindowPreset(200000)).toBe(false)
  })

  it('展示口径为十进制整数，缺失展示占位符', () => {
    expect(formatContextWindowTokens(262144)).toBe('262144')
    expect(formatContextWindowTokens(undefined)).toBe('—')
  })
})
