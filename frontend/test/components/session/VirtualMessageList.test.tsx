import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import VirtualMessageList from '@/components/session/VirtualMessageList'

describe('VirtualMessageList', () => {
  it('只渲染视口附近消息，滚动后切换到新的窗口', () => {
    const items = Array.from({ length: 100 }, (_, index) => index)
    render(
      <VirtualMessageList
        items={items}
        getKey={(item) => item}
        renderItem={(item) => <div>消息 {item}</div>}
        header={
          <button type="button" onClick={vi.fn()}>
            加载更早的消息
          </button>
        }
        footer={<div>正在生成</div>}
        estimateItemHeight={100}
        overscan={0}
      />,
    )

    expect(screen.getByText('消息 0')).toBeInTheDocument()
    expect(screen.queryByText('消息 99')).toBeNull()
    expect(screen.getByText('加载更早的消息')).toBeInTheDocument()
    expect(screen.getByText('正在生成')).toBeInTheDocument()

    const viewport = screen.getByTestId('virtual-message-list')
    Object.defineProperty(viewport, 'scrollTop', {
      value: 5000,
      writable: true,
      configurable: true,
    })
    Object.defineProperty(viewport, 'scrollHeight', {
      value: 10000,
      writable: true,
      configurable: true,
    })
    Object.defineProperty(viewport, 'clientHeight', {
      value: 768,
      writable: true,
      configurable: true,
    })
    fireEvent.scroll(viewport)

    expect(screen.getByText('消息 50')).toBeInTheDocument()
    expect(screen.queryByText('消息 0')).toBeNull()
  })

  it('空列表展示传入的空态', () => {
    render(
      <VirtualMessageList
        items={[] as number[]}
        getKey={(item) => item}
        renderItem={(item) => <div>{item}</div>}
        empty={<div>还没有消息</div>}
      />,
    )

    expect(screen.getByText('还没有消息')).toBeInTheDocument()
  })
})
