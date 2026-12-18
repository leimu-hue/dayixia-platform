import { render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'

import ErrorBoundary from '@/components/common/feedback/ErrorBoundary'

/** 故意抛错的子组件，用于验证兜底渲染 */
function Boom(): never {
  throw new Error('boom')
}

describe('ErrorBoundary', () => {
  it('正常时直接渲染子组件', () => {
    render(
      <ErrorBoundary>
        <p>ok</p>
      </ErrorBoundary>,
    )

    expect(screen.getByText('ok')).toBeInTheDocument()
    expect(screen.queryByText('页面出错了')).not.toBeInTheDocument()
  })

  it('子组件抛错时展示兜底页面与刷新入口', () => {
    // React 会把渲染异常打到 console.error，测试里屏蔽掉避免噪音
    vi.spyOn(console, 'error').mockImplementation(() => {})

    render(
      <ErrorBoundary>
        <Boom />
      </ErrorBoundary>,
    )

    expect(screen.getByText('页面出错了')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '刷新页面' })).toBeInTheDocument()
  })
})
