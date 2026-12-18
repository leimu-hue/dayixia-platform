import { PlusOutlined } from '@ant-design/icons'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Empty, Flex, Input, Modal, Select, Spin, Typography } from 'antd'
import { useEffect, useRef, useState, lazy, Suspense } from 'react'
import {
  deleteModel,
  fetchChannels,
  fetchModels,
  setDefaultModel,
  testModel,
  updateChannelStatus,
  updateModelStatus,
} from '@/api/ai'
import { AI_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/client'
import type {
  AiChannel,
  AiModel,
  ModelPageQuery,
  ModelTestResult,
} from '@/api/types/ai'
import { EnabledStatus } from '@/api/types/common'
import ChannelList from '@/components/ai/ChannelList'
import ChannelSummary from '@/components/ai/ChannelSummary'
import ConnectivityTestModal from '@/components/ai/ConnectivityTestModal'
import ModelTable, { type ModelRowAction } from '@/components/ai/ModelTable'
import styles from '@/pages/admin/model-config/ModelConfigPage.module.css'

// 表单弹窗按需加载：ProForm / ModalForm 体积较大，首屏只需要列表与概览
const ChannelFormModal = lazy(() => import('@/components/ai/ChannelFormModal'))
const ModelFormModal = lazy(() => import('@/components/ai/ModelFormModal'))

/** 状态筛选的取值：`all` 表示不按状态过滤 */
type StatusFilterValue = EnabledStatus | 'all'

interface ModelQueryState {
  page: number
  size: number
  keyword: string
  status: EnabledStatus | undefined
}

/** 通道表单目标：新增，或编辑某条已有通道 */
type ChannelFormState = { mode: 'create' } | { mode: 'edit'; channel: AiChannel }

/** 模型表单目标：在通道下新增，或编辑某个已有模型 */
type ModelFormState = { mode: 'create' } | { mode: 'edit'; model: AiModel }

/** 连通性测试的上下文：结果展示需要通道基址与模型标识 */
interface TestTarget {
  model: AiModel
  channel: AiChannel
}

const DEFAULT_PAGE_SIZE = 10
const INITIAL_QUERY: ModelQueryState = {
  page: 1,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  status: undefined,
}
const STATUS_OPTIONS: { label: string; value: StatusFilterValue }[] = [
  { label: '全部状态', value: 'all' },
  { label: '已启用', value: EnabledStatus.Enabled },
  { label: '已停用', value: EnabledStatus.Disabled },
]

function toPageQuery(channelId: number, query: ModelQueryState): ModelPageQuery {
  const params: ModelPageQuery = { page: query.page, size: query.size, channelId }
  if (query.keyword) params.keyword = query.keyword
  if (query.status !== undefined) params.status = query.status
  return params
}

/** 模型配置管理：左侧接入通道，右侧通道下的模型清单与连通性测试 */
export default function ModelConfigPage() {
  const { page, pageHead, workspace, channelCard, toolbar, spacer } = styles
  const queryClient = useQueryClient()
  const { message } = App.useApp()
  const [selectedChannelId, setSelectedChannelId] = useState<number | null>(null)
  const [query, setQuery] = useState<ModelQueryState>(INITIAL_QUERY)
  // 输入框与查询关键字分开：输入时只更新输入框，防抖后再发请求
  const [keywordInput, setKeywordInput] = useState('')
  const [channelFormState, setChannelFormState] = useState<ChannelFormState | null>(null)
  const [modelFormState, setModelFormState] = useState<ModelFormState | null>(null)
  const [testTarget, setTestTarget] = useState<TestTarget | null>(null)
  const [deleteTarget, setDeleteTarget] = useState<AiModel | null>(null)
  // 工作区顶部（左右两栏同一起点）：切换通道后用来把视图滚回模型区开头
  const workspaceRef = useRef<HTMLDivElement>(null)

  const channelsQuery = useQuery({ queryKey: cacheKey.channels, queryFn: fetchChannels })
  const channels = channelsQuery.data ?? []
  // 未显式选择时默认落到第一个通道；通道列表按品牌与排序值返回
  const selectedChannel =
    channels.find((channel) => channel.id === selectedChannelId) ?? channels[0] ?? null
  const channelId = selectedChannel?.id ?? 0

  const modelsQuery = useQuery({
    queryKey: cacheKey.models(channelId, query),
    queryFn: () => fetchModels(toPageQuery(channelId, query)),
    enabled: channelId > 0,
    placeholderData: keepPreviousData,
  })

  const refreshChannels = () =>
    void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.channels })
  const refreshModels = () =>
    void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.models })

  const channelStatusMutation = useMutation({
    mutationFn: (vars: { id: number; status: EnabledStatus }) =>
      updateChannelStatus(vars.id, vars.status),
    onSuccess: (_data, vars) => {
      message.success(
        vars.status === EnabledStatus.Enabled ? '通道已启用' : '通道已停用，其下模型不可用',
      )
      refreshChannels()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      refreshChannels()
    },
  })

  const modelStatusMutation = useMutation({
    mutationFn: (vars: { id: number; status: EnabledStatus }) =>
      updateModelStatus(vars.id, vars.status),
    onSuccess: (_data, vars) => {
      message.success(vars.status === EnabledStatus.Enabled ? '模型已启用' : '模型已停用')
      refreshModels()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      refreshModels()
    },
  })

  const defaultMutation = useMutation({
    mutationFn: (id: number) => setDefaultModel(id),
    onSuccess: () => {
      message.success('已设为默认模型，旧默认已自动取消')
      refreshModels()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      refreshModels()
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteModel(id),
    onSuccess: () => {
      message.success('模型已删除')
      refreshModels()
      refreshChannels()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      refreshModels()
    },
  })

  const testMutation = useMutation<ModelTestResult, Error, number>({
    mutationFn: (id) => testModel(id),
  })

  // 关键字防抖：连续输入只发一次请求
  useEffect(() => {
    const timer = setTimeout(() => {
      const keyword = keywordInput.trim()
      setQuery((prev) => (prev.keyword === keyword ? prev : { ...prev, keyword, page: 1 }))
    }, 300)
    return () => clearTimeout(timer)
  }, [keywordInput])

  // 切换通道后把视图带回模型区开头：否则会停在新通道表格的中段。
  // 只在工作区顶部已滚出视口时执行，避免首次加载自动选中通道时把页头一起顶走。
  useEffect(() => {
    if (channelId === 0) return
    const workspaceEl = workspaceRef.current
    if (workspaceEl && workspaceEl.getBoundingClientRect().top < 0) {
      workspaceEl.scrollIntoView({ block: 'start' })
    }
  }, [channelId])

  const selectChannel = (id: number) => {
    setSelectedChannelId(id)
    setQuery((prev) => ({ ...prev, page: 1 }))
  }

  const openTest = (model: AiModel) => {
    if (!selectedChannel) return
    setTestTarget({ model, channel: selectedChannel })
    testMutation.reset()
    testMutation.mutate(model.id)
  }

  const handleDeleteConfirm = async () => {
    if (!deleteTarget) return
    // 失败文案由 mutation 的 onError 统一展示；成功才关闭确认弹窗
    const deleted = await deleteMutation.mutateAsync(deleteTarget.id).then(
      () => true,
      () => false,
    )
    if (deleted) setDeleteTarget(null)
  }

  const handleRowAction = (action: ModelRowAction, model: AiModel) => {
    if (action === 'default') {
      defaultMutation.mutate(model.id)
      return
    }
    if (action === 'toggle') {
      modelStatusMutation.mutate({
        id: model.id,
        status:
          model.status === EnabledStatus.Enabled ? EnabledStatus.Disabled : EnabledStatus.Enabled,
      })
      return
    }
    setDeleteTarget(model)
  }

  const renderChannelPanel = () => {
    if (channelsQuery.isLoading) {
      return (
        <Flex justify="center" style={{ padding: 24 }}>
          <Spin />
        </Flex>
      )
    }
    if (channelsQuery.error) {
      return (
        <Alert
          type="error"
          showIcon
          style={{ margin: 8 }}
          title="通道列表加载失败"
          description={apiErrorMessage(channelsQuery.error)}
          action={
            <Button size="small" onClick={() => void channelsQuery.refetch()}>
              重试
            </Button>
          }
        />
      )
    }
    return (
      <ChannelList channels={channels} selectedId={selectedChannel?.id} onSelect={selectChannel} />
    )
  }

  const renderModelPanel = () => {
    if (!selectedChannel) {
      return (
        <Empty
          image={Empty.PRESENTED_IMAGE_SIMPLE}
          description="请选择或先新增一个接入通道"
          style={{ padding: 64 }}
        />
      )
    }
    return (
      <>
        <ChannelSummary
          channel={selectedChannel}
          pending={
            channelStatusMutation.isPending &&
            channelStatusMutation.variables?.id === selectedChannel.id
          }
          onEdit={() => setChannelFormState({ mode: 'edit', channel: selectedChannel })}
          onToggle={(status) => channelStatusMutation.mutate({ id: selectedChannel.id, status })}
        />

        <Flex className={toolbar} align="center" gap={8} wrap>
          <Input
            allowClear
            aria-label="搜索模型"
            placeholder="搜索模型标识或展示名"
            value={keywordInput}
            onChange={(event) => setKeywordInput(event.target.value)}
            style={{ width: 210 }}
          />
          <Select<StatusFilterValue>
            aria-label="按状态筛选"
            value={query.status ?? 'all'}
            options={STATUS_OPTIONS}
            style={{ width: 120 }}
            onChange={(value) =>
              setQuery((prev) => ({
                ...prev,
                status: value === 'all' ? undefined : value,
                page: 1,
              }))
            }
          />
          <div className={spacer} />
          <Button
            type="primary"
            size="small"
            icon={<PlusOutlined />}
            onClick={() => setModelFormState({ mode: 'create' })}
          >
            新增模型
          </Button>
        </Flex>

        {modelsQuery.error ? (
          <Alert
            type="error"
            showIcon
            style={{ margin: 16 }}
            title="模型列表加载失败"
            description={apiErrorMessage(modelsQuery.error)}
            action={
              <Button size="small" onClick={() => void modelsQuery.refetch()}>
                重试
              </Button>
            }
          />
        ) : null}

        <ModelTable
          models={modelsQuery.data?.list ?? []}
          total={modelsQuery.data?.total ?? 0}
          page={query.page}
          size={query.size}
          loading={modelsQuery.isLoading || modelsQuery.isFetching}
          channelStatus={selectedChannel.status}
          onPageChange={(nextPage, nextSize) =>
            setQuery((prev) => ({ ...prev, page: nextPage, size: nextSize || prev.size }))
          }
          onEdit={(model) => setModelFormState({ mode: 'edit', model })}
          onTest={openTest}
          onAction={handleRowAction}
        />
      </>
    )
  }

  return (
    <div className={page}>
      <div className={pageHead}>
        <Typography.Title level={4} style={{ margin: 0 }}>
          模型管理
        </Typography.Title>
        <Typography.Text type="secondary">
          维护接入通道与模型清单；密钥加密存储，列表只展示脱敏值。
        </Typography.Text>
      </div>

      <div className={workspace} ref={workspaceRef}>
        <Card
          className={channelCard ?? ''}
          size="small"
          title="接入通道"
          extra={
            <Button
              size="small"
              icon={<PlusOutlined />}
              onClick={() => setChannelFormState({ mode: 'create' })}
            >
              新增通道
            </Button>
          }
          styles={{ body: { padding: 8 } }}
        >
          {renderChannelPanel()}
        </Card>

        <Card size="small" styles={{ body: { padding: 0 } }}>
          {renderModelPanel()}
        </Card>
      </div>

      {channelFormState ? (
        <Suspense fallback={null}>
          <ChannelFormModal
            key={channelFormState.mode === 'edit' ? `edit-${channelFormState.channel.id}` : 'create'}
            channel={channelFormState.mode === 'edit' ? channelFormState.channel : undefined}
            onClose={() => setChannelFormState(null)}
            onSaved={(saved) => {
              setChannelFormState(null)
              setSelectedChannelId(saved.id)
              refreshChannels()
            }}
          />
        </Suspense>
      ) : null}

      {modelFormState && selectedChannel ? (
        <Suspense fallback={null}>
          <ModelFormModal
            key={modelFormState.mode === 'edit' ? `edit-${modelFormState.model.id}` : 'create'}
            channel={selectedChannel}
            model={modelFormState.mode === 'edit' ? modelFormState.model : undefined}
            onClose={() => setModelFormState(null)}
            onSaved={() => {
              setModelFormState(null)
              refreshModels()
              refreshChannels()
            }}
          />
        </Suspense>
      ) : null}

      {testTarget ? (
        <ConnectivityTestModal
          model={testTarget.model}
          channel={testTarget.channel}
          pending={testMutation.isPending}
          result={testMutation.data ?? null}
          error={testMutation.error}
          onRetest={() => testMutation.mutate(testTarget.model.id)}
          onClose={() => setTestTarget(null)}
        />
      ) : null}

      <Modal
        open={deleteTarget !== null}
        title="确认删除模型？"
        okText="删除"
        okButtonProps={{ danger: true }}
        cancelText="取消"
        confirmLoading={deleteMutation.isPending}
        onCancel={() => setDeleteTarget(null)}
        onOk={handleDeleteConfirm}
      >
        {deleteTarget
          ? `删除「${deleteTarget.displayName}」后，模型标识不再释放，同通道下不能重建同名标识。`
          : null}
      </Modal>
    </div>
  )
}
