import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Alert,
  App,
  Breadcrumb,
  Button,
  Card,
  Descriptions,
  Empty,
  Flex,
  Input,
  Modal,
  Spin,
  Tabs,
  Tag,
  Tree,
  Typography,
} from 'antd'
import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { apiErrorMessage } from '@/api/client'
import { AI_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import {
  deleteSkill,
  discardSkillEditVersion,
  ensureSkillEditVersion,
  fetchSkill,
  fetchSkillVersion,
  fetchSkillVersionResource,
  publishSkillEditVersion,
  updateSkillStatus,
} from '@/api/skill'
import { EnabledStatus } from '@/api/types/common'
import { SkillVersionStatus, type SkillVersionDetail } from '@/api/types/skill'
import FilePreview from '@/components/common/preview/FilePreview'
import { formatMetadataValue, formatSkillSize } from '@/components/skill/format'
import { SOURCE_TYPE_LABELS, SKILL_ENTRY_FILE } from '@/components/skill/constants'
import {
  buildResourceTree,
  resourceFileKey,
  resourcePathFromKey,
  type ResourceTreeNode,
} from '@/components/skill/resourceTree'
import styles from '@/pages/admin/skill-config/SkillVersionPages.module.css'

const {
  page = '',
  breadcrumbs = '',
  pageHead = '',
  resourceGrid = '',
  fileTree = '',
  fileNode = '',
  fileName = '',
  fileSize = '',
  mono = '',
  metadataValue = '',
  actions: actionsClass = '',
  stats = '',
  statLabel = '',
  statValue = '',
} = styles

type DetailTab = 'instructions' | 'files' | 'metadata'
type ConfirmAction = 'publish' | 'discard' | 'disable' | 'delete'

const RESOURCE_TREE_HEIGHT = 380

interface SkillVersionDetailPageProps {
  skillId: number
  versionId?: number
}

function versionLabel(version: SkillVersionDetail): string {
  return version.status === SkillVersionStatus.Edit ? 'edit' : `v${version.revision}`
}

function renderResourceTitle(node: ResourceTreeNode) {
  if (!node.isLeaf) return node.title
  return (
    <span className={fileNode}>
      <span className={fileName}>{node.title}</span>
      <span className={fileSize}>{formatSkillSize(node.size)}</span>
    </span>
  )
}

function errorAlert(title: string, error: unknown, retry: () => void) {
  return (
    <Alert
      type="error"
      showIcon
      title={title}
      description={apiErrorMessage(error)}
      action={
        <Button size="small" onClick={retry}>
          重试
        </Button>
      }
    />
  )
}

/** 展示任意已发布版本或唯一 edit 草稿；内容与资源均按版本快照读取 */
export default function SkillVersionDetailPage({
  skillId,
  versionId,
}: SkillVersionDetailPageProps) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { message } = App.useApp()
  const [tab, setTab] = useState<DetailTab>('instructions')
  const [pickedPath, setPickedPath] = useState<string | null>(null)
  const [confirmAction, setConfirmAction] = useState<ConfirmAction | null>(null)
  const [publishNote, setPublishNote] = useState('')

  const skillQuery = useQuery({
    queryKey: cacheKey.skillDetail(skillId),
    queryFn: () => fetchSkill(skillId),
  })
  const skill = skillQuery.data
  const effectiveVersionId =
    versionId ?? (skill?.currentVersionId || skill?.editVersionId || undefined)
  const versionQuery = useQuery({
    queryKey: cacheKey.skillVersionDetail(skillId, effectiveVersionId ?? 0),
    queryFn: () => fetchSkillVersion(skillId, effectiveVersionId ?? 0),
    enabled: effectiveVersionId !== undefined,
  })
  const detail = versionQuery.data
  const activePath =
    pickedPath !== null && detail?.files.some((file) => file.path === pickedPath) === true
      ? pickedPath
      : null
  const resourceQuery = useQuery({
    queryKey: cacheKey.skillVersionResource(skillId, effectiveVersionId ?? 0, activePath ?? ''),
    queryFn: () => fetchSkillVersionResource(skillId, effectiveVersionId ?? 0, activePath ?? ''),
    enabled: tab === 'files' && effectiveVersionId !== undefined && activePath !== null,
    placeholderData: (previous) => previous,
  })

  const refreshSkillData = () => {
    void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.skills })
    void queryClient.invalidateQueries({ queryKey: cacheKey.skillVersionsBySkill(skillId) })
  }
  const editMutation = useMutation({
    mutationFn: () => ensureSkillEditVersion(skillId),
    onSuccess: (edit) => {
      refreshSkillData()
      navigate(`/admin/skills/${skillId}/versions/${edit.id}`)
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })
  const publishMutation = useMutation({
    mutationFn: () => publishSkillEditVersion(skillId, { note: publishNote.trim() }),
    onSuccess: (published) => {
      message.success(`已发布为 v${published.revision}`)
      setConfirmAction(null)
      setPublishNote('')
      refreshSkillData()
      navigate(`/admin/skills/${skillId}/versions/${published.id}`)
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })
  const discardMutation = useMutation({
    mutationFn: () => discardSkillEditVersion(skillId),
    onSuccess: () => {
      message.success('已放弃编辑版本')
      setConfirmAction(null)
      refreshSkillData()
      navigate(`/admin/skills/${skillId}/versions`)
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })
  const statusMutation = useMutation({
    mutationFn: (status: EnabledStatus) => updateSkillStatus(skillId, status),
    onSuccess: (_result, status) => {
      message.success(status === EnabledStatus.Enabled ? '技能已启用' : '技能已停用')
      setConfirmAction(null)
      refreshSkillData()
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })
  const deleteMutation = useMutation({
    mutationFn: () => deleteSkill(skillId),
    onSuccess: () => {
      message.success('技能已删除')
      setConfirmAction(null)
      refreshSkillData()
      navigate('/admin/skills')
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })

  if (skillQuery.isLoading || (effectiveVersionId !== undefined && versionQuery.isLoading)) {
    return (
      <div className={page}>
        <Flex justify="center" style={{ padding: 48 }}>
          <Spin size="large" />
        </Flex>
      </div>
    )
  }

  if (skillQuery.error) {
    return <div className={page}>{errorAlert('技能信息加载失败', skillQuery.error, () => void skillQuery.refetch())}</div>
  }

  if (versionId === undefined && effectiveVersionId !== undefined) {
    return <Navigate to={`/admin/skills/${skillId}/versions/${effectiveVersionId}`} replace />
  }

  if (versionQuery.error) {
    return (
      <div className={page}>
        {errorAlert('技能版本加载失败', versionQuery.error, () => void versionQuery.refetch())}
      </div>
    )
  }

  if (!skill || !detail) {
    return (
      <div className={page}>
        <Breadcrumb
          className={breadcrumbs}
          items={[{ title: <Link to="/admin/skills">技能管理</Link> }, { title: '技能详情' }]}
        />
        <Card>
          <Alert
            type="warning"
            showIcon
            title="该技能还没有可查看的版本"
            description="导入或同步技能后会生成 edit 编辑版本；确认内容后发布，才会进入模型目录。"
          />
          <Flex gap={8} style={{ marginTop: 16 }}>
            <Button type="primary" onClick={() => navigate(`/admin/skills/${skillId}/edit`)}>
              导入或同步
            </Button>
            <Button onClick={() => navigate(`/admin/skills/${skillId}/versions`)}>
              版本列表
            </Button>
          </Flex>
        </Card>
      </div>
    )
  }

  const isEdit = detail.status === SkillVersionStatus.Edit
  const isCurrent = detail.current
  const actionPending =
    editMutation.isPending ||
    publishMutation.isPending ||
    discardMutation.isPending ||
    statusMutation.isPending ||
    deleteMutation.isPending
  const confirmText: Record<ConfirmAction, { title: string; body: string; ok: string }> = {
    publish: {
      title: '发布编辑版本 edit',
      body: `发布后 edit 将成为下一个已发布版本并切换为当前版本。已冻结会话继续使用原版本，新会话使用新版本。`,
      ok: '确认发布',
    },
    discard: {
      title: '放弃编辑版本 edit',
      body: '放弃后会清理当前未发布内容与资源，已发布版本和当前版本不受影响。',
      ok: '确认放弃',
    },
    disable: {
      title: '停用技能？',
      body: '停用后该技能不再出现在目录中，也不能被加载；重新启用后恢复。',
      ok: '停用',
    },
    delete: {
      title: '删除技能？',
      body: `删除「${skill.name}」会清理其全部已发布版本、编辑版本与资源；如果技能仍被智能体挂载，服务端会拒绝删除。`,
      ok: '删除',
    },
  }

  const confirmOk = () => {
    if (confirmAction === 'publish') publishMutation.mutate()
    if (confirmAction === 'discard') discardMutation.mutate()
    if (confirmAction === 'disable') statusMutation.mutate(EnabledStatus.Disabled)
    if (confirmAction === 'delete') deleteMutation.mutate()
  }

  const renderFiles = () => {
    if (detail.files.length === 0) {
      return <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="当前版本没有额外资源文件" />
    }
    return (
      <div className={resourceGrid}>
        <Tree.DirectoryTree<ResourceTreeNode>
          key={detail.id}
          className={fileTree}
          treeData={buildResourceTree(detail.files)}
          defaultExpandAll
          height={RESOURCE_TREE_HEIGHT}
          virtual
          motion={false}
          blockNode
          selectedKeys={activePath ? [resourceFileKey(activePath)] : []}
          onSelect={(keys) => {
            const path = resourcePathFromKey(String(keys[0] ?? ''))
            if (path !== null) setPickedPath(path)
          }}
          titleRender={renderResourceTitle}
        />
        <div>
          {activePath === null ? (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="从左侧选择一个资源文件查看内容" />
          ) : resourceQuery.error ? (
            errorAlert('资源读取失败', resourceQuery.error, () => void resourceQuery.refetch())
          ) : resourceQuery.data ? (
            <FilePreview path={resourceQuery.data.path} content={resourceQuery.data.content} />
          ) : (
            <Flex justify="center" style={{ padding: 32 }}><Spin /></Flex>
          )}
        </div>
      </div>
    )
  }

  const renderMetadata = () => (
    <Descriptions
      size="small"
      column={{ xs: 1, sm: 1, md: 1 }}
      bordered
      items={[
        { key: 'revision', label: '版本', children: `${versionLabel(detail)}${isCurrent ? ' · 当前' : ''}` },
        { key: 'description', label: '描述', children: detail.description || '—' },
        { key: 'whenToUse', label: '使用提示', children: detail.whenToUse || '—' },
        {
          key: 'base',
          label: '基线版本',
          children: detail.baseRevision ? `v${detail.baseRevision}` : '无',
        },
        ...Object.entries(detail.metadata).map(([key, value]) => ({
          key: `metadata-${key}`,
          label: <span className={mono}>{key}</span>,
          children: <span className={metadataValue}>{formatMetadataValue(value)}</span>,
        })),
        {
          key: 'source',
          label: '来源',
          children: (
            <div className={mono}>
              {SOURCE_TYPE_LABELS[detail.sourceType]}
              {detail.sourceUrl ? ` · ${detail.sourceUrl}` : ''}
              {detail.sourceRef ? ` · ${detail.sourceRef}` : ''}
              {detail.sourcePath ? ` · ${detail.sourcePath}` : ''}
            </div>
          ),
        },
        {
          key: 'publishedTime',
          label: isEdit ? '创建时间' : '发布时间',
          children: detail.publishedTime || detail.createTime || '—',
        },
        { key: 'publishNote', label: '发布说明', children: detail.publishNote || '—' },
      ]}
    />
  )

  const actions = isEdit ? (
    <>
      <Button onClick={() => navigate(`/admin/skills/${skillId}/edit`)}>重新导入 / 同步</Button>
      <Button onClick={() => setConfirmAction('discard')}>放弃 edit</Button>
      <Button type="primary" onClick={() => setConfirmAction('publish')}>发布</Button>
    </>
  ) : isCurrent ? (
    <>
      <Button
        loading={editMutation.isPending}
        onClick={() => {
          if (skill.editVersionId) navigate(`/admin/skills/${skillId}/versions/${skill.editVersionId}`)
          else editMutation.mutate()
        }}
      >
        编辑
      </Button>
      {skill.status === EnabledStatus.Enabled ? (
        <Button danger onClick={() => setConfirmAction('disable')}>停用</Button>
      ) : (
        <Button
          loading={statusMutation.isPending}
          onClick={() => statusMutation.mutate(EnabledStatus.Enabled)}
        >
          启用
        </Button>
      )}
      <Button danger onClick={() => setConfirmAction('delete')}>删除</Button>
    </>
  ) : (
    <Button
      onClick={() => navigate(`/admin/skills/${skillId}/versions/${detail.id}/compare`)}
    >
      版本对比
    </Button>
  )

  return (
    <div className={page}>
      <Breadcrumb
        className={breadcrumbs}
        items={[
          { title: <Link to="/admin/skills">技能管理</Link> },
          { title: <Link to={`/admin/skills/${skillId}/versions`}>{skill.name}</Link> },
          { title: `版本 ${versionLabel(detail)}` },
        ]}
      />
      <div className={pageHead}>
        <div>
          <Typography.Title level={4} style={{ margin: 0 }}>{skill.name}</Typography.Title>
          <Flex wrap gap={6} style={{ marginTop: 8 }}>
            <Tag color={skill.status === EnabledStatus.Enabled ? 'success' : 'default'}>
              {skill.status === EnabledStatus.Enabled ? '已启用' : '已停用'}
            </Tag>
            <Tag>{SOURCE_TYPE_LABELS[detail.sourceType]}</Tag>
            {isEdit ? (
              <Tag color="warning">edit 编辑版本 · 未发布</Tag>
            ) : (
              <Tag color={isCurrent ? 'processing' : 'default'}>
                {isCurrent ? '当前版本' : '历史版本'} · v{detail.revision}
              </Tag>
            )}
            {detail.activeSessionCount > 0 ? (
              <Tag color="purple">冻结会话 {detail.activeSessionCount}</Tag>
            ) : null}
          </Flex>
        </div>
        <div className={actionsClass}>
          {actions}
          <Button onClick={() => navigate(`/admin/skills/${skillId}/versions`)}>版本列表</Button>
        </div>
      </div>

      <div className={stats}>
        <Card size="small"><div className={statLabel}>查看版本</div><div className={statValue}>{versionLabel(detail)}</div></Card>
        <Card size="small"><div className={statLabel}>版本状态</div><div className={statValue}>{isEdit ? '编辑版本' : isCurrent ? '当前已发布' : '历史已发布'}</div></Card>
        <Card size="small"><div className={statLabel}>基线版本</div><div className={statValue}>{detail.baseRevision ? `v${detail.baseRevision}` : '无'}</div></Card>
        <Card size="small"><div className={statLabel}>资源与大小</div><div className={statValue}>{detail.fileCount} 个 · {formatSkillSize(detail.totalSize)}</div></Card>
        <Card size="small"><div className={statLabel}>活跃冻结会话</div><div className={statValue}>{detail.activeSessionCount}</div></Card>
        <Card size="small"><div className={statLabel}>{isEdit ? '最近写入' : '发布时间'}</div><div className={statValue}>{detail.publishedTime || detail.createTime || '—'}</div></Card>
      </div>

      <Card>
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 12 }}
          title={
            isEdit
              ? '正在查看未发布的 edit 编辑版本'
              : isCurrent
                ? `正在查看当前已发布版本 v${detail.revision}（只读）`
                : `正在查看历史已发布版本 v${detail.revision}（只读）`
          }
          description={
            isEdit
              ? '内容通过上传技能包、远程导入或重新同步写入；确认无误后发布，才会在线上生效。'
              : '已发布版本不可直接修改；如需更新，请基于当前版本或历史版本创建 edit 编辑版本。'
          }
        />
        <Tabs
          activeKey={tab}
          onChange={(key) => setTab(key as DetailTab)}
          items={[
            {
              key: 'instructions',
              label: '指令正文',
              children: detail.entryContent
                ? <FilePreview path={SKILL_ENTRY_FILE} content={detail.entryContent} />
                : <Typography.Text type="secondary">该版本没有指令正文。</Typography.Text>,
            },
            { key: 'files', label: '资源文件', children: renderFiles() },
            { key: 'metadata', label: '元数据', children: renderMetadata() },
          ]}
        />
      </Card>

      <Modal
        open={confirmAction !== null}
        title={confirmAction ? confirmText[confirmAction].title : ''}
        okText={confirmAction ? confirmText[confirmAction].ok : '确定'}
        okButtonProps={{ danger: confirmAction === 'delete' || confirmAction === 'discard' || confirmAction === 'disable' }}
        cancelText="取消"
        confirmLoading={actionPending}
        onCancel={() => setConfirmAction(null)}
        onOk={confirmOk}
      >
        {confirmAction ? (
          <>
            <Typography.Paragraph>{confirmText[confirmAction].body}</Typography.Paragraph>
            {confirmAction === 'publish' ? (
              // 字数统计绝对定位在输入框下方，留出空间避免压到弹窗按钮
              <Input.TextArea
                aria-label="发布说明（选填）"
                placeholder="如：优化分页与空状态描述"
                maxLength={255}
                showCount
                value={publishNote}
                onChange={(event) => setPublishNote(event.target.value)}
                autoSize={{ minRows: 2, maxRows: 4 }}
                style={{ marginBottom: 22 }}
              />
            ) : null}
          </>
        ) : null}
      </Modal>
    </div>
  )
}
