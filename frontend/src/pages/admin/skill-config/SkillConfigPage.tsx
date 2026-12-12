import { PlusOutlined } from '@ant-design/icons'
import { ProFormSelect, ProFormText, QueryFilter } from '@ant-design/pro-components'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Modal, Typography } from 'antd'
import { Suspense, lazy, useState } from 'react'
import { apiErrorMessage } from '@/api/client'
import { deleteSkill, fetchSkills, resyncSkill, updateSkillStatus } from '@/api/skill'
import { EnabledStatus } from '@/api/types/common'
import type { Skill, SkillPageQuery, SkillSourceType } from '@/api/types/skill'
import { SOURCE_TYPE_OPTIONS, STATUS_OPTIONS } from '@/components/skill/constants'
import { isRemoteSkill } from '@/components/skill/format'
import SkillTable from '@/components/skill/SkillTable'
import styles from '@/pages/admin/skill-config/SkillConfigPage.module.css'

// 弹窗与抽屉按需加载：ProForm 与详情视图体积较大，首屏只需要列表
const SkillImportModal = lazy(() => import('@/components/skill/SkillImportModal'))
const SkillDetailDrawer = lazy(() => import('@/components/skill/SkillDetailDrawer'))
const SkillEditModal = lazy(() => import('@/components/skill/SkillEditModal'))

interface SkillQueryState {
  page: number
  size: number
  keyword: string
  status: EnabledStatus | undefined
  sourceType: SkillSourceType | undefined
}

/** 查询区表单字段：与查询状态一一对应，点「查询」时才写回，输入过程中不发请求 */
interface QueryFormValues {
  keyword?: string
  status?: EnabledStatus
  sourceType?: SkillSourceType
}

/** 二次确认的目标：停用、删除、重新同步都需要说明后果 */
type ConfirmState =
  | { kind: 'disable'; skill: Skill }
  | { kind: 'delete'; skill: Skill }
  | { kind: 'resync'; skill: Skill }

const DEFAULT_PAGE_SIZE = 10
const INITIAL_QUERY: SkillQueryState = {
  page: 1,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  status: undefined,
  sourceType: undefined,
}

function toPageQuery(query: SkillQueryState): SkillPageQuery {
  const params: SkillPageQuery = { page: query.page, size: query.size }
  if (query.keyword) params.keyword = query.keyword
  if (query.status !== undefined) params.status = query.status
  if (query.sourceType) params.sourceType = query.sourceType
  return params
}

/** 确认弹窗文案：与后端语义对齐，说明操作后果 */
function confirmCopy(state: ConfirmState): {
  title: string
  body: string
  okText: string
  danger: boolean
} {
  if (state.kind === 'delete') {
    return {
      title: '删除技能？',
      body: `删除「${state.skill.name}」为逻辑删除；删除后名称可以重新导入，资源不再可访问。`,
      okText: '删除',
      danger: true,
    }
  }
  if (state.kind === 'resync') {
    return {
      title: '重新同步技能？',
      body: `将从「${state.skill.sourceUrl}」重新拉取，并覆盖正文与资源；名称必须保持一致，内容无变化时不会升版本。`,
      okText: '重新同步',
      danger: false,
    }
  }
  return {
    title: '停用技能？',
    body: `停用「${state.skill.name}」后，模型目录、用户目录与加载接口都不会再返回它；重新启用后恢复。`,
    okText: '停用',
    danger: true,
  }
}

