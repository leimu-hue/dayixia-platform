import { describe, expect, it, vi } from 'vitest'

vi.mock('@/api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/api/client')>()
  return { ...actual, request: vi.fn(async () => null) }
})

import { IMPORT_TIMEOUT_MS, request } from '@/api/client'
import {
  commitSkillBatch,
  compareSkillVersions,
  discardSkillEditVersion,
  encodeResourcePath,
  ensureSkillEditVersion,
  fetchSkillBatch,
  fetchSkillVersionResource,
  fetchSkillVersions,
  prepareSkillBatchRemote,
  publishSkillEditVersion,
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
      IMPORT_TIMEOUT_MS,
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
      IMPORT_TIMEOUT_MS,
    )
  })

  it('查询批次按候选页传参', async () => {
    vi.mocked(request).mockClear()

    await fetchSkillBatch('abc', 2, 5)

    expect(request).toHaveBeenCalledWith('/admin/ai/skills/imports/abc?candidatePage=2&candidateSize=5')
  })
})

describe('技能版本接口', () => {
  it('查询版本列表时传递分页与状态筛选', async () => {
    vi.mocked(request).mockClear()

    await fetchSkillVersions(7, { page: 2, size: 20, status: 'PUBLISHED' })

    expect(request).toHaveBeenCalledWith(
      '/admin/ai/skills/7/versions?page=2&size=20&status=PUBLISHED',
    )
  })

  it('版本资源路径逐段编码并保留分隔符', async () => {
    vi.mocked(request).mockClear()

    await fetchSkillVersionResource(7, 42, '参考资料/table patterns.md')

    expect(request).toHaveBeenCalledWith(
      '/admin/ai/skills/7/versions/42/files/%E5%8F%82%E8%80%83%E8%B5%84%E6%96%99/table%20patterns.md',
    )
  })

  it('版本对比可选传基线版本', async () => {
    vi.mocked(request).mockClear()

    await compareSkillVersions(7, 42, 39)

    expect(request).toHaveBeenCalledWith(
      '/admin/ai/skills/7/versions/42/compare?baseVersionId=39',
    )
  })

  it('创建、发布与放弃编辑版本使用对应接口和方法', async () => {
    vi.mocked(request).mockClear()

    await ensureSkillEditVersion(7, { baseVersionId: 39, overwrite: true })
    await publishSkillEditVersion(7, { note: 'release' })
    await discardSkillEditVersion(7)

    expect(request).toHaveBeenNthCalledWith(
      1,
      '/admin/ai/skills/7/edit-version',
      { method: 'POST', body: JSON.stringify({ baseVersionId: 39, overwrite: true }) },
    )
    expect(request).toHaveBeenNthCalledWith(
      2,
      '/admin/ai/skills/7/edit-version/publish',
      { method: 'POST', body: JSON.stringify({ note: 'release' }) },
    )
    expect(request).toHaveBeenNthCalledWith(3, '/admin/ai/skills/7/edit-version', {
      method: 'DELETE',
    })
  })
})
