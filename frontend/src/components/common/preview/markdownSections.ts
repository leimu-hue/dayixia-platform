/**
 * 大文件 Markdown 分片：按顶层标题切分，避免一次性解析整篇文档。
 *
 * 小文件不分片，保持原有单次渲染路径；存在引用式链接定义、脚注定义或原始 HTML 块时
 * 不按标题切分，避免跨分片的引用或未闭合标签被破坏。
 */

/** 超过该字符数才启用分片渲染 */
export const LARGE_MARKDOWN_THRESHOLD = 32 * 1024

/** 单个分片偏大时按空行继续切分 */
const MAX_SECTION_CHARS = 8 * 1024

const HEADING_LINE = /^#{1,6}(?:[ \t]|$)/
const REFERENCE_DEFINITION_LINE = /^ {0,3}\[[^\]]*\]:/
const HTML_BLOCK_OPEN = /^ {0,3}<(?:[a-zA-Z]|![A-Z]+|\?|\/[a-zA-Z])/

interface FenceState {
  char: '`' | '~'
  length: number
}

function openingFence(line: string): FenceState | null {
  const match = /^ {0,3}(`{3,}|~{3,})(.*)$/.exec(line)
  if (!match) return null
  const run = match[1] ?? ''
  if (run.startsWith('`') && (match[2] ?? '').includes('`')) {
    return null
  }
  const char = run[0] === '`' ? '`' : '~'
  return { char, length: run.length }
}

function closingFence(line: string, fence: FenceState): boolean {
  const match = /^ {0,3}(`{3,}|~{3,})[ \t]*$/.exec(line)
  if (!match) return false
  const run = match[1] ?? ''
  return run[0] === fence.char && run.length >= fence.length
}

function splitByHeadings(lines: string[]): string[] | null {
  let fence: FenceState | null = null
  const boundaries: number[] = []
  for (let index = 0; index < lines.length; index += 1) {
    const line = lines[index] ?? ''
    if (fence !== null) {
      if (closingFence(line, fence)) fence = null
      continue
    }
    const opened = openingFence(line)
    if (opened !== null) {
      fence = opened
      continue
    }
    if (REFERENCE_DEFINITION_LINE.test(line) || HTML_BLOCK_OPEN.test(line)) {
      return null
    }
    if (HEADING_LINE.test(line) && index > 0) {
      boundaries.push(index)
    }
  }
  if (boundaries.length === 0) {
    return [lines.join('\n')]
  }
  const sections: string[] = []
  let start = 0
  for (const boundary of boundaries) {
    const part = lines.slice(start, boundary).join('\n')
    if (part.trim()) sections.push(part)
    start = boundary
  }
  const tail = lines.slice(start).join('\n')
  if (tail.trim()) sections.push(tail)
  return sections.length > 0 ? sections : [lines.join('\n')]
}

function splitOversizedSection(section: string): string[] {
  if (section.length <= MAX_SECTION_CHARS) return [section]
  const lines = section.split('\n')
  const chunks: string[] = []
  let current: string[] = []
  let currentLength = 0
  let fence: FenceState | null = null
  const flush = () => {
    if (current.length === 0) return
    chunks.push(current.join('\n'))
    current = []
    currentLength = 0
  }
  for (const line of lines) {
    if (fence === null && current.length > 0 && currentLength >= MAX_SECTION_CHARS && line.trim() === '') {
      flush()
    }
    current.push(line)
    currentLength += line.length + 1
    if (fence !== null) {
      if (closingFence(line, fence)) fence = null
    } else {
      fence = openingFence(line)
    }
  }
  flush()
  return chunks.length > 0 ? chunks : [section]
}

/** 把 Markdown 切成可按帧顺序渲染的分片；未达到阈值时原样返回单元素数组 */
export function splitMarkdownSections(content: string): string[] {
  if (content.length <= LARGE_MARKDOWN_THRESHOLD) {
    return [content]
  }
  const byHeading = splitByHeadings(content.split('\n'))
  if (byHeading === null) {
    return [content]
  }
  const sections: string[] = []
  for (const section of byHeading) {
    sections.push(...splitOversizedSection(section))
  }
  return sections
}
