import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'

vi.mock('@/api/skill', () => ({
  fetchSkills: vi.fn(),
}))

import { fetchSkills } from '@/api/skill'
import type { Skill } from '@/api/types/skill'
import { SkillSourceType } from '@/api/types/skill'
import { EnabledStatus } from '@/api/types/common'
import SkillPickerModal from '@/components/agent/SkillPickerModal'

const skill: Skill = {
  id: 1,
  name: '代码审查',
  description: '检查改动里的问题',
  whenToUse: '提交前',
  status: EnabledStatus.Enabled,
  sort: 0,
  sourceType: SkillSourceType.Upload,
  sourceUrl: '',
  fileCount: 0,
  totalSize: 0,
  revision: 1,
  currentVersionId: 1,
  editVersionId: 0,
  createTime: '2026-12-10T10:00:00+08:00',
  updateTime: '2026-12-10T10:00:00+08:00',
}

function renderModal(selected: { id: number; name: string }[], onOk = vi.fn()) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  render(
    <QueryClientProvider client={client}>
      <SkillPickerModal value={selected} onCancel={() => undefined} onOk={onOk} />
    </QueryClientProvider>,
  )
  return onOk
}

describe('SkillPickerModal', () => {
  it('用 Listy 渲染技能行，勾选后随确定一起回传', async () => {
    // 旧 List 组件在 antd 6 已废弃，这里顺带盯住别再换回去
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined)
    vi.mocked(fetchSkills).mockResolvedValue({ total: 1, page: 1, size: 10, list: [skill] })

    const onOk = renderModal([])

    expect(await screen.findByText('代码审查')).toBeInTheDocument()
    expect(document.querySelector('.ant-listy-item')).not.toBeNull()
    expect(document.querySelector('.ant-list')).toBeNull()

    fireEvent.click(screen.getByRole('checkbox', { name: /代码审查/ }))
    fireEvent.click(screen.getByRole('button', { name: /确\s*定/ }))

    expect(onOk).toHaveBeenCalledWith([{ id: 1, name: '代码审查' }])
    expect(consoleError.mock.calls.flat().join(' ')).not.toContain('deprecated')
  })

  it('已选技能在打开时保留，取消勾选后从结果里移除', async () => {
    vi.mocked(fetchSkills).mockResolvedValue({ total: 1, page: 1, size: 10, list: [skill] })

    const onOk = renderModal([{ id: 1, name: '代码审查' }])

    const checkbox = await screen.findByRole('checkbox', { name: /代码审查/ })
    expect(checkbox).toBeChecked()

    fireEvent.click(checkbox)
    fireEvent.click(screen.getByRole('button', { name: /确\s*定/ }))

    expect(onOk).toHaveBeenCalledWith([])
  })

  it('没有可选技能时给出空状态', async () => {
    vi.mocked(fetchSkills).mockResolvedValue({ total: 0, page: 1, size: 10, list: [] })

    renderModal([])

    expect(await screen.findByText('暂无可选技能')).toBeInTheDocument()
  })
})
