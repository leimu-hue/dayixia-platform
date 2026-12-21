import { InfoCircleOutlined } from '@ant-design/icons'
import { useQuery } from '@tanstack/react-query'
import { Alert, Button, Descriptions, Drawer, Spin, Table, Tag, type TableColumnsType } from 'antd'
import { cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/client'
import { fetchAdminProject } from '@/api/project'
import { SessionStatus, type ProjectSession } from '@/api/types/project'
import { INIT_SOURCE_LABELS } from '@/components/project/constants'
import { SESSION_STATUS_LABELS } from '@/components/session/constants'
import ProjectStatusTag from '@/components/project/ProjectStatusTag'

interface AdminProjectDrawerProps {
  projectId: number
  onClose: () => void
}

/** 管理端项目只读抽屉：展示项目元数据与会话元数据，不含任何消息与文件内容 */
export default function AdminProjectDrawer({ projectId, onClose }: AdminProjectDrawerProps) {
  const detailQuery = useQuery({
    queryKey: cacheKey.adminProjectDetail(projectId),
    queryFn: () => fetchAdminProject(projectId),
  })
  const detail = detailQuery.data
  const sessions = detail?.sessions ?? []

  const columns: TableColumnsType<ProjectSession> = [
    {
      title: '标题',
      dataIndex: 'title',
      key: 'title',
      render: (_, record) => <span className="block wrap-anywhere">{record.title}</span>,
    },
    {
      title: '状态',
      dataIndex: 'status',
      key: 'status',
      width: 88,
      render: (_, record) => (
        <Tag color={record.status === SessionStatus.Active ? 'processing' : 'default'}>
          {SESSION_STATUS_LABELS[record.status]}
        </Tag>
      ),
    },
    {
      title: '最近消息',
      dataIndex: 'lastMessageAt',
      key: 'lastMessageAt',
      width: 166,
      render: (_, record) => record.lastMessageAt || '—',
    },
  ]

  return (
    <Drawer
      open
      size={560}
      destroyOnHidden
      onClose={onClose}
      title={
        <span className="flex min-w-0 items-center gap-2">
          <span className="min-w-0 truncate">{detail?.name ?? '项目详情'}</span>
          <Tag className="me-0">只读</Tag>
        </span>
      }
      footer={
        <span className="inline-flex items-center gap-1.5 text-xs leading-relaxed text-fg-tertiary">
          <InfoCircleOutlined />
          管理端无编辑入口；如需处理异常，请联系属主在其工作区操作
        </span>
      }
    >
      <div className="flex flex-col gap-4">
        <Alert
          type="info"
          showIcon
          title="管理端只提供项目与会话的元数据。消息正文、工具结果与项目文件均不在此开放。"
        />

        {detailQuery.isLoading ? (
          <div className="flex min-h-55 items-center justify-center">
            <Spin />
          </div>
        ) : detailQuery.error ? (
          <Alert
            type="error"
            showIcon
            title="项目详情加载失败"
            description={apiErrorMessage(detailQuery.error)}
            action={
              <Button size="small" onClick={() => void detailQuery.refetch()}>
                重试
              </Button>
            }
          />
        ) : detail ? (
          <>
            <Descriptions
              bordered
              column={1}
              size="small"
              styles={{ label: { width: 96, whiteSpace: 'nowrap' } }}
              items={[
                { key: 'id', label: '项目 ID', children: `#${detail.id}` },
                { key: 'owner', label: '所属用户', children: detail.owner.username },
                {
                  key: 'source',
                  label: '来源',
                  children: INIT_SOURCE_LABELS[detail.initSource],
                },
                {
                  key: 'status',
                  label: '导入状态',
                  children: <ProjectStatusTag status={detail.initStatus} />,
                },
                { key: 'sessions', label: '会话数', children: `${detail.sessionCount} 个` },
                { key: 'updateTime', label: '更新时间', children: detail.updateTime },
                { key: 'description', label: '描述', children: detail.description || '—' },
              ]}
            />

            <h3 className="m-0 text-sm font-semibold text-fg">会话列表</h3>
            <Table<ProjectSession>
              rowKey="id"
              size="small"
              columns={columns}
              dataSource={sessions}
              pagination={false}
              locale={{ emptyText: '该项目暂无会话' }}
            />
            <p className="m-0 text-xs leading-relaxed text-fg-tertiary">
              仅展示会话元数据，不包含任何消息内容。
            </p>
          </>
        ) : null}
      </div>
    </Drawer>
  )
}
