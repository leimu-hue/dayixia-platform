import {
  ProForm,
  ProFormDigit,
  ProFormSelect,
  ProFormText,
  ProFormTextArea,
  type ProFormInstance,
} from '@ant-design/pro-components'
import { App, Button, Drawer, Space, Tabs, Tag, Typography } from 'antd'
import { useRef, useState } from 'react'
import {
  updateAgentBasic,
  updateAgentCapabilities,
  updateAgentModels,
  updateAgentPrompt,
} from '@/api/agent'
import { apiErrorMessage } from '@/api/client'
import type { AgentDetail, AgentModelRef, AgentSkill } from '@/api/types/agent'
import AgentCapabilitiesEditor from '@/components/agent/AgentCapabilitiesEditor'
import { AGENT_ICONS } from '@/components/agent/constants'
import ModelOptionLabel, { type AgentModelOptionData } from '@/components/agent/ModelOptionLabel'
import ModelPickerModal from '@/components/agent/ModelPickerModal'
import { joinQuestions, splitQuestions } from '@/components/agent/questions'

interface AgentEditDrawerProps {
  agent: AgentDetail
  onClose: () => void
  onSaved: (agent: AgentDetail) => void
}

interface BasicValues {
  name: string
  icon: string
  description: string
  sort: number
}

interface PromptValues {
  systemPrompt: string
  welcomeMessage: string
  questionsText: string
}

interface ModelsValues {
  defaultModelId: number
}

/**
 * 分段编辑智能体：基本信息 / 提示词 / 模型 / 能力四段各自保存，只提交当前段。
 *
 * <p>新增能力段时只加一个 Tab 与一个新接口，不改已有段的请求体。
 */
