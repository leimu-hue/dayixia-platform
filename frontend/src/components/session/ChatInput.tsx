import { MarkdownInputField } from '@ant-design/agentic-ui/dist/MarkdownInputField/MarkdownInputField.js'
import { App } from 'antd'
import { useState } from 'react'
import {
  InitStatus,
  SessionStatus,
  type ProjectDetail,
  type ProjectSession,
} from '@/api/types/project'
import {
  MESSAGE_MAX_BYTES,
  utf8ByteLength,
} from '@/components/session/constants'
import styles from '@/components/session/ChatInput.module.css'

const { composer, composerNote } = styles

interface ChatInputProps {
  session: ProjectSession | null
  project: Pick<ProjectDetail, 'initStatus'>
  generating: boolean
  onSend: (content: string) => Promise<void>
}

function composerPlaceholder(
  readonly: boolean,
  status: InitStatus,
  generating: boolean,
): string {
  if (readonly) return '历史会话只读，继续对话请新建会话'
  if (status === InitStatus.Importing) return '初始内容导入中，暂不能发送'
  if (status === InitStatus.Failed) return '初始内容导入失败，重试后可发送'
  if (generating) return '正在生成回复…'
  return '输入消息，Enter 发送，Shift + Enter 换行'
}

/** 对话输入区：基于 agentic-ui MarkdownInputField，Enter 发送、Shift+Enter 换行、空内容与字节上限校验 */
export default function ChatInput({
  session,
  project,
  generating,
  onSend,
}: ChatInputProps) {
  const { message } = App.useApp()
  const [draft, setDraft] = useState('')
  const readonly = !session || session.status !== SessionStatus.Active
  const blocking = project.initStatus !== InitStatus.Ready
  const disabled = readonly || blocking || generating
  const placeholder = composerPlaceholder(readonly, project.initStatus, generating)

  const handleSend = async (rawValue: string) => {
    const content = rawValue.trim()
    if (!content) {
      message.error('请输入消息内容')
      return
    }
    if (utf8ByteLength(content) > MESSAGE_MAX_BYTES) {
      message.error('消息内容超过长度限制')
      // MarkdownInputField 会在 onSend resolve 后清空内部内容，这里恢复草稿避免用户丢失超长输入
      window.setTimeout(() => setDraft(content), 0)
      return
    }
    await onSend(content)
  }

  return (
    <div className={composer}>
      <MarkdownInputField
        value={draft}
        onChange={setDraft}
        onSend={handleSend}
        placeholder={placeholder}
        disabled={disabled}
        triggerSendKey="Enter"
        maxHeight={180}
        allowEmptySubmit
        attachment={{ enable: false }}
        suggestionProps={{ enabled: false }}
        sendButtonProps={{ disabled }}
        testId="project-chat-input"
      />
      {readonly ? (
        <p className={composerNote}>历史会话只读：不能继续对话，可以重命名或删除。</p>
      ) : null}
    </div>
  )
}
