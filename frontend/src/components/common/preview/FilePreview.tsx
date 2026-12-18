import { CodeHighlighter } from '@ant-design/x'
import { XMarkdown, type ComponentProps, type XMarkdownProps } from '@ant-design/x-markdown'
import { Flex, Segmented } from 'antd'
import {
  createElement,
  isValidElement,
  useEffect,
  useRef,
  useState,
  type MouseEvent,
  type ReactNode,
} from 'react'

import styles from '@/components/common/preview/FilePreview.module.css'
import { splitMarkdownSections } from '@/components/common/preview/markdownSections'
import { normalizeCodeLang, PreviewKind, resolvePreview } from '@/components/common/preview/previewKind'

// CSS Modules 的类型是索引签名，配合 noPropertyAccessFromIndexSignature 只能解构取值
const {
  source,
  pane,
  markdownPane,
  markdown,
  codePane,
  codeFile,
  inlineCode,
  codeBlock,
  codeHighlight,
  imagePlaceholder,
  loadingMore,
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

type HeadingTag = 'h1' | 'h2' | 'h3' | 'h4' | 'h5' | 'h6'

const HEADING_TAGS: HeadingTag[] = ['h1', 'h2', 'h3', 'h4', 'h5', 'h6']

/** 取 props 里的字符串字段：ComponentProps 的索引签名把未声明属性收成了 unknown */
function stringProp(value: unknown): string | undefined {
  return typeof value === 'string' ? value : undefined
}

/** 递归取 React 节点的纯文本：标题 id 与代码内容都靠它从节点树里捞原文 */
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

function renderHeading(tag: HeadingTag, props: ComponentProps): ReactNode {
  // 只透传 className：XMarkdown 另外注入的 domNode / streamStatus / lang / block 是解析信息，
  // 落到标题元素上只会变成非法属性
  const { children, className } = props
  const id = headingSlug(textOf(children))
  return createElement(tag, className ? { id, className } : { id }, children)
}

/** 行内代码与围栏代码块：块级代码走高亮，没有语言标注的围栏退回等宽纯文本 */
function MarkdownCode({ block, lang, children }: ComponentProps) {
  if (!block) {
    return <code className={inlineCode}>{children}</code>
  }
  const code = textOf(children)
  const prismLang = normalizeCodeLang(stringProp(lang))
  if (!prismLang) {
    return <pre className={codeBlock}>{code}</pre>
  }
  return (
    // 关闭 PrismLight：它会按语言名在运行时 import 一个裸模块路径，Vite 开发态无法解析，
    // 控制台会报 Failed to resolve module specifier。整包 Prism 由构建期拆到 vendor-syntax，
    // 只在打开代码预览时加载。
    <CodeHighlighter
      lang={prismLang}
      header={false}
      prismLightMode={false}
      className={codeHighlight}
    >
      {code}
    </CodeHighlighter>
  )
}

/** 站外链接新开页并断开 referrer；站内锚点交给外层容器的点击处理 */
function MarkdownLink(props: ComponentProps) {
  const { children, href: rawHref, title } = props
  const href = stringProp(rawHref)
  const external = href !== undefined && !href.startsWith('#')
  return (
    <a href={href} title={title} {...(external ? { target: '_blank', rel: 'noreferrer' } : {})}>
      {children}
    </a>
  )
}

/** 只有绝对地址能直接加载：技能包内的相对路径要走资源接口，本轮不提供图片预览 */
function MarkdownImage(props: ComponentProps) {
  const { src: rawSrc, alt: rawAlt } = props
  const src = stringProp(rawSrc)
  const alt = stringProp(rawAlt) ?? ''
  if (src !== undefined && /^https?:\/\//i.test(src)) {
    return <img src={src} alt={alt} loading="lazy" />
  }
  return <span className={imagePlaceholder}>图片 {alt || src || ''}（技能包内的图片暂不支持内联预览）</span>
}

/** 模块级常量：组件引用保持稳定，内容不变时不触发重新挂载 */
const MARKDOWN_COMPONENTS: NonNullable<XMarkdownProps['components']> = {
  // 默认的 <pre> 只是包装，块级代码由 code 自己渲染 CodeHighlighter，留着会变成 pre 套 pre
  pre: ({ children }: ComponentProps) => <>{children}</>,
  code: MarkdownCode,
  a: MarkdownLink,
  img: MarkdownImage,
  ...Object.fromEntries(
    HEADING_TAGS.map((tag) => [tag, (props: ComponentProps) => renderHeading(tag, props)]),
  ),
}

/** pre / code 的默认样式由本组件的样式表接管；引用固定，避免 XMarkdown 内部 memo 每次失效 */
const OWNED_STYLE_TAGS: ('pre' | 'code')[] = ['pre', 'code']

/** 大文件首屏约渲染这么多字符，随后每个宏任务继续追加，避免一次同步渲染整篇文档 */
const INITIAL_RENDER_CHARS = 8 * 1024
const NEXT_RENDER_CHARS = 4 * 1024

function nextSectionCount(sections: string[], start: number, budget: number): number {
  let count = start
  let chars = 0
  while (count < sections.length) {
    chars += sections[count]?.length ?? 0
    count += 1
    if (chars >= budget) break
  }
  return count
}

function contentIdentity(path: string, content: string): string {
  let hash = 2166136261
  for (let index = 0; index < content.length; index += 1) {
    hash ^= content.charCodeAt(index)
    hash = Math.imul(hash, 16777619)
  }
  return `${path}:${content.length}:${hash >>> 0}`
}

/** 大文件分片渐进渲染；小文件仍只有单个 XMarkdown 实例 */
function ProgressiveMarkdown({ content }: { content: string }) {
  const [sections] = useState(() => splitMarkdownSections(content))
  const [renderedCount, setRenderedCount] = useState(() =>
    nextSectionCount(sections, 0, INITIAL_RENDER_CHARS),
  )
  useEffect(() => {
    if (renderedCount >= sections.length) return
    const timer = window.setTimeout(() => {
      setRenderedCount((current) => nextSectionCount(sections, current, NEXT_RENDER_CHARS))
    }, 0)
    return () => window.clearTimeout(timer)
  }, [renderedCount, sections])

  const visibleSections = sections.slice(0, renderedCount)
  return (
    <>
      {visibleSections.map((section, index) => (
        <XMarkdown
          key={index}
          content={section}
          components={MARKDOWN_COMPONENTS}
          disableDefaultStyles={OWNED_STYLE_TAGS}
        />
      ))}
      {renderedCount < sections.length ? (
        <div className={loadingMore} role="status">
          正在加载剩余内容…
        </div>
      ) : null}
    </>
  )
}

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
          <ProgressiveMarkdown key={contentIdentity(path, content)} content={content} />
        </div>
      )
    }
    return (
      <div className={`${pane} ${codePane}`}>
        <CodeHighlighter lang={target.lang} prismLightMode={false} className={codeFile}>
          {content}
        </CodeHighlighter>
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
