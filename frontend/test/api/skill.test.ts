import { describe, expect, it, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  request: vi.fn(async () => null),
  IMPORT_TIMEOUT_MS: 180_000,
}))

import { request } from '@/api/client'
import { encodeResourcePath, importSkillRemote } from '@/api/skill'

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

describe('importSkillRemote', () => {
  it('远程导入使用长超时', async () => {
    vi.mocked(request).mockClear()

    await importSkillRemote({
      url: 'https://github.com/vercel-labs/agent-skills',
      overwrite: false,
    })

    expect(request).toHaveBeenCalledWith(
      '/admin/ai/skills/import/remote',
      expect.objectContaining({ method: 'POST' }),
      180_000,
    )
  })
})
