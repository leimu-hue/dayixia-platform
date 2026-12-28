import { ProTable, type ProColumns, type ProFormInstance } from '@ant-design/pro-components'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Alert,
  App,
  Avatar,
  Button,
  Input,
  Modal,
  Popconfirm,
  Space,
  Tag,
  theme,
} from 'antd'
import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import { approveUser, fetchUsers, rejectUser, updateUserStatus } from '@/api/admin'
import {
  ADMIN_USER_CACHE_PREFIX,
  MESSAGE_CACHE_PREFIX,
  cacheKey,
} from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/errors'
import type { AdminUserItem, UserPageQuery } from '@/api/types/admin'
import { EnabledStatus } from '@/api/types/common'
import { UserRole, UserStatus } from '@/api/types/user'
import { useAuth } from '@/context/AuthContext'

/** 搜索表单字段（映射到接口查询参数） */
interface SearchParams {
  keyword?: string
  status?: UserStatus
}

interface QueryState {
  page: number
  size: number
  keyword: string
  status: UserStatus | undefined
  id: number | undefined
}

const DEFAULT_PAGE_SIZE = 10
const INITIAL_QUERY: QueryState = {
  page: 1,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  status: undefined,
  id: undefined,
}

/** 账号状态文案：取值来自账号四态常量，漏 key 编译报错 */
const STATUS_LABELS: Record<UserStatus, string> = {
  [UserStatus.Disabled]: '禁用',
  [UserStatus.Normal]: '正常',
  [UserStatus.Pending]: '待审核',
  [UserStatus.Rejected]: '已驳回',
}

const STATUS_TAG_COLORS: Record<UserStatus, string> = {
  [UserStatus.Disabled]: 'default',
  [UserStatus.Normal]: 'success',
  [UserStatus.Pending]: 'processing',
  [UserStatus.Rejected]: 'error',
}

/** 状态筛选项：与接口取值同源，不另手写数字 */
const STATUS_OPTIONS = Object.values(UserStatus).map((value) => ({
  value,
  label: STATUS_LABELS[value],
}))

/** 角色文案：与后端 Role 取值一一对应 */
const ROLE_LABELS: Record<UserRole, string> = {
  [UserRole.User]: '普通用户',
  [UserRole.Admin]: '管理员',
}

/** 解析 URL 上的状态取值，仅接受与枚举库值完全一致的字符串，其他按「全部」处理 */
function parseStatus(raw: string | null): UserStatus | undefined {
  if (!raw) return undefined
  return Object.values(UserStatus).find((status) => String(status) === raw)
}

/** 解析 URL 上的用户 ID，仅接受正整数字符串 */
function parseUserId(raw: string | null): number | undefined {
  if (!raw || !/^[1-9]\d*$/.test(raw)) return undefined
  const value = Number(raw)
  return Number.isSafeInteger(value) ? value : undefined
}

/** 解析 URL 上的正整数，非法值回落到默认值 */
function parsePositive(raw: string | null, fallback: number): number {
  const value = Number(raw)
  return Number.isInteger(value) && value > 0 ? value : fallback
}

/** 从 URL 还原筛选与分页，刷新、分享、回退都能落到同一屏 */
function readQuery(params: URLSearchParams): QueryState {
  return {
    page: parsePositive(params.get('page'), 1),
    size: parsePositive(params.get('size'), DEFAULT_PAGE_SIZE),
    keyword: params.get('keyword') ?? '',
    status: parseStatus(params.get('status')),
    id: parseUserId(params.get('id')),
  }
}

/** 只把非默认值写进 URL，地址栏保持干净 */
function toSearchParams(query: QueryState): URLSearchParams {
  const params = new URLSearchParams()
  if (query.id !== undefined) params.set('id', String(query.id))
  if (query.page !== 1) params.set('page', String(query.page))
  if (query.size !== DEFAULT_PAGE_SIZE) params.set('size', String(query.size))
  if (query.keyword) params.set('keyword', query.keyword)
  if (query.status !== undefined) params.set('status', String(query.status))
  return params
}

function toPageQuery(query: QueryState): UserPageQuery {
  const params: UserPageQuery = { page: query.page, size: query.size }
  if (query.id !== undefined) params.id = query.id
  if (query.keyword) params.keyword = query.keyword
  if (query.status !== undefined) params.status = query.status
  return params
}

