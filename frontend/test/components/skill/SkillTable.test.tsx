import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import type { Skill } from '@/api/types/skill'
import SkillTable from '@/components/skill/SkillTable'

const noop = () => {}

const remoteSkill: Skill = {
  id: 1,
  name: 'admin-page-builder',
  description: '生成后台管理页面时使用',
  whenToUse: '用户要求搭建管理后台页面时',
  status: 1,
  sort: 0,
  sourceType: 'GITHUB',
  sourceUrl: 'https://github.com/dayixia/skills/tree/main/admin-page-builder',
  fileCount: 3,
  totalSize: 3180,
  revision: 2,
  createTime: '2026-12-06 10:00:00',
  updateTime: '2026-12-06 11:20:00',
}

const uploadSkill: Skill = {
  ...remoteSkill,
  id: 2,
  name: 'react-form-validation',
  sourceType: 'UPLOAD',
  sourceUrl: '',
  revision: 1,
}

function renderTable(skills: Skill[]) {
  return render(
    <SkillTable
      skills={skills}
      total={skills.length}
      page={1}
      size={10}
      loading={false}
      statusPendingId={null}
      onPageChange={noop}
      onToggle={noop}
      onDetail={noop}
      onEdit={noop}
      onResync={noop}
      onDelete={noop}
    />,
  )
}

describe('SkillTable', () => {
  it('展示名称、来源、版本与资源统计', () => {
    renderTable([remoteSkill])

    expect(screen.getByText('admin-page-builder')).toBeInTheDocument()
    expect(screen.getByText('GitHub')).toBeInTheDocument()
    expect(screen.getByText('#1 · rev 2')).toBeInTheDocument()
    expect(screen.getByText('3 个 · 3.1 KB')).toBeInTheDocument()
    expect(screen.getByText('github.com/dayixia/skills/tree/main/admin-page-builder')).toBeInTheDocument()
  })

  it('远程来源提供「同步」操作', () => {
    renderTable([remoteSkill])
    // antd Table 会额外渲染一行测量行，同一按钮可能出现多次，只断言有无
    expect(screen.getAllByRole('button', { name: '同步' }).length).toBeGreaterThan(0)
  })

  it('上传来源没有「同步」操作', () => {
    renderTable([uploadSkill])
    expect(screen.queryByRole('button', { name: '同步' })).not.toBeInTheDocument()
  })

  it('上传来源没有来源地址时只显示类型标签，不渲染空占位', () => {
    renderTable([uploadSkill])
    expect(screen.getByText('本地上传')).toBeInTheDocument()
    expect(screen.queryByText('—')).not.toBeInTheDocument()
  })

  it('列表为空时给出下一步动作', () => {
    renderTable([])
    expect(
      screen.getByText('没有符合条件的技能。调整筛选，或点击右上角「导入技能」开始。'),
    ).toBeInTheDocument()
  })
})
