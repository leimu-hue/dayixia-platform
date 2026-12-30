import { ArrowLeftOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  App,
  Button,
  Card,
  Descriptions,
  Empty,
  Flex,
  Modal,
  Skeleton,
  Space,
  Tag,
  Typography,
} from 'antd'
import { Suspense, lazy, useState } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router'
import { deleteAgent, fetchAgent, updateAgentStatus } from '@/api/agent'
import { AI_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/errors'
import {
  CompactionMode,
  CompactionTriggerType,
  type AgentDetail,
} from '@/api/types/agent'
import { EnabledStatus } from '@/api/types/common'
import ErrorAlert from '@/components/common/feedback/ErrorAlert'

// 编辑抽屉拆成独立分块：悬停 / 聚焦「编辑」时先预热，点开时不用等分块下载
const loadAgentEditDrawer = () => import('@/components/agent/AgentEditDrawer')
const AgentEditDrawer = lazy(loadAgentEditDrawer)
const preloadAgentEditDrawer = () => void loadAgentEditDrawer()

const PAGE_CLASS = 'p-4 md:p-6'
const CARD_CLASS = 'mt-4'

/** 智能体详情：独立页面，编辑、启停、删除在本页完成；渠道绑定只显示标记 */
export default function AgentDetailPage() {
  const navigate = useNavigate()
  const params = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const queryClient = useQueryClient()
  const { message } = App.useApp()
  const [deleteOpen, setDeleteOpen] = useState(false)

  const agentId = Number(params['id'])
  const validId = Number.isInteger(agentId) && agentId > 0
  const editOpen = searchParams.get('edit') === '1'

  const detailQuery = useQuery({
    queryKey: cacheKey.agentDetail(agentId),
    queryFn: () => fetchAgent(agentId),
    enabled: validId,
  })
  const agent = detailQuery.data

  const refreshList = () => void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.agentList })
  const refreshDetail = () =>
    void queryClient.invalidateQueries({ queryKey: cacheKey.agentDetail(agentId) })

  const statusMutation = useMutation({
    mutationFn: (status: EnabledStatus) => updateAgentStatus(agentId, status),
    onSuccess: (_data, status) => {
      message.success(status === EnabledStatus.Enabled ? '智能体已启用' : '智能体已停用')
      refreshList()
      refreshDetail()
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })

  const deleteMutation = useMutation({
    mutationFn: () => deleteAgent(agentId),
    onSuccess: () => {
      message.success('智能体已删除')
      // 记录已经不存在：直接摘掉详情缓存，避免离开页面前再取一次拿到 404
      queryClient.removeQueries({ queryKey: cacheKey.agentDetail(agentId) })
      refreshList()
      navigate('/admin/agents')
    },
    onError: (error) => message.error(apiErrorMessage(error)),
  })

  /** 保存分段接口都返回完整详情：直接写缓存，列表单独失效 */
  const handleSaved = (updated: AgentDetail) => {
    queryClient.setQueryData(cacheKey.agentDetail(agentId), updated)
    refreshList()
  }

  const closeEdit = () => {
    const next = new URLSearchParams(searchParams)
    next.delete('edit')
    setSearchParams(next, { replace: true })
  }

  if (!validId) {
    return (
      <div className={PAGE_CLASS}>
        <Empty description="智能体不存在">
          <Button type="primary" onClick={() => navigate('/admin/agents')}>
            返回列表
          </Button>
        </Empty>
      </div>
    )
  }

  return (
    <div className={PAGE_CLASS}>
      <div className="mb-4 flex flex-col items-start gap-4 md:flex-row md:justify-between">
        <div className="flex items-start gap-3">
          <Button
            type="text"
            icon={<ArrowLeftOutlined />}
            onClick={() => navigate('/admin/agents')}
            aria-label="返回智能体列表"
          />
          <span className="flex-none text-4xl leading-none" aria-hidden>
            {agent?.icon || '✨'}
          </span>
          <div>
            <Typography.Title level={3} className="m-0 text-2xl">
              {agent?.name ?? '智能体详情'}
            </Typography.Title>
            <Typography.Paragraph type="secondary" className="mt-1.5 mb-0">
              {agent?.description || '暂无简介'}
            </Typography.Paragraph>
            {agent ? (
              <Space size={6} wrap>
                <Tag color={agent.status === EnabledStatus.Enabled ? 'green' : 'default'}>
                  {agent.status === EnabledStatus.Enabled ? '启用' : '停用'}
                </Tag>
                <Tag color={agent.bound ? 'blue' : 'default'}>
                  {agent.bound ? '已绑定渠道' : '未绑定渠道'}
                </Tag>
                {agent.bound ? (
                  <Button type="link" size="small" onClick={() => navigate('/admin/channels')}>
                    去渠道管理
                  </Button>
                ) : null}
              </Space>
            ) : null}
          </div>
        </div>
        <Space wrap>
          <Button
            disabled={!agent}
            onClick={() => setSearchParams({ edit: '1' }, { replace: true })}
            onMouseEnter={preloadAgentEditDrawer}
            onFocus={preloadAgentEditDrawer}
          >
            编辑
          </Button>
          <Button
            disabled={!agent}
            loading={statusMutation.isPending}
            onClick={() =>
              statusMutation.mutate(
                agent?.status === EnabledStatus.Enabled
                  ? EnabledStatus.Disabled
                  : EnabledStatus.Enabled,
              )
            }
          >
            {agent?.status === EnabledStatus.Enabled ? '停用' : '启用'}
          </Button>
          <Button danger disabled={!agent} onClick={() => setDeleteOpen(true)}>
            删除
          </Button>
        </Space>
      </div>

      {detailQuery.error ? (
        <ErrorAlert
          title="智能体详情加载失败"
          error={detailQuery.error}
          onRetry={() => void detailQuery.refetch()}
        />
      ) : null}

      {detailQuery.isLoading ? (
        <Skeleton active paragraph={{ rows: 10 }} />
      ) : !agent ? null : (
        <>
          <Card size="small" title="模型" className={CARD_CLASS}>
            <Flex vertical gap={8}>
              <div className="flex flex-wrap gap-1.5">
                {agent.models.length === 0 ? (
                  <Typography.Text type="secondary">未绑定模型</Typography.Text>
                ) : (
                  agent.models.map((model) => (
                    <Tag
                      key={model.modelId}
                      color={
                        model.status === EnabledStatus.Enabled
                          ? model.isDefault
                            ? 'blue'
                            : 'default'
                          : 'red'
                      }
                    >
                      {model.modelName}
                      {model.isDefault ? '（默认）' : ''}
                      {model.status === EnabledStatus.Enabled ? '' : ' · 已停用'}
                      {model.channelName ? (
                        <span className="opacity-70"> · {model.channelName}</span>
                      ) : null}
                    </Tag>
                  ))
                )}
              </div>
              <Typography.Text type="secondary" className="text-xs">
                运行时只使用默认模型；其他模型仅作为配置候选。
              </Typography.Text>
            </Flex>
          </Card>

          <Card size="small" title="上下文压缩" className={CARD_CLASS}>
            {agent.compactionConfig.triggerType ? (
              <Descriptions column={2} size="small">
                <Descriptions.Item label="触发方式">
                  {agent.compactionConfig.triggerType === CompactionTriggerType.ContextPercent
                    ? `按上下文百分比（${agent.compactionConfig.triggerValue}%）`
                    : `按预估 token 数量（${agent.compactionConfig.triggerValue}）`}
                </Descriptions.Item>
                <Descriptions.Item label="压缩方式">
                  {agent.compactionConfig.compactionMode === CompactionMode.ModelSummary
                    ? '模型摘要'
                    : '窗口压缩'}
                </Descriptions.Item>
                <Descriptions.Item label="保留窗口条数">
                  {agent.compactionConfig.windowSize}
                </Descriptions.Item>
                {agent.compactionConfig.compactionMode === CompactionMode.ModelSummary ? (
                  <Descriptions.Item label="压缩提示词" span={2}>
                    <pre className="m-0 rounded-lg bg-fill-quaternary p-3 text-sm wrap-anywhere whitespace-pre-wrap">
                      {agent.compactionConfig.compactionPrompt || '未配置'}
                    </pre>
                  </Descriptions.Item>
                ) : null}
              </Descriptions>
            ) : (
              <Typography.Text type="secondary">未启用</Typography.Text>
            )}
          </Card>

          <Card size="small" title="系统提示词" className={CARD_CLASS}>
            <pre className="m-0 rounded-lg bg-fill-quaternary p-3 text-sm wrap-anywhere whitespace-pre-wrap">
              {agent.systemPrompt}
            </pre>
          </Card>

          <Card size="small" title="欢迎语" className={CARD_CLASS}>
            <Typography.Paragraph className="m-0">
              {agent.welcomeMessage || '未配置'}
            </Typography.Paragraph>
          </Card>

          <Card size="small" title="推荐问题" className={CARD_CLASS}>
            {agent.suggestedQuestions.length === 0 ? (
              <Typography.Text type="secondary">未配置</Typography.Text>
            ) : (
              <div className="flex flex-wrap gap-1.5">
                {agent.suggestedQuestions.map((question, index) => (
                  <Tag key={`${index}-${question}`}>{question || '（空）'}</Tag>
                ))}
              </div>
            )}
          </Card>

          <Card size="small" title="已挂载技能" className={CARD_CLASS}>
            {agent.skills.length === 0 ? (
              <Typography.Text type="secondary">未挂载技能</Typography.Text>
            ) : (
              <div className="flex flex-wrap gap-1.5">
                {agent.skills.map((skill) => (
                  <Tag key={skill.id} color="geekblue">
                    {skill.name}
                  </Tag>
                ))}
              </div>
            )}
          </Card>

          <Card size="small" title="已挂载工具" className={CARD_CLASS}>
            {agent.toolKeys.length === 0 ? (
              <Typography.Text type="secondary">未挂载工具</Typography.Text>
            ) : (
              <div className="flex flex-wrap gap-1.5">
                {agent.toolKeys.map((toolKey) => (
                  <Tag key={toolKey} color="purple">
                    {toolKey}
                  </Tag>
                ))}
              </div>
            )}
          </Card>

          <Card size="small" title="配置概览" className={CARD_CLASS}>
            <Descriptions column={2} size="small">
              <Descriptions.Item label="模型数量">{agent.modelCount}</Descriptions.Item>
              <Descriptions.Item label="技能数量">{agent.skills.length}</Descriptions.Item>
              <Descriptions.Item label="工具数量">{agent.toolKeys.length}</Descriptions.Item>
              <Descriptions.Item label="渠道绑定">
                {agent.bound ? '已绑定（明细见渠道管理）' : '未绑定'}
              </Descriptions.Item>
              <Descriptions.Item label="创建时间">{agent.createTime}</Descriptions.Item>
              <Descriptions.Item label="更新时间">{agent.updateTime}</Descriptions.Item>
            </Descriptions>
          </Card>
        </>
      )}

      {editOpen && agent ? (
        <Suspense fallback={null}>
          <AgentEditDrawer agent={agent} onClose={closeEdit} onSaved={handleSaved} />
        </Suspense>
      ) : null}

      <Modal
        open={deleteOpen}
        title="删除智能体？"
        okText="删除"
        okButtonProps={{ danger: true }}
        cancelText="取消"
        confirmLoading={deleteMutation.isPending}
        onCancel={() => setDeleteOpen(false)}
        onOk={() => deleteMutation.mutate()}
      >
        {agent
          ? `删除「${agent.name}」为逻辑删除；删除后名称可重新使用。被渠道账号绑定的智能体需要先取消绑定。`
          : null}
      </Modal>
    </div>
  )
}