/** 管理端用户管理：分页列表、四态筛选、按用户 ID 定位与账号审核 */
export default function AdminUsersPage() {
  const { user } = useAuth()
  const { token } = theme.useToken()
  const [searchParams, setSearchParams] = useSearchParams()
  // URL 是筛选与分页的唯一事实来源：刷新、分享、回退都落到同一屏，不必再用 state 镜像一份
  const query = readQuery(searchParams)
  const searchFormRef = useRef<ProFormInstance | undefined>(undefined)
  const queryClient = useQueryClient()
  const { message } = App.useApp()
  const [rejectTarget, setRejectTarget] = useState<AdminUserItem | null>(null)
  const [rejectReason, setRejectReason] = useState('')
  const [rejectError, setRejectError] = useState('')

  /** 写回 URL：调用方只关心新的查询条件，序列化交给 toSearchParams */
  const applyQuery = (next: QueryState) => {
    setSearchParams(toSearchParams(next), { replace: true })
  }

  const { data, isLoading, isFetching, error, refetch } = useQuery({
    queryKey: cacheKey.adminUsers(query),
    queryFn: () => fetchUsers(toPageQuery(query)),
    placeholderData: keepPreviousData,
  })

  // 目标用户行首次出现后滚动到可见区域，遵循减少动态效果偏好
  useEffect(() => {
    if (query.id === undefined || !data) return
    const row = document.querySelector<HTMLElement>(`[data-row-key="${query.id}"]`)
    if (!row) return
    const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    row.scrollIntoView?.({ block: 'nearest', behavior: reduceMotion ? 'auto' : 'smooth' })
  }, [query.id, data])

  const refreshAfterAction = () => {
    void queryClient.invalidateQueries({ queryKey: ADMIN_USER_CACHE_PREFIX.list })
    void queryClient.invalidateQueries({ queryKey: MESSAGE_CACHE_PREFIX.unreadCount })
    void queryClient.invalidateQueries({ queryKey: MESSAGE_CACHE_PREFIX.list })
  }

  const statusMutation = useMutation({
    mutationFn: (vars: { id: number; status: EnabledStatus }) =>
      updateUserStatus(vars.id, vars.status),
    onSuccess: (_data, vars) => {
      message.success(vars.status === EnabledStatus.Enabled ? '账号已启用' : '账号已禁用')
    },
    onError: (mutationError) => {
      message.error(apiErrorMessage(mutationError))
    },
    onSettled: refreshAfterAction,
  })

  const approveMutation = useMutation({
    mutationFn: (id: number) => approveUser(id),
    onSuccess: () => {
      message.success('审核已通过')
    },
    onError: (mutationError) => {
      message.error(apiErrorMessage(mutationError))
    },
    onSettled: refreshAfterAction,
  })

  const rejectMutation = useMutation({
    mutationFn: (vars: { id: number; reason: string }) => rejectUser(vars.id, vars.reason),
    onSuccess: () => {
      message.success('已驳回')
      setRejectTarget(null)
      setRejectReason('')
      setRejectError('')
    },
    onError: (mutationError) => {
      message.error(apiErrorMessage(mutationError))
    },
    onSettled: refreshAfterAction,
  })

  const openRejectDialog = (record: AdminUserItem) => {
    setRejectTarget(record)
    setRejectReason('')
    setRejectError('')
  }

  const closeRejectDialog = () => {
    if (rejectMutation.isPending) return
    setRejectTarget(null)
    setRejectReason('')
    setRejectError('')
  }

  const submitReject = () => {
    if (!rejectTarget) return
    const trimmed = rejectReason.trim()
    if (trimmed.length < 1 || trimmed.length > 200) {
      setRejectError('请填写 1–200 字的驳回原因')
      return
    }
    setRejectError('')
    rejectMutation.mutate({ id: rejectTarget.id, reason: trimmed })
  }

  const removeFilter = (key: 'id' | 'keyword' | 'status') => {
    if (key === 'id') {
      applyQuery({ ...query, id: undefined, page: 1 })
      return
    }
    if (key === 'keyword') {
      applyQuery({ ...query, keyword: '', page: 1 })
      searchFormRef.current?.setFieldsValue({ keyword: '' })
      return
    }
    applyQuery({ ...query, status: undefined, page: 1 })
    searchFormRef.current?.setFieldsValue({ status: undefined })
  }

  const clearFilters = () => {
    applyQuery(INITIAL_QUERY)
    searchFormRef.current?.setFieldsValue({ keyword: '', status: undefined })
  }

  const anyMutationPending =
    statusMutation.isPending || approveMutation.isPending || rejectMutation.isPending
  const hasFilter = Boolean(query.keyword) || query.status !== undefined || query.id !== undefined

  const columns: ProColumns<AdminUserItem>[] = [
    {
      title: '关键字',
      dataIndex: 'keyword',
      key: 'keyword',
      hideInTable: true,
      // 从 URL 还原关键字，刷新后表单仍是同一条筛选
      initialValue: query.keyword || undefined,
      fieldProps: { placeholder: '用户名或邮箱' },
    },
    {
      title: '状态',
      dataIndex: 'status',
      // 不设 key：ProTable 搜索表单的字段名取 column.name || column.key || column.dataIndex，
      // 设了 key 就会注册成 key 名，onSubmit 里按 status 取不到值（表格列另用 statusTag 作 key 避免重名）
      hideInTable: true,
      valueType: 'select',
      initialValue: query.status,
      // 用 options 显式传数值 value：valueEnum 的对象键在运行时是字符串，与状态枚举的数值不符
      fieldProps: {
        allowClear: true,
        placeholder: '全部',
        options: STATUS_OPTIONS,
      },
    },
    {
      title: '头像',
      dataIndex: 'avatar',
      key: 'avatar',
      width: 64,
      search: false,
      render: (_, record) => (
        <Avatar
          src={record.avatar || undefined}
          style={{ backgroundColor: token.colorPrimaryBg, color: token.colorPrimary }}
        >
          {(record.nickname || record.username).charAt(0)}
        </Avatar>
      ),
    },
    { title: '用户名', dataIndex: 'username', key: 'username', search: false },
    { title: '邮箱', dataIndex: 'email', key: 'email', search: false },
    {
      title: '昵称',
      dataIndex: 'nickname',
      key: 'nickname',
      search: false,
      render: (_, record) => record.nickname || '-',
    },
    {
      title: '角色',
      dataIndex: 'role',
      key: 'role',
      search: false,
      render: (_, record) => (
        <Tag color={record.role === UserRole.Admin ? 'blue' : 'default'}>
          {ROLE_LABELS[record.role]}
        </Tag>
      ),
    },
    {
      title: '状态',
      dataIndex: 'status',
      key: 'statusTag',
      search: false,
      render: (_, record) => (
        <Tag color={STATUS_TAG_COLORS[record.status]}>
          {STATUS_LABELS[record.status]}
        </Tag>
      ),
    },
    {
      title: '驳回原因',
      dataIndex: 'rejectReason',
      key: 'rejectReason',
      search: false,
      render: (_, record) =>
        record.status === UserStatus.Rejected && record.rejectReason
          ? record.rejectReason
          : '-',
    },
    {
      title: '最近登录时间',
      dataIndex: 'lastLoginTime',
      key: 'lastLoginTime',
      width: 170,
      search: false,
      render: (_, record) => record.lastLoginTime || '-',
    },
    {
      title: '创建时间',
      dataIndex: 'createTime',
      key: 'createTime',
      width: 170,
      search: false,
    },
    {
      title: '操作',
      key: 'action',
      valueType: 'option',
      search: false,
      render: (_, record) => {
        // 不能操作自己：当前登录用户所在行不提供操作入口
        if (record.id === user?.id) return null
        const statusPending =
          statusMutation.isPending && statusMutation.variables?.id === record.id
        const approvePending =
          approveMutation.isPending && approveMutation.variables === record.id
        const rejectPending =
          rejectMutation.isPending && rejectMutation.variables?.id === record.id

        if (record.status === UserStatus.Normal) {
          return (
            <Popconfirm
              title="确认禁用该账号？"
              description="禁用后该账号将无法登录。"
              okText="确认"
              cancelText="取消"
              onConfirm={() =>
                statusMutation.mutate({ id: record.id, status: EnabledStatus.Disabled })
              }
            >
              <Button
                size="small"
                danger
                loading={statusPending}
                disabled={anyMutationPending}
              >
                禁用
              </Button>
            </Popconfirm>
          )
        }
        if (record.status === UserStatus.Disabled) {
          return (
            <Popconfirm
              title="确认启用该账号？"
              description="启用后该账号可以正常登录。"
              okText="确认"
              cancelText="取消"
              onConfirm={() =>
                statusMutation.mutate({ id: record.id, status: EnabledStatus.Enabled })
              }
            >
              <Button
                size="small"
                loading={statusPending}
                disabled={anyMutationPending}
              >
                启用
              </Button>
            </Popconfirm>
          )
        }
        if (record.status === UserStatus.Pending) {
          return (
            <Space size="small">
              <Popconfirm
                title="确认通过该账号？"
                description="通过后该账号可立即登录，并收到审核通过通知。"
                okText="确认"
                cancelText="取消"
                onConfirm={() => approveMutation.mutate(record.id)}
              >
                <Button
                  size="small"
                  type="primary"
                  loading={approvePending}
                  disabled={anyMutationPending}
                >
                  通过
                </Button>
              </Popconfirm>
              <Button
                size="small"
                danger
                loading={rejectPending}
                disabled={anyMutationPending}
                onClick={() => openRejectDialog(record)}
              >
                驳回
              </Button>
            </Space>
          )
        }
        if (record.status === UserStatus.Rejected) {
          return (
            <Popconfirm
              title="确认改判通过？"
              description="改判通过后将清空驳回原因，账号可正常登录。"
              okText="确认"
              cancelText="取消"
              onConfirm={() => approveMutation.mutate(record.id)}
            >
              <Button
                size="small"
                type="primary"
                loading={approvePending}
                disabled={anyMutationPending}
              >
                通过
              </Button>
            </Popconfirm>
          )
        }
        return null
      },
    },
  ]

  return (
    // 外壳内容区不留白，页面自己决定内边距
    <div style={{ padding: 24 }}>
      {error ? (
        <Alert
          type="error"
          showIcon
          style={{ marginBottom: 16 }}
          message="用户列表加载失败"
          description={apiErrorMessage(error)}
          action={
            <Button size="small" onClick={() => void refetch()}>
              重试
            </Button>
          }
        />
      ) : null}
      {hasFilter ? (
        <div className="mb-4 flex flex-wrap items-center gap-2">
          <span className="text-sm text-fg-secondary">已选条件：</span>
          {query.id !== undefined ? (
            <Tag closable onClose={() => removeFilter('id')}>
              用户 ID：{query.id}
            </Tag>
          ) : null}
          {query.keyword ? (
            <Tag closable onClose={() => removeFilter('keyword')}>
              关键字：{query.keyword}
            </Tag>
          ) : null}
          {query.status !== undefined ? (
            <Tag closable onClose={() => removeFilter('status')}>
              状态：{STATUS_LABELS[query.status]}
            </Tag>
          ) : null}
          <Button type="link" size="small" onClick={clearFilters}>
            清空筛选
          </Button>
        </div>
      ) : null}
      <ProTable<AdminUserItem, SearchParams>
        rowKey="id"
        formRef={searchFormRef}
        headerTitle="用户管理"
        columns={columns}
        rowClassName={(record) => (query.id === record.id ? 'bg-primary-bg' : '')}
        search={{ labelWidth: 'auto' }}
        options={{ reload: false }}
        loading={isLoading || isFetching}
        dataSource={data?.list ?? []}
        pagination={{
          current: query.page,
          pageSize: query.size,
          total: data?.total ?? 0,
          showSizeChanger: true,
          onChange: (page, size) => applyQuery({ ...query, page, size: size || query.size }),
        }}
        onSubmit={(params) =>
          applyQuery({
            ...query,
            page: 1,
            id: undefined,
            keyword: params.keyword ?? '',
            status: params.status,
          })
        }
        onReset={() => {
          applyQuery(INITIAL_QUERY)
          // resetFields 会先把 URL 还原出来的 initialValue 写回表单，这里再清一次才算真正重置
          searchFormRef.current?.setFieldsValue({ keyword: '', status: undefined })
        }}
      />
      <Modal
        title="驳回账号申请"
        open={rejectTarget !== null}
        okText="确认驳回"
        cancelText="取消"
        okButtonProps={{ danger: true }}
        confirmLoading={rejectMutation.isPending}
        cancelButtonProps={{ disabled: rejectMutation.isPending }}
        closable={!rejectMutation.isPending}
        mask={{ closable: !rejectMutation.isPending }}
        onCancel={closeRejectDialog}
        onOk={submitReject}
      >
        {rejectTarget ? (
          <p className="mb-3 text-fg-secondary">
            即将驳回 {rejectTarget.username}（{rejectTarget.email}）的注册申请，驳回后该用户登录时将看到以下原因。
          </p>
        ) : null}
        {rejectError ? (
          <Alert type="error" showIcon message={rejectError} className="mb-3" />
        ) : null}
        <Input.TextArea
          value={rejectReason}
          onChange={(event) => {
            setRejectReason(event.target.value)
            if (rejectError) setRejectError('')
          }}
          maxLength={200}
          rows={4}
          showCount
          disabled={rejectMutation.isPending}
          placeholder="请填写驳回原因（1–200 个字符）"
          aria-label="驳回原因"
        />
      </Modal>
    </div>
  )
}
