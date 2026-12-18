import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Alert,
  App,
  Breadcrumb,
  Button,
  Card,
  Empty,
  Flex,
  Modal,
  Pagination,
  Spin,
  Tag,
  Typography,
} from 'antd'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { apiErrorMessage } from '@/api/client'
import { AI_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import {
  discardSkillEditVersion,
  ensureSkillEditVersion,
  fetchSkill,
  fetchSkillVersions,
} from '@/api/skill'
import { SkillVersionStatus, type SkillVersion } from '@/api/types/skill'
import { formatSkillSize } from '@/components/skill/format'
import styles from '@/pages/admin/skill-config/SkillVersionPages.module.css'

const {
  page = '',
  breadcrumbs = '',
  pageHead = '',
  versionCard = '',
  versionMeta = '',
} = styles

interface SkillVersionsPageProps {
  skillId: number
}

const VERSION_PAGE_SIZE = 10

type VersionAction =
  | { kind: 'discard' }
  | { kind: 'rollback'; version: SkillVersion }
  | null

/** 展示 edit 草稿与历史已发布版本；历史版本只能带入 edit，不能直接回滚当前指针 */
export default function SkillVersionsPage({ skillId }: SkillVersionsPageProps) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { message } = App.useApp()
  const [action, setAction] = useState<VersionAction>(null)
  const [versionPage, setVersionPage] = useState(1)

  const skillQuery = useQuery({
    queryKey: cacheKey.skillDetail(skillId),
    queryFn: () => fetchSkill(skillId),
  })
  const editVersionQuery = useQuery({
    queryKey: cacheKey.skillVersions(skillId, 1, 1, SkillVersionStatus.Edit),
    queryFn: () =>
      fetchSkillVersions(skillId, { page: 1, size: 1, status: SkillVersionStatus.Edit }),
  })
  const versionsQuery = useQuery({
    queryKey: cacheKey.skillVersions(
      skillId,
      versionPage,
      VERSION_PAGE_SIZE,
      SkillVersionStatus.Published,
    ),
    queryFn: () =>
      fetchSkillVersions(skillId, {
        page: versionPage,
        size: VERSION_PAGE_SIZE,
        status: SkillVersionStatus.Published,
      }),
    placeholderData: keepPreviousData,
  })
  const editVersion = editVersionQuery.data?.list[0]
  const versions = versionsQuery.data?.list ?? []
  const publishedTotal = versionsQuery.data?.total ?? 0

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.skills })
    void queryClient.invalidateQueries({ queryKey: cacheKey.skillVersionsBySkill(skillId) })
  }
  const editMutation = useMutation({
    mutationFn: (baseVersionId?: number) =>
      ensureSkillEditVersion(skillId, baseVersionId === undefined ? {} : { baseVersionId }),
    onSuccess: (edit) => {
      refresh()
      navigate(`/admin/skills/${skillId}/versions/${edit.id}`)
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })
  const rollbackMutation = useMutation({
    mutationFn: (version: SkillVersion) =>
      ensureSkillEditVersion(skillId, {
        baseVersionId: version.id,
        ...(editVersion ? { overwrite: true } : {}),
      }),
    onSuccess: (edit) => {
      message.success(`已基于 v${edit.baseRevision} 写入 edit 编辑版本`)
      setAction(null)
      refresh()
      navigate(`/admin/skills/${skillId}/versions/${edit.id}`)
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })
  const discardMutation = useMutation({
    mutationFn: () => discardSkillEditVersion(skillId),
    onSuccess: () => {
      message.success('已放弃编辑版本')
      setAction(null)
      refresh()
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })

  if (skillQuery.isLoading || editVersionQuery.isLoading || versionsQuery.isLoading) {
    return <Flex justify="center" style={{ padding: 48 }}><Spin size="large" /></Flex>
  }
  if (skillQuery.error || editVersionQuery.error || versionsQuery.error) {
    const error = skillQuery.error ?? editVersionQuery.error ?? versionsQuery.error
    return (
      <div className={page}>
        <Alert
          type="error"
          showIcon
          title={skillQuery.error ? '技能信息加载失败' : '版本列表加载失败'}
          description={apiErrorMessage(error)}
          action={
            <Button
              size="small"
              onClick={() => {
                if (skillQuery.error) void skillQuery.refetch()
                if (editVersionQuery.error) void editVersionQuery.refetch()
                if (versionsQuery.error) void versionsQuery.refetch()
              }}
            >
              重试
            </Button>
          }
        />
      </div>
    )
  }
  if (!skillQuery.data) return null

  const skill = skillQuery.data
  const pending = rollbackMutation.isPending || discardMutation.isPending

  return (
    <div className={page}>
      <Breadcrumb
        className={breadcrumbs}
        items={[
          { title: <Link to="/admin/skills">技能管理</Link> },
          { title: <Link to={`/admin/skills/${skillId}`}>{skill.name}</Link> },
          { title: '版本列表' },
        ]}
      />
      <div className={pageHead}>
        <div>
          <Typography.Title level={4} style={{ margin: 0 }}>{skill.name} · 版本列表</Typography.Title>
          <Typography.Text type="secondary">
            已发布版本只读；如需回滚，请先将历史版本带入 edit，再检查并发布。
          </Typography.Text>
        </div>
        <Button onClick={() => navigate(`/admin/skills/${skillId}`)}>返回详情</Button>
      </div>

      <Card size="small" style={{ marginBottom: 16 }}>
        <Flex wrap gap={8} align="center">
          <Tag color="processing">
            当前版本 {skill.revision > 0 ? `v${skill.revision}` : '尚未发布'}
          </Tag>
          <Tag>已发布 {publishedTotal}</Tag>
          <Tag color="warning">编辑版本 {editVersion ? 'edit 编辑中' : '未创建'}</Tag>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            版本号单调递增；回滚通过历史版本带入 edit 后再次发布。
          </Typography.Text>
        </Flex>
      </Card>

      {editVersion ? (
        <Card
          className={versionCard}
          title={
            <Flex wrap gap={8} align="center">
              <Typography.Text strong>edit</Typography.Text>
              <Tag color="warning">未发布</Tag>
              <Tag color="warning">编辑版本</Tag>
            </Flex>
          }
          extra={
            <Flex wrap gap={8}>
              <Button size="small" onClick={() => navigate(`/admin/skills/${skillId}/versions/${editVersion.id}`)}>
                查看此版本
              </Button>
              <Button size="small" onClick={() => navigate(`/admin/skills/${skillId}/edit`)}>
                重新导入 / 同步
              </Button>
              <Button size="small" danger onClick={() => setAction({ kind: 'discard' })}>
                放弃
              </Button>
            </Flex>
          }
        >
          <Typography.Paragraph style={{ marginBottom: 0 }}>
            {editVersion.description || '—'}
          </Typography.Paragraph>
          <div className={versionMeta}>
            <span>基线 {editVersion.baseRevision ? `v${editVersion.baseRevision}` : '无'}</span>
            <span>{editVersion.fileCount} 个资源</span>
            <span>{formatSkillSize(editVersion.totalSize)}</span>
            <span>最近写入 {editVersion.createTime || editVersion.publishedTime || '—'}</span>
          </div>
          <Alert
            type="info"
            showIcon
            style={{ marginTop: 12 }}
            title="内容通过导入或同步写入"
            description="已发布版本不可直接编辑；请在确认 edit 内容后发布。"
          />
        </Card>
      ) : (
        <Card className={versionCard}>
          <Flex wrap justify="space-between" gap={12} align="center">
            <div>
              <Typography.Text strong>edit · 未创建</Typography.Text>
              <Typography.Paragraph type="secondary" style={{ margin: '4px 0 0' }}>
                当前没有编辑版本。可以基于当前已发布版本创建 edit，或直接导入技能包。
              </Typography.Paragraph>
            </div>
            <Flex gap={8}>
              {skill.currentVersionId > 0 ? (
                <Button
                  loading={editMutation.isPending}
                  onClick={() => editMutation.mutate(skill.currentVersionId)}
                >
                  基于当前版本编辑
                </Button>
              ) : null}
              <Button type="primary" onClick={() => navigate(`/admin/skills/${skillId}/edit`)}>
                导入 / 同步
              </Button>
            </Flex>
          </Flex>
        </Card>
      )}

      {versions.length === 0 ? (
        <Card><Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="尚无已发布版本" /></Card>
      ) : (
        versions.map((version) => (
          <Card
            key={version.id}
            className={versionCard}
            title={
              <Flex wrap gap={8} align="center">
                <Typography.Text strong>v{version.revision}</Typography.Text>
                <Tag color="success">已发布</Tag>
                {version.current ? <Tag color="processing">当前版本</Tag> : null}
                {version.activeSessionCount > 0 ? (
                  <Tag color="purple">冻结会话 {version.activeSessionCount}</Tag>
                ) : null}
              </Flex>
            }
            extra={
              <Flex wrap gap={8}>
                <Button
                  size="small"
                  type={version.current ? 'primary' : 'default'}
                  onClick={() => navigate(`/admin/skills/${skillId}/versions/${version.id}`)}
                >
                  查看此版本
                </Button>
                {!version.current ? (
                  <Button size="small" onClick={() => setAction({ kind: 'rollback', version })}>
                    回滚带入
                  </Button>
                ) : null}
              </Flex>
            }
          >
            <Typography.Paragraph style={{ marginBottom: 0 }}>
              {version.description || '—'}
            </Typography.Paragraph>
            <div className={versionMeta}>
              <span>基线 {version.baseRevision ? `v${version.baseRevision}` : '无'}</span>
              <span>{version.fileCount} 个资源</span>
              <span>{formatSkillSize(version.totalSize)}</span>
              <span>发布于 {version.publishedTime || '—'}</span>
            </div>
            {version.publishNote ? (
              <Typography.Paragraph type="secondary" style={{ margin: '8px 0 0' }}>
                发布说明：{version.publishNote}
              </Typography.Paragraph>
            ) : null}
          </Card>
        ))
      )}

      {publishedTotal > VERSION_PAGE_SIZE ? (
        <Flex justify="flex-end" style={{ marginTop: 16 }}>
          <Pagination
            current={versionPage}
            pageSize={VERSION_PAGE_SIZE}
            total={publishedTotal}
            showSizeChanger={false}
            onChange={setVersionPage}
          />
        </Flex>
      ) : null}

      <Modal
        open={action !== null}
        title={action?.kind === 'discard' ? '放弃编辑版本 edit' : '回滚带入历史版本'}
        okText={action?.kind === 'discard' ? '确认放弃' : '带入编辑版本'}
        okButtonProps={{ danger: action?.kind === 'discard' }}
        cancelText="取消"
        confirmLoading={pending}
        onCancel={() => setAction(null)}
        onOk={() => {
          if (action?.kind === 'discard') discardMutation.mutate()
          if (action?.kind === 'rollback') rollbackMutation.mutate(action.version)
        }}
      >
        {action?.kind === 'discard'
          ? '放弃后会清理当前 edit 草稿资源，所有已发布版本和当前版本保持不变。'
          : action?.kind === 'rollback'
            ? editVersion
              ? `将以 v${action.version.revision} 覆盖当前 edit 编辑版本，现有未发布内容会被替换。已发布版本不受影响。`
              : `将以 v${action.version.revision} 创建 edit 编辑版本；发布后才会成为当前版本。`
            : null}
      </Modal>
    </div>
  )
}
