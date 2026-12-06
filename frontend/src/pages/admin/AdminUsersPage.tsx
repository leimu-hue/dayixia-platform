import { ProTable, type ProColumns, type ProFormInstance } from '@ant-design/pro-components'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, Avatar, Button, message, Popconfirm, Tag, theme } from 'antd'
import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import { fetchUsers, updateUserStatus } from '../../api/admin'
import { apiErrorMessage } from '../../api/client'
import type { AdminUserItem, UserPageQuery } from '../../api/types/admin'
import { useAuth } from '../../context/AuthContext'

/** 搜索表单字段（映射到接口查询参数） */
interface SearchParams {
  keyword?: string
  status?: 0 | 1
}

interface QueryState {
  page: number
  size: number
  keyword: string
  status: 0 | 1 | undefined
}

const DEFAULT_PAGE_SIZE = 10
const INITIAL_QUERY: QueryState = {
  page: 1,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  status: undefined,
}

/** 解析 URL 上的正整数，非法值回落到默认值 */
function parsePositive(raw: string | null, fallback: number): number {
  const value = Number(raw)
  return Number.isInteger(value) && value > 0 ? value : fallback
}

/** 从 URL 还原筛选与分页，刷新、分享、回退都能落到同一屏 */
function readQuery(params: URLSearchParams): QueryState {
  const status = params.get('status')
  return {
    page: parsePositive(params.get('page'), 1),
    size: parsePositive(params.get('size'), DEFAULT_PAGE_SIZE),
    keyword: params.get('keyword') ?? '',
    status: status === '0' ? 0 : status === '1' ? 1 : undefined,
  }
}

/** 只把非默认值写进 URL，地址栏保持干净 */
function toSearchParams(query: QueryState): URLSearchParams {
  const params = new URLSearchParams()
  if (query.page !== 1) params.set('page', String(query.page))
  if (query.size !== DEFAULT_PAGE_SIZE) params.set('size', String(query.size))
  if (query.keyword) params.set('keyword', query.keyword)
  if (query.status !== undefined) params.set('status', String(query.status))
  return params
}

function toPageQuery(query: QueryState): UserPageQuery {
  const params: UserPageQuery = { page: query.page, size: query.size }
  if (query.keyword) params.keyword = query.keyword
  if (query.status !== undefined) params.status = query.status
  return params
}

/** 管理端用户管理：分页列表、筛选与账号启用 / 禁用 */
export default function AdminUsersPage() {
  const { user } = useAuth()
  const { token } = theme.useToken()
  const [searchParams, setSearchParams] = useSearchParams()
  const [query, setQuery] = useState<QueryState>(() => readQuery(searchParams))
  const searchFormRef = useRef<ProFormInstance | undefined>(undefined)
  const queryClient = useQueryClient()

  // 筛选与分页同步回 URL；与当前地址一致时不重复导航
  useEffect(() => {
    const next = toSearchParams(query).toString()
    if (next === window.location.search.slice(1)) return
    setSearchParams(new URLSearchParams(next), { replace: true })
  }, [query, setSearchParams])

  const { data, isLoading, isFetching, error, refetch } = useQuery({
    queryKey: ['admin-users', query],
    queryFn: () => fetchUsers(toPageQuery(query)),
    placeholderData: keepPreviousData,
  })

  const statusMutation = useMutation({
    mutationFn: (vars: { id: number; status: 0 | 1 }) => updateUserStatus(vars.id, vars.status),
    onSuccess: (_data, vars) => {
      message.success(vars.status === 1 ? '账号已启用' : '账号已禁用')
      void queryClient.invalidateQueries({ queryKey: ['admin-users'] })
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
      // 失败也刷新列表，保证展示与服务端状态一致
      void queryClient.invalidateQueries({ queryKey: ['admin-users'] })
    },
  })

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
      // 用 options 显式传数字 value：valueEnum 的对象键在运行时是字符串，会与 0 | 1 类型不符
      fieldProps: {
        allowClear: true,
        placeholder: '全部',
        options: [
          { label: '正常', value: 1 },
          { label: '禁用', value: 0 },
        ],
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
        <Tag color={record.role === 'admin' ? 'blue' : 'default'}>
          {record.role === 'admin' ? '管理员' : '普通用户'}
        </Tag>
      ),
    },
    {
      title: '状态',
      dataIndex: 'status',
      key: 'statusTag',
      search: false,
      render: (_, record) => (
        <Tag color={record.status === 1 ? 'success' : 'default'}>
          {record.status === 1 ? '正常' : '禁用'}
        </Tag>
      ),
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
        const nextStatus: 0 | 1 = record.status === 1 ? 0 : 1
        const pending = statusMutation.isPending && statusMutation.variables?.id === record.id
        return (
          <Popconfirm
            title={nextStatus === 0 ? '确认禁用该账号？' : '确认启用该账号？'}
            description={nextStatus === 0 ? '禁用后该账号将无法登录。' : '启用后该账号可以正常登录。'}
            okText="确认"
            cancelText="取消"
            onConfirm={() => statusMutation.mutate({ id: record.id, status: nextStatus })}
          >
            <Button
              size="small"
              danger={nextStatus === 0}
              loading={pending}
              disabled={statusMutation.isPending && !pending}
            >
              {nextStatus === 0 ? '禁用' : '启用'}
            </Button>
          </Popconfirm>
        )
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
      <ProTable<AdminUserItem, SearchParams>
        rowKey="id"
        formRef={searchFormRef}
        headerTitle="用户管理"
        columns={columns}
        search={{ labelWidth: 'auto' }}
        options={{ reload: false }}
        loading={isLoading || isFetching}
        dataSource={data?.list ?? []}
        pagination={{
          current: query.page,
          pageSize: query.size,
          total: data?.total ?? 0,
          showSizeChanger: true,
          onChange: (page, size) => setQuery((prev) => ({ ...prev, page, size: size || prev.size })),
        }}
        onSubmit={(params) =>
          setQuery((prev) => ({
            ...prev,
            page: 1,
            keyword: params.keyword ?? '',
            status: params.status,
          }))
        }
        onReset={() => {
          setQuery(INITIAL_QUERY)
          // resetFields 会先把 URL 还原出来的 initialValue 写回表单，这里再清一次才算真正重置
          searchFormRef.current?.setFieldsValue({ keyword: '', status: undefined })
        }}
      />
    </div>
  )
}
