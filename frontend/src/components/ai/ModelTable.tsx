import { DownOutlined } from '@ant-design/icons'
import {
  Button,
  Dropdown,
  Empty,
  Flex,
  Space,
  Table,
  Tag,
  Tooltip,
  Typography,
  type MenuProps,
  type TableProps,
} from 'antd'
import type { AiModel, Modality } from '@/api/types/ai'
import { EnabledStatus } from '@/api/types/common'
import { MODALITY_LABELS, MONO_FONT_FAMILY } from '@/components/ai/constants'
import { countExtParams } from '@/components/common/form/extParams'
import {
  ENABLED_STATUS_COLORS,
  ENABLED_STATUS_LABELS,
} from '@/components/common/shared/constants'
import {
  formatContextWindowTokens,
  formatMaxTokens,
  hasTextOutput,
} from '@/components/ai/modelRules'

/** 行内「更多」菜单的动作 */
export type ModelRowAction = 'default' | 'toggle' | 'delete'

/** 空态与统计文案提到模块级，避免每次渲染重建 */
const EMPTY_MODELS = (
  <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="该通道下还没有模型，点击「新增模型」开始配置。" />
)
const showTotal = (total: number) => `共 ${total} 条`

/** 行内菜单：与后端的默认模型保护口径一致，不可执行的动作直接置灰 */
function rowMenuItems(model: AiModel, channelStatus: EnabledStatus): NonNullable<MenuProps['items']> {
  const textOutput = hasTextOutput(model.outputModalities)
  const enabled = model.status === EnabledStatus.Enabled
  return [
    {
      key: 'default',
      label: '设为默认',
      disabled: model.isDefault || !enabled || channelStatus !== EnabledStatus.Enabled || !textOutput,
    },
    {
      key: 'toggle',
      label: enabled ? '停用模型' : '启用模型',
      disabled: enabled && model.isDefault,
    },
    { type: 'divider' },
    {
      key: 'delete',
      label: '删除模型',
      danger: true,
      disabled: model.isDefault,
    },
  ]
}

interface ModelTableProps {
  models: AiModel[]
  total: number
  page: number
  size: number
  loading: boolean
  /** 所属通道状态：决定「设为默认」是否可用 */
  channelStatus: EnabledStatus
  onPageChange: (page: number, size: number) => void
  onEdit: (model: AiModel) => void
  onTest: (model: AiModel) => void
  onAction: (action: ModelRowAction, model: AiModel) => void
}

/** 通道下的模型清单：模态、温度 / 最大输出与行内操作 */
export default function ModelTable({
  models,
  total,
  page,
  size,
  loading,
  channelStatus,
  onPageChange,
  onEdit,
  onTest,
  onAction,
}: ModelTableProps) {
  const columns: TableProps<AiModel>['columns'] = [
    {
      title: '模型',
      key: 'model',
      render: (_, record) => {
        const extCount = countExtParams(record.extParams)
        return (
          <div>
            <div style={{ fontSize: 13.5, fontWeight: 600 }}>{record.displayName}</div>
            <Typography.Text
              type="secondary"
              style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12 }}
            >
              {record.modelKey}
            </Typography.Text>
            <Flex gap={4} wrap style={{ marginTop: 4 }}>
              {record.isDefault ? <Tag color="processing">默认</Tag> : null}
              <Tag color={ENABLED_STATUS_COLORS[record.status]}>
                {ENABLED_STATUS_LABELS[record.status]}
              </Tag>
              {extCount > 0 ? <Tag>扩展 {extCount}</Tag> : null}
            </Flex>
          </div>
        )
      },
    },
    {
      title: '模态（输入 → 输出）',
      key: 'modalities',
      render: (_, record) => (
        <Flex align="center" gap={4} wrap>
          {record.inputModalities.map((modality: Modality) => (
            <Tag key={`in-${modality}`}>{MODALITY_LABELS[modality]}</Tag>
          ))}
          <Typography.Text type="secondary">→</Typography.Text>
          {record.outputModalities.map((modality: Modality) => (
            <Tag key={`out-${modality}`}>{MODALITY_LABELS[modality]}</Tag>
          ))}
        </Flex>
      ),
    },
    {
      title: '温度 / 最大输出',
      key: 'params',
      render: (_, record) =>
        hasTextOutput(record.outputModalities)
          ? `${record.temperature.toFixed(2)} / ${formatMaxTokens(record.maxTokens)}`
          : '—',
    },
    {
      title: '最大上下文',
      key: 'contextWindowTokens',
      render: (_, record) => formatContextWindowTokens(record.contextWindowTokens),
    },
    {
      title: '操作',
      key: 'action',
      width: 190,
      render: (_, record) => {
        const textOutput = hasTextOutput(record.outputModalities)
        return (
          <Space size={0}>
            <Button type="link" size="small" onClick={() => onEdit(record)}>
              编辑
            </Button>
            <Tooltip title={textOutput ? '' : '仅文本输出模型可测试'}>
              <Button type="link" size="small" disabled={!textOutput} onClick={() => onTest(record)}>
                测试
              </Button>
            </Tooltip>
            <Dropdown
              trigger={['click']}
              menu={{
                items: rowMenuItems(record, channelStatus),
                onClick: ({ key }) => onAction(key as ModelRowAction, record),
              }}
            >
              <Button type="link" size="small">
                更多 <DownOutlined />
              </Button>
            </Dropdown>
          </Space>
        )
      },
    },
  ]

  return (
    <Table<AiModel>
      rowKey="id"
      columns={columns}
      dataSource={models}
      loading={loading}
      locale={{ emptyText: EMPTY_MODELS }}
      pagination={{
        current: page,
        pageSize: size,
        total,
        showSizeChanger: true,
        showTotal,
        onChange: onPageChange,
      }}
    />
  )
}
