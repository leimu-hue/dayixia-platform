import { useMutation, useQuery } from '@tanstack/react-query'
import { Alert, App, Button, Flex, Modal, Select, Typography } from 'antd'
import { useState } from 'react'
import { cacheKey } from '@/api/cache/cacheConstant'
import { fetchAgents } from '@/api/agent'
import { setChannelAccountAgentBinding } from '@/api/channel'
import { apiErrorMessage } from '@/api/client'
import type { ChannelAccount, ChannelAccountBindingPayload } from '@/api/types/channel'
import { EnabledStatus } from '@/api/types/common'
import { AGENT_OPTION_PAGE_SIZE } from '@/components/channel/constants'

/** 解绑在界面上是一个「不绑定」选项，用哨兵字符串和智能体 ID 区分 */
type BindingSelection = number | 'none'

interface AgentBindingModalProps {
  account: ChannelAccount
  /** 渠道类型展示名：标题区说明当前账号属于哪个渠道 */
  typeLabel: string
  onClose: () => void
  /** 绑定或解绑成功：调用方负责关闭弹窗并刷新列表 */
  onSaved: () => void
}

/** 设置渠道账号的智能体绑定：一个账号同时只绑定一个智能体 */
export default function AgentBindingModal({
  account,
  typeLabel,
  onClose,
  onSaved,
}: AgentBindingModalProps) {
  const { message } = App.useApp()
  const enabled = account.status === EnabledStatus.Enabled
  const currentAgentId = account.boundAgentId
  const [selected, setSelected] = useState<BindingSelection>(currentAgentId ?? 'none')

  const agentsQuery = useQuery({
    queryKey: cacheKey.agentBindingOptions,
    queryFn: () =>
      fetchAgents({ page: 1, size: AGENT_OPTION_PAGE_SIZE, status: EnabledStatus.Enabled }),
  })

  const bindingMutation = useMutation({
    mutationFn: (payload: ChannelAccountBindingPayload) =>
      setChannelAccountAgentBinding(account.id, payload),
    onSuccess: (_data, payload) => {
      message.success(payload.bound ? '已绑定智能体' : '已解绑智能体')
      onSaved()
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
    },
  })

  const agents = agentsQuery.data?.list ?? []
  // 当前绑定的智能体可能已停用，不在启用列表里；补一个选项，避免下拉显示成空值
  const currentMissing =
    currentAgentId !== null && !agents.some((agent) => agent.id === currentAgentId)

  const options: { label: string; value: BindingSelection; disabled?: boolean }[] = [
    { label: '不绑定（解绑）', value: 'none' },
    ...(currentMissing
      ? [
          {
            label: `${account.boundAgentName ?? `#${currentAgentId}`}（当前绑定）`,
            value: currentAgentId,
          },
        ]
      : []),
    ...agents.map((agent) => ({
      label: agent.name,
      value: agent.id,
      // 渠道账号停用后只允许解绑，不允许新绑定或改绑
      disabled: !enabled,
    })),
  ]

  const handleSave = () => {
    if (selected === 'none') {
      if (currentAgentId === null) {
        message.info('当前未绑定智能体')
        onClose()
        return
      }
      bindingMutation.mutate({ bound: false })
      return
    }
    if (selected === currentAgentId) {
      message.info('绑定关系未变化')
      onClose()
      return
    }
    if (!enabled) {
      message.warning('渠道账号未启用，只能解绑')
      return
    }
    bindingMutation.mutate({ bound: true, agentId: selected })
  }

  return (
    <Modal
      open
      title="绑定智能体"
      width={520}
      okText="保存绑定"
      cancelText="取消"
      confirmLoading={bindingMutation.isPending}
      onOk={handleSave}
      onCancel={onClose}
    >
      <Flex vertical gap={12}>
        <Alert
          type="info"
          showIcon
          title={`${account.displayName || account.accountKey} · ${account.accountKey} · ${typeLabel}`}
        />
        {!enabled ? (
          <Alert
            type="warning"
            showIcon
            title="渠道账号已停用：只能解绑，不能绑定或改绑。"
          />
        ) : null}
        {agentsQuery.error ? (
          <Alert
            type="error"
            showIcon
            title="智能体列表加载失败"
            description={apiErrorMessage(agentsQuery.error)}
            action={
              <Button size="small" onClick={() => void agentsQuery.refetch()}>
                重试
              </Button>
            }
          />
        ) : null}
        <div>
          <Typography.Text>智能体</Typography.Text>
          <Select<BindingSelection>
            value={selected}
            options={options}
            onChange={setSelected}
            showSearch
            optionFilterProp="label"
            loading={agentsQuery.isLoading}
            style={{ width: '100%', marginTop: 6 }}
            placeholder="选择要绑定的智能体"
            aria-label="选择绑定的智能体"
          />
          <Typography.Paragraph type="secondary" style={{ margin: '6px 0 0', fontSize: 12 }}>
            一个渠道账号同时只绑定一个智能体；选择「不绑定」即解绑。
          </Typography.Paragraph>
        </div>
      </Flex>
    </Modal>
  )
}
