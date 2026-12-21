import { PlusOutlined } from '@ant-design/icons'
import { ProFormSelect, ProFormText, QueryFilter } from '@ant-design/pro-components'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Modal, Typography } from 'antd'
import { lazy, Suspense, useState } from 'react'
import { useNavigate } from 'react-router'
import { apiErrorMessage } from '@/api/errors'
import { AI_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { deleteSkill, fetchSkills } from '@/api/skill'
import { EnabledStatus } from '@/api/types/common'
import type { Skill, SkillPageQuery, SkillSourceType } from '@/api/types/skill'
import { SOURCE_TYPE_OPTIONS, STATUS_OPTIONS } from '@/components/skill/constants'
import SkillTable from '@/components/skill/SkillTable'

const SkillImportModal = lazy(() => import('@/components/skill/SkillImportModal'))

interface SkillQueryState {
  page: number
  size: number
  keyword: string
  status: EnabledStatus | undefined
  sourceType: SkillSourceType | undefined
}

interface QueryFormValues {
  keyword?: string
  status?: EnabledStatus
  sourceType?: SkillSourceType
}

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

/** 技能目录：展示当前发布版本与 edit 草稿状态，行内操作仅进入详情或删除 */
export default function SkillListPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { message } = App.useApp()
  const [query, setQuery] = useState<SkillQueryState>(INITIAL_QUERY)
  const [importOpen, setImportOpen] = useState(false)
  const [deleteTarget, setDeleteTarget] = useState<Skill | null>(null)

  const skillsQuery = useQuery({
    queryKey: cacheKey.skills(query),
    queryFn: () => fetchSkills(toPageQuery(query)),
    placeholderData: keepPreviousData,
  })
  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteSkill(id),
    onSuccess: () => {
      message.success('技能已删除')
      setDeleteTarget(null)
      void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.skills })
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })

  const handleSearch = (values: QueryFormValues) => {
    setQuery((previous): SkillQueryState => ({
      page: 1,
      size: previous.size,
      keyword: values.keyword?.trim() ?? '',
      status: values.status,
      sourceType: values.sourceType,
    }))
  }
  const pageSkills = skillsQuery.data?.list ?? []
  const pageEditCount = pageSkills.filter((skill) => skill.editVersionId > 0).length
  const pageEnabledCount = pageSkills.filter((skill) => skill.status === EnabledStatus.Enabled).length

  return (
    <div className="p-4 md:p-6">
      <div className="mb-4 flex flex-col items-start gap-4 md:flex-row md:justify-between">
        <div>
          <Typography.Title level={4} className="m-0">
            技能管理
          </Typography.Title>
          <Typography.Text type="secondary">
            管理技能包、审核已发布版本并控制技能启停。
          </Typography.Text>
        </div>
        <Button type="primary" icon={<PlusOutlined />} onClick={() => setImportOpen(true)}>
          导入技能
        </Button>
      </div>

      <div className="mb-4 grid grid-cols-1 gap-3 md:grid-cols-3">
        <Card size="small">
          <div className="text-xs text-fg-tertiary">技能总数（当前筛选）</div>
          <div className="my-0.5 text-2xl leading-tight font-semibold">
            {skillsQuery.data?.total ?? '—'}
          </div>
          <Typography.Text type="secondary">未删除技能</Typography.Text>
        </Card>
        <Card size="small">
          <div className="text-xs text-fg-tertiary">编辑中技能（当前页）</div>
          <div className="my-0.5 text-2xl leading-tight font-semibold">{pageEditCount}</div>
          <Typography.Text type="secondary">存在未发布的 edit 编辑版本</Typography.Text>
        </Card>
        <Card size="small">
          <div className="text-xs text-fg-tertiary">已启用技能（当前页）</div>
          <div className="my-0.5 text-2xl leading-tight font-semibold">
            {pageEnabledCount}
          </div>
          <Typography.Text type="secondary">停用后运行时不再提供该技能</Typography.Text>
        </Card>
      </div>

      <Card size="small" className="mb-4" styles={{ body: { padding: 0 } }}>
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
            className="m-4"
            title="技能列表加载失败"
            description={apiErrorMessage(skillsQuery.error)}
            action={<Button size="small" onClick={() => void skillsQuery.refetch()}>重试</Button>}
          />
        ) : null}
        <SkillTable
          skills={pageSkills}
          total={skillsQuery.data?.total ?? 0}
          page={query.page}
          size={query.size}
          loading={skillsQuery.isLoading || skillsQuery.isFetching}
          onPageChange={(nextPage, nextSize) =>
            setQuery((previous) => ({
              ...previous,
              page: nextPage,
              size: nextSize || previous.size,
            }))
          }
          onDetail={(skill) => navigate(`/admin/skills/${skill.id}`)}
          onDelete={setDeleteTarget}
        />
      </Card>

      {importOpen ? (
        <Suspense fallback={null}>
          <SkillImportModal
            onClose={() => setImportOpen(false)}
            onImported={() => void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.skills })}
            onOpenDetail={(skillId, versionId) => {
              setImportOpen(false)
              navigate(
                versionId
                  ? `/admin/skills/${skillId}/versions/${versionId}`
                  : `/admin/skills/${skillId}/versions`,
              )
            }}
          />
        </Suspense>
      ) : null}

      <Modal
        open={deleteTarget !== null}
        title="删除技能？"
        okText="删除"
        okButtonProps={{ danger: true }}
        cancelText="取消"
        confirmLoading={deleteMutation.isPending}
        onCancel={() => setDeleteTarget(null)}
        onOk={() => {
          if (deleteTarget) deleteMutation.mutate(deleteTarget.id)
        }}
      >
        {deleteTarget
          ? `删除「${deleteTarget.name}」会清理其所有版本和资源。若技能仍被智能体挂载，服务端会拒绝删除。`
          : null}
      </Modal>
    </div>
  )
}
