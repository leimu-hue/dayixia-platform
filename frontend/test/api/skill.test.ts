import { describe, expect, it } from 'vitest'

import { encodeResourcePath } from '@/api/skill'

describe('encodeResourcePath', () => {
  it('保留路径分隔符，只转义每一段', () => {
    expect(encodeResourcePath('references/table patterns.md')).toBe(
      'references/table%20patterns.md',
    )
  })

  it('转义含特殊字符的段', () => {
    expect(encodeResourcePath('a/b:c#d.md')).toBe('a/b%3Ac%23d.md')
  })

  it('单段路径原样返回', () => {
    expect(encodeResourcePath('SKILL.md')).toBe('SKILL.md')
  })

  it('中文字段按 UTF-8 转义', () => {
    expect(encodeResourcePath('参考/表格.md')).toBe(
      '%E5%8F%82%E8%80%83/%E8%A1%A8%E6%A0%BC.md',
    )
  })
})
