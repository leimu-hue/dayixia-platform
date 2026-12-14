import { Flex, Typography } from 'antd'

/** 下拉项携带的模型信息 */
export interface AgentModelOptionData {
  modelName?: string
  channelName?: string
}

/**
 * 模型下拉项：模型名靠左，所属通道用灰字靠右，避免同名模型选错。
 *
 * <p>选中态直接使用带通道名的字符串标签，搜索也按该标签匹配。
 */
export default function ModelOptionLabel({ data }: { data: AgentModelOptionData }) {
  return (
    <Flex align="center" justify="space-between" gap={12}>
      <span>{data.modelName}</span>
      {data.channelName ? (
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
          {data.channelName}
        </Typography.Text>
      ) : null}
    </Flex>
  )
}
