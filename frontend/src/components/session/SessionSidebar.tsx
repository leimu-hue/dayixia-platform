import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons'
import { Alert, Button, Spin, Tag } from 'antd'
import type { KeyboardEvent } from 'react'
import { apiErrorMessage } from '@/api/errors'
import { SessionStatus, type ProjectSession } from '@/api/types/project'
import { cn } from '@/components/common/shared/cn'
import { formatShortDate } from '@/components/common/shared/format'
import { SESSION_TAG_LABELS } from '@/components/session/constants'

const ITEM_CLASS =
  'group flex cursor-pointer items-stretch gap-1.5 rounded-lg px-2 py-1.5 transition-colors duration-200 ease-out hover:bg-fill-tertiary focus-visible:outline-2 focus-visible:outline-primary focus-visible:-outline-offset-2'
const OPS_CLASS =
  'flex flex-none items-center gap-0 opacity-0 transition-opacity duration-200 ease-out group-hover:opacity-100 group-focus-within:opacity-100'

interface SessionSidebarProps {
  sessions: ProjectSession[]
  selectedSessionId: number | null
  loading: boolean
  creating: boolean
  error?: Error | null
  onRetry?: () => void
  onSelect: (session: ProjectSession) => void
  onNew: () => void
  onRename: (session: ProjectSession) => void
  onDelete: (session: ProjectSession) => void
}

interface SessionItemProps {
  session: ProjectSession
  selected: boolean
  onSelect: (session: ProjectSession) => void
  onRename: (session: ProjectSession) => void
  onDelete: (session: ProjectSession) => void
}

function SessionItem({ session, selected: isSelected, onSelect, onRename, onDelete }: SessionItemProps) {
  const isActive = session.status === SessionStatus.Active

  const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.target !== event.currentTarget) return
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault()
      onSelect(session)
    }
  }

  return (
    <div
      role="button"
      tabIndex={0}
      aria-current={isSelected ? 'true' : undefined}
      className={cn(ITEM_CLASS, isSelected && 'bg-fill-secondary')}
      onClick={() => onSelect(session)}
      onKeyDown={handleKeyDown}
    >
      <span
        className={cn('w-1 flex-none rounded-xs bg-transparent', isActive && 'bg-primary')}
        aria-hidden="true"
      />
      <span className="flex min-w-0 flex-1 flex-col gap-1">
        <span className="truncate text-sm font-medium text-fg" title={session.title}>
          {session.title}
        </span>
        <span className="flex flex-wrap items-center gap-1 text-xs text-fg-tertiary">
          <span>
            {session.lastMessageAt ? formatShortDate(session.lastMessageAt) : '暂无消息'}
          </span>
          <Tag
            color={isActive ? 'processing' : 'default'}
            className="me-0 px-1 text-xs leading-4"
          >
            {SESSION_TAG_LABELS[session.status]}
          </Tag>
        </span>
      </span>
      <span className={cn(OPS_CLASS, isSelected && 'opacity-100')}>
        <Button
          type="text"
          size="small"
          icon={<EditOutlined aria-hidden />}
          aria-label="重命名会话"
          title="重命名"
          onClick={(event) => {
            event.stopPropagation()
            onRename(session)
          }}
        />
        <Button
          type="text"
          size="small"
          danger
          icon={<DeleteOutlined aria-hidden />}
          aria-label="删除会话"
          title="删除"
          onClick={(event) => {
            event.stopPropagation()
            onDelete(session)
          }}
        />
      </span>
    </div>
  )
}

/** 会话栏：按进行中 / 历史只读分组展示，支持新建、切换、重命名与删除 */
export default function SessionSidebar({
  sessions,
  selectedSessionId,
  loading,
  creating,
  error = null,
  onRetry,
  onSelect,
  onNew,
  onRename,
  onDelete,
}: SessionSidebarProps) {
  const activeSessions = sessions.filter((item) => item.status === SessionStatus.Active)
  const historySessions = sessions.filter((item) => item.status !== SessionStatus.Active)

  return (
    <aside className="box-border flex h-full min-h-0 w-full flex-col overflow-hidden rounded-xl border border-border-secondary bg-container">
      <div className="flex flex-none items-center justify-between gap-2 border-b border-border-secondary px-3 py-2.5">
        <h2 className="m-0 text-sm font-semibold text-fg">会话</h2>
        <Button
          size="small"
          icon={<PlusOutlined aria-hidden />}
          loading={creating}
          onClick={onNew}
        >
          新建
        </Button>
      </div>

      <div className="flex min-h-0 flex-1 flex-col gap-0.5 overflow-y-auto p-2">
        {loading && sessions.length === 0 ? (
          <div className="flex items-center justify-center py-5">
            <Spin size="small" />
          </div>
        ) : null}
        {!loading && error ? (
          <Alert
            type="error"
            showIcon
            title="会话列表加载失败"
            description={apiErrorMessage(error)}
            action={
              onRetry ? (
                <Button size="small" onClick={onRetry}>
                  重试
                </Button>
              ) : null
            }
          />
        ) : null}
        {!loading && !error && sessions.length === 0 ? (
          <p className="m-0 px-2 py-4 text-center text-xs text-fg-tertiary">暂无会话</p>
        ) : null}
        {activeSessions.length > 0 ? (
          <>
            <div className="px-1 pt-2 pb-1 text-xs tracking-wider text-fg-tertiary">进行中</div>
            {activeSessions.map((session) => (
              <SessionItem
                key={session.id}
                session={session}
                selected={session.id === selectedSessionId}
                onSelect={onSelect}
                onRename={onRename}
                onDelete={onDelete}
              />
            ))}
          </>
        ) : null}
        {historySessions.length > 0 ? (
          <>
            <div className="px-1 pt-2 pb-1 text-xs tracking-wider text-fg-tertiary">历史 · 只读</div>
            {historySessions.map((session) => (
              <SessionItem
                key={session.id}
                session={session}
                selected={session.id === selectedSessionId}
                onSelect={onSelect}
                onRename={onRename}
                onDelete={onDelete}
              />
            ))}
          </>
        ) : null}
      </div>

      <div className="flex-none border-t border-border-secondary px-3 py-2 text-xs text-fg-tertiary">
        同一项目同时只有一个进行中的会话
      </div>
    </aside>
  )
}
