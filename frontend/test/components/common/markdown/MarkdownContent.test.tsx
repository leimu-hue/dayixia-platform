import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import MarkdownContent from '@/components/common/markdown/MarkdownContent'

describe('MarkdownContent', () => {
  it('渲染标题锚点、外链与 GFM 表格', () => {
    render(
      <MarkdownContent
        content={'[外部](https://example.com)\n\n## 目录\n\n| 列 | 值 |\n| --- | --- |\n| A | 1 |'}
      />,
    )

    const heading = screen.getByRole('heading', { level: 2, name: '目录' })
    expect(heading).toHaveAttribute('id', '目录')
    const external = screen.getByRole('link', { name: '外部' })
    expect(external).toHaveAttribute('target', '_blank')
    expect(external).toHaveAttribute('rel', 'noreferrer')
    expect(screen.getByRole('table')).toBeInTheDocument()
  })
})
