import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import {
  MessageStatus,
  MessageType,
  PlatformNoticeType,
  SkillInvalidReason,
  type MessageVO,
} from '@/api/types/project'
import AssistantMarkdown, { LONG_MESSAGE_CHAR_LIMIT } from '@/components/session/AssistantMarkdown'
import ChatMessage, { PendingUserMessage } from '@/components/session/ChatMessage'

const baseMessage: MessageVO = {
  id: 1,
  type: MessageType.ModelOutput,
  noticeType: '',
  noticeData: {},
  content: '',
  status: MessageStatus.Success,
  toolName: '',
  toolCalls: [],
  agentName: '',
  modelName: '',
  tokenCount: 0,
  errorCode: 0,
  errorMessage: '',
  skillId: 0,
  skillName: '',
  skillVersionId: 0,
  skillRevision: 0,
  truncated: false,
  createTime: '2026-12-14 09:58:00',
}

function renderMessage(message: MessageVO) {
  return render(<ChatMessage message={message} />)
}

describe('会话消息渲染', () => {
  it('用户消息使用右对齐气泡并展示身份时间', () => {
    renderMessage({ ...baseMessage, type: MessageType.UserInput, content: '先看下仓库结构' })

    expect(screen.getByText('先看下仓库结构')).toBeInTheDocument()
    expect(screen.getByText('你 · 09:58')).toBeInTheDocument()
  })

  it('发送中的乐观用户消息使用独立提示文案', () => {
    render(<PendingUserMessage content="再改一下" />)

    expect(screen.getByText('再改一下')).toBeInTheDocument()
    expect(screen.getByText('你 · 发送中')).toBeInTheDocument()
  })

  it('工具结果默认折叠，点击后展开内容并提示截断', () => {
    renderMessage({
      ...baseMessage,
      type: MessageType.ToolResult,
      toolName: 'list_dir',
      content: 'src/\n  main.ts',
      truncated: true,
      skillName: '代码审查',
      skillRevision: 3,
    })

    const chip = screen.getByRole('button', { name: /调用了 list_dir · 查看结果/ })
    expect(chip).toHaveAttribute('aria-expanded', 'false')
    expect(screen.getByText('已截断')).toBeInTheDocument()
    expect(screen.getByText('2 行')).toBeInTheDocument()
    expect(screen.getByText('工具结果 · 技能 代码审查 · 版本 3 · 09:58')).toBeInTheDocument()
    expect(screen.queryByText(/src\//)).toBeNull()

    fireEvent.click(chip)

    expect(chip).toHaveAttribute('aria-expanded', 'true')
    expect(screen.getByText(/src\//)).toBeInTheDocument()
    expect(screen.getByText(/回放时截断至 16KB，完整结果保存在消息记录中/)).toBeInTheDocument()
  })

  it('失败消息展示错误码与不可重试说明，缺省时回落到默认值', () => {
    const { container } = renderMessage({
      ...baseMessage,
      type: MessageType.PlatformNotice,
      status: MessageStatus.Failed,
      noticeType: PlatformNoticeType.ChatFailed,
    })

    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(container.textContent).toContain('生成失败')
    expect(container.textContent).toContain('50203 对话生成失败')
    expect(container.textContent).toContain(
      '本条不参与历史回放；暂不支持一键重试，可重新发送。',
    )
  })

  it('模型输出渲染 Markdown 并拼出智能体、模型、工具与 token 元信息', () => {
    renderMessage({
      ...baseMessage,
      content: '看完了，src 下分四块。',
      agentName: '通用助手',
      modelName: 'gpt-4.1-mini',
      toolCalls: [
        { id: 'c1', name: 'read_file', arguments: '{}' },
        { id: 'c2', name: 'grep', arguments: '{}' },
      ],
      tokenCount: 96,
    })

    expect(screen.getByText('看完了，src 下分四块。')).toBeInTheDocument()
    expect(screen.getByTestId('markdown-content')).toBeInTheDocument()
    expect(
      screen.getByText('通用助手 · gpt-4.1-mini · 工具 read_file、grep · 96 tokens · 09:58'),
    ).toBeInTheDocument()
  })

  it('生成中的模型输出显示正在生成且允许内容为空', () => {
    const { container } = renderMessage({
      ...baseMessage,
      status: MessageStatus.Streaming,
      agentName: '通用助手',
    })

    expect(screen.getByText('正在生成')).toBeInTheDocument()
    expect(screen.getByText('通用助手 · 09:58')).toBeInTheDocument()
    expect(container.querySelector('[role="status"]')).not.toBeNull()
  })

  it('技能失效通知展示技能版本与失效原因', () => {
    renderMessage({
      ...baseMessage,
      type: MessageType.PlatformNotice,
      noticeType: PlatformNoticeType.SkillInvalidated,
      noticeData: {
        skillName: '代码审查',
        revision: 2,
        reason: SkillInvalidReason.SkillDisabled,
        message: '技能已停用，本会话不再可用',
      },
    })

    expect(screen.getByText('技能已失效')).toBeInTheDocument()
    expect(screen.getByText('技能已停用，本会话不再可用')).toBeInTheDocument()
    expect(screen.getByText('技能 代码审查 · 版本 2')).toBeInTheDocument()
    expect(screen.getByText('原因：技能已停用')).toBeInTheDocument()
  })

  it('未知通知类型与原因按普通文本展示', () => {
    renderMessage({
      ...baseMessage,
      type: MessageType.PlatformNotice,
      noticeType: PlatformNoticeType.SkillInvalidated,
      content: '通知正文',
      noticeData: { reason: 'FUTURE_REASON' },
    })

    expect(screen.getByText('技能已失效')).toBeInTheDocument()
    expect(screen.getByText('通知正文')).toBeInTheDocument()
    expect(screen.getByText('原因：FUTURE_REASON')).toBeInTheDocument()
  })

  it('超长助手消息先折叠，点击展开后才挂载完整 Markdown', () => {
    render(
      <AssistantMarkdown content={`首段\n\n${'长内容'.repeat(LONG_MESSAGE_CHAR_LIMIT / 3 + 10)}`} />,
    )

    expect(screen.queryByTestId('markdown-content')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: /展开全文/ }))
    expect(screen.getByTestId('markdown-content')).toBeInTheDocument()
  })
})
