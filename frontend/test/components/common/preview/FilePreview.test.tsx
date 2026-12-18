import { act, fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import FilePreview from '@/components/common/preview/FilePreview'

/** 技能正文的入口文件名，与实际调用方保持一致 */
const SKILL_ENTRY = 'SKILL.md'

const MARKDOWN = `# 技能标题

- [包概述](#包概述)
- [快速开始](#快速开始)

## 📦 包概述

正文一段。

| 文件 | 说明 |
| --- | --- |
| SKILL.md | 正文 |

## 快速开始

\`\`\`bash
pnpm install
\`\`\`
`

describe('FilePreview', () => {
  // jsdom 没有实现滚动，锚点用例只关心是否把目标元素交给 scrollIntoView
  beforeEach(() => {
    Element.prototype.scrollIntoView = vi.fn()
  })

  it('把 Markdown 正文渲染成标题、表格与代码块，而不是源码', () => {
    const { container } = render(<FilePreview path={SKILL_ENTRY} content={MARKDOWN} />)

    const heading = screen.getByRole('heading', { level: 2, name: '📦 包概述' })
    // id 按 GitHub 的 slug 规则生成：去掉 emoji 后剩下的前导空格会变成连字符
    expect(heading).toHaveAttribute('id', '-包概述')
    expect(container.querySelector('table')).not.toBeNull()
    // 围栏语法本身不应出现在渲染结果里，代码块内容要保留
    expect(container.textContent).not.toContain('```')
    expect(container.textContent).toContain('pnpm install')
  })

  it('切到源码后回到原始 Markdown 文本', () => {
    render(<FilePreview path={SKILL_ENTRY} content={MARKDOWN} />)

    fireEvent.click(screen.getByText('源码'))

    expect(screen.getByText(/```bash/)).toBeInTheDocument()
    expect(screen.queryByRole('heading', { level: 2, name: '📦 包概述' })).toBeNull()
    expect(screen.getByText('预览')).toBeInTheDocument()
  })

  it('脚本类资源按代码块展示，同样可以切回源码', () => {
    const script = '#!/usr/bin/env bash\necho "build"\n'
    render(<FilePreview path="scripts/build.sh" content={script} />)

    expect(screen.getByText('源码')).toBeInTheDocument()
    fireEvent.click(screen.getByText('源码'))
    expect(screen.getByText(/echo "build"/)).toBeInTheDocument()
  })

  it('判定不出类型时按纯文本展示，且不给无意义的预览开关', () => {
    const { container } = render(<FilePreview path="notes" content="一行普通文本" />)

    expect(container.querySelector('pre')?.textContent).toBe('一行普通文本')
    expect(screen.queryByText('预览')).toBeNull()
    expect(screen.queryByText('源码')).toBeNull()
  })

  it('点击目录锚点会滚到对应标题，并拦住默认的 hash 跳转', () => {
    render(<FilePreview path={SKILL_ENTRY} content={MARKDOWN} />)

    const event = clickHashLink('快速开始')

    const target = screen.getByRole('heading', { level: 2, name: '快速开始' })
    expect(target.scrollIntoView).toHaveBeenCalledWith({ block: 'start', behavior: 'smooth' })
    expect(event.defaultPrevented).toBe(true)
  })

  it('目录里不带前导连字符的锚点，也能命中 emoji 开头的标题', () => {
    render(<FilePreview path={SKILL_ENTRY} content={MARKDOWN} />)

    clickHashLink('包概述')

    const target = screen.getByRole('heading', { level: 2, name: '📦 包概述' })
    expect(target.scrollIntoView).toHaveBeenCalledWith({ block: 'start', behavior: 'smooth' })
  })

  it('大 Markdown 先渲染首屏内容，剩余章节异步补齐', () => {
    vi.useFakeTimers()
    const content = Array.from(
      { length: 40 },
      (_, index) => `## 章节 ${index}\n\n${'正文内容'.repeat(400)}`,
    ).join('\n\n')
    try {
      render(<FilePreview path={SKILL_ENTRY} content={content} />)

      expect(screen.getByRole('heading', { level: 2, name: '章节 0' })).toBeInTheDocument()
      expect(screen.queryByRole('heading', { level: 2, name: '章节 39' })).toBeNull()
      expect(screen.getByText('正在加载剩余内容…')).toBeInTheDocument()

      for (let step = 0; step < 100; step += 1) {
        if (screen.queryByText('正在加载剩余内容…') === null) break
        act(() => {
          vi.runOnlyPendingTimers()
        })
      }

      expect(screen.getByRole('heading', { level: 2, name: '章节 39' })).toBeInTheDocument()
      expect(screen.queryByText('正在加载剩余内容…')).toBeNull()
    } finally {
      vi.useRealTimers()
    }
  })
})

/** 派发一次真实点击：handler 挂在滚动容器上，靠冒泡拿到锚点 */
function clickHashLink(name: string): MouseEvent {
  const event = new MouseEvent('click', { bubbles: true, cancelable: true })
  screen.getByRole('link', { name }).dispatchEvent(event)
  return event
}
