// 直接从 MarkdownRenderer 文件引入：包根入口与 MarkdownRenderer 目录入口会顺带拉起
// 图表/动效等无关模块（lottie、@galacean/effects），只渲染 Markdown 时不需要这些依赖。
import MarkdownRenderer from '@ant-design/agentic-ui/dist/MarkdownRenderer/MarkdownRenderer.js'
import type {
  MarkdownRendererEleProps,
  MarkdownRendererProps,
} from '@ant-design/agentic-ui/dist/MarkdownRenderer/types.js'
import { Flex, Segmented } from 'antd'
import {
  createElement,
  isValidElement,
  lazy,
  Suspense,
  useRef,
  useState,
  type MouseEvent,
  type ReactNode,
} from 'react'

import styles from '@/components/common/preview/FilePreview.module.css'
import { PreviewKind, resolvePreview } from '@/components/common/preview/previewKind'

// CSS Modules 的类型是索引签名，配合 noPropertyAccessFromIndexSignature 只能解构取值
const {
  source,
  pane,
  markdownPane,
  markdown,
  codePane,
  imagePlaceholder,
} = styles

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

const HEADING_TAGS = ['h1', 'h2', 'h3', 'h4', 'h5', 'h6'] as const

type HeadingTag = (typeof HEADING_TAGS)[number]

function isHeadingTag(value: string): value is HeadingTag {
  return (HEADING_TAGS as readonly string[]).includes(value)
}

/** 取 props 里的字符串字段：agentic-ui 的 eleRender 把未知属性收进了索引签名 */
function stringProp(value: unknown): string | undefined {
  return typeof value === 'string' ? value : undefined
}

/** 递归取 React 节点的纯文本：标题 id 靠它从节点树里捞原文 */
function textOf(node: ReactNode): string {
  if (typeof node === 'string' || typeof node === 'number') {
    return String(node)
  }
  if (Array.isArray(node)) {
    return node.map(textOf).join('')
  }
  if (isValidElement<{ children?: ReactNode }>(node)) {
    return textOf(node.props.children)
  }
  return ''
}

/**
 * 标题 id：让文档里手写的 `[目录](#锚点)` 能跳转。
 *
 * 规则对齐 GitHub 的 slugger：去掉标点与 emoji、空格转连字符、保留中英文与数字，
 * 技能文档的目录就是按它写的（`[📦 包概述](#包概述)`）。重复标题不加序号——确定性的 id
 * 比「第几个重名」更重要，而重复标题在技能文档里基本不出现。
 */
function headingSlug(text: string): string {
  return text
    .trim()
    .toLowerCase()
    .replace(/[^\p{L}\p{N}\s-]/gu, '')
    .replace(/\s+/g, '-')
}

/**
 * 锚点匹配的容错口径：emoji 开头的标题按上面的规则会得到前导连字符（`-包概述`），
 * 但文档作者手写目录时通常不带它（`#包概述`）。命中不到精确 id 时按去掉首尾连字符再比一次。
 */
function normalizeAnchor(value: string): string {
  return value.replace(/^-+|-+$/g, '')
}

/** agentic-ui 的 eleRender 回调：只接管标题锚点、外链与图片占位，其余走默认渲染 */
function renderMarkdownElement(props: MarkdownRendererEleProps): ReactNode {
  const { tagName, children } = props

  if (isHeadingTag(tagName)) {
    const id = headingSlug(textOf(children))
    const className = stringProp(props['className'])
    return createElement(
      tagName,
      {
        id,
        className,
        'data-be': 'head',
        'data-testid': `markdown-heading-${tagName.slice(1)}`,
      },
      children,
    )
  }

  if (tagName === 'a') {
    const href = stringProp(props['href'])
    const title = stringProp(props['title'])
    const external = href !== undefined && !href.startsWith('#')
    return (
      <a href={href} title={title} {...(external ? { target: '_blank', rel: 'noreferrer' } : {})}>
        {children}
      </a>
    )
  }

  if (tagName === 'img') {
    const src = stringProp(props['src'])
    const alt = stringProp(props['alt']) ?? ''
    if (src !== undefined && /^https?:\/\//i.test(src)) {
      return <img src={src} alt={alt} loading="lazy" />
    }
    return <span className={imagePlaceholder}>图片 {alt || src || ''}（技能包内的图片暂不支持内联预览）</span>
  }

  return undefined
}

/** 模块级常量：引用保持稳定，避免 MarkdownRenderer 每次渲染重建处理器 */
const MARKDOWN_ELE_RENDER: NonNullable<MarkdownRendererProps['eleRender']> = (props) =>
  renderMarkdownElement(props)

