import {
  DownOutlined,
  ExclamationCircleOutlined,
  InfoCircleOutlined,
  ToolOutlined,
} from '@ant-design/icons'
import { useState } from 'react'
import {
  MessageStatus,
  PlatformNoticeType,
  type MessageVO,
} from '@/api/types/project'
import {
  DEFAULT_CHAT_FAILED_CODE,
  DEFAULT_CHAT_FAILED_MESSAGE,
  formatClock,
} from '@/components/session/constants'
import {
  modelMessageMeta,
  noticeTypeLabel,
  skillInvalidReasonLabel,
  toolResultMeta,
} from '@/components/session/messageMeta'
import styles from '@/components/session/MessageBlocks.module.css'

const {
  meta,
  metaRight,
  msg,
  toolStep,
  toolChip,
  grow,
  toolTrunc,
  toolLines,
  chevron,
  chevronOpen,
  toolBody,
  fail,
  failIcon,
  code,
  notice,
  noticeIcon,
  noticeBody,
  noticeTitle,
  noticeExtra,
  streamBubble,
  typing,
  dots,
  dot,
} = styles

export function MessageMeta({ text, alignRight = false }: { text: string; alignRight?: boolean }) {
  return <div className={`${meta} ${alignRight ? metaRight : ''}`}>{text}</div>
}

/** 工具结果：默认折叠，点击查看截断后的结果内容 */
export function ToolResultBlock({ message }: { message: MessageVO }) {
  const [expanded, setExpanded] = useState(false)
  const lines = message.content.split('\n').length

  return (
    <div className={msg}>
      <div className={toolStep}>
        <button
          type="button"
          className={toolChip}
          aria-expanded={expanded}
          onClick={() => setExpanded((previous) => !previous)}
        >
          <ToolOutlined aria-hidden />
          <span className={grow}>
            调用了 <b>{message.toolName || '工具'}</b> · 查看结果
          </span>
          {message.truncated ? <span className={toolTrunc}>已截断</span> : null}
          <span className={toolLines}>{lines} 行</span>
          <DownOutlined
            className={expanded ? `${chevron} ${chevronOpen}` : chevron}
            aria-hidden
          />
        </button>
        {expanded ? (
          <pre className={toolBody}>
            {message.content}
            {message.truncated
              ? '\n… 回放时截断至 16KB，完整结果保存在消息记录中'
              : ''}
          </pre>
        ) : null}
      </div>
      <MessageMeta text={toolResultMeta(message)} />
    </div>
  )
}

/** 对话失败轮次：展示错误码与不可重试说明 */
export function FailedChatBlock({ message }: { message: MessageVO }) {
  const errorCode = message.errorCode || DEFAULT_CHAT_FAILED_CODE
  const errorText = message.errorMessage || DEFAULT_CHAT_FAILED_MESSAGE

  return (
    <div className={msg}>
      <div className={fail} role="alert">
        <ExclamationCircleOutlined className={failIcon} aria-hidden />
        <span>
          生成失败{' '}
          <span className={code}>
            （{errorCode} {errorText}）
          </span>
          <br />
          本条不参与历史回放；暂不支持一键重试，可重新发送。
        </span>
      </div>
      <MessageMeta text={formatClock(message.createTime)} />
    </div>
  )
}

/** 平台通知：已知类型展示业务文案，技能失效补充版本与原因 */
export function PlatformNoticeBlock({ message }: { message: MessageVO }) {
  const data = message.noticeData
  const isSkillInvalidated = message.noticeType === PlatformNoticeType.SkillInvalidated
  const text = message.content || data.message || ''
  const skillMeta =
    isSkillInvalidated && data.skillName
      ? `技能 ${data.skillName}${data.revision ? ` · 版本 ${data.revision}` : ''}`
      : ''
  const reason = isSkillInvalidated ? skillInvalidReasonLabel(data.reason) : undefined

  return (
    <div className={msg}>
      <div className={notice}>
        <InfoCircleOutlined className={noticeIcon} aria-hidden />
        <div className={noticeBody}>
          <div className={noticeTitle}>{noticeTypeLabel(message.noticeType)}</div>
          {text ? <div>{text}</div> : null}
          {skillMeta || reason ? (
            <div className={noticeExtra}>
              {skillMeta ? <span>{skillMeta}</span> : null}
              {reason ? <span>原因：{reason}</span> : null}
            </div>
          ) : null}
        </div>
      </div>
      <MessageMeta text={formatClock(message.createTime)} />
    </div>
  )
}

/** 生成中的历史消息：展示已有内容、生成中状态与元信息 */
export function StreamingMessageBlock({ message }: { message: MessageVO }) {
  const streaming = message.status === MessageStatus.Streaming

  return (
    <div className={msg}>
      {message.content ? <div className={streamBubble}>{message.content}</div> : null}
      {streaming ? (
        <div className={typing} role="status">
          正在生成
          <span className={dots} aria-hidden="true">
            <span className={dot} />
            <span className={dot} />
            <span className={dot} />
          </span>
        </div>
      ) : null}
      <MessageMeta text={modelMessageMeta(message)} />
    </div>
  )
}

/** 发送等待中的本地状态指示 */
export function PendingTypingIndicator() {
  return (
    <div className={typing} role="status">
      正在生成
      <span className={dots} aria-hidden="true">
        <span className={dot} />
        <span className={dot} />
        <span className={dot} />
      </span>
    </div>
  )
}
