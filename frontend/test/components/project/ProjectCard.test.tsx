import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { InitSource, InitStatus, type ProjectSummary } from '@/api/types/project'
import ProjectCard from '@/components/project/ProjectCard'

const readyProject: ProjectSummary = {
  id: 1,
  name: '渠道接入说明',
  description: '整理新渠道接入的前置条件与联调清单',
  initStatus: InitStatus.Ready,
  initSource: InitSource.Github,
  sessionCount: 2,
  createTime: '2026-12-14 10:00:00',
  updateTime: '2026-12-14 10:31:00',
}

function renderCard(project: ProjectSummary = readyProject, retrying = false) {
  const handlers = {
    onOpen: vi.fn(),
    onRename: vi.fn(),
    onRetry: vi.fn(),
    onDelete: vi.fn(),
  }
  render(<ProjectCard project={project} retrying={retrying} {...handlers} />)
  return handlers
}

describe('ProjectCard', () => {
  it('展示名称、状态、描述、来源与会话数，点击卡片打开项目', () => {
    const handlers = renderCard()

    expect(screen.getByText('渠道接入说明')).toBeInTheDocument()
    expect(screen.getByText('就绪')).toBeInTheDocument()
    expect(screen.getByText('整理新渠道接入的前置条件与联调清单')).toBeInTheDocument()
    expect(screen.getByText('GitHub')).toBeInTheDocument()
    expect(screen.getByText('2 个会话')).toBeInTheDocument()
    expect(screen.getByText('更新于 12-14 10:31')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: '打开项目 渠道接入说明' }))
    expect(handlers.onOpen).toHaveBeenCalledWith(readyProject)
    expect(handlers.onRetry).not.toHaveBeenCalled()
  })

  it('没有描述时使用占位文案', () => {
    renderCard({ ...readyProject, description: '' })
    expect(screen.getByText('暂无描述')).toBeInTheDocument()
  })

  it('只有非空白项目导入失败时才提供重试导入', () => {
    const failed = { ...readyProject, initStatus: InitStatus.Failed }
    const { unmount } = render(
      <ProjectCard
        project={failed}
        retrying
        onOpen={vi.fn()}
        onRename={vi.fn()}
        onRetry={vi.fn()}
        onDelete={vi.fn()}
      />,
    )
    expect(screen.getByRole('button', { name: /重试导入/ })).toBeInTheDocument()
    unmount()

    renderCard({ ...failed, initSource: InitSource.Blank, initStatus: InitStatus.Failed })
    expect(screen.queryByRole('button', { name: /重试导入/ })).toBeNull()
  })

  it('卡片内操作不会冒泡触发打开', () => {
    const handlers = renderCard({ ...readyProject, initStatus: InitStatus.Failed })

    fireEvent.click(screen.getByRole('button', { name: '重命名' }))
    fireEvent.click(screen.getByRole('button', { name: '删除' }))
    fireEvent.click(screen.getByRole('button', { name: '重试导入' }))

    expect(handlers.onRename).toHaveBeenCalledWith(expect.objectContaining({ id: 1 }))
    expect(handlers.onDelete).toHaveBeenCalledWith(expect.objectContaining({ id: 1 }))
    expect(handlers.onRetry).toHaveBeenCalledWith(expect.objectContaining({ id: 1 }))
    expect(handlers.onOpen).not.toHaveBeenCalled()
  })
})
