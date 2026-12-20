import { Button, Card, Tag } from 'antd'
import type { KeyboardEvent } from 'react'
import { InitSource, InitStatus, type ProjectSummary } from '@/api/types/project'
import { formatShortDate } from '@/components/common/shared/format'
import { INIT_SOURCE_LABELS } from '@/components/project/constants'
import ProjectStatusTag from '@/components/project/ProjectStatusTag'
import styles from '@/components/project/ProjectCard.module.css'

interface ProjectCardProps {
  project: ProjectSummary
  retrying: boolean
  onOpen: (project: ProjectSummary) => void
  onRename: (project: ProjectSummary) => void
  onRetry: (project: ProjectSummary) => void
  onDelete: (project: ProjectSummary) => void
}

/** 我的项目卡片：展示状态、描述、来源与会话数，底部提供打开 / 重命名 / 重试 / 删除 */
export default function ProjectCard({
  project,
  retrying,
  onOpen,
  onRename,
  onRetry,
  onDelete,
}: ProjectCardProps) {
  const { card, body, head, name, description, meta, footer, spacer } = styles
  const canRetry =
    project.initStatus === InitStatus.Failed && project.initSource !== InitSource.Blank

  const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.target !== event.currentTarget) return
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault()
      onOpen(project)
    }
  }

  return (
    <Card
      hoverable
      className={card ?? ''}
      styles={{ body: { padding: 16 } }}
      role="button"
      tabIndex={0}
      aria-label={`打开项目 ${project.name}`}
      onClick={() => onOpen(project)}
      onKeyDown={handleKeyDown}
    >
      <div className={body}>
        <div className={head}>
          <h3 className={name} title={project.name}>
            {project.name}
          </h3>
          <ProjectStatusTag status={project.initStatus} />
        </div>

        <p className={description}>{project.description || '暂无描述'}</p>

        <div className={meta}>
          <Tag style={{ marginInlineEnd: 0 }}>{INIT_SOURCE_LABELS[project.initSource]}</Tag>
          <span>·</span>
          <span>{project.sessionCount} 个会话</span>
          <span>·</span>
          <span>更新于 {formatShortDate(project.updateTime)}</span>
        </div>

        <div className={footer}>
          <Button
            size="small"
            type="text"
            onClick={(event) => {
              event.stopPropagation()
              onOpen(project)
            }}
          >
            打开
          </Button>
          <Button
            size="small"
            type="text"
            onClick={(event) => {
              event.stopPropagation()
              onRename(project)
            }}
          >
            重命名
          </Button>
          <span className={spacer} />
          {canRetry ? (
            <Button
              size="small"
              loading={retrying}
              onClick={(event) => {
                event.stopPropagation()
                onRetry(project)
              }}
            >
              重试导入
            </Button>
          ) : null}
          <Button
            size="small"
            type="text"
            danger
            onClick={(event) => {
              event.stopPropagation()
              onDelete(project)
            }}
          >
            删除
          </Button>
        </div>
      </div>
    </Card>
  )
}
