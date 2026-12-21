import { PlusOutlined } from '@ant-design/icons'
import { ProFormSelect, ProFormText, QueryFilter } from '@ant-design/pro-components'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Alert,
  App,
  Button,
  Card,
  Col,
  Empty,
  Flex,
  Pagination,
  Row,
  Space,
  Spin,
  Switch,
  Tag,
  Typography,
} from 'antd'
import { Suspense, lazy, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { fetchAgents, updateAgentStatus } from '@/api/agent'
import { AI_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/client'
import type { AgentPageQuery, AgentSummary } from '@/api/types/agent'
import { EnabledStatus } from '@/api/types/common'
import { AGENT_PAGE_SIZE } from '@/components/agent/constants'

// 新建抽屉体积较大（ProForm + 模型 / 技能 / 工具选择），首屏只加载列表；
// 悬停 / 聚焦按钮时先拉一次模块，点开时不用等分块加载
const loadAgentFormDrawer = () => import('@/components/agent/AgentFormDrawer')
const AgentFormDrawer = lazy(loadAgentFormDrawer)
const preloadAgentFormDrawer = () => void loadAgentFormDrawer()

const AGENT_CARD_CLASS =
  'h-full cursor-pointer transition-[border-color,box-shadow] duration-200 ease-out hover:border-primary hover:shadow-tertiary'

interface AgentQueryState {
  page: number
  size: number
  keyword: string
  status: EnabledStatus | undefined
}

/** 查询表单字段：状态留空即「全部」，与渠道管理页一致 */
interface AgentSearchValues {
  keyword?: string
  status?: EnabledStatus
}

/** 状态筛选项：与接口取值同源，不另写数字 */
const STATUS_OPTIONS = [
  { label: '启用', value: EnabledStatus.Enabled },
  { label: '停用', value: EnabledStatus.Disabled },
]

const INITIAL_QUERY: AgentQueryState = {
  page: 1,
  size: AGENT_PAGE_SIZE,
  keyword: '',
  status: undefined,
}

function toPageQuery(query: AgentQueryState): AgentPageQuery {
  const params: AgentPageQuery = { page: query.page, size: query.size }
  if (query.keyword) params.keyword = query.keyword
  if (query.status !== undefined) params.status = query.status
  return params
}

/** 解析 URL 上的状态取值，非法值按「全部」处理 */
function parseStatus(raw: string | null): EnabledStatus | undefined {
  if (raw === String(EnabledStatus.Enabled)) return EnabledStatus.Enabled
  if (raw === String(EnabledStatus.Disabled)) return EnabledStatus.Disabled
  return undefined
}

/** 解析 URL 上的正整数，非法值回落到默认值 */
function parsePositive(raw: string | null, fallback: number): number {
  const value = Number(raw)
  return Number.isInteger(value) && value > 0 ? value : fallback
}

/** 从 URL 还原筛选与分页，刷新、分享、回退都能落到同一屏 */
function readQuery(params: URLSearchParams): AgentQueryState {
  return {
    page: parsePositive(params.get('page'), 1),
    size: parsePositive(params.get('size'), AGENT_PAGE_SIZE),
    keyword: params.get('keyword') ?? '',
    status: parseStatus(params.get('status')),
  }
}

/** 只把非默认值写进 URL，地址栏保持干净 */
function toSearchParams(query: AgentQueryState): URLSearchParams {
  const params = new URLSearchParams()
  if (query.page !== 1) params.set('page', String(query.page))
  if (query.size !== AGENT_PAGE_SIZE) params.set('size', String(query.size))
  if (query.keyword) params.set('keyword', query.keyword)
  if (query.status !== undefined) params.set('status', String(query.status))
  return params
}

/** 智能体管理：列表卡片进入独立详情页，绑定状态只显示标记 */
export default function AgentConfigPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [searchParams, setSearchParams] = useSearchParams()
  const query = readQuery(searchParams)
  const [createOpen, setCreateOpen] = useState(false)
  const { message } = App.useApp()

  const applyQuery = (next: AgentQueryState) => {
    setSearchParams(toSearchParams(next), { replace: true })
  }

  const agentsQuery = useQuery({
    queryKey: cacheKey.agentList(query),
    queryFn: () => fetchAgents(toPageQuery(query)),
    placeholderData: keepPreviousData,
  })

  // 列表与详情分开失效：保存后详情直接用接口返回值写缓存，不必再整页重取
  const refreshList = () => void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.agentList })

  const statusMutation = useMutation({
    mutationFn: (vars: { agent: AgentSummary; status: EnabledStatus }) =>
      updateAgentStatus(vars.agent.id, vars.status),
    onSuccess: (_data, vars) => {
      message.success(vars.status === EnabledStatus.Enabled ? '智能体已启用' : '智能体已停用')
      refreshList()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      refreshList()
    },
  })

  const handleToggle = (agent: AgentSummary) => {
    if (agent.status === EnabledStatus.Enabled && agent.bound) {
      message.warning('该智能体已被渠道账号绑定，请先在渠道管理页取消绑定或改绑')
      return
    }
    statusMutation.mutate({
      agent,
      status: agent.status === EnabledStatus.Enabled ? EnabledStatus.Disabled : EnabledStatus.Enabled,
    })
  }

  const openDetail = (agent: AgentSummary) => navigate(`/admin/agents/${agent.id}`)
  const openEdit = (agent: AgentSummary) => navigate(`/admin/agents/${agent.id}?edit=1`)

  const agents = agentsQuery.data?.list ?? []
  const total = agentsQuery.data?.total ?? 0

  return (
    <div className="p-4 md:p-6">
      <div className="mb-4 flex flex-col items-start gap-4 md:flex-row md:justify-between">
        <div>
          <Typography.Title level={4} className="m-0">
            智能体管理
          </Typography.Title>
          <Typography.Text type="secondary">
            维护平台级智能体：绑定模型、挂载技能与工具；渠道账号在渠道管理页绑定。
          </Typography.Text>
        </div>
        <Button
          type="primary"
          icon={<PlusOutlined />}
          onClick={() => setCreateOpen(true)}
          onMouseEnter={preloadAgentFormDrawer}
          onFocus={preloadAgentFormDrawer}
        >
          新建智能体
        </Button>
      </div>

      {/*
        与渠道管理同一套查询表单（ProTable 搜索区用的就是 QueryFilter）。
        URL 是唯一事实来源：重置、前进后退都靠 key 重新挂载，把表单拉回 URL 上的值。
      */}
      <div className="mb-4 rounded-lg bg-container">
        <QueryFilter<AgentSearchValues>
          key={`${query.keyword}|${query.status ?? 'all'}`}
          labelWidth="auto"
          defaultCollapsed={false}
          initialValues={{ keyword: query.keyword || undefined, status: query.status }}
          onFinish={(values) =>
            applyQuery({
              ...query,
              page: 1,
              keyword: values.keyword?.trim() ?? '',
              status: values.status,
            })
          }
          onReset={() => applyQuery(INITIAL_QUERY)}
        >
          <ProFormText
            name="keyword"
            label="关键字"
            fieldProps={{ allowClear: true, placeholder: '智能体名称或描述' }}
          />
          <ProFormSelect
            name="status"
            label="状态"
            fieldProps={{ allowClear: true, placeholder: '全部', options: STATUS_OPTIONS }}
          />
        </QueryFilter>
      </div>

      {agentsQuery.error ? (
        <Alert
          type="error"
          showIcon
          className="mb-4"
          title="智能体列表加载失败"
          description={apiErrorMessage(agentsQuery.error)}
          action={
            <Button size="small" onClick={() => void agentsQuery.refetch()}>
              重试
            </Button>
          }
        />
      ) : null}

      {agentsQuery.isLoading ? (
        <Row gutter={[16, 16]}>
          {Array.from({ length: 8 }, (_, index) => (
            <Col key={index} xs={24} sm={12} lg={8} xl={6}>
              <Card loading />
            </Col>
          ))}
        </Row>
      ) : agents.length === 0 ? (
        agentsQuery.error ? null : (
          <Empty description="暂无智能体，先创建一个" className="mt-12">
            <Button
              type="primary"
              onClick={() => setCreateOpen(true)}
              onMouseEnter={preloadAgentFormDrawer}
              onFocus={preloadAgentFormDrawer}
            >
              新建智能体
            </Button>
          </Empty>
        )
      ) : (
        <Spin spinning={agentsQuery.isFetching}>
          <Row gutter={[16, 16]}>
            {agents.map((agent) => (
              <Col key={agent.id} xs={24} sm={12} lg={8} xl={6}>
                <Card className={AGENT_CARD_CLASS} onClick={() => openDetail(agent)}>
                  <div className="flex items-start gap-3">
                    <span className="flex-none text-3xl leading-none" aria-hidden>
                      {agent.icon || '✨'}
                    </span>
                    <Flex vertical className="min-w-0">
                      <Typography.Title level={5} className="m-0 text-base" ellipsis>
                        {agent.name}
                      </Typography.Title>
                      <Space size={6} wrap>
                        <Tag color={agent.status === EnabledStatus.Enabled ? 'green' : 'default'}>
                          {agent.status === EnabledStatus.Enabled ? '启用' : '停用'}
                        </Tag>
                        {agent.bound ? <Tag color="blue">已绑定渠道</Tag> : null}
                      </Space>
                    </Flex>
                  </div>
                  <Typography.Paragraph
                    type="secondary"
                    className="mt-2.5 mb-0 line-clamp-2 min-h-10"
                  >
                    {agent.description || '暂无简介'}
                  </Typography.Paragraph>
                  <div className="mt-3 flex flex-wrap gap-1.5">
                    <Tag>
                      {agent.modelName || '未绑定默认模型'}
                      {agent.modelChannelName ? ` · ${agent.modelChannelName}` : ''}
                    </Tag>
                    <Tag>模型 {agent.modelCount}</Tag>
                    <Tag>技能 {agent.skillCount}</Tag>
                    <Tag>工具 {agent.toolCount}</Tag>
                  </div>
                  <Flex
                    justify="space-between"
                    align="center"
                    className="mt-3"
                    onClick={(event) => event.stopPropagation()}
                  >
                    <Space size={4}>
                      <Switch
                        size="small"
                        checked={agent.status === EnabledStatus.Enabled}
                        loading={
                          statusMutation.isPending &&
                          statusMutation.variables?.agent.id === agent.id
                        }
                        onChange={() => handleToggle(agent)}
                        aria-label={`切换 ${agent.name} 状态`}
                      />
                      <Typography.Text type="secondary" className="text-xs">
                        {agent.status === EnabledStatus.Enabled ? '启用中' : '已停用'}
                      </Typography.Text>
                    </Space>
                    <Space size={4}>
                      <Button type="link" size="small" onClick={() => openEdit(agent)}>
                        编辑
                      </Button>
                      <Button type="link" size="small" onClick={() => openDetail(agent)}>
                        详情 →
                      </Button>
                    </Space>
                  </Flex>
                </Card>
              </Col>
            ))}
          </Row>
        </Spin>
      )}

      {total > 0 ? (
        <div className="mt-4 flex justify-end">
          <Pagination
            current={query.page}
            pageSize={query.size}
            total={total}
            showSizeChanger
            pageSizeOptions={[12, 24, 48]}
            showTotal={(count) => `共 ${count} 条`}
            onChange={(page, size) => applyQuery({ ...query, page, size })}
          />
        </div>
      ) : null}

      {createOpen ? (
        <Suspense fallback={null}>
          <AgentFormDrawer
            onClose={() => setCreateOpen(false)}
            onSaved={(created) => {
              setCreateOpen(false)
              // 创建接口已返回完整详情：先写进详情缓存，跳转后直接出内容，不用再等一次加载
              queryClient.setQueryData(cacheKey.agentDetail(created.id), created)
              refreshList()
              navigate(`/admin/agents/${created.id}`)
            }}
          />
        </Suspense>
      ) : null}
    </div>
  )
}
