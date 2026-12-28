import { BellOutlined } from '@ant-design/icons'
import { Alert, App, Badge, Button, Drawer, Empty, Spin, Tag } from 'antd'
import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
  type InfiniteData,
} from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { apiErrorMessage } from '@/api/errors'
import {
  fetchMessages,
  fetchUnreadMessageCount,
  markAllMessagesRead,
  markMessageRead,
} from '@/api/message'
import { cacheKey } from '@/api/cache/cacheConstant'
import {
  MessageBizType,
  type MessageItem,
  type MessagePageResult,
} from '@/api/types/message'
import { cn } from '@/components/common/shared/cn'
import styles from '@/components/common/message/MessageBell.module.css'

type MessagePages = InfiniteData<MessagePageResult, number>

const PAGE_SIZE = 10

/**
 * 平台头部消息铃铛与右侧消息抽屉。
 */
export default function MessageBell() {
  const {
    root,
    drawerTitle,
    unreadNote,
    body,
    loading,
    list,
    item: itemClass,
    unread: unreadClass,
    itemButton,
    titleRow,
    title: titleClass,
    unreadTag,
    content: contentClass,
    time: timeClass,
    reviewAction,
    footer,
    noMore,
  } = styles
  const { message } = App.useApp()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)

  const { data: unread = 0 } = useQuery({
    queryKey: cacheKey.messageUnreadCount,
    queryFn: fetchUnreadMessageCount,
    refetchInterval: 30_000,
    refetchIntervalInBackground: false,
    retry: false,
  })

  const {
    data,
    isLoading,
    isFetchingNextPage,
    hasNextPage,
    fetchNextPage,
    isError,
    error,
    refetch,
  } = useInfiniteQuery({
    queryKey: cacheKey.messageList,
    queryFn: ({ pageParam }) => fetchMessages({ page: pageParam, size: PAGE_SIZE }),
    initialPageParam: 1,
    getNextPageParam: (lastPage, allPages) => {
      const loaded = allPages.reduce((sum, page) => sum + page.list.length, 0)
      return loaded < lastPage.total ? lastPage.page + 1 : undefined
    },
    enabled: open,
    retry: false,
  })

  const markReadMutation = useMutation({
    mutationFn: (id: number) => markMessageRead(id),
    onSuccess: (_result, id) => {
      queryClient.setQueryData<MessagePages>(cacheKey.messageList, (current) =>
        current
          ? {
              ...current,
              pages: current.pages.map((page) => ({
                ...page,
                list: page.list.map((item) =>
                  item.id === id ? { ...item, read: true } : item,
                ),
              })),
            }
          : current,
      )
      void queryClient.invalidateQueries({ queryKey: cacheKey.messageUnreadCount })
    },
    onError: (mutationError) => {
      message.error(apiErrorMessage(mutationError))
    },
  })

  const markAllMutation = useMutation({
    mutationFn: () => markAllMessagesRead(),
    onSuccess: () => {
      queryClient.setQueryData<MessagePages>(cacheKey.messageList, (current) =>
        current
          ? {
              ...current,
              pages: current.pages.map((page) => ({
                ...page,
                list: page.list.map((item) => ({ ...item, read: true })),
              })),
            }
          : current,
      )
      void queryClient.invalidateQueries({ queryKey: cacheKey.messageUnreadCount })
      void queryClient.invalidateQueries({ queryKey: cacheKey.messageList })
    },
    onError: (mutationError) => {
      message.error(apiErrorMessage(mutationError))
    },
  })

  const refreshQueries = () => {
    void queryClient.invalidateQueries({ queryKey: cacheKey.messageUnreadCount })
    void queryClient.invalidateQueries({ queryKey: cacheKey.messageList })
  }

  const toggleDrawer = () => {
    if (open) {
      setOpen(false)
      return
    }
    setOpen(true)
    refreshQueries()
  }

  const handleMarkRead = (item: MessageItem) => {
    if (item.read) return
    markReadMutation.mutate(item.id)
  }

  const handleGoReview = (item: MessageItem) => {
    if (!item.read) markReadMutation.mutate(item.id)
    setOpen(false)
    navigate(`/admin/users?id=${item.bizId}`)
  }

  const messages = data?.pages.flatMap((page) => page.list) ?? []

  return (
    <div className={root}>
      <Badge count={unread} overflowCount={99} size="small">
        <Button
          type="text"
          icon={<BellOutlined />}
          aria-label={unread > 0 ? `平台消息，${unread} 条未读` : '平台消息'}
          title="平台消息"
          aria-expanded={open}
          onClick={toggleDrawer}
        />
      </Badge>
      <Drawer
        title={
          <span className={drawerTitle}>
            <span>平台消息</span>
            {unread > 0 ? <span className={unreadNote}>未读 {unread} 条</span> : null}
          </span>
        }
        extra={
          <Button
            size="small"
            disabled={unread === 0 || markAllMutation.isPending}
            loading={markAllMutation.isPending}
            onClick={() => markAllMutation.mutate()}
          >
            全部已读
          </Button>
        }
        placement="right"
        width={420}
        open={open}
        onClose={() => setOpen(false)}
      >
        <div className={body}>
          {isError ? (
            <Alert
              type="error"
              showIcon
              message="消息加载失败"
              description={apiErrorMessage(error)}
              action={
                <Button size="small" onClick={() => void refetch()}>
                  重试
                </Button>
              }
            />
          ) : null}
          {isLoading ? (
            <div className={loading}>
              <Spin />
            </div>
          ) : null}
          {!isLoading && !isError && messages.length === 0 ? (
            <Empty description="暂无消息" />
          ) : null}
          {messages.length > 0 ? (
            <ul className={list}>
              {messages.map((item) => (
                <li
                  key={item.id}
                  className={cn(itemClass, !item.read && unreadClass)}
                >
                  <button
                    type="button"
                    className={itemButton}
                    onClick={() => handleMarkRead(item)}
                  >
                    <span className={titleRow}>
                      <span className={titleClass}>{item.title}</span>
                      {!item.read ? (
                        <Tag color="processing" className={unreadTag ?? ''}>
                          未读
                        </Tag>
                      ) : null}
                    </span>
                    <span className={contentClass}>{item.content}</span>
                    <span className={timeClass}>{item.createTime}</span>
                  </button>
                  {item.bizType === MessageBizType.UserReviewPending ? (
                    <Button
                      type="link"
                      size="small"
                      className={reviewAction ?? ''}
                      onClick={() => handleGoReview(item)}
                    >
                      去审核
                    </Button>
                  ) : null}
                </li>
              ))}
            </ul>
          ) : null}
          {hasNextPage || messages.length > 0 ? (
            <div className={footer}>
              {hasNextPage ? (
                <Button
                  size="small"
                  loading={isFetchingNextPage}
                  disabled={isFetchingNextPage}
                  onClick={() => void fetchNextPage()}
                >
                  加载更多
                </Button>
              ) : (
                <span className={noMore}>没有更多了</span>
              )}
            </div>
          ) : null}
        </div>
      </Drawer>
    </div>
  )
}
