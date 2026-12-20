import { Flex, Segmented } from 'antd'
import { useRef, useState, type MouseEvent } from 'react'
import CodeContent from '@/components/common/markdown/CodeContent'
import MarkdownContent from '@/components/common/markdown/MarkdownContent'
import styles from '@/components/common/preview/FilePreview.module.css'
import { PreviewKind, resolvePreview } from '@/components/common/preview/previewKind'

const { source, pane, markdownPane, codePane } = styles

/** 「预览 / 源码」两态：只影响 Markdown 与代码类文件，纯文本恒为源码 */
const PreviewMode = {
  Preview: 'preview',
  Source: 'source',
} as const

type PreviewMode = (typeof PreviewMode)[keyof typeof PreviewMode]

const MODE_OPTIONS = [
  { label: '预览', value: PreviewMode.Preview },
  { label: '源码', value: PreviewMode.Source },
]

function normalizeAnchor(value: string): string {
  return value.replace(/^-+|-+$/g, '')
}

interface FilePreviewProps {
  /** 用于判定预览方式，内容本身来自 content */
  path: string
  content: string
}

/** 文本文件预览：Markdown 渲染、代码高亮、其余等宽纯文本，并可随时切回源码 */
export default function FilePreview({ path, content }: FilePreviewProps) {
  const [mode, setMode] = useState<PreviewMode>(PreviewMode.Preview)
  const rootRef = useRef<HTMLDivElement>(null)

  const target = resolvePreview(path)
  const showSource = mode === PreviewMode.Source || target.kind === PreviewKind.Text

  const handleAnchorClick = (event: MouseEvent<HTMLDivElement>) => {
    const anchor = (event.target as HTMLElement).closest('a[href^="#"]')
    const href = anchor?.getAttribute('href')
    if (!href) {
      return
    }
    // 拦住默认跳转：hash 变化会把地址栏改脏，而且该滚的是 Drawer 里的滚动容器
    event.preventDefault()
    const id = decodeURIComponent(href.slice(1))
    const headings = Array.from(
      rootRef.current?.querySelectorAll<HTMLElement>('h1, h2, h3, h4, h5, h6') ?? [],
    )
    const heading =
      headings.find((node) => node.id === id) ??
      headings.find((node) => normalizeAnchor(node.id) === normalizeAnchor(id))
    heading?.scrollIntoView({ block: 'start', behavior: 'smooth' })
  }

  const renderBody = () => {
    if (showSource) {
      return <pre className={source}>{content}</pre>
    }
    if (target.kind === PreviewKind.Markdown) {
      return (
        <div ref={rootRef} className={`${pane} ${markdownPane}`} onClick={handleAnchorClick}>
          <MarkdownContent content={content} />
        </div>
      )
    }
    return (
      <div className={`${pane} ${codePane}`}>
        <CodeContent
          content={content}
          language={target.lang}
          fallback={<pre className={source}>{content}</pre>}
        />
      </div>
    )
  }

  return (
    <Flex vertical gap={8}>
      {target.kind === PreviewKind.Text ? null : (
        <Flex justify="flex-end">
          <Segmented
            size="small"
            value={mode}
            options={MODE_OPTIONS}
            onChange={(value) => setMode(value as PreviewMode)}
          />
        </Flex>
      )}
      {renderBody()}
    </Flex>
  )
}
