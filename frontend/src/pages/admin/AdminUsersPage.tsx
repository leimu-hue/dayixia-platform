import { ProTable, type ProColumns } from '@ant-design/pro-components'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Avatar, Button, message, Popconfirm, Tag } from 'antd'
import { useState } from 'react'
import { fetchUsers, updateUserStatus } from '../../api/admin'
import { apiErrorMessage } from '../../api/client'
import type { AdminUserItem, UserPageQuery } from '../../api/types'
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

const INITIAL_QUERY: QueryState = { page: 1, size: 10, keyword: '', status: undefined }

function toPageQuery(query: QueryState): UserPageQuery {
  const params: UserPageQuery = { page: query.page, size: query.size }
  if (query.keyword) params.keyword = query.keyword
  if (query.status !== undefined) params.status = query.status
  return params
}

/** 管理端用户管理：分页列表、筛选与账号启用 / 禁用 */
export default function AdminUsersPage() {
  const { user } = useAuth()
  const [query, setQuery] = useState<QueryState>(INITIAL_QUERY)
  const queryClient = useQueryClient()

  const { data, isLoading } = useQuery({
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
      fieldProps: { placeholder: '用户名或邮箱' },
    },
    {
      title: '状态',
      dataIndex: 'status',
      // 不设 key：ProTable 搜索表单的字段名取 column.name || column.key || column.dataIndex，
      // 设了 key 就会注册成 key 名，onSubmit 里按 status 取不到值（表格列另用 statusTag 作 key 避免重名）
      hideInTable: true,
      valueType: 'select',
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
          style={{ backgroundColor: '#EDEFFB', color: '#4C5FD5' }}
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
    <ProTable<AdminUserItem, SearchParams>
      rowKey="id"
      headerTitle="用户管理"
      columns={columns}
      search={{ labelWidth: 'auto' }}
      options={{ reload: false }}
      loading={isLoading}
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
      onReset={() => setQuery(INITIAL_QUERY)}
    />
  )
}