export default function AgentEditDrawer({ agent, onClose, onSaved }: AgentEditDrawerProps) {
  const { message } = App.useApp()
  const [models, setModels] = useState<AgentModelRef[]>(
    agent.models.map((model) => ({
      modelId: model.modelId,
      modelName: model.modelName,
      channelName: model.channelName,
    })),
  )
  const [modelPickerOpen, setModelPickerOpen] = useState(false)
  const [skills, setSkills] = useState<AgentSkill[]>(agent.skills)
  const [toolKeys, setToolKeys] = useState<string[]>(agent.toolKeys)
  const [capabilitySaving, setCapabilitySaving] = useState(false)
  const modelsFormRef = useRef<ProFormInstance<ModelsValues> | undefined>(undefined)

  const submitter = { searchConfig: { submitText: '保存本节' }, resetButtonProps: false as const }

  /** 模型集合变化后，默认模型若已被移出集合就一并清掉，避免提交非法组合 */
  const replaceModels = (next: AgentModelRef[]) => {
    setModels(next)
    const currentDefault = modelsFormRef.current?.getFieldValue('defaultModelId') as
      | number
      | undefined
    if (currentDefault !== undefined && !next.some((model) => model.modelId === currentDefault)) {
      modelsFormRef.current?.setFieldValue('defaultModelId', undefined)
    }
  }

  const saveBasic = async (values: BasicValues) => {
    try {
      const updated = await updateAgentBasic(agent.id, {
        name: values.name.trim(),
        description: values.description ?? '',
        icon: values.icon ?? '',
        sort: values.sort ?? 0,
      })
      message.success('基本信息已保存')
      onSaved(updated)
      return true
    } catch (error) {
      message.error(apiErrorMessage(error))
      return false
    }
  }

  const savePrompt = async (values: PromptValues) => {
    const questions = splitQuestions(values.questionsText)
    if (questions.length > 6) {
      message.error('推荐问题最多 6 条')
      return false
    }
    try {
      const updated = await updateAgentPrompt(agent.id, {
        systemPrompt: values.systemPrompt,
        welcomeMessage: values.welcomeMessage ?? '',
        suggestedQuestions: questions,
      })
      message.success('提示词已保存')
      onSaved(updated)
      return true
    } catch (error) {
      message.error(apiErrorMessage(error))
      return false
    }
  }

  const saveModels = async (values: ModelsValues) => {
    if (models.length === 0) {
      message.error('请至少选择一个模型')
      return false
    }
    if (!models.some((model) => model.modelId === values.defaultModelId)) {
      message.error('默认模型必须属于已绑定模型集合')
      return false
    }
    try {
      const updated = await updateAgentModels(agent.id, {
        modelIds: models.map((model) => model.modelId),
        defaultModelId: values.defaultModelId,
      })
      message.success('模型已保存')
      onSaved(updated)
      return true
    } catch (error) {
      message.error(apiErrorMessage(error))
      return false
    }
  }

  const saveCapabilities = async () => {
    setCapabilitySaving(true)
    try {
      const updated = await updateAgentCapabilities(agent.id, {
        skillIds: skills.map((skill) => skill.id),
        toolKeys,
      })
      message.success('能力挂载已保存')
      onSaved(updated)
    } catch (error) {
      message.error(apiErrorMessage(error))
    } finally {
      setCapabilitySaving(false)
    }
  }

  return (
    <Drawer open title="编辑智能体" size={760} onClose={onClose}>
      <Tabs
        items={[
          {
            key: 'basic',
            label: '基本信息',
            children: (
              <ProForm<BasicValues>
                layout="vertical"
                initialValues={{
                  name: agent.name,
                  icon: agent.icon || AGENT_ICONS[0].value,
                  description: agent.description,
                  sort: agent.sort,
                }}
                submitter={submitter}
                onFinish={saveBasic}
              >
                <ProFormText
                  name="name"
                  label="名称"
                  fieldProps={{ maxLength: 64, autoComplete: 'off' }}
                  rules={[
                    { required: true, whitespace: true, message: '请输入智能体名称' },
                    { max: 64, message: '名称不能超过 64 个字符' },
                  ]}
                />
                <ProFormSelect
                  name="icon"
                  label="图标"
                  options={AGENT_ICONS.map((icon) => ({ label: icon.label, value: icon.value }))}
                  allowClear={false}
                />
                <ProFormTextArea
                  name="description"
                  label="简介"
                  fieldProps={{ maxLength: 512, rows: 2 }}
                  extra="0–512 字符。"
                />
                <ProFormDigit name="sort" label="排序值" min={0} max={9999} />
              </ProForm>
            ),
          },
          {
            key: 'prompt',
            label: '提示词',
            children: (
              <ProForm<PromptValues>
                layout="vertical"
                initialValues={{
                  systemPrompt: agent.systemPrompt,
                  welcomeMessage: agent.welcomeMessage,
                  questionsText: joinQuestions(agent.suggestedQuestions),
                }}
                submitter={submitter}
                onFinish={savePrompt}
              >
                <ProFormTextArea
                  name="systemPrompt"
                  label="系统提示词"
                  fieldProps={{ rows: 8 }}
                  rules={[{ required: true, message: '请输入系统提示词' }]}
                  extra="必填，UTF-8 下不超过 16 KB。"
                />
                <ProFormTextArea
                  name="welcomeMessage"
                  label="欢迎语"
                  fieldProps={{ maxLength: 2048, rows: 2 }}
                />
                <ProFormTextArea
                  name="questionsText"
                  label="推荐问题"
                  fieldProps={{ rows: 3 }}
                  extra="每行一条，最多 6 条，每条 200 字符以内。"
                />
              </ProForm>
            ),
          },
          {
            key: 'models',
            label: '模型',
            children: (
              <ProForm<ModelsValues>
                formRef={modelsFormRef}
                layout="vertical"
                initialValues={{
                  defaultModelId: agent.modelId,
                }}
                submitter={submitter}
                onFinish={saveModels}
              >
                <Space wrap style={{ marginBottom: 8 }}>
                  <Typography.Text strong>已绑定模型</Typography.Text>
                  <Tag color="blue">已选 {models.length} 个</Tag>
                  <Button size="small" onClick={() => setModelPickerOpen(true)}>
                    选择模型
                  </Button>
                  {models.length > 0 ? (
                    <Button size="small" type="text" onClick={() => replaceModels([])}>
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
                          replaceModels(models.filter((item) => item.modelId !== model.modelId))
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
                  rules={[{ required: true, message: '请选择默认模型' }]}
                  extra="默认模型必须属于已绑定模型集合。"
                  fieldProps={{
                    optionFilterProp: 'label',
                    optionRender: (option) => (
                      <ModelOptionLabel data={option.data as AgentModelOptionData} />
                    ),
                  }}
                />
                {modelPickerOpen ? (
                  <ModelPickerModal
                    value={models}
                    onCancel={() => setModelPickerOpen(false)}
                    onOk={(next) => {
                      replaceModels(next)
                      setModelPickerOpen(false)
                    }}
                  />
                ) : null}
              </ProForm>
            ),
          },
          {
            key: 'capabilities',
            label: '能力',
            children: (
              <>
                <AgentCapabilitiesEditor
                  skills={skills}
                  onSkillsChange={setSkills}
                  toolKeys={toolKeys}
                  onToolKeysChange={setToolKeys}
                />
                <Typography.Paragraph type="secondary" style={{ marginTop: 16 }}>
                  保存后整体替换技能与工具挂载；只提交本节，不影响模型与基础信息。
                </Typography.Paragraph>
                <Button type="primary" loading={capabilitySaving} onClick={() => void saveCapabilities()}>
                  保存本节
                </Button>
              </>
            ),
          },
        ]}
      />
    </Drawer>
  )
}
