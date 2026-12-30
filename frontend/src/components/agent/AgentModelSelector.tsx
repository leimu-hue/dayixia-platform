import { ProFormSelect } from '@ant-design/pro-components'
import { Button, Space, Tag, Typography } from 'antd'
import { useState } from 'react'
import type { AgentModelRef } from '@/api/types/agent'
import ModelOptionLabel, { type AgentModelOptionData } from '@/components/agent/ModelOptionLabel'
import ModelPickerModal from '@/components/agent/ModelPickerModal'

interface AgentModelSelectorProps {
  models: AgentModelRef[]
  /** 模型集合变化后回写父级状态，并按需清理已失效的默认模型 */
  onChange: (models: AgentModelRef[]) => void
  placeholder?: string
}

/** 智能体表单的模型区：已绑定标签、选择弹窗入口与默认模型下拉 */
export default function AgentModelSelector({
  models,
  onChange,
  placeholder,
}: AgentModelSelectorProps) {
  const [pickerOpen, setPickerOpen] = useState(false)

  return (
    <>
      <Space wrap style={{ marginBottom: 8 }}>
        <Typography.Text strong>已绑定模型</Typography.Text>
        <Tag color="blue">已选 {models.length} 个</Tag>
        <Button size="small" onClick={() => setPickerOpen(true)}>
          选择模型
        </Button>
        {models.length > 0 ? (
          <Button size="small" type="text" onClick={() => onChange([])}>
            清空
          </Button>
        ) : null}
      </Space>
      <div style={{ marginBottom: 16 }}>
        {models.length === 0 ? (
          <Typography.Text type="secondary">未绑定模型；至少选择一个模型。</Typography.Text>
        ) : (
          models.map((model) => (
            <Tag
              key={model.modelId}
              color="geekblue"
              closable
              onClose={() =>
                onChange(models.filter((item) => item.modelId !== model.modelId))
              }
              style={{ marginBottom: 4 }}
            >
              {model.modelName} · {model.channelName}
            </Tag>
          ))
        )}
      </div>
      <ProFormSelect
        name="defaultModelId"
        label="默认模型"
        options={models.map((model) => ({
          value: model.modelId,
          label: `${model.modelName} · ${model.channelName}`,
          modelName: model.modelName,
          channelName: model.channelName,
        }))}
        allowClear={false}
        disabled={models.length === 0}
        {...(placeholder ? { placeholder } : {})}
        rules={[{ required: true, message: '请选择默认模型' }]}
        extra="默认模型必须属于已绑定模型集合。"
        fieldProps={{
          optionFilterProp: 'label',
          optionRender: (option) => (
            <ModelOptionLabel data={option.data as AgentModelOptionData} />
          ),
        }}
      />
      {pickerOpen ? (
        <ModelPickerModal
          value={models}
          onCancel={() => setPickerOpen(false)}
          onOk={(next) => {
            onChange(next)
            setPickerOpen(false)
          }}
        />
      ) : null}
    </>
  )
}
