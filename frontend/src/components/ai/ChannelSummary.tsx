import { Button, Flex, Popconfirm, Space, Typography } from 'antd'
import type { AiChannel } from '@/api/types/ai'
import { EnabledStatus } from '@/api/types/common'
import { PROTOCOL_LABELS } from '@/components/ai/constants'
import { countExtParams } from '@/components/common/form/extParams'

interface ChannelSummaryProps {
  channel: AiChannel
  /** 启停请求进行中，按钮转 loading */
  pending: boolean
  onEdit: () => void
  onToggle: (nextStatus: EnabledStatus) => void
}

/** 通道概览：名称、品牌/协议/基址/脱敏密钥/扩展参数与启停操作 */
export default function ChannelSummary({
  channel,
  pending,
  onEdit,
  onToggle,
}: ChannelSummaryProps) {
  const enabled = channel.status === EnabledStatus.Enabled
  const extCount = countExtParams(channel.extParams)

  return (
    <Flex
      className="border-b border-border-secondary p-4"
      justify="space-between"
      align="flex-start"
      gap={16}
      wrap
    >
      <div>
        <Typography.Title level={5} className="m-0">
          {channel.name}
        </Typography.Title>
        <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs text-fg-secondary">
          <span>
            品牌 <Typography.Text strong>{channel.brand}</Typography.Text>
          </span>
          <span>
            协议 <Typography.Text strong>{PROTOCOL_LABELS[channel.protocol]}</Typography.Text>
          </span>
          <span>
            Base URL <Typography.Text code>{channel.baseUrl}</Typography.Text>
          </span>
          <span>
            密钥{' '}
            <Typography.Text code>
              {channel.apiKeyConfigured ? channel.apiKeyMasked : '未配置'}
            </Typography.Text>
          </span>
          <span>
            扩展参数 <Typography.Text strong>{extCount > 0 ? `${extCount} 项` : '无'}</Typography.Text>
          </span>
        </div>
      </div>
      <Space size={8} wrap>
        <Button size="small" onClick={onEdit}>
          编辑通道
        </Button>
        <Popconfirm
          title={enabled ? '确认停用该通道？' : '确认启用该通道？'}
          description={enabled ? '停用后其下模型不可用。' : '启用后其下模型恢复可用。'}
          okText="确认"
          cancelText="取消"
          onConfirm={() =>
            onToggle(enabled ? EnabledStatus.Disabled : EnabledStatus.Enabled)
          }
        >
          <Button size="small" danger={enabled} loading={pending}>
            {enabled ? '停用通道' : '启用通道'}
          </Button>
        </Popconfirm>
      </Space>
    </Flex>
  )
}
