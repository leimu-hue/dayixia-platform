import { ProTable, type ProColumns, type ProFormInstance } from '@ant-design/pro-components'
import { Button, Flex, Space, Switch, Tag, Tooltip, Typography } from 'antd'
import { useRef } from 'react'
import { EnabledStatus } from '@/api/types/common'
import type { ChannelAccount, ChannelTypeDescriptor } from '@/api/types/channel'
import { MONO_FONT_FAMILY } from '@/components/channel/constants'

/** 搜索表单字段（映射到接口查询参数） */
export interface ChannelAccountSearchParams {
  keyword: string
  channelType: string | undefined
  status: EnabledStatus | undefined
}

/** 当前查询条件：用于回填搜索表单 */
export interface ChannelAccountQuery {
  keyword: string
  channelType: string | undefined
  status: EnabledStatus | undefined
}

interface ChannelAccountTableProps {
  accounts: ChannelAccount[]
  total: number
  page: number
  size: number
  loading: boolean
  /** 渠道类型目录：用于搜索选项、类型名与凭证是否必需 */
  descriptors: ChannelTypeDescriptor[]
  query: ChannelAccountQuery
  /** 正在切换状态的行 ID：只让该行的开关转圈 */
  statusPendingId: number | null
  onSearch: (params: ChannelAccountSearchParams) => void
  onReset: () => void
  onPageChange: (page: number, size: number) => void
  onToggle: (account: ChannelAccount) => void
  onTrial: (account: ChannelAccount) => void
  onBind: (account: ChannelAccount) => void
  onEdit: (account: ChannelAccount) => void
}

/** 状态筛选项：与接口取值同源，不另手写数字 */
const STATUS_OPTIONS = [
  { label: '启用', value: EnabledStatus.Enabled },
  { label: '停用', value: EnabledStatus.Disabled },
]

