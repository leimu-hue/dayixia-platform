import { App } from 'antd'
import { render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import HomePage from '@/pages/home/HomePage'

vi.mock('@/context/AuthContext', () => ({
  useAuth: () => ({ user: null, status: 'anonymous' }),
}))

vi.mock('@/context/useAuthAction', () => ({
  useAuthAction: () => ({ runWithLogin: vi.fn() }),
}))

describe('HomePage', () => {
  it('使用 agentic-ui 对话启动组件与 Markdown 输入框渲染首页', () => {
    render(
      <App>
        <HomePage />
      </App>,
    )

    expect(screen.getByText('想搭点什么？')).toBeInTheDocument()
    expect(screen.getByText('一句话描述你想搭的应用，其余的交给搭一下。')).toBeInTheDocument()
    expect(screen.getByText('你好，访客')).toBeInTheDocument()
    expect(screen.getByText('网页')).toBeInTheDocument()
    expect(screen.getByText('小程序')).toBeInTheDocument()
    expect(screen.getByText('工具')).toBeInTheDocument()
    expect(screen.getByText('游戏')).toBeInTheDocument()
  })
})