/** 技能管理：导入、审核与启停平台技能；技能目录只向模型暴露名称与描述 */
export default function SkillConfigPage() {
  const { page: pageClass, pageHead } = styles
  const queryClient = useQueryClient()
  const { message } = App.useApp()
  const [query, setQuery] = useState<SkillQueryState>(INITIAL_QUERY)
  const [importOpen, setImportOpen] = useState(false)
  const [detailId, setDetailId] = useState<number | null>(null)
  const [editTarget, setEditTarget] = useState<Skill | null>(null)
  const [confirmState, setConfirmState] = useState<ConfirmState | null>(null)

  const skillsQuery = useQuery({
    queryKey: ['ai', 'skills', query],
    queryFn: () => fetchSkills(toPageQuery(query)),
    placeholderData: keepPreviousData,
  })

  const refreshList = () => void queryClient.invalidateQueries({ queryKey: ['ai', 'skills'] })
  const refreshDetail = () => void queryClient.invalidateQueries({ queryKey: ['ai', 'skill'] })

  const statusMutation = useMutation({
    mutationFn: (vars: { id: number; status: EnabledStatus }) =>
      updateSkillStatus(vars.id, vars.status),
    onSuccess: (_data, vars) => {
      message.success(vars.status === EnabledStatus.Enabled ? '技能已启用' : '技能已停用')
      refreshList()
      refreshDetail()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      refreshList()
      refreshDetail()
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteSkill(id),
    onSuccess: () => {
      message.success('技能已删除')
      refreshList()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      refreshList()
    },
  })

  const resyncMutation = useMutation({
    mutationFn: (id: number) => resyncSkill(id),
    onSuccess: (result) => {
      message.success(
        result.changed
          ? `同步完成，当前版本 rev ${result.skill?.revision ?? '-'}`
          : '同步完成，内容无变化',
      )
      refreshList()
      refreshDetail()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      refreshList()
      refreshDetail()
    },
  })

  const handleSearch = (values: QueryFormValues) => {
    setQuery(
      (prev): SkillQueryState => ({
        page: 1,
        size: prev.size,
        keyword: values.keyword?.trim() ?? '',
        status: values.status,
        sourceType: values.sourceType,
      }),
    )
  }

  const handleToggle = (skill: Skill) => {
    if (skill.status === EnabledStatus.Enabled) {
      setConfirmState({ kind: 'disable', skill })
      return
    }
    statusMutation.mutate({ id: skill.id, status: EnabledStatus.Enabled })
  }

  const handleConfirmOk = async () => {
    if (!confirmState) return
    const { kind, skill } = confirmState
    if (kind === 'delete') {
      const deleted = await deleteMutation.mutateAsync(skill.id).then(
        () => true,
        () => false,
      )
      if (!deleted) return
      if (detailId === skill.id) setDetailId(null)
    } else if (kind === 'resync') {
      const synced = await resyncMutation.mutateAsync(skill.id).then(
        () => true,
        () => false,
      )
      if (!synced) return
    } else {
      const updated = await statusMutation
        .mutateAsync({ id: skill.id, status: EnabledStatus.Disabled })
        .then(
          () => true,
          () => false,
        )
      if (!updated) return
    }
    setConfirmState(null)
  }

  const confirmPending =
    deleteMutation.isPending || resyncMutation.isPending || statusMutation.isPending
  const confirm = confirmState ? confirmCopy(confirmState) : null

  return (
    <div className={pageClass}>
      <div className={pageHead}>
        <div>
          <Typography.Title level={4} style={{ margin: 0 }}>
            技能管理
          </Typography.Title>
          <Typography.Text type="secondary">
            导入、审核与启停平台技能；技能目录只向模型暴露名称与描述。
          </Typography.Text>
        </div>
        <Button type="primary" icon={<PlusOutlined />} onClick={() => setImportOpen(true)}>
          导入技能
        </Button>
      </div>

      {/* 查询区与用户管理同一形态：ProComponents 查询过滤器，右侧「重置」「查询」，提交才发请求 */}
      <Card size="small" style={{ marginBottom: 16 }} styles={{ body: { padding: 0 } }}>
        <QueryFilter<QueryFormValues>
          labelWidth="auto"
          span={{ xs: 24, sm: 12, md: 8, lg: 6, xl: 6, xxl: 6 }}
          defaultCollapsed={false}
          searchText="查询"
          resetText="重置"
          onFinish={handleSearch}
          onReset={() => setQuery(INITIAL_QUERY)}
        >
          <ProFormText
            name="keyword"
            label="关键字"
            fieldProps={{ allowClear: true, placeholder: '技能名称或描述' }}
          />
          <ProFormSelect
            name="status"
            label="状态"
            options={STATUS_OPTIONS}
            fieldProps={{ allowClear: true, placeholder: '全部' }}
          />
          <ProFormSelect
            name="sourceType"
            label="来源"
            options={SOURCE_TYPE_OPTIONS}
            fieldProps={{ allowClear: true, placeholder: '全部' }}
          />
        </QueryFilter>
      </Card>

      <Card size="small" styles={{ body: { padding: 0 } }}>
        {skillsQuery.error ? (
          <Alert
            type="error"
            showIcon
            style={{ margin: 16 }}
            title="技能列表加载失败"
            description={apiErrorMessage(skillsQuery.error)}
            action={
              <Button size="small" onClick={() => void skillsQuery.refetch()}>
                重试
              </Button>
            }
          />
        ) : null}

        <SkillTable
          skills={skillsQuery.data?.list ?? []}
          total={skillsQuery.data?.total ?? 0}
          page={query.page}
          size={query.size}
          loading={skillsQuery.isLoading || skillsQuery.isFetching}
          statusPendingId={
            statusMutation.isPending ? (statusMutation.variables?.id ?? null) : null
          }
          onPageChange={(nextPage, nextSize) =>
            setQuery((prev) => ({ ...prev, page: nextPage, size: nextSize || prev.size }))
          }
          onToggle={handleToggle}
          onDetail={(skill) => setDetailId(skill.id)}
          onEdit={(skill) => setEditTarget(skill)}
          onResync={(skill) => {
            if (!isRemoteSkill(skill.sourceType)) return
            setConfirmState({ kind: 'resync', skill })
          }}
          onDelete={(skill) => setConfirmState({ kind: 'delete', skill })}
        />
      </Card>

      {importOpen ? (
        <Suspense fallback={null}>
          <SkillImportModal
            onClose={() => setImportOpen(false)}
            onImported={refreshList}
            onOpenDetail={(skillId) => {
              setImportOpen(false)
              setDetailId(skillId)
            }}
          />
        </Suspense>
      ) : null}

      {detailId !== null ? (
        <Suspense fallback={null}>
          <SkillDetailDrawer
            skillId={detailId}
            actionPending={confirmPending}
            onClose={() => setDetailId(null)}
            onEdit={(detail) => setEditTarget(detail)}
            onToggle={(detail) => handleToggle(detail)}
            onResync={(detail) => setConfirmState({ kind: 'resync', skill: detail })}
            onDelete={(detail) => setConfirmState({ kind: 'delete', skill: detail })}
          />
        </Suspense>
      ) : null}

      {editTarget ? (
        <Suspense fallback={null}>
          <SkillEditModal
            key={`edit-${editTarget.id}`}
            skill={editTarget}
            onClose={() => setEditTarget(null)}
            onSaved={() => {
              setEditTarget(null)
              refreshList()
              refreshDetail()
            }}
          />
        </Suspense>
      ) : null}

      <Modal
        open={confirmState !== null}
        title={confirm?.title}
        okText={confirm?.okText}
        okButtonProps={{ danger: confirm?.danger ?? false }}
        cancelText="取消"
        confirmLoading={confirmPending}
        onCancel={() => setConfirmState(null)}
        onOk={() => void handleConfirmOk()}
      >
        {confirm?.body}
      </Modal>
    </div>
  )
}
