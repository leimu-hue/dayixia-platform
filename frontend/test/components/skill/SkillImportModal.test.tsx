import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import type { ComponentProps } from 'react'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/skill', () => ({
  fetchResumableSkillBatches: vi.fn(),
  fetchSkillBatch: vi.fn(),
  prepareSkillBatchUpload: vi.fn(),
  prepareSkillBatchRemote: vi.fn(),
  abandonSkillBatch: vi.fn(),
  commitSkillBatch: vi.fn(),
}))

import {
  abandonSkillBatch,
  commitSkillBatch,
  fetchResumableSkillBatches,
  fetchSkillBatch,
  prepareSkillBatchRemote,
} from '@/api/skill'
import type { SkillBatch, SkillBatchSummary } from '@/api/types/skill'
import { ApiError } from '@/api/client'
import SkillImportModal from '@/components/skill/SkillImportModal'

const noop = () => undefined

const summary: SkillBatchSummary = {
  batchId: 'b1',
  status: 'PARTIAL',
  sourceType: 'UPLOAD',
  sourceFileName: 'skills-bundle.zip',
  sourceUrl: '',
  sourceRef: '',
  scanRoot: '',
  candidateTotal: 2,
  expiresAt: new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString(),
  updateTime: '2026-12-09T13:58:12+08:00',
}

const batch: SkillBatch = {
  batchId: 'b1',
  status: 'SELECTABLE',
  sourceType: 'UPLOAD',
  sourceFileName: 'skills-bundle.zip',
  sourceUrl: '',
  sourceRef: '',
  scanRoot: '',
  expiresAt: summary.expiresAt,
  candidates: [
    {
      candidateId: '1',
      path: 'skills/a',
      name: 'a',
      fileCount: 3,
      status: 'READY',
      message: '',
      lastResult: '',
      lastErrorCode: 0,
    },
    {
      candidateId: '2',
      path: 'skills/broken',
      name: '',
      fileCount: 0,
      status: 'INVALID',
      message: 'no SKILL.md',
      lastResult: '',
      lastErrorCode: 0,
    },
  ],
  candidateTotal: 2,
  candidatePage: 1,
  hiddenCount: 0,
  warnings: [],
}

function renderModal(props: Partial<ComponentProps<typeof SkillImportModal>> = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <SkillImportModal onClose={noop} onImported={noop} onOpenDetail={noop} {...props} />
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.mocked(fetchResumableSkillBatches).mockResolvedValue({ batches: [] })
  vi.mocked(fetchSkillBatch).mockResolvedValue(batch)
  vi.mocked(prepareSkillBatchRemote).mockResolvedValue(batch)
  vi.mocked(abandonSkillBatch).mockResolvedValue(null)
  vi.mocked(commitSkillBatch).mockResolvedValue({
    batchId: 'b1',
    batchStatus: 'COMMITTED',
    total: 1,
    succeeded: 1,
    failed: 0,
    items: [
      {
        path: 'skills/a',
        name: 'a',
        status: 'CREATED',
        candidateId: '1',
        skill: {
          id: 12,
          name: 'a',
          description: 'd',
          whenToUse: '',
          status: 1,
          sort: 0,
          sourceType: 'UPLOAD',
          sourceUrl: '',
          fileCount: 3,
          totalSize: 1024,
          revision: 1,
          currentVersionId: 0,
          editVersionId: 13,
          createTime: '',
          updateTime: '',
        },
        errorCode: 0,
        errorMessage: '',
        warnings: [],
      },
    ],
  })
})

