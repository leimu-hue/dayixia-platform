import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { Alert, Breadcrumb, Button, Card, Empty, Flex, Select, Spin, Table, Tag, Typography, type TableProps } from 'antd'
import { useState, type UIEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { apiErrorMessage } from '@/api/client'
import { cacheKey } from '@/api/cache/cacheConstant'
import { compareSkillVersions, fetchSkill, fetchSkillVersions } from '@/api/skill'
import {
  SkillVersionResourceChangeType,
  SkillVersionStatus,
  type SkillVersion,
  type SkillVersionResourceChange,
} from '@/api/types/skill'
import { formatSkillSize } from '@/components/skill/format'
import styles from '@/pages/admin/skill-config/SkillVersionPages.module.css'

const {
  page = '',
  breadcrumbs = '',
  pageHead = '',
  mono = '',
  diff = '',
  diffLine = '',
  diffHeader = '',
  diffAdd = '',
  diffRemove = '',
  section = '',
} = styles

interface SkillVersionComparePageProps {
  skillId: number
  versionId: number
}

const VERSION_PAGE_SIZE = 100

const CHANGE_LABELS: Record<SkillVersionResourceChangeType, string> = {
  [SkillVersionResourceChangeType.Added]: '新增',
  [SkillVersionResourceChangeType.Removed]: '删除',
  [SkillVersionResourceChangeType.Modified]: '修改',
}

function versionLabel(version: { revision: number; status: string }): string {
  return version.status === SkillVersionStatus.Edit ? 'edit' : `v${version.revision}`
}

function diffClass(line: string): string {
  if (line.startsWith('+++') || line.startsWith('---') || line.startsWith('@@')) {
    return diffHeader
  }
  if (line.startsWith('+')) return diffAdd
  if (line.startsWith('-')) return diffRemove
  return ''
}

/** 对比正文行级差异与资源新增、修改、删除 */
export default function SkillVersionComparePage({
  skillId,
  versionId,
}: SkillVersionComparePageProps) {
  const navigate = useNavigate()
  const [baseVersionId, setBaseVersionId] = useState<number | undefined>()

  const skillQuery = useQuery({
    queryKey: cacheKey.skillDetail(skillId),
    queryFn: () => fetchSkill(skillId),
  })
  const versionsQuery = useInfiniteQuery({
    queryKey: cacheKey.skillVersions(
      skillId,
      1,
      VERSION_PAGE_SIZE,
      SkillVersionStatus.Published,
    ),
    queryFn: ({ pageParam }) =>
      fetchSkillVersions(skillId, {
        page: pageParam,
        size: VERSION_PAGE_SIZE,
        status: SkillVersionStatus.Published,
      }),
    initialPageParam: 1,
    getNextPageParam: (lastPage) =>
      lastPage.page * lastPage.size < lastPage.total ? lastPage.page + 1 : undefined,
  })
  const compareQuery = useQuery({
    queryKey: cacheKey.skillVersionCompare(skillId, versionId, baseVersionId),
    queryFn: () => compareSkillVersions(skillId, versionId, baseVersionId),
  })

  if (skillQuery.isLoading || versionsQuery.isLoading || compareQuery.isLoading) {
    return <Flex justify="center" style={{ padding: 48 }}><Spin size="large" /></Flex>
  }

  const error = skillQuery.error ?? versionsQuery.error ?? compareQuery.error
  if (error) {
    const errorTitle = skillQuery.error
      ? '技能信息加载失败'
      : versionsQuery.error
        ? '版本列表加载失败'
        : '版本对比加载失败'
    return (
      <div className={page}>
        <Alert
          type="error"
          showIcon
          title={errorTitle}
          description={apiErrorMessage(error)}
          action={
            <Button
              size="small"
              onClick={() => {
                if (skillQuery.error) void skillQuery.refetch()
                if (versionsQuery.error) void versionsQuery.refetch()
                if (compareQuery.error) void compareQuery.refetch()
              }}
            >
              重试
            </Button>
          }
        />
      </div>
    )
  }
  if (!skillQuery.data || !compareQuery.data) return null

  const comparison = compareQuery.data
  const publishedVersions = versionsQuery.data?.pages.flatMap((page) => page.list) ?? []
  const handleBaseSelectScroll = (event: UIEvent<HTMLDivElement>) => {
    const target = event.currentTarget
    if (
      versionsQuery.hasNextPage &&
      !versionsQuery.isFetchingNextPage &&
      target.scrollTop + target.clientHeight >= target.scrollHeight - 16
    ) {
      void versionsQuery.fetchNextPage()
    }
  }
  const columns: TableProps<SkillVersionResourceChange>['columns'] = [
    {
      title: '资源路径',
      dataIndex: 'path',
      key: 'path',
      render: (path: string) => <span className={mono}>{path}</span>,
    },
    {
      title: '变化',
      dataIndex: 'change',
      key: 'change',
      width: 100,
      render: (change: SkillVersionResourceChange['change']) => (
        <Tag
          color={
            change === SkillVersionResourceChangeType.Added
              ? 'success'
              : change === SkillVersionResourceChangeType.Removed
                ? 'error'
                : 'warning'
          }
        >
          {CHANGE_LABELS[change]}
        </Tag>
      ),
    },
    {
      title: '基线大小',
      dataIndex: 'baseSize',
      key: 'baseSize',
      width: 120,
      render: (size: number) => size > 0 ? formatSkillSize(size) : '—',
    },
    {
      title: '目标大小',
      dataIndex: 'targetSize',
      key: 'targetSize',
      width: 120,
      render: (size: number) => size > 0 ? formatSkillSize(size) : '—',
    },
  ]

  return (
    <div className={page}>
      <Breadcrumb
        className={breadcrumbs}
        items={[
          { title: <Link to="/admin/skills">技能管理</Link> },
          { title: <Link to={`/admin/skills/${skillId}`}>{skillQuery.data.name}</Link> },
          { title: <Link to={`/admin/skills/${skillId}/versions`}>版本列表</Link> },
          { title: '版本对比' },
        ]}
      />
      <div className={pageHead}>
        <div>
          <Typography.Title level={4} style={{ margin: 0 }}>版本对比</Typography.Title>
          <Typography.Text type="secondary">
            {skillQuery.data.name} · 基线 {versionLabel(comparison.base)} → 目标 {versionLabel(comparison.target)}
          </Typography.Text>
        </div>
        <Flex wrap gap={8}>
          <Button onClick={() => navigate(`/admin/skills/${skillId}/versions/${versionId}`)}>
            返回版本详情
          </Button>
          <Button onClick={() => navigate(`/admin/skills/${skillId}/versions`)}>
            版本列表
          </Button>
        </Flex>
      </div>

      <Card>
        <Flex wrap gap={8} align="center" style={{ marginBottom: 16 }}>
          <Tag>
            基线 {versionLabel(comparison.base)} · {comparison.base.status === SkillVersionStatus.Edit ? '编辑版本' : '已发布'}
          </Tag>
          <Typography.Text aria-hidden="true" type="secondary">→</Typography.Text>
          <Tag color="processing">
            目标 {versionLabel(comparison.target)} · {comparison.target.status === SkillVersionStatus.Edit ? '编辑版本' : '已发布'}
          </Tag>
          <Flex align="center" gap={8} style={{ marginInlineStart: 'auto' }}>
            <Typography.Text type="secondary">切换基线</Typography.Text>
            <Select<number>
              allowClear
              aria-label="切换基线版本"
              placeholder="自动选择"
              value={baseVersionId ?? null}
              style={{ width: 180 }}
              onPopupScroll={handleBaseSelectScroll}
              options={publishedVersions
                .filter((version) => version.id !== versionId)
                .map((version: SkillVersion) => ({
                  value: version.id,
                  label: `v${version.revision}${version.current ? ' · 当前' : ''}`,
                }))}
              onChange={(value) => setBaseVersionId(value)}
            />
          </Flex>
        </Flex>

        {comparison.diffTruncated ? (
          <Alert
            type="warning"
            showIcon
            style={{ marginBottom: 12 }}
            title="正文差异过长，已截断显示"
          />
        ) : null}
        <Typography.Title level={5}>指令正文差异</Typography.Title>
        {comparison.entryChanged ? (
          <pre className={diff} aria-label="指令正文差异">
            {comparison.entryDiff.split('\n').map((line, index) => (
              <span key={`${index}-${line}`} className={`${diffLine} ${diffClass(line)}`}>
                {line || ' '}
              </span>
            ))}
          </pre>
        ) : (
          <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="指令正文完全一致" />
        )}

        <div className={section}>
          <Typography.Title level={5}>资源变更</Typography.Title>
          {comparison.resourceChanges.length > 0 ? (
            <Table<SkillVersionResourceChange>
              rowKey="path"
              size="small"
              tableLayout="fixed"
              scroll={{ x: 620 }}
              columns={columns}
              dataSource={comparison.resourceChanges}
              pagination={false}
            />
          ) : (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="资源文件无变化" />
          )}
        </div>
      </Card>
    </div>
  )
}
