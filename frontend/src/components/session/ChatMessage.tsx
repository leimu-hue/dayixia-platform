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
import styles from '@/components/session/ChatMessage.module.css'

const { userRow, userBubble, assistantRow, assistantBody } = styles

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
      <div className={userRow}>
        <div className={userBubble}>{message.content}</div>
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
    <div className={assistantRow}>
      {message.content ? (
        <div className={assistantBody}>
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
    <div className={userRow}>
      <div className={userBubble}>{content}</div>
      <MessageMeta text="你 · 发送中" alignRight />
    </div>
  )
}
