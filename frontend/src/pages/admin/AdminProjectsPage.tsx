import { ProTable, type ProColumns, type ProFormInstance } from '@ant-design/pro-components'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Alert, Avatar, Button, Tag, theme } from 'antd'
import { lazy, Suspense, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import { cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/client'
import { fetchAdminProjects } from '@/api/project'
import type { AdminProjectPageQuery, AdminProjectVO } from '@/api/types/project'
import ProjectStatusTag from '@/components/project/ProjectStatusTag'
import styles from '@/pages/admin/AdminProjectsPage.module.css'

/** 搜索表单字段（映射到接口查询参数） */
interface SearchFormParams {
  keyword?: string
  ownerUserId?: number | null
}

interface QueryState {
  page: number
  size: number
  keyword: string
  ownerUserId: number | undefined
}

const DEFAULT_PAGE_SIZE = 10
const INITIAL_QUERY: QueryState = {
  page: 1,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  ownerUserId: undefined,
}

// 只读详情抽屉只在点击「查看」后加载
const AdminProjectDrawer = lazy(() => import('@/components/project/AdminProjectDrawer'))

const {
  page,
  head,
  titleRow,
  title,
  subtitle,
  projectCell,
  projectName,
  projectId: projectIdClass,
  ownerCell,
  ownerName,
  timeCell,
} = styles

/** 解析 URL 上的正整数，非法值回落到默认值 */
function parsePositive(raw: string | null, fallback: number): number {
  const value = Number(raw)
  return Number.isInteger(value) && value > 0 ? value : fallback
}

/** 解析 URL 上可缺省的属主用户 ID：非正整数按未筛选处理 */
function parseOptionalPositive(raw: string | null): number | undefined {
  if (!raw) return undefined
  const value = Number(raw)
  return Number.isInteger(value) && value > 0 ? value : undefined
}

/** 筛选表单里的属主用户 ID 只接受正整数 */
function normalizeOwnerUserId(raw: number | null | undefined): number | undefined {
  if (typeof raw !== 'number') return undefined
  return Number.isInteger(raw) && raw > 0 ? raw : undefined
}

/** 从 URL 还原筛选与分页，刷新、分享、回退都能落到同一屏 */
function readQuery(params: URLSearchParams): QueryState {
  return {
    page: parsePositive(params.get('page'), 1),
    size: parsePositive(params.get('size'), DEFAULT_PAGE_SIZE),
    keyword: params.get('keyword') ?? '',
    ownerUserId: parseOptionalPositive(params.get('ownerUserId')),
  }
}

/** 只把非默认值写进 URL，地址栏保持干净 */
function toSearchParams(query: QueryState): URLSearchParams {
  const params = new URLSearchParams()
  if (query.page !== 1) params.set('page', String(query.page))
  if (query.size !== DEFAULT_PAGE_SIZE) params.set('size', String(query.size))
  if (query.keyword) params.set('keyword', query.keyword)
  if (query.ownerUserId !== undefined) params.set('ownerUserId', String(query.ownerUserId))
  return params
}

function toPageQuery(query: QueryState): AdminProjectPageQuery {
  const params: AdminProjectPageQuery = { page: query.page, size: query.size }
  if (query.keyword) params.keyword = query.keyword
  if (query.ownerUserId !== undefined) params.ownerUserId = query.ownerUserId
  return params
}

/** 管理端项目管理：只读列表、筛选与只读详情抽屉 */
export default function AdminProjectsPage() {
  const { token } = theme.useToken()
  const [searchParams, setSearchParams] = useSearchParams()
  // URL 是筛选与分页的唯一事实来源：刷新、分享、回退都落到同一屏，不必再用 state 镜像一份
  const query = readQuery(searchParams)
  const searchFormRef = useRef<ProFormInstance | undefined>(undefined)
  const [viewingId, setViewingId] = useState<number | null>(null)

  const applyQuery = (next: QueryState) => {
    setSearchParams(toSearchParams(next), { replace: true })
  }

  const { data, isLoading, isFetching, error, refetch } = useQuery({
    queryKey: cacheKey.adminProjects(query),
    queryFn: () => fetchAdminProjects(toPageQuery(query)),
    placeholderData: keepPreviousData,
  })

  const columns: ProColumns<AdminProjectVO>[] = [
    {
      title: '项目名称',
      dataIndex: 'keyword',
      key: 'keyword',
      hideInTable: true,
      initialValue: query.keyword || undefined,
      fieldProps: { placeholder: '项目名称' },
    },
    {
      title: '属主用户 ID',
      dataIndex: 'ownerUserId',
      hideInTable: true,
      valueType: 'digit',
      initialValue: query.ownerUserId,
      fieldProps: {
        min: 1,
        precision: 0,
        style: { width: '100%' },
        placeholder: '按用户 ID 精确筛选',
      },
    },
    {
      title: '项目',
      dataIndex: 'name',
      key: 'name',
      search: false,
      render: (_, record) => (
        <div className={projectCell}>
          <span className={projectName} title={record.name}>
            {record.name}
          </span>
          <span className={projectIdClass}>#{record.id}</span>
        </div>
      ),
    },
    {
      title: '属主',
      dataIndex: 'ownerUsername',
      key: 'owner',
      search: false,
      render: (_, record) => (
        <span className={ownerCell}>
          <Avatar
            size={22}
            style={{
              flex: 'none',
              backgroundColor: token.colorPrimaryBg,
              color: token.colorPrimary,
              fontSize: 11,
              fontWeight: 600,
            }}
          >
            {(record.ownerUsername || '?').charAt(0).toUpperCase()}
          </Avatar>
          <span className={ownerName}>{record.ownerUsername}</span>
        </span>
      ),
    },
    {
      title: '导入状态',
      dataIndex: 'initStatus',
      key: 'initStatus',
      search: false,
      render: (_, record) => <ProjectStatusTag status={record.initStatus} />,
    },
    {
      title: '会话数',
      dataIndex: 'sessionCount',
      key: 'sessionCount',
      width: 90,
      search: false,
    },
    {
      title: '更新时间',
      dataIndex: 'updateTime',
      key: 'updateTime',
      width: 180,
      search: false,
      render: (_, record) => <span className={timeCell}>{record.updateTime}</span>,
    },
    {
      title: '操作',
      key: 'action',
      valueType: 'option',
      search: false,
      render: (_, record) => (
        <Button
          size="small"
          type="link"
          style={{ paddingInline: 0 }}
          onClick={() => setViewingId(record.id)}
        >
          查看
        </Button>
      ),
    },
  ]

  return (
    <div className={page}>
      <div className={head}>
        <div className={titleRow}>
          <h1 className={title}>项目管理</h1>
          <Tag style={{ marginInlineEnd: 0 }}>只读</Tag>
        </div>
        <p className={subtitle}>
          可查看项目与会话的元数据；消息内容与项目文件不开放，且不提供任何写入入口
        </p>
      </div>

      <Alert
        type="info"
        showIcon
        style={{ marginBottom: 16 }}
        title="管理端仅有查询接口。若需要处理异常项目，请让属主在自己的工作区操作。"
      />

      {error ? (
        <Alert
          type="error"
          showIcon
          style={{ marginBottom: 16 }}
          title="项目列表加载失败"
          description={apiErrorMessage(error)}
          action={
            <Button size="small" onClick={() => void refetch()}>
              重试
            </Button>
          }
        />
      ) : null}

      <ProTable<AdminProjectVO, SearchFormParams>
        rowKey="id"
        formRef={searchFormRef}
        headerTitle={false}
        columns={columns}
        search={{ labelWidth: 'auto' }}
        options={{ reload: false }}
        loading={isLoading || isFetching}
        dataSource={data?.list ?? []}
        locale={{ emptyText: '没有匹配的项目' }}
        pagination={{
          current: query.page,
          pageSize: query.size,
          total: data?.total ?? 0,
          showSizeChanger: true,
          showTotal: (total) => `共 ${total} 个项目`,
          onChange: (nextPage, nextSize) =>
            applyQuery({ ...query, page: nextPage, size: nextSize || query.size }),
        }}
        onSubmit={(params) =>
          applyQuery({
            ...query,
            page: 1,
            keyword: params.keyword ?? '',
            ownerUserId: normalizeOwnerUserId(params.ownerUserId),
          })
        }
        onReset={() => {
          applyQuery(INITIAL_QUERY)
          // resetFields 会先把 URL 还原出来的 initialValue 写回表单，这里再清一次才算真正重置
          searchFormRef.current?.setFieldsValue({ keyword: '', ownerUserId: undefined })
        }}
      />

      {viewingId !== null ? (
        <Suspense fallback={null}>
          <AdminProjectDrawer projectId={viewingId} onClose={() => setViewingId(null)} />
        </Suspense>
      ) : null}
    </div>
  )
}
