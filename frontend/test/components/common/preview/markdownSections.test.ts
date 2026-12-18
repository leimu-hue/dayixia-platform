import { describe, expect, it } from 'vitest'

import {
  LARGE_MARKDOWN_THRESHOLD,
  splitMarkdownSections,
} from '@/components/common/preview/markdownSections'

function headingSection(index: number, repeats = 60): string {
  return `## 章节 ${index}\n\n${'正文内容'.repeat(repeats)}`
}

describe('splitMarkdownSections', () => {
  it('小文件保持单分片', () => {
    const content = '# 标题\n\n正文'
    expect(splitMarkdownSections(content)).toEqual([content])
  })

  it('大文件按顶层标题切分，正文标题前不丢内容', () => {
    const content = Array.from({ length: 30 }, (_, index) => headingSection(index, 1000)).join('\n\n')
    expect(content.length).toBeGreaterThan(LARGE_MARKDOWN_THRESHOLD)

    const sections = splitMarkdownSections(content)

    expect(sections.length).toBeGreaterThan(1)
    expect(sections[0]).toContain('## 章节 0')
    expect(sections.at(-1)).toContain('## 章节 29')
  })

  it('代码围栏内的 # 行不会被当成标题切分', () => {
    const fence = `\`\`\`bash\n# 这不是标题\n${'echo hello\n'.repeat(100)}\`\`\``
    const content = `${headingSection(0, 5000)}\n\n${fence}\n\n${headingSection(1, 5000)}`
    expect(content.length).toBeGreaterThan(LARGE_MARKDOWN_THRESHOLD)

    const sections = splitMarkdownSections(content)

    expect(sections.length).toBeGreaterThan(1)
    expect(sections.some((section) => section.includes('# 这不是标题'))).toBe(true)
    expect(sections.every((section) => !section.startsWith('# 这不是标题'))).toBe(true)
  })

  it('存在引用式链接定义时不切分，避免跨分片引用失效', () => {
    const content = `${headingSection(0, 5000)}\n\n[ref]: https://example.com\n\n${headingSection(1, 5000)}`
    expect(content.length).toBeGreaterThan(LARGE_MARKDOWN_THRESHOLD)

    expect(splitMarkdownSections(content)).toEqual([content])
  })

  it('超长章节按空行继续切分，且不拆开代码块', () => {
    const bigFence = `\`\`\`ts\n${'const value = 1\n'.repeat(400)}\`\`\``
    const paragraphs = Array.from({ length: 30 }, () => '很长的段落。'.repeat(250)).join('\n\n')
    const content = `## 大章节\n\n${bigFence}\n\n${paragraphs}`
    expect(content.length).toBeGreaterThan(LARGE_MARKDOWN_THRESHOLD)

    const sections = splitMarkdownSections(content)

    expect(sections.length).toBeGreaterThan(1)
    expect(sections[0]).toContain('const value = 1')
    expect(sections.join('\n')).toContain('很长的段落。')
  })
})
