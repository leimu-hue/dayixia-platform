import { PlusOutlined } from '@ant-design/icons'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Modal, Typography } from 'antd'
import { Suspense, lazy, useState } from 'react'
import { useSearchParams } from 'react-router'
import {
  deleteChannelAccount,
  fetchChannelAccounts,
  fetchChannelTypes,
  updateChannelAccountStatus,
} from '@/api/channel'
import { AI_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/client'
import type { ChannelAccount, ChannelAccountPageQuery } from '@/api/types/channel'
import { EnabledStatus } from '@/api/types/common'
import ChannelAccountTable, {
  type ChannelAccountSearchParams,
} from '@/components/channel/ChannelAccountTable'
import styles from '@/pages/admin/channel-config/ChannelConfigPage.module.css'

// 抽屉与绑定弹窗按需加载：ProForm 与下拉体积较大，首屏只需要列表
const ChannelAccountFormDrawer = lazy(
  () => import('@/components/channel/ChannelAccountFormDrawer'),
)
const AgentBindingModal = lazy(() => import('@/components/channel/AgentBindingModal'))

interface ChannelQueryState {
  page: number
  size: number
  keyword: string
  channelType: string | undefined
  status: EnabledStatus | undefined
}

/** 新建 / 编辑抽屉：编辑时带上当前账号承载初始值 */
type FormState = { mode: 'create' } | { mode: 'edit'; account: ChannelAccount }

const DEFAULT_PAGE_SIZE = 10
const INITIAL_QUERY: ChannelQueryState = {
  page: 1,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  channelType: undefined,
  status: undefined,
}

function toPageQuery(query: ChannelQueryState): ChannelAccountPageQuery {
  const params: ChannelAccountPageQuery = { page: query.page, size: query.size }
  if (query.keyword) params.keyword = query.keyword
  if (query.channelType) params.channelType = query.channelType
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
function readQuery(params: URLSearchParams): ChannelQueryState {
  return {
    page: parsePositive(params.get('page'), 1),
    size: parsePositive(params.get('size'), DEFAULT_PAGE_SIZE),
    keyword: params.get('keyword') ?? '',
    channelType: params.get('channelType') || undefined,
    status: parseStatus(params.get('status')),
  }
}

/** 只把非默认值写进 URL，地址栏保持干净 */
function toSearchParams(query: ChannelQueryState): URLSearchParams {
  const params = new URLSearchParams()
  if (query.page !== 1) params.set('page', String(query.page))
  if (query.size !== DEFAULT_PAGE_SIZE) params.set('size', String(query.size))
  if (query.keyword) params.set('keyword', query.keyword)
  if (query.channelType) params.set('channelType', query.channelType)
  if (query.status !== undefined) params.set('status', String(query.status))
  return params
}

/** 渠道管理：平台与 QQ 机器人账号的维护入口，以及渠道账号侧的智能体绑定 */
export default function ChannelConfigPage() {
  const { page: pageClass, pageHead } = styles
  const queryClient = useQueryClient()
  const [searchParams, setSearchParams] = useSearchParams()
  // URL 是筛选与分页的唯一事实来源：刷新、分享、回退都落到同一屏，不必再用 state 镜像一份
  const query = readQuery(searchParams)
  const [formState, setFormState] = useState<FormState | null>(null)
  const [bindTarget, setBindTarget] = useState<ChannelAccount | null>(null)
  const [deleteTarget, setDeleteTarget] = useState<ChannelAccount | null>(null)
  const { message } = App.useApp()

  /** 写回 URL：调用方只关心新的查询条件，序列化交给 toSearchParams */
  const applyQuery = (next: ChannelQueryState) => {
    setSearchParams(toSearchParams(next), { replace: true })
  }

  const typesQuery = useQuery({
    queryKey: cacheKey.channelTypes,
    queryFn: fetchChannelTypes,
  })
  const descriptors = typesQuery.data ?? []
  const manageableTypes = descriptors.filter((descriptor) => descriptor.manageable)

  const accountsQuery = useQuery({
    queryKey: cacheKey.channelAccounts(query),
    queryFn: () => fetchChannelAccounts(toPageQuery(query)),
    placeholderData: keepPreviousData,
  })

  const refreshList = () =>
    void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.channelAccounts })

  const statusMutation = useMutation({
    mutationFn: (vars: { account: ChannelAccount; status: EnabledStatus }) =>
      updateChannelAccountStatus(vars.account.id, vars.status),
    onSuccess: (_data, vars) => {
      if (vars.status === EnabledStatus.Disabled) {
        message.success(
          vars.account.bound
            ? '渠道账号已停用；绑定保留，运行时会提示「渠道账号未启用」'
            : '渠道账号已停用',
        )
      } else {
        message.success('渠道账号已启用')
      }
      refreshList()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      refreshList()
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteChannelAccount(id),
    onSuccess: () => {
      message.success('渠道账号已删除')
      refreshList()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      refreshList()
    },
  })

  const typeLabel = (type: string) =>
    descriptors.find((descriptor) => descriptor.type === type)?.displayName ?? type

  const handleSearch = (params: ChannelAccountSearchParams) => {
    applyQuery({
      ...query,
      page: 1,
      keyword: params.keyword,
      channelType: params.channelType,
      status: params.status,
    })
  }

  const openCreate = () => {
    if (manageableTypes.length === 0) {
      message.warning('渠道类型尚未加载，暂时不能新建账号')
      return
    }
    setFormState({ mode: 'create' })
  }

  const openEdit = (account: ChannelAccount) => {
    if (!descriptors.some((descriptor) => descriptor.type === account.channelType)) {
      message.error('渠道类型信息尚未加载，暂时不能编辑')
      return
    }
    setFormState({ mode: 'edit', account })
  }

  const handleToggle = (account: ChannelAccount) => {
    statusMutation.mutate({
      account,
      status:
        account.status === EnabledStatus.Enabled
          ? EnabledStatus.Disabled
          : EnabledStatus.Enabled,
    })
  }

  const requestDelete = (account: ChannelAccount) => {
    if (account.bound) {
      message.warning('该账号已被智能体绑定，请先在当前页解绑或改绑')
      return
    }
    setDeleteTarget(account)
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

  return (
    <div className={pageClass}>
      <div className={pageHead}>
        <div>
          <Typography.Title level={4} style={{ margin: 0 }}>
            渠道管理
          </Typography.Title>
          <Typography.Text type="secondary">
            维护平台与 QQ 机器人账号；一个渠道账号绑定一个智能体，删除前需先解绑。
          </Typography.Text>
        </div>
        <Button
          type="primary"
          icon={<PlusOutlined />}
          loading={typesQuery.isLoading}
          disabled={!typesQuery.isLoading && manageableTypes.length === 0}
          onClick={openCreate}
        >
          新建渠道账号
        </Button>
      </div>

      {typesQuery.error ? (
        <Alert
          type="error"
          showIcon
          style={{ marginBottom: 16 }}
          title="渠道类型加载失败"
          description={apiErrorMessage(typesQuery.error)}
          action={
            <Button size="small" onClick={() => void typesQuery.refetch()}>
              重试
            </Button>
          }
        />
      ) : null}

      {accountsQuery.error ? (
        <Alert
          type="error"
          showIcon
          style={{ marginBottom: 16 }}
          title="渠道账号列表加载失败"
          description={apiErrorMessage(accountsQuery.error)}
          action={
            <Button size="small" onClick={() => void accountsQuery.refetch()}>
              重试
            </Button>
          }
        />
      ) : null}

      <ChannelAccountTable
        accounts={accountsQuery.data?.list ?? []}
        total={accountsQuery.data?.total ?? 0}
        page={query.page}
        size={query.size}
        loading={accountsQuery.isLoading || accountsQuery.isFetching}
        descriptors={descriptors}
        query={query}
        statusPendingId={
          statusMutation.isPending ? (statusMutation.variables?.account.id ?? null) : null
        }
        onSearch={handleSearch}
        onReset={() => applyQuery(INITIAL_QUERY)}
        onPageChange={(nextPage, nextSize) =>
          applyQuery({ ...query, page: nextPage, size: nextSize || query.size })
        }
        onToggle={handleToggle}
        onBind={setBindTarget}
        onEdit={openEdit}
        onDelete={requestDelete}
      />

      {formState ? (
        <Suspense fallback={null}>
          <ChannelAccountFormDrawer
            key={formState.mode === 'edit' ? `edit-${formState.account.id}` : 'create'}
            account={formState.mode === 'edit' ? formState.account : undefined}
            descriptors={descriptors}
            onClose={() => setFormState(null)}
            onSaved={() => {
              const created = formState.mode === 'create'
              setFormState(null)
              // 新建的账号按排序值可能落在任意页，回到第一页方便确认结果
              if (created && query.page !== 1) applyQuery({ ...query, page: 1 })
              refreshList()
            }}
          />
        </Suspense>
      ) : null}

      {bindTarget ? (
        <Suspense fallback={null}>
          <AgentBindingModal
            key={bindTarget.id}
            account={bindTarget}
            typeLabel={typeLabel(bindTarget.channelType)}
            onClose={() => setBindTarget(null)}
            onSaved={() => {
              setBindTarget(null)
              refreshList()
            }}
          />
        </Suspense>
      ) : null}

      <Modal
        open={deleteTarget !== null}
        title="删除渠道账号？"
        okText="删除"
        okButtonProps={{ danger: true }}
        cancelText="取消"
        confirmLoading={deleteMutation.isPending}
        onCancel={() => setDeleteTarget(null)}
        onOk={() => void handleDeleteConfirm()}
      >
        {deleteTarget
          ? `删除「${deleteTarget.displayName || deleteTarget.accountKey}」为逻辑删除；删除后账号标识可在同类型下重新使用。`
          : null}
      </Modal>
    </div>
  )
}
