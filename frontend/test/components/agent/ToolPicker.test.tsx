import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'

import type { AgentToolGroup } from '@/api/types/agent'
import ToolPicker from '@/components/agent/ToolPicker'

const groups: AgentToolGroup[] = [
  {
    group: 'edit_file',
    description: '替换工作区文本文件中的精确文本',
    requiresSandbox: false,
    tools: [
      {
        name: 'edit_file',
        description: '替换工作区文本文件中的精确文本',
        requiresSandbox: false,
      },
    ],
  },
  {
    group: 'skill',
    description: '技能工具',
    requiresSandbox: false,
    tools: [
      { name: 'skill', description: '加载技能', requiresSandbox: false },
      { name: 'skill_resource', description: '读取资源', requiresSandbox: false },
    ],
  },
]

describe('ToolPicker', () => {
  it('单工具组只渲染一个勾选项，不再重复展示整组选择', () => {
    render(<ToolPicker groups={groups} loading={false} error={null} onRetry={() => {}} value={[]} onChange={() => {}} />)

    // 每个组只保留一个勾选项：单工具组一个，多工具组一个整组勾选
    expect(screen.getAllByRole('checkbox')).toHaveLength(2)
    expect(screen.queryByText('整组选择')).not.toBeInTheDocument()
    expect(screen.getAllByText('edit_file')).toHaveLength(1)
  })

  it('单工具组勾选提交该工具名', () => {
    const onChange = vi.fn()
    render(<ToolPicker groups={groups} loading={false} error={null} onRetry={() => {}} value={[]} onChange={onChange} />)

    fireEvent.click(screen.getByRole('checkbox', { name: /edit_file/ }))

    expect(onChange).toHaveBeenCalledWith(['edit_file'])
  })

  it('多工具组按整组提交，组内工具只作为说明列出', () => {
    const onChange = vi.fn()
    render(<ToolPicker groups={groups} loading={false} error={null} onRetry={() => {}} value={[]} onChange={onChange} />)

    fireEvent.click(screen.getByRole('checkbox', { name: /整组挂载/ }))

    expect(onChange).toHaveBeenCalledWith(['skill', 'skill_resource'])
    expect(screen.getAllByText('skill_resource')).toHaveLength(1)
  })
})
