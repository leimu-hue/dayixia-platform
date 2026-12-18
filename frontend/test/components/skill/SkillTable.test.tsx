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
  currentVersionId: 11,
  editVersionId: 0,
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
  currentVersionId: 12,
}

function renderTable(skills: Skill[]) {
  return render(
    <SkillTable
      skills={skills}
      total={skills.length}
      page={1}
      size={10}
      loading={false}
      onPageChange={noop}
      onDetail={noop}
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

  it('提供详情与删除操作', () => {
    renderTable([remoteSkill])
    expect(screen.getAllByRole('button', { name: '详情' }).length).toBeGreaterThan(0)
    expect(screen.getAllByRole('button', { name: '删除' }).length).toBeGreaterThan(0)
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

  it('显示当前发布版本与编辑版本状态', () => {
    renderTable([{ ...remoteSkill, editVersionId: 13 }])
    expect(screen.getByText('v2')).toBeInTheDocument()
    expect(screen.getByText('edit 编辑中')).toBeInTheDocument()
  })
})
