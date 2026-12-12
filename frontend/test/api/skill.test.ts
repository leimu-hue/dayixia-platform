import { describe, expect, it, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  request: vi.fn(async () => null),
  IMPORT_TIMEOUT_MS: 180_000,
}))

import { request } from '@/api/client'
import {
  commitSkillBatch,
  encodeResourcePath,
  fetchSkillBatch,
  prepareSkillBatchRemote,
} from '@/api/skill'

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

describe('批次接口', () => {
  it('远程准备使用长超时且不带覆盖开关', async () => {
    vi.mocked(request).mockClear()

    await prepareSkillBatchRemote({
      url: 'https://github.com/vercel-labs/agent-skills',
      ref: 'main',
    })

    expect(request).toHaveBeenCalledWith(
      '/admin/ai/skills/imports/remote',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ url: 'https://github.com/vercel-labs/agent-skills', ref: 'main' }),
      }),
      180_000,
    )
  })

  it('批量提交走 commits 路径并携带勾选项', async () => {
    vi.mocked(request).mockClear()

    await commitSkillBatch('abc', { candidateIds: ['1', '2'], overwrite: true })

    expect(request).toHaveBeenCalledWith(
      '/admin/ai/skills/imports/abc/commit',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ candidateIds: ['1', '2'], overwrite: true }),
      }),
      180_000,
    )
  })

  it('查询批次按候选页传参', async () => {
    vi.mocked(request).mockClear()

    await fetchSkillBatch('abc', 2, 5)

    expect(request).toHaveBeenCalledWith('/admin/ai/skills/imports/abc?candidatePage=2&candidateSize=5')
  })
})
