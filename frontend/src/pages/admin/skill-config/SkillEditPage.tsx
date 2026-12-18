import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Breadcrumb, Button, Card, Flex, Modal, Spin, Tag, Typography } from 'antd'
import { Suspense, lazy, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { apiErrorMessage } from '@/api/client'
import { AI_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { fetchSkill, resyncSkill } from '@/api/skill'
import { SkillSourceType } from '@/api/types/skill'
import { formatSkillSize, isRemoteSkill } from '@/components/skill/format'
import styles from '@/pages/admin/skill-config/SkillVersionPages.module.css'

const SkillImportModal = lazy(() => import('@/components/skill/SkillImportModal'))
const {
  page = '',
  pageHead = '',
  breadcrumbs = '',
  section = '',
} = styles

interface SkillEditPageProps {
  skillId: number
}

/** 编辑通过重新导入或重新同步写入 edit，不提供已发布内容的在线编辑 */
export default function SkillEditPage({ skillId }: SkillEditPageProps) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { message } = App.useApp()
  const [importOpen, setImportOpen] = useState(false)
  const [confirmResync, setConfirmResync] = useState(false)

  const skillQuery = useQuery({
    queryKey: cacheKey.skillDetail(skillId),
    queryFn: () => fetchSkill(skillId),
  })
  const skill = skillQuery.data
  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.skills })
    void queryClient.invalidateQueries({ queryKey: cacheKey.skillVersionsBySkill(skillId) })
  }
  const resyncMutation = useMutation({
    mutationFn: () => resyncSkill(skillId),
    onSuccess: (result) => {
      message.success(
        result.changed ? '同步内容已写入 edit 编辑版本（尚未发布）' : '同步完成，内容无变化',
      )
      setConfirmResync(false)
      refresh()
      const editVersionId = result.skill?.editVersionId
      if (editVersionId) navigate(`/admin/skills/${skillId}/versions/${editVersionId}`)
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })

  if (skillQuery.isLoading) {
    return <Flex justify="center" style={{ padding: 48 }}><Spin size="large" /></Flex>
  }
  if (skillQuery.error) {
    return (
      <div className={page}>
        <Alert
          type="error"
          showIcon
          title="技能信息加载失败"
          description={apiErrorMessage(skillQuery.error)}
          action={<Button size="small" onClick={() => void skillQuery.refetch()}>重试</Button>}
        />
      </div>
    )
  }
  if (!skill) return null

  return (
    <div className={page}>
      <Breadcrumb
        className={breadcrumbs}
        items={[
          { title: <Link to="/admin/skills">技能管理</Link> },
          { title: <Link to={`/admin/skills/${skillId}`}>{skill.name}</Link> },
          { title: '编辑技能' },
        ]}
      />
      <div className={pageHead}>
        <div>
          <Typography.Title level={4} style={{ margin: 0 }}>编辑技能</Typography.Title>
          <Typography.Text type="secondary">
            {skill.name} · 通过技能包导入或来源同步更新 edit 编辑版本
          </Typography.Text>
        </div>
        <Flex wrap gap={8}>
          <Button onClick={() => navigate(`/admin/skills/${skillId}`)}>返回详情</Button>
          <Button onClick={() => navigate(`/admin/skills/${skillId}/versions`)}>版本列表</Button>
        </Flex>
      </div>

      <Card>
        <Alert
          type="info"
          showIcon
          title="技能内容以技能包为唯一载体"
          description="上传技能包、远程导入或重新同步只会创建或覆盖 edit 编辑版本，不修改任何已发布版本与当前版本。写入后请进入 edit 版本详情确认，再发布使其生效。"
        />

        <Card size="small" style={{ marginTop: 16 }}>
          <Flex wrap justify="space-between" gap={12} align="center">
            <div>
              <Flex wrap align="center" gap={8}>
                <Typography.Text strong>当前 edit 编辑版本</Typography.Text>
                {skill.editVersionId ? (
                  <Tag color="warning">未发布</Tag>
                ) : (
                  <Tag>未创建</Tag>
                )}
              </Flex>
              <Typography.Paragraph type="secondary" style={{ margin: '4px 0 0' }}>
                {skill.editVersionId
                  ? '导入或同步会覆盖现有 edit 内容；已发布版本不会变化。'
                  : skill.currentVersionId
                    ? `当前已发布版本 v${skill.revision}；首次导入会以此版本为基线创建 edit。`
                    : '当前技能尚未发布；导入技能包后会先生成 edit，再由管理员审核并发布。'}
              </Typography.Paragraph>
            </div>
            {skill.editVersionId ? (
              <Button onClick={() => navigate(`/admin/skills/${skillId}/versions/${skill.editVersionId}`)}>
                查看 edit 版本
              </Button>
            ) : null}
          </Flex>
        </Card>

        <div className={section}>
          <Typography.Title level={5}>写入方式</Typography.Title>
          <Flex vertical gap={12}>
            <Card size="small">
              <Flex wrap justify="space-between" gap={12} align="center">
                <div>
                  <Typography.Text strong>上传技能包 / 远程导入</Typography.Text>
                  <Typography.Paragraph type="secondary" style={{ margin: '4px 0 0' }}>
                    支持 ZIP、Markdown、GitHub 或 HTTPS 来源；候选名称必须与当前技能「{skill.name}」一致。
                  </Typography.Paragraph>
                </div>
                <Button type="primary" onClick={() => setImportOpen(true)}>
                  选择导入来源
                </Button>
              </Flex>
            </Card>

            <Card size="small">
              <Flex wrap justify="space-between" gap={12} align="center">
                <div>
                  <Typography.Text strong>重新同步原来源</Typography.Text>
                  <Typography.Paragraph type="secondary" style={{ margin: '4px 0 0' }}>
                    {skill.sourceType === SkillSourceType.Upload
                      ? '本地上传来源不支持重新同步，请改用上传技能包。'
                      : `${skill.sourceUrl} · 来源内容会写入 edit，不会直接发布。`}
                  </Typography.Paragraph>
                  {skill.sourceType !== SkillSourceType.Upload && (skill.sourceRef || skill.sourcePath) ? (
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                      {skill.sourceRef ? `分支 / 标签：${skill.sourceRef}` : ''}
                      {skill.sourceRef && skill.sourcePath ? ' · ' : ''}
                      {skill.sourcePath ? `来源路径：${skill.sourcePath}` : ''}
                    </Typography.Text>
                  ) : null}
                </div>
                <Button
                  disabled={!isRemoteSkill(skill.sourceType)}
                  loading={resyncMutation.isPending}
                  onClick={() => setConfirmResync(true)}
                >
                  重新同步并写入 edit
                </Button>
              </Flex>
            </Card>
          </Flex>
        </div>

        <Alert
          type="warning"
          showIcon
          style={{ marginTop: 16 }}
          title="覆盖保护"
          description={`当前有 ${skill.fileCount} 个资源（${formatSkillSize(skill.totalSize)}）。覆盖 edit 会替换未发布草稿；请确认来源和技能名称正确。`}
        />
      </Card>

      <Modal
        open={confirmResync}
        title="重新同步原来源？"
        okText="重新同步"
        cancelText="取消"
        confirmLoading={resyncMutation.isPending}
        onCancel={() => setConfirmResync(false)}
        onOk={() => resyncMutation.mutate()}
      >
        将按记录的原来源重新获取技能内容并写入 edit 编辑版本。已发布版本和当前版本不会被修改；需要另行发布后才会生效。
      </Modal>

      {importOpen ? (
        <Suspense fallback={null}>
          <SkillImportModal
            key={`edit-import-${skill.id}`}
            targetSkillName={skill.name}
            forceOverwrite
            onClose={() => setImportOpen(false)}
            onImported={refresh}
            onOpenDetail={(resultSkillId, versionId) => {
              setImportOpen(false)
              navigate(
                versionId
                  ? `/admin/skills/${resultSkillId}/versions/${versionId}`
                  : `/admin/skills/${resultSkillId}/versions`,
              )
            }}
          />
        </Suspense>
      ) : null}
    </div>
  )
}
