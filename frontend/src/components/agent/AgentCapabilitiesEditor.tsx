import { useQuery } from '@tanstack/react-query'
import { cacheKey } from '@/api/cache/cacheConstant'
import { Button, Empty, Flex, Segmented, Space, Tag, Typography } from 'antd'
import { useState } from 'react'
import { fetchToolCatalog } from '@/api/agent'
import type { AgentSkill } from '@/api/types/agent'
import SkillPickerModal from '@/components/agent/SkillPickerModal'
import ToolPicker from '@/components/agent/ToolPicker'
import styles from '@/components/agent/AgentCapabilitiesEditor.module.css'

interface AgentCapabilitiesEditorProps {
  skills: AgentSkill[]
  onSkillsChange: (skills: AgentSkill[]) => void
  toolKeys: string[]
  onToolKeysChange: (toolKeys: string[]) => void
  disabled?: boolean
}

type CapabilityScope = 'skills' | 'tools'

const SCOPE = {
  Skills: 'skills',
  Tools: 'tools',
} as const

/** 工具目录来自代码注册表，很少变；抽屉反复开关时不必每次重拉 */
const TOOL_CATALOG_STALE_TIME = 5 * 60 * 1000

/**
 * 能力挂载编辑：技能与工具分成两个视图，各自滚动，避免任一集合变多后表单过长。
 *
 * <p>技能从服务端分页选择；工具按组整组勾选；两者都允许为空。
 */
export default function AgentCapabilitiesEditor({
  skills,
  onSkillsChange,
  toolKeys,
  onToolKeysChange,
  disabled = false,
}: AgentCapabilitiesEditorProps) {
  const { pane, sectionHead } = styles
  const [scope, setScope] = useState<CapabilityScope>(SCOPE.Skills)
  const [pickerOpen, setPickerOpen] = useState(false)
  const toolsQuery = useQuery({
    queryKey: cacheKey.tools,
    queryFn: fetchToolCatalog,
    staleTime: TOOL_CATALOG_STALE_TIME,
  })
  const groups = toolsQuery.data ?? []

  const skillPane = (
    <>
      <div className={sectionHead}>
        <Button size="small" disabled={disabled} onClick={() => setPickerOpen(true)}>
          选择技能
        </Button>
        {skills.length > 0 ? (
          <Button size="small" type="text" disabled={disabled} onClick={() => onSkillsChange([])}>
            清空
          </Button>
        ) : null}
        <Tag color="blue">已选 {skills.length} 个</Tag>
      </div>
      <div className={pane}>
        {skills.length === 0 ? (
          <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="未挂载技能；允许不挂载。" />
        ) : (
          <Flex wrap gap={4}>
            {skills.map((skill) => (
              <Tag
                key={skill.id}
                color="geekblue"
                closable={!disabled}
                onClose={() => onSkillsChange(skills.filter((item) => item.id !== skill.id))}
              >
                {skill.name}
              </Tag>
            ))}
          </Flex>
        )}
      </div>
    </>
  )

  const toolPane = (
    <div className={pane}>
      <ToolPicker
        groups={groups}
        loading={toolsQuery.isLoading}
        error={toolsQuery.error}
        onRetry={() => void toolsQuery.refetch()}
        value={toolKeys}
        onChange={onToolKeysChange}
      />
    </div>
  )

  return (
    <Flex vertical gap={12}>
      <Space wrap>
        <Segmented<CapabilityScope>
          value={scope}
          onChange={setScope}
          options={[
            { label: `技能 ${skills.length}`, value: SCOPE.Skills },
            { label: `工具 ${toolKeys.length}`, value: SCOPE.Tools },
          ]}
        />
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
          {scope === SCOPE.Skills
            ? '技能可多选；未挂载时允许为空。'
            : '工具按组挂载；同组工具必须一起选择。'}
        </Typography.Text>
      </Space>
      {scope === SCOPE.Skills ? skillPane : toolPane}
      {pickerOpen ? (
        <SkillPickerModal
          value={skills}
          onCancel={() => setPickerOpen(false)}
          onOk={(next) => {
            onSkillsChange(next)
            setPickerOpen(false)
          }}
        />
      ) : null}
    </Flex>
  )
}
