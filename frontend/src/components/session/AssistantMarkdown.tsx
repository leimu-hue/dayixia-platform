import { Button } from 'antd'
import { useState } from 'react'
import MarkdownContent from '@/components/common/markdown/MarkdownContent'

/** 超过该字符数的单条回复先折叠，避免一次性挂载超大 Markdown DOM */
export const LONG_MESSAGE_CHAR_LIMIT = 20_000
const PREVIEW_CHAR_LIMIT = 1_200

interface AssistantMarkdownProps {
  content: string
}

/**
 * 助手 Markdown 正文：普通长度直接渲染；
 * 超长消息先显示纯文本摘要，用户点击展开后才挂载完整 MarkdownRenderer。
 */
export default function AssistantMarkdown({ content }: AssistantMarkdownProps) {
  const [expanded, setExpanded] = useState(false)

  if (content.length <= LONG_MESSAGE_CHAR_LIMIT || expanded) {
    return <MarkdownContent content={content} />
  }

  return (
    <div className="flex min-w-0 flex-col items-start gap-1">
      <p className="m-0 text-sm leading-relaxed wrap-anywhere whitespace-pre-wrap text-fg-secondary">
        {content.slice(0, PREVIEW_CHAR_LIMIT)}…
      </p>
      <p className="m-0 text-xs text-fg-tertiary">
        内容较长（约 {Math.ceil(content.length / 1000)} 千字），已省略部分内容。
      </p>
      <Button size="small" type="link" onClick={() => setExpanded(true)}>
        展开全文
      </Button>
    </div>
  )
}
