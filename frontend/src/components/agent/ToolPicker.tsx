import { Alert, Button, Card, Checkbox, Flex, Space, Tag, Typography } from 'antd'
import { apiErrorMessage } from '@/api/client'
import type { AgentToolGroup } from '@/api/types/agent'

interface ToolPickerProps {
  groups: AgentToolGroup[]
  loading: boolean
  error: Error | null
  onRetry: () => void
  value: string[]
  onChange: (toolKeys: string[]) => void
}

/**
 * 工具选择：组是挂载最小单位。
 *
 * <p>单工具组直接用一个勾选项展示，不再套「整组选择」；多工具组只保留一个整组勾选项，
 * 组内工具作为说明列出，避免出现两层重复勾选。
 */
export default function ToolPicker({ groups, loading, error, onRetry, value, onChange }: ToolPickerProps) {
  if (error) {
    return (
      <Alert
        type="error"
        showIcon
        title="工具目录加载失败"
        description={apiErrorMessage(error)}
        action={
          <Button size="small" onClick={onRetry}>
            重试
          </Button>
        }
      />
    )
  }
  if (!loading && groups.length === 0) {
    return <Typography.Text type="secondary">暂无可选工具</Typography.Text>
  }

  // 已选键通常是几十个，用 Set 查表避免每组、每个工具都线性扫一遍
  const selected = new Set(value)
  const toggleGroup = (group: AgentToolGroup, checked: boolean) => {
    const names = group.tools.map((tool) => tool.name)
    const groupNames = new Set(names)
    const others = value.filter((name) => !groupNames.has(name))
    onChange(checked ? [...others, ...names] : others)
  }
  const isChecked = (group: AgentToolGroup) =>
    group.tools.every((tool) => selected.has(tool.name))

  const singleGroups = groups.filter((group) => group.tools.length === 1)
  const multiGroups = groups.filter((group) => group.tools.length > 1)

  return (
    <Flex vertical gap={10}>
      {singleGroups.map((group) => {
        const tool = group.tools[0]
        if (!tool) return null
        const sandbox = group.requiresSandbox
        return (
          <Checkbox
            key={group.group}
            checked={isChecked(group)}
            disabled={sandbox}
            onChange={(event) => toggleGroup(group, event.target.checked)}
          >
            <Space wrap>
              <Typography.Text code>{tool.name}</Typography.Text>
              <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                {tool.description}
              </Typography.Text>
              {sandbox ? <Tag color="orange">需沙箱</Tag> : null}
            </Space>
          </Checkbox>
        )
      })}
      {multiGroups.map((group) => {
        const sandbox = group.requiresSandbox
        return (
          <Card
            key={group.group}
            size="small"
            title={
              <Space wrap>
                <Typography.Text strong>{group.description || group.group}</Typography.Text>
                <Tag>{group.group}</Tag>
                {sandbox ? <Tag color="orange">需沙箱</Tag> : null}
              </Space>
            }
          >
            <Checkbox
              checked={isChecked(group)}
              disabled={sandbox}
              onChange={(event) => toggleGroup(group, event.target.checked)}
            >
              整组挂载（{group.tools.length} 个工具）
            </Checkbox>
            <Flex vertical gap={4} style={{ marginTop: 8, paddingLeft: 24 }}>
              {group.tools.map((tool) => (
                <Space key={tool.name} wrap>
                  <Typography.Text code>{tool.name}</Typography.Text>
                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                    {tool.description}
                  </Typography.Text>
                </Space>
              ))}
            </Flex>
          </Card>
        )
      })}
    </Flex>
  )
}
