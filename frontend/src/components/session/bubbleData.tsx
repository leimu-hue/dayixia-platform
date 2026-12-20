import type { BubbleRenderConfig, BubbleProps, MessageBubbleData } from '@ant-design/agentic-ui/Bubble'
import {
  MessageStatus,
  MessageType,
  type MessageVO,
} from '@/api/types/project'
import { isFailedMessage } from '@/components/session/constants'
import {
  FailedChatBlock,
  MessageMeta,
  PlatformNoticeBlock,
  StreamingMessageBlock,
  ToolResultBlock,
} from '@/components/session/MessageBlocks'
import { modelMessageMeta, userMessageMeta } from '@/components/session/messageMeta'

/** 单条气泡的业务附加信息：普通对话气泡走 agentic-ui 默认渲染，其余类型走专用展示块 */
type BubbleKind = 'chat' | 'tool' | 'failed' | 'notice' | 'streaming'

interface ProjectBubbleExtra {
  kind: BubbleKind
  message?: MessageVO
  meta?: string
  [key: string]: unknown
}

function createBase(message: MessageVO) {
  const timestamp = toTimestamp(message.createTime)
  return {
    id: `msg-${message.id}`,
    createAt: timestamp,
    updateAt: timestamp,
  }
}

function toTimestamp(value: string): number {
  if (!value) return 0
  const parsed = Date.parse(value.replace(' ', 'T'))
  return Number.isNaN(parsed) ? 0 : parsed
}

/** 将后端消息映射为 agentic-ui BubbleList 数据 */
export function toMessageBubble(message: MessageVO): MessageBubbleData {
  const base = createBase(message)

  if (isFailedMessage(message.status, message.noticeType)) {
    return {
      ...base,
      role: 'assistant',
      isFinished: true,
      extra: { kind: 'failed', message } satisfies ProjectBubbleExtra,
    }
  }

  if (message.type === MessageType.UserInput) {
    return {
      ...base,
      role: 'user',
      content: message.content,
      isFinished: true,
      extra: {
        kind: 'chat',
        message,
        meta: userMessageMeta(message),
      } satisfies ProjectBubbleExtra,
    }
  }

  if (message.type === MessageType.ToolResult) {
    return {
      ...base,
      role: 'assistant',
      isFinished: true,
      extra: { kind: 'tool', message } satisfies ProjectBubbleExtra,
    }
  }

  if (message.type === MessageType.PlatformNotice) {
    return {
      ...base,
      role: 'assistant',
      isFinished: true,
      extra: { kind: 'notice', message } satisfies ProjectBubbleExtra,
    }
  }

  if (message.status === MessageStatus.Streaming) {
    return {
      ...base,
      role: 'assistant',
      content: message.content,
      isFinished: false,
      extra: { kind: 'streaming', message } satisfies ProjectBubbleExtra,
    }
  }

  return {
    ...base,
    role: 'assistant',
    content: message.content,
    isFinished: true,
    extra: {
      kind: 'chat',
      message,
      meta: modelMessageMeta(message),
    } satisfies ProjectBubbleExtra,
  }
}

/** 发送等待中的乐观用户气泡 */
export function pendingUserBubble(content: string): MessageBubbleData {
  return {
    id: 'pending-user',
    role: 'user',
    content,
    createAt: 0,
    updateAt: 0,
    isFinished: true,
    extra: { kind: 'chat', meta: '你 · 发送中' } satisfies ProjectBubbleExtra,
  }
}

function readExtra(originData: BubbleProps['originData'] | undefined): ProjectBubbleExtra | undefined {
  if (!originData) return undefined
  return originData.extra as unknown as ProjectBubbleExtra | undefined
}

const renderBubbleContent: NonNullable<BubbleRenderConfig['render']> = (
  props,
  _doms,
  defaultDom,
) => {
  const extra = readExtra(props.originData)
  if (!extra || extra.kind === 'chat') return defaultDom
  const message = extra.message
  if (!message) return defaultDom

  if (extra.kind === 'tool') return <ToolResultBlock message={message} />
  if (extra.kind === 'failed') return <FailedChatBlock message={message} />
  if (extra.kind === 'notice') return <PlatformNoticeBlock message={message} />
  return <StreamingMessageBlock message={message} />
}

const renderBubbleMeta: NonNullable<BubbleRenderConfig['contentAfterRender']> = (props) => {
  const extra = readExtra(props.originData)
  if (!extra || extra.kind !== 'chat' || !extra.meta) return null
  return <MessageMeta text={extra.meta} alignRight={props.placement === 'right'} />
}

/**
 * 项目对话气泡的统一渲染配置：
 * 普通用户 / 模型消息使用 agentic-ui 默认气泡与 Markdown 渲染，业务消息类型按专用展示块输出。
 */
export const PROJECT_BUBBLE_RENDER_CONFIG: BubbleRenderConfig = {
  render: renderBubbleContent,
  contentAfterRender: renderBubbleMeta,
  titleRender: false,
  avatarRender: false,
  extraRender: false,
}