describe('SkillImportModal', () => {
  it('没有未完成批次时进入准备表单', async () => {
    renderModal()

    expect(await screen.findByText('上传技能包')).toBeInTheDocument()
    expect(screen.getByText('准备后不会立即写入')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '开始准备' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '继续上次准备' })).not.toBeInTheDocument()
  })

  it('切到远程地址展示 URL、分支与来源内子目录输入', async () => {
    renderModal()

    fireEvent.click(await screen.findByText('远程地址'))

    expect(
      screen.getByPlaceholderText('https://github.com/owner/repo/tree/main/skills'),
    ).toBeInTheDocument()
    expect(screen.getByPlaceholderText('main')).toBeInTheDocument()
    expect(screen.getByPlaceholderText('skills')).toBeInTheDocument()
  })

  it('存在未完成批次时展示继续卡片，来源按上传文件名渲染', async () => {
    vi.mocked(fetchResumableSkillBatches).mockResolvedValue({ batches: [summary] })
    renderModal()

    expect(await screen.findByText('skills-bundle.zip')).toBeInTheDocument()
    expect(screen.getByText('候选技能 2 个')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '放弃并重新准备' })).toBeInTheDocument()
    expect(screen.getByText('上次提交存在失败项，继续后可只重试失败项。')).toBeInTheDocument()
  })

  it('继续上次准备后展示候选勾选与提交入口', async () => {
    vi.mocked(fetchResumableSkillBatches).mockResolvedValue({ batches: [summary] })
    renderModal()

    fireEvent.click(await screen.findByRole('button', { name: '继续上次准备' }))

    expect(await screen.findByText('已勾选 1 项')).toBeInTheDocument()
    // INVALID 候选不可勾选，仍展示但标注原因
    expect(screen.getByText('说明文件无法解析')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /提交 1 项/ })).toBeInTheDocument()
  })

  it('提交后展示逐项结果', async () => {
    vi.mocked(fetchResumableSkillBatches).mockResolvedValue({ batches: [summary] })
    renderModal()

    fireEvent.click(await screen.findByRole('button', { name: '继续上次准备' }))
    fireEvent.click(await screen.findByRole('button', { name: /提交 1 项/ }))

    await waitFor(() =>
      expect(commitSkillBatch).toHaveBeenCalledWith('b1', { candidateIds: ['1'], overwrite: false }),
    )
    expect(await screen.findByText('已写入 1 个技能')).toBeInTheDocument()
    expect(screen.getByText('新建')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '查看详情' })).toBeInTheDocument()
  })

  it('编辑指定技能时只选中同名候选并强制覆盖 edit 草稿', async () => {
    vi.mocked(fetchResumableSkillBatches).mockResolvedValue({ batches: [summary] })
    const onOpenDetail = vi.fn()
    renderModal({ targetSkillName: 'a', forceOverwrite: true, onOpenDetail })

    fireEvent.click(await screen.findByRole('button', { name: '继续上次准备' }))
    expect(await screen.findByText('已勾选 1 项')).toBeInTheDocument()
    expect(screen.getByText('覆盖技能「a」的 edit 草稿')).toBeInTheDocument()
    fireEvent.click(await screen.findByRole('button', { name: /提交 1 项/ }))

    await waitFor(() =>
      expect(commitSkillBatch).toHaveBeenCalledWith('b1', { candidateIds: ['1'], overwrite: true }),
    )
    fireEvent.click(await screen.findByRole('button', { name: '查看详情' }))
    expect(onOpenDetail).toHaveBeenCalledWith(12, 13)
  })

  it('准备中的批次不给继续入口，只提示放弃后重新准备', async () => {
    vi.mocked(fetchResumableSkillBatches).mockResolvedValue({
      batches: [{ ...summary, status: 'PREPARING', candidateTotal: 0 }],
    })
    renderModal()

    expect(await screen.findByText('候选尚未生成')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '放弃并重新准备' })).toBeInTheDocument()
    // 没有候选可勾选，继续进去只是空清单
    expect(screen.queryByRole('button', { name: '继续上次准备' })).not.toBeInTheDocument()
  })

  it('可继续批次查询失败时给出提示，不当作没有未完成批次', async () => {
    vi.mocked(fetchResumableSkillBatches).mockRejectedValue(new ApiError(50000, '服务异常，请稍后重试'))
    renderModal()

    expect(await screen.findByText('无法获取未完成的导入准备')).toBeInTheDocument()
    expect(screen.getByText('服务异常，请稍后重试')).toBeInTheDocument()
  })

  it('放弃并重新准备会调用放弃接口', async () => {
    vi.mocked(fetchResumableSkillBatches).mockResolvedValue({ batches: [summary] })
    renderModal()

    fireEvent.click(await screen.findByRole('button', { name: '放弃并重新准备' }))

    await waitFor(() => expect(abandonSkillBatch).toHaveBeenCalledWith('b1'))
  })
})