/** 渠道账号清单：查询表单、账号、类型、凭证、绑定、状态与行内操作 */
export default function ChannelAccountTable({
  accounts,
  total,
  page,
  size,
  loading,
  descriptors,
  query,
  statusPendingId,
  onSearch,
  onReset,
  onPageChange,
  onToggle,
  onTrial,
  onBind,
  onEdit,
}: ChannelAccountTableProps) {
  const searchFormRef = useRef<ProFormInstance | undefined>(undefined)
  const describe = (type: string) => descriptors.find((descriptor) => descriptor.type === type)

  const columns: ProColumns<ChannelAccount>[] = [
    {
      title: '关键字',
      dataIndex: 'keyword',
      hideInTable: true,
      // 从当前查询条件还原关键字，刷新/重新挂载后表单仍是同一条筛选
      initialValue: query.keyword || undefined,
      fieldProps: { placeholder: '账号标识或展示名' },
    },
    {
      title: '渠道类型',
      dataIndex: 'channelType',
      hideInTable: true,
      valueType: 'select',
      initialValue: query.channelType,
      // 不设 key：ProTable 搜索字段名取 dataIndex，设了 key 就按 key 注册，onSubmit 里取不到值
      fieldProps: {
        allowClear: true,
        placeholder: '全部',
        options: descriptors.map((descriptor) => ({
          label: descriptor.displayName,
          value: descriptor.type,
        })),
      },
    },
    {
      title: '状态',
      dataIndex: 'status',
      hideInTable: true,
      valueType: 'select',
      initialValue: query.status,
      fieldProps: {
        allowClear: true,
        placeholder: '全部',
        options: STATUS_OPTIONS,
      },
    },
    {
      title: '渠道账号',
      key: 'account',
      search: false,
      render: (_, record) => (
        <div style={{ minWidth: 0 }}>
          <Tooltip title={record.displayName || record.accountKey}>
            <div
              style={{
                fontSize: 13.5,
                fontWeight: 600,
                overflow: 'hidden',
                textOverflow: 'ellipsis',
                whiteSpace: 'nowrap',
              }}
            >
              {record.displayName || record.accountKey}
            </div>
          </Tooltip>
          <Typography.Text
            type="secondary"
            style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 11.5 }}
          >
            {record.accountKey} · #{record.id}
          </Typography.Text>
        </div>
      ),
    },
    {
      title: '类型',
      key: 'type',
      width: 130,
      search: false,
      render: (_, record) => (
        <Flex align="center" gap={4} wrap>
          <Tag>{describe(record.channelType)?.displayName ?? record.channelType}</Tag>
          {record.builtIn ? <Tag>内置</Tag> : null}
        </Flex>
      ),
    },
    {
      title: '凭证',
      key: 'credential',
      width: 90,
      search: false,
      render: (_, record) => {
        const descriptor = describe(record.channelType)
        // 平台等类型不要求凭证：显示占位符，避免和「未配置」混淆
        if (descriptor && !descriptor.credentialRequired) {
          return (
            <Typography.Text type="secondary" aria-label="无需凭证">
              —
            </Typography.Text>
          )
        }
        return record.credentialConfigured ? (
          <Tag color="success">已配置</Tag>
        ) : (
          <Tag color="warning">未配置</Tag>
        )
      },
    },
    {
      title: '绑定智能体',
      key: 'bound',
      width: 160,
      search: false,
      render: (_, record) =>
        record.bound ? (
          <Tooltip title={record.boundAgentName ?? '已绑定'}>
            <Tag color="processing" style={{ maxWidth: '100%', overflow: 'hidden' }}>
              <span
                style={{
                  display: 'block',
                  overflow: 'hidden',
                  textOverflow: 'ellipsis',
                  whiteSpace: 'nowrap',
                }}
              >
                {record.boundAgentName ?? '已绑定'}
              </span>
            </Tag>
          </Tooltip>
        ) : (
          <Tag>未绑定</Tag>
        ),
    },
    {
      title: '状态',
      key: 'statusTag',
      width: 110,
      search: false,
      render: (_, record) => {
        const enabled = record.status === EnabledStatus.Enabled
        return (
          <Flex align="center" gap={6}>
            <Switch
              size="small"
              checked={enabled}
              disabled={!record.manageable}
              loading={statusPendingId === record.id}
              onChange={() => onToggle(record)}
              aria-label={`切换渠道账号「${record.displayName || record.accountKey}」状态`}
            />
            <span style={{ color: 'var(--ant-color-text-secondary)', fontSize: 12 }}>
              {record.manageable ? (enabled ? '启用' : '停用') : '只读'}
            </span>
          </Flex>
        )
      },
    },
    {
      title: '排序',
      dataIndex: 'sort',
      key: 'sort',
      width: 70,
      search: false,
      render: (_, record) => (
        <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12 }}>{record.sort}</span>
      ),
    },
    {
      title: '更新时间',
      dataIndex: 'updateTime',
      key: 'updateTime',
      width: 175,
      search: false,
      render: (_, record) => (
        <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12, whiteSpace: 'nowrap' }}>
          {record.updateTime}
        </span>
      ),
    },
    {
      title: '操作',
      key: 'action',
      valueType: 'option',
      width: 230,
      search: false,
      render: (_, record) => {
        const trialDisabledReason =
          record.status !== EnabledStatus.Enabled
            ? '渠道账号已停用，请先启用'
            : !record.bound
              ? '请先绑定智能体'
              : null
        return (
          <Space size={0}>
            {trialDisabledReason ? (
              <Tooltip title={trialDisabledReason}>
                <span className="inline-block">
                  <Button type="link" size="small" disabled>
                    试聊
                  </Button>
                </span>
              </Tooltip>
            ) : (
              <Button type="link" size="small" onClick={() => onTrial(record)}>
                试聊
              </Button>
            )}
            <Button type="link" size="small" onClick={() => onBind(record)}>
              绑定管理
            </Button>
            {record.manageable ? (
              <Button type="link" size="small" onClick={() => onEdit(record)}>
                编辑
              </Button>
            ) : (
              <Tag>只读</Tag>
            )}
          </Space>
        )
      },
    },
  ]

  return (
    <ProTable<ChannelAccount, ChannelAccountSearchParams>
      rowKey="id"
      formRef={searchFormRef}
      columns={columns}
      search={{ labelWidth: 'auto' }}
      options={{ reload: false }}
      loading={loading}
      dataSource={accounts}
      scroll={{ x: 1060 }}
      pagination={{
        current: page,
        pageSize: size,
        total,
        showSizeChanger: true,
        onChange: onPageChange,
      }}
      onSubmit={(params) =>
        onSearch({
          keyword: params.keyword ?? '',
          channelType: params.channelType,
          status: params.status,
        })
      }
      onReset={() => {
        // ProTable 会先把回填进来的 initialValue 写回表单，这里再清一次才算真正重置
        searchFormRef.current?.setFieldsValue({
          keyword: '',
          channelType: undefined,
          status: undefined,
        })
        onReset()
      }}
    />
  )
}
