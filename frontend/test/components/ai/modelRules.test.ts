import { describe, expect, it } from 'vitest'

import { formatMaxTokens, hasTextOutput } from '@/components/ai/modelRules'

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
