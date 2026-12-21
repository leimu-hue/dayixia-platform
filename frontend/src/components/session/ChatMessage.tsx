import {
  MessageStatus,
  MessageType,
  type MessageVO,
} from '@/api/types/project'
import { isFailedMessage } from '@/components/session/constants'
import { modelMessageMeta, userMessageMeta } from '@/components/session/messageMeta'
import AssistantMarkdown from '@/components/session/AssistantMarkdown'
import {
  FailedChatBlock,
  MessageMeta,
  PlatformNoticeBlock,
  StreamingMessageBlock,
  ToolResultBlock,
} from '@/components/session/MessageBlocks'

const USER_ROW_CLASS = 'flex w-full min-w-0 flex-col items-end gap-1'
// 窄屏气泡最宽 88%，宽屏最多 78% 且不超过 640px
const USER_BUBBLE_CLASS =
  'max-w-[88%] rounded-2xl bg-primary-bg px-3 py-2 text-sm leading-relaxed wrap-anywhere whitespace-pre-wrap text-fg sm:max-w-[min(78%,640px)]'
const ASSISTANT_ROW_CLASS = 'flex w-full min-w-0 flex-col items-start gap-1.5'
const ASSISTANT_BODY_CLASS = 'w-full min-w-0'

interface ChatMessageProps {
  message: MessageVO
}

/** 单条消息渲染：按消息类型选择 Harness 风格气泡或复用专用展示块 */
export default function ChatMessage({ message }: ChatMessageProps) {
  if (isFailedMessage(message.status, message.noticeType)) {
    return <FailedChatBlock message={message} />
  }

  if (message.type === MessageType.UserInput) {
    return (
      <div className={USER_ROW_CLASS}>
        <div className={USER_BUBBLE_CLASS}>{message.content}</div>
        <MessageMeta text={userMessageMeta(message)} alignRight />
      </div>
    )
  }

  if (message.type === MessageType.ToolResult) {
    return <ToolResultBlock message={message} />
  }

  if (message.type === MessageType.PlatformNotice) {
    return <PlatformNoticeBlock message={message} />
  }

  if (message.status === MessageStatus.Streaming) {
    return <StreamingMessageBlock message={message} />
  }

  return (
    <div className={ASSISTANT_ROW_CLASS}>
      {message.content ? (
        <div className={ASSISTANT_BODY_CLASS}>
          <AssistantMarkdown content={message.content} />
        </div>
      ) : null}
      <MessageMeta text={modelMessageMeta(message)} />
    </div>
  )
}

/** 发送等待中的乐观用户消息 */
export function PendingUserMessage({ content }: { content: string }) {
  return (
    <div className={USER_ROW_CLASS}>
      <div className={USER_BUBBLE_CLASS}>{content}</div>
      <MessageMeta text="你 · 发送中" alignRight />
    </div>
  )
}