/** 标准 HTML/SVG 标签白名单：Markdown 里的非标准标签不交给 React 渲染 */
const STANDARD_HTML_TAGS = new Set([
  'a', 'abbr', 'address', 'area', 'article', 'aside', 'audio', 'b', 'base', 'bdi', 'bdo', 'big',
  'blockquote', 'body', 'br', 'button', 'canvas', 'caption', 'cite', 'code', 'col', 'colgroup',
  'data', 'datalist', 'dd', 'del', 'details', 'dfn', 'dialog', 'div', 'dl', 'dt', 'em', 'embed',
  'fieldset', 'figcaption', 'figure', 'footer', 'form', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'head',
  'header', 'hgroup', 'hr', 'html', 'i', 'iframe', 'img', 'input', 'ins', 'kbd', 'label', 'legend',
  'li', 'link', 'main', 'map', 'mark', 'menu', 'meta', 'meter', 'nav', 'noscript', 'object', 'ol',
  'optgroup', 'option', 'output', 'p', 'picture', 'pre', 'progress', 'q', 'rp', 'rt', 'ruby', 's',
  'samp', 'script', 'search', 'section', 'select', 'slot', 'small', 'source', 'span', 'strong',
  'style', 'sub', 'summary', 'sup', 'table', 'tbody', 'td', 'template', 'textarea', 'tfoot', 'th',
  'thead', 'time', 'title', 'tr', 'track', 'u', 'ul', 'var', 'video', 'wbr',
  'svg', 'path', 'g', 'circle', 'ellipse', 'line', 'polyline', 'polygon', 'rect', 'text', 'tspan',
  'defs', 'use', 'symbol', 'marker', 'mask', 'pattern', 'linearGradient', 'radialGradient', 'stop',
  'clipPath', 'filter', 'foreignObject',
])

interface HastNode {
  type?: string
  tagName?: string
  children?: HastNode[]
}

function unwrapUnsupportedHtml(node: HastNode): void {
  const children = node.children
  if (!children) return
  const next: HastNode[] = []
  for (const child of children) {
    unwrapUnsupportedHtml(child)
    if (
      child.type === 'element' &&
      child.tagName !== undefined &&
      !STANDARD_HTML_TAGS.has(child.tagName)
    ) {
      if (child.children) next.push(...child.children)
      continue
    }
    next.push(child)
  }
  node.children = next
}

/**
 * unified 插件：在 rehypeRaw 解析原始 HTML 后解包非标准标签（如文档里手写的 `<Skeleton>`），
 * 避免 React 把未知标签当作组件渲染而报 unrecognized tag 警告。
 */
function rehypeUnwrapUnsupportedHtml() {
  return (tree: unknown) => {
    if (typeof tree === 'object' && tree !== null) {
      unwrapUnsupportedHtml(tree as HastNode)
    }
  }
}

const MARKDOWN_REMARK_PLUGINS: NonNullable<MarkdownRendererProps['remarkPlugins']> = [
  rehypeUnwrapUnsupportedHtml,
]

/** 独立代码文件按需加载 agentic-ui 的代码块渲染器，避免把代码渲染器打进文件预览首屏 */
const LazyCodeBlockRenderer = lazy(() =>
  import('@ant-design/agentic-ui/dist/MarkdownRenderer/renderers/CodeRenderer.js').then(
    (module) => ({ default: module.CodeBlockRenderer }),
  ),
)

interface FilePreviewProps {
  /** 用于判定预览方式，内容本身来自 content */
  path: string
  content: string
}

/** 文本文件预览：Markdown 渲染、脚本高亮、其余等宽纯文本，并可随时切回源码 */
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
    // 拦住默认跳转：hash 变化会把地址栏改脏，且该滚的是 Drawer 里的滚动容器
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
        <div
          ref={rootRef}
          className={`${pane} ${markdownPane} ${markdown}`}
          onClick={handleAnchorClick}
        >
          <MarkdownRenderer
            content={content}
            eleRender={MARKDOWN_ELE_RENDER}
            remarkPlugins={MARKDOWN_REMARK_PLUGINS}
          />
        </div>
      )
    }
    return (
      <div className={`${pane} ${codePane}`}>
        <Suspense fallback={<pre className={source}>{content}</pre>}>
          <LazyCodeBlockRenderer language={target.lang}>{content}</LazyCodeBlockRenderer>
        </Suspense>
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
