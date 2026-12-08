import { useQuery } from '@tanstack/react-query'
import {
  Alert,
  Button,
  Descriptions,
  Drawer,
  Flex,
  Spin,
  Tabs,
  Tag,
  Typography,
} from 'antd'
import { useState } from 'react'
import { apiErrorMessage } from '@/api/client'
import { fetchSkill, fetchSkillResource } from '@/api/skill'
import type { SkillDetail } from '@/api/types/skill'
import { MONO_FONT_FAMILY, SOURCE_TYPE_LABELS } from '@/components/skill/constants'
import {
  formatMetadataValue,
  formatSkillSize,
  isRemoteSkill,
  lastPathSegment,
  parentPath,
} from '@/components/skill/format'

type DetailTab = 'content' | 'files' | 'metadata'

/** 正文与资源预览共用的等宽块样式：内容可能很长，滚动交给外层的固定高度容器 */
const preStyle = {
  margin: 0,
  padding: 12,
  background: 'rgba(0, 0, 0, 0.02)',
  border: '1px solid rgba(0, 0, 0, 0.06)',
  borderRadius: 8,
  maxHeight: '54vh',
  overflow: 'auto',
  whiteSpace: 'pre-wrap' as const,
  wordBreak: 'break-word' as const,
  fontFamily: MONO_FONT_FAMILY,
  fontSize: 12.5,
  lineHeight: 1.7,
}

interface SkillDetailDrawerProps {
  skillId: number
  onClose: () => void
  onEdit: (detail: SkillDetail) => void
  onToggle: (detail: SkillDetail) => void
  onResync: (detail: SkillDetail) => void
  onDelete: (detail: SkillDetail) => void
  /** 启停 / 同步 / 删除请求进行中：底栏按钮统一置灰，避免重复提交 */
  actionPending: boolean
}

