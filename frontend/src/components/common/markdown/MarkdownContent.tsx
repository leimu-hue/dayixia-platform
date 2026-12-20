// 直接从 MarkdownRenderer 文件引入：包根入口与 MarkdownRenderer 目录入口会顺带拉起
// 图表/动效等无关模块（lottie、Galacean/effects），只渲染 Markdown 时不需要这些依赖。
import MarkdownRenderer from '@ant-design/agentic-ui/dist/MarkdownRenderer/MarkdownRenderer.js'
import type {
  MarkdownRendererEleProps,
  MarkdownRendererProps,
} from '@ant-design/agentic-ui/dist/MarkdownRenderer/types.js'
import { createElement, isValidElement, type ReactNode } from 'react'
import styles from '@/components/common/markdown/MarkdownContent.module.css'

const { markdown, imagePlaceholder } = styles

const HEADING_TAGS = ['h1', 'h2', 'h3', 'h4', 'h5', 'h6'] as const

type HeadingTag = (typeof HEADING_TAGS)[number]

function isHeadingTag(value: string): value is HeadingTag {
  return (HEADING_TAGS as readonly string[]).includes(value)
}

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
 * 规则对齐 GitHub 的 slugger：去掉标点与 emoji、空格转连字符、保留中英文与数字。
 */
function headingSlug(text: string): string {
  return text
    .trim()
    .toLowerCase()
    .replace(/[^\p{L}\p{N}\s-]/gu, '')
    .replace(/\s+/g, '-')
}

/** 标题锚点、外链与图片占位：其余标签走 MarkdownRenderer 默认渲染 */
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
    return (
      <span className={imagePlaceholder}>
        图片 {alt || src || ''}（技能包内的图片暂不支持内联预览）
      </span>
    )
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

interface MarkdownContentProps {
  content: string
  className?: string
}

/**
 * 全站唯一的 Markdown 内容渲染入口：会话消息与文件预览共用，
 * 对 agentic-ui 的依赖仅保留这里的 MarkdownRenderer。
 */
export default function MarkdownContent({ content, className }: MarkdownContentProps) {
  return (
    <div
      className={className ? `${markdown} ${className}` : markdown}
      data-testid="markdown-content"
    >
      <MarkdownRenderer
        content={content}
        eleRender={MARKDOWN_ELE_RENDER}
        remarkPlugins={MARKDOWN_REMARK_PLUGINS}
      />
    </div>
  )
}
