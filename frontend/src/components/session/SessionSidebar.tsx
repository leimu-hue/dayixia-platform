import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons'
import { Button, Spin, Tag } from 'antd'
import type { KeyboardEvent } from 'react'
import { SessionStatus, type ProjectSession } from '@/api/types/project'
import { formatShortDate } from '@/components/common/shared/format'
import { SESSION_TAG_LABELS } from '@/components/session/constants'
import styles from '@/components/session/SessionSidebar.module.css'

const {
  sess,
  head,
  headTitle,
  list,
  groupLabel,
  item: itemClass,
  selected,
  active: activeClass,
  bar,
  main,
  title,
  timeRow,
  ops,
  empty,
  center,
  foot,
} = styles

interface SessionSidebarProps {
  sessions: ProjectSession[]
  selectedSessionId: number | null
  loading: boolean
  creating: boolean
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
      className={`${itemClass} ${isActive ? activeClass : ''} ${isSelected ? selected : ''}`}
      onClick={() => onSelect(session)}
      onKeyDown={handleKeyDown}
    >
      <span className={bar} aria-hidden="true" />
      <span className={main}>
        <span className={title} title={session.title}>
          {session.title}
        </span>
        <span className={timeRow}>
          <span>
            {session.lastMessageAt ? formatShortDate(session.lastMessageAt) : '暂无消息'}
          </span>
          <Tag
            color={isActive ? 'processing' : 'default'}
            style={{ marginInlineEnd: 0, lineHeight: '16px', fontSize: 11, paddingInline: 5 }}
          >
            {SESSION_TAG_LABELS[session.status]}
          </Tag>
        </span>
      </span>
      <span className={ops}>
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
  onSelect,
  onNew,
  onRename,
  onDelete,
}: SessionSidebarProps) {
  const activeSessions = sessions.filter((item) => item.status === SessionStatus.Active)
  const historySessions = sessions.filter((item) => item.status !== SessionStatus.Active)

  return (
    <aside className={sess}>
      <div className={head}>
        <h2 className={headTitle}>会话</h2>
        <Button
          size="small"
          icon={<PlusOutlined aria-hidden />}
          loading={creating}
          onClick={onNew}
        >
          新建
        </Button>
      </div>

      <div className={list}>
        {loading && sessions.length === 0 ? (
          <div className={center}>
            <Spin size="small" />
          </div>
        ) : null}
        {!loading && sessions.length === 0 ? (
          <p className={empty}>暂无会话</p>
        ) : null}
        {activeSessions.length > 0 ? (
          <>
            <div className={groupLabel}>进行中</div>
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
            <div className={groupLabel}>历史 · 只读</div>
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

      <div className={foot}>同一项目同时只有一个进行中的会话</div>
    </aside>
  )
}