/** 技能详情：指令正文、资源文件预览与 frontmatter 元数据 */
export default function SkillDetailDrawer({
  skillId,
  onClose,
  onEdit,
  onToggle,
  onResync,
  onDelete,
  actionPending,
}: SkillDetailDrawerProps) {
  const [tab, setTab] = useState<DetailTab>('content')
  // null 表示还没手动选过文件：默认落到第一个资源，省掉一次「选中首项」的 effect 写入
  const [pickedPath, setPickedPath] = useState<string | null>(null)

  const detailQuery = useQuery({
    queryKey: ['ai', 'skill', skillId],
    queryFn: () => fetchSkill(skillId),
  })
  const detail = detailQuery.data ?? null

  const activePath = pickedPath ?? detail?.files[0]?.path ?? null
  const resourceQuery = useQuery({
    queryKey: ['ai', 'skill', skillId, 'resource', activePath],
    queryFn: () => fetchSkillResource(skillId, activePath ?? ''),
    enabled: activePath !== null,
  })

  const renderContent = () => {
    if (!detail) return null
    if (!detail.content) {
      return <Typography.Text type="secondary">该技能没有指令正文。</Typography.Text>
    }
    return <pre style={preStyle}>{detail.content}</pre>
  }

  const renderFiles = () => {
    if (!detail) return null
    if (detail.files.length === 0) {
      return <Typography.Text type="secondary">该技能没有资源文件。</Typography.Text>
    }
    const sortedFiles = [...detail.files].sort((a, b) => a.path.localeCompare(b.path))
    return (
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: '240px minmax(0, 1fr)',
          gap: 12,
          alignItems: 'start',
        }}
      >
        <div
          style={{
            border: '1px solid rgba(0, 0, 0, 0.06)',
            borderRadius: 8,
            padding: 6,
            maxHeight: '54vh',
            overflow: 'auto',
          }}
        >
          {sortedFiles.map((file) => {
            const active = file.path === activePath
            const dir = parentPath(file.path)
            return (
              <Button
                key={file.path}
                type="text"
                block
                onClick={() => setPickedPath(file.path)}
                style={{
                  height: 'auto',
                  padding: '5px 8px',
                  textAlign: 'left',
                  background: active ? 'rgba(46, 91, 255, 0.08)' : undefined,
                  color: active ? '#2E5BFF' : undefined,
                }}
              >
                <Flex vertical align="flex-start" gap={0} style={{ width: '100%', minWidth: 0 }}>
                  <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12.5 }}>
                    {lastPathSegment(file.path)}
                  </span>
                  <Flex justify="space-between" gap={8} style={{ width: '100%' }}>
                    <Typography.Text type="secondary" style={{ fontSize: 11.5 }}>
                      {dir ? `${dir}/` : '根目录'}
                    </Typography.Text>
                    <Typography.Text type="secondary" style={{ fontSize: 11.5 }}>
                      {formatSkillSize(file.size)}
                    </Typography.Text>
                  </Flex>
                </Flex>
              </Button>
            )
          })}
        </div>

        <div>
          {resourceQuery.isLoading ? (
            <Flex justify="center" style={{ padding: 24 }}>
              <Spin />
            </Flex>
          ) : null}
          {resourceQuery.error ? (
            <Alert
              type="error"
              showIcon
              title="资源读取失败"
              description={apiErrorMessage(resourceQuery.error)}
              action={
                <Button size="small" onClick={() => void resourceQuery.refetch()}>
                  重试
                </Button>
              }
            />
          ) : null}
          {resourceQuery.data ? <pre style={preStyle}>{resourceQuery.data.content}</pre> : null}
        </div>
      </div>
    )
  }

  const renderMetadata = () => {
    if (!detail) return null
    const entries = Object.entries(detail.metadata)
    if (entries.length === 0) {
      return <Typography.Text type="secondary">该技能没有 frontmatter 元数据。</Typography.Text>
    }
    return (
      <Descriptions
        size="small"
        column={1}
        bordered
        items={entries.map(([key, value]) => ({
          key,
          label: <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12.5 }}>{key}</span>,
          children: (
            <span style={{ wordBreak: 'break-word' }}>{formatMetadataValue(value)}</span>
          ),
        }))}
      />
    )
  }

  const renderSummary = () => {
    if (!detail) return null
    const sourceContent = detail.sourceUrl ? (
      detail.sourceType === 'UPLOAD' ? (
        <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12.5 }}>{detail.sourceUrl}</span>
      ) : (
        <a
          href={detail.sourceUrl}
          target="_blank"
          rel="noreferrer"
          style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12.5 }}
        >
          {detail.sourceUrl}
        </a>
      )
    ) : (
      '—'
    )
    return (
      <Descriptions
        size="small"
        column={1}
        style={{ marginBottom: 12 }}
        items={[
          { key: 'description', label: '描述', children: detail.description || '—' },
          { key: 'whenToUse', label: '使用提示', children: detail.whenToUse || '—' },
          { key: 'source', label: '来源', children: sourceContent },
          {
            key: 'sourceLocation',
            label: '分支 / 路径',
            children: (
              <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12.5 }}>
                {detail.sourceRef || '—'} · {detail.sourcePath || '—'}
              </span>
            ),
          },
          {
            key: 'ownership',
            label: '调用归属',
            children: '由智能体挂载关系决定；本页只维护启停',
          },
          {
            key: 'resource',
            label: '资源',
            children: `${detail.fileCount} 个 · ${formatSkillSize(detail.totalSize)}`,
          },
          {
            key: 'updateTime',
            label: '更新时间',
            children: (
              <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12.5 }}>
                {detail.updateTime}
              </span>
            ),
          },
        ]}
      />
    )
  }

  const renderBody = () => {
    if (detailQuery.error) {
      return (
        <Alert
          type="error"
          showIcon
          title="技能详情加载失败"
          description={apiErrorMessage(detailQuery.error)}
          action={
            <Button size="small" onClick={() => void detailQuery.refetch()}>
              重试
            </Button>
          }
        />
      )
    }
    if (!detail) return null
    return (
      <>
        {renderSummary()}
        <Tabs
          activeKey={tab}
          onChange={(key) => setTab(key as DetailTab)}
          items={[
            { key: 'content', label: '指令正文', children: renderContent() },
            { key: 'files', label: '资源文件', children: renderFiles() },
            { key: 'metadata', label: '元数据', children: renderMetadata() },
          ]}
        />
      </>
    )
  }

  return (
    <Drawer
      open
      size={720}
      loading={detailQuery.isLoading}
      onClose={onClose}
      title={
        detail ? (
          <div>
            <Typography.Title level={5} style={{ margin: 0 }}>
              {detail.name}
            </Typography.Title>
            <Flex gap={4} wrap style={{ marginTop: 4 }}>
              <Tag color={detail.status === 1 ? 'success' : 'default'}>
                {detail.status === 1 ? '已启用' : '已停用'}
              </Tag>
              <Tag color={isRemoteSkill(detail.sourceType) ? 'processing' : 'default'}>
                {SOURCE_TYPE_LABELS[detail.sourceType]}
              </Tag>
              <Tag>rev {detail.revision}</Tag>
            </Flex>
          </div>
        ) : (
          '技能详情'
        )
      }
      footer={
        detail ? (
          <Flex justify="flex-end" gap={8}>
            {isRemoteSkill(detail.sourceType) ? (
              <Button disabled={actionPending} onClick={() => onResync(detail)}>
                重新同步
              </Button>
            ) : null}
            <Button danger disabled={actionPending} onClick={() => onDelete(detail)}>
              删除
            </Button>
            <Button disabled={actionPending} onClick={() => onToggle(detail)}>
              {detail.status === 1 ? '停用' : '启用'}
            </Button>
            <Button type="primary" disabled={actionPending} onClick={() => onEdit(detail)}>
              编辑
            </Button>
          </Flex>
        ) : null
      }
    >
      {renderBody()}
    </Drawer>
  )
}
