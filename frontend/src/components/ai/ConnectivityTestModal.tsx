import { Alert, Badge, Button, Descriptions, Flex, Modal, Spin, Typography, theme } from 'antd'
import { apiErrorMessage } from '@/api/client'
import type { AiChannel, AiModel, ModelTestResult } from '@/api/types/ai'
import { CONNECTIVITY_LABELS, MONO_FONT_FAMILY } from '@/components/ai/constants'

interface ConnectivityTestModalProps {
  model: AiModel
  channel: AiChannel
  pending: boolean
  result: ModelTestResult | null
  error: Error | null
  onRetest: () => void
  onClose: () => void
}

/** 连通性测试结果：只做即时展示，不落库；失败原因按后端返回文案展示 */
export default function ConnectivityTestModal({
  model,
  channel,
  pending,
  result,
  error,
  onRetest,
  onClose,
}: ConnectivityTestModalProps) {
  const { token } = theme.useToken()

  const renderBody = () => {
    if (pending) {
      return (
        <Flex vertical gap={12}>
          <Flex align="center" gap={10} style={{ fontSize: 15, fontWeight: 600 }}>
            <Spin size="small" />
            正在发起最小对话请求…
          </Flex>
          <Typography.Text type="secondary">单次请求总超时 10 秒，不重试。</Typography.Text>
        </Flex>
      )
    }
    if (error) {
      return <Alert type="error" showIcon title="测试未完成" description={apiErrorMessage(error)} />
    }
    if (!result) return null
    return (
      <Flex vertical gap={12}>
        <Flex align="center" gap={10} style={{ fontSize: 15, fontWeight: 600 }}>
          <Badge status={result.success ? 'success' : 'error'} />
          {result.success ? '测试通过' : '测试失败'}
        </Flex>
        <Descriptions
          column={1}
          size="small"
          colon={false}
          items={[
            {
              key: 'category',
              label: '结果分类',
              children: `${CONNECTIVITY_LABELS[result.category]}（${result.category}）`,
            },
            { key: 'latency', label: '耗时', children: `${result.latencyMs} ms` },
            {
              key: 'request',
              label: '请求',
              children: (
                <Typography.Text code>
                  POST {channel.baseUrl}/chat/completions
                </Typography.Text>
              ),
            },
            {
              key: 'model',
              label: '模型标识',
              children: <Typography.Text code>{model.modelKey}</Typography.Text>,
            },
          ]}
        />
        <div
          style={{
            padding: '8px 12px',
            borderRadius: token.borderRadius,
            background: token.colorFillQuaternary,
            fontFamily: MONO_FONT_FAMILY,
            fontSize: 12,
            color: token.colorTextSecondary,
            wordBreak: 'break-all',
          }}
        >
          {result.detail}
        </div>
        <Typography.Text type="secondary">
          测试结果不落库，仅用于确认当前配置能否调通。
        </Typography.Text>
      </Flex>
    )
  }

  return (
    <Modal
      open
      title={`连通性测试 · ${model.displayName}`}
      width={520}
      mask={{ closable: false }}
      onCancel={onClose}
      footer={[
        <Button key="close" onClick={onClose}>
          关闭
        </Button>,
        <Button key="retest" type="primary" loading={pending} onClick={onRetest}>
          重新测试
        </Button>,
      ]}
    >
      {renderBody()}
    </Modal>
  )
}
