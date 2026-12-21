import { InfoCircleOutlined, ToolOutlined } from '@ant-design/icons'
import {
  useInfiniteQuery,
  useMutation,
  useQueryClient,
  type InfiniteData,
} from '@tanstack/react-query'
import { Alert, App, Button, Spin, Tag } from 'antd'
import { useEffect, useRef } from 'react'
import { PROJECT_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/errors'
import { fetchMessages, sendMessage } from '@/api/project'
import {
  InitStatus,
  SessionStatus,
  type MessagePage,
  type MessageSendResult,
  type MessageVO,
  type ProjectDetail,
  type ProjectSession,
} from '@/api/types/project'
import ChatInput from '@/components/session/ChatInput'
import ChatMessage, { PendingUserMessage } from '@/components/session/ChatMessage'
import { PendingTypingIndicator } from '@/components/session/MessageBlocks'
import VirtualMessageList from '@/components/session/VirtualMessageList'
import { MESSAGE_PAGE_SIZE, SESSION_CHAT_TAG_LABELS } from '@/components/session/constants'
import styles from '@/components/session/ChatPanel.module.css'

const {
  conversation,
  sessionHeader,
  headerLeft,
  sessionTitle,
  agentHint,
  body,
  center,
  listHeader: listHeaderRow,
  loadMore,
  empty,
  emptyBadge,
  emptyTitle,
  emptyText,
  composerArea,
  composerShell,
} = styles

interface ChatPanelProps {
  projectId: number
  project: ProjectDetail
  session: ProjectSession | null
  /** 首页快捷创建项目带入的首条提示词，就绪后自动作为第一条消息发送一次 */
  initialPrompt?: string | null
  onInitialPromptConsumed?: () => void
}

interface SendMessageVariables {
  projectId: number
  sessionId: number
  content: string
}

type ChatListItem =
  | { key: string; message: MessageVO }
  | { key: 'pending-user'; pendingContent: string }

function emptyHintFor(status: InitStatus): string {
  if (status === InitStatus.Importing) return '初始内容导入完成后即可开始对话。'
  if (status === InitStatus.Failed) return '先重试导入，导入成功后即可开始对话。'
  return '项目文件已就绪。给智能体发第一条消息开始，或从顶部打开「文件」查看项目文件。'
}

/** 对话区：自研会话容器，消息列表虚拟化，Markdown 只复用 MarkdownRenderer */
export default function ChatPanel({
  projectId,
  project,
  session,
  initialPrompt = null,
  onInitialPromptConsumed,
}: ChatPanelProps) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const sessionId = session?.id ?? 0

  const messagesQuery = useInfiniteQuery({
    queryKey: cacheKey.projectMessages(projectId, sessionId),
    queryFn: ({ pageParam }) => {
      if (!session) {
        return Promise.resolve<MessagePage>({ list: [], hasMore: false, nextBeforeId: null })
      }
      if (pageParam !== undefined) {
        return fetchMessages(projectId, session.id, {
          beforeId: pageParam,
          size: MESSAGE_PAGE_SIZE,
        })
      }
      return fetchMessages(projectId, session.id, { size: MESSAGE_PAGE_SIZE })
    },
    initialPageParam: undefined as number | undefined,
    getNextPageParam: (lastPage) =>
      lastPage.hasMore && lastPage.nextBeforeId !== null ? lastPage.nextBeforeId : undefined,
    enabled: session !== null,
  })

  const sendMutation = useMutation<MessageSendResult, Error, SendMessageVariables>({
    mutationFn: (variables) =>
      sendMessage(variables.projectId, variables.sessionId, { content: variables.content }),
    onSuccess: (result, variables) => {
      const key = cacheKey.projectMessages(variables.projectId, variables.sessionId)
      queryClient.setQueryData<InfiniteData<MessagePage, number | undefined>>(key, (old) => {
        if (!old || old.pages.length === 0) return old
        const [newest, ...rest] = old.pages
        if (!newest) return old
        const existing = new Set(newest.list.map((item) => item.id))
        const appended = result.messages.filter((item) => !existing.has(item.id))
        return {
          ...old,
          pages: [{ ...newest, list: [...newest.list, ...appended] }, ...rest],
        }
      })
      void queryClient.invalidateQueries({ queryKey: cacheKey.projectSessions(variables.projectId) })
      void queryClient.invalidateQueries({ queryKey: cacheKey.projectDetail(variables.projectId) })
      void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.list })
    },
    onError: (error, variables) => {
      message.error(apiErrorMessage(error))
      void queryClient.invalidateQueries({
        queryKey: cacheKey.projectMessages(variables.projectId, variables.sessionId),
      })
      void queryClient.invalidateQueries({ queryKey: cacheKey.projectSessions(variables.projectId) })
      void queryClient.invalidateQueries({ queryKey: cacheKey.projectDetail(variables.projectId) })
      void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.list })
    },
  })

  const autoSentRef = useRef(false)
  useEffect(() => {
    if (!initialPrompt || autoSentRef.current) return
    if (!session || session.status !== SessionStatus.Active) return
    if (project.initStatus !== InitStatus.Ready) return
    // 等消息缓存就绪再发送，确保本轮结果能追加到已有消息页
    if (!messagesQuery.isSuccess) return
    autoSentRef.current = true
    onInitialPromptConsumed?.()
    void sendMutation
      .mutateAsync({ projectId, sessionId: session.id, content: initialPrompt })
      .catch(() => undefined)
  }, [
    initialPrompt,
    onInitialPromptConsumed,
    project.initStatus,
    messagesQuery.isSuccess,
    projectId,
    session,
    sendMutation,
  ])

  const pages = messagesQuery.data?.pages ?? []
  const messages: MessageVO[] = [...pages].reverse().flatMap((page) => page.list)
  const pendingVariables =
    sendMutation.isPending && sendMutation.variables?.sessionId === session?.id
      ? sendMutation.variables
      : undefined
  const generating = pendingVariables !== undefined

  let agentName = ''
  for (let index = messages.length - 1; index >= 0; index -= 1) {
    const candidate = messages[index]?.agentName
    if (candidate) {
      agentName = candidate
      break
    }
  }

  const handleSend = async (content: string): Promise<boolean> => {
    if (!session) return false
    try {
      await sendMutation.mutateAsync({ projectId, sessionId: session.id, content })
      return true
    } catch {
      // onError 已提示错误并失效消息缓存，返回失败让输入组件保留草稿
      return false
    }
  }

  const handleLoadMore = () => {
    void messagesQuery.fetchNextPage()
  }

  const active = session?.status === SessionStatus.Active
  const showEmpty =
    messagesQuery.isSuccess && messages.length === 0 && pendingVariables === undefined

  const listItems: ChatListItem[] = messages.map((item) => ({
    key: `msg-${item.id}`,
    message: item,
  }))
  if (pendingVariables) {
    listItems.push({ key: 'pending-user', pendingContent: pendingVariables.content })
  }

  const listHeader =
    messagesQuery.error || messagesQuery.hasNextPage ? (
      <div className={listHeaderRow}>
        {messagesQuery.error ? (
          <Alert
            type="error"
            showIcon
            title="消息加载失败"
            description={apiErrorMessage(messagesQuery.error)}
            action={
              <Button size="small" onClick={() => void messagesQuery.refetch()}>
                重试
              </Button>
            }
          />
        ) : null}
        {messagesQuery.hasNextPage ? (
          <Button
            size="small"
            className={loadMore ?? ''}
            loading={messagesQuery.isFetchingNextPage}
            onClick={handleLoadMore}
          >
            加载更早的消息
          </Button>
        ) : null}
      </div>
    ) : null

  return (
    <section className={conversation} aria-label="项目会话">
      <header className={sessionHeader}>
        <div className={headerLeft}>
          <h2 className={sessionTitle} title={session?.title ?? '会话'}>
            {session?.title ?? '会话'}
          </h2>
          {session ? (
            <Tag color={active ? 'processing' : 'default'} style={{ marginInlineEnd: 0 }}>
              {SESSION_CHAT_TAG_LABELS[session.status]}
            </Tag>
          ) : null}
        </div>
        {session ? (
          <span className={agentHint}>
            <InfoCircleOutlined aria-hidden />
            {agentName
              ? `执行者：${agentName} · 由渠道绑定决定`
              : '由渠道绑定的智能体执行'}
          </span>
        ) : null}
      </header>

      <div className={body}>
        {messagesQuery.isLoading ? (
          <div className={center}>
            <Spin />
          </div>
        ) : (
          <VirtualMessageList
            key={sessionId}
            items={listItems}
            getKey={(item) => item.key}
            renderItem={(item) =>
              'message' in item ? (
                <ChatMessage message={item.message} />
              ) : (
                <PendingUserMessage content={item.pendingContent} />
              )
            }
            header={listHeader}
            footer={pendingVariables ? <PendingTypingIndicator /> : null}
            empty={
              showEmpty ? (
                <div className={empty}>
                  <div className={emptyBadge} aria-hidden="true">
                    <ToolOutlined />
                  </div>
                  <h3 className={emptyTitle}>还没有消息</h3>
                  <p className={emptyText}>{emptyHintFor(project.initStatus)}</p>
                </div>
              ) : null
            }
          />
        )}
      </div>

      <div className={composerArea}>
        <div className={composerShell}>
          <ChatInput
            key={session?.id ?? 'no-session'}
            session={session}
            project={project}
            generating={generating}
            onSend={handleSend}
          />
        </div>
      </div>
    </section>
  )
}
