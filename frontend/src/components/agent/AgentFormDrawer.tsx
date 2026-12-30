import {
  DrawerForm,
  ProFormDigit,
  ProFormSelect,
  ProFormText,
  ProFormTextArea,
  type ProFormInstance,
} from '@ant-design/pro-components'
import { App, Divider, Typography } from 'antd'
import { useRef, useState } from 'react'
import { createAgent } from '@/api/agent'
import { apiErrorMessage } from '@/api/errors'
import type { AgentCreatePayload, AgentDetail, AgentModelRef, AgentSkill } from '@/api/types/agent'
import AgentCapabilitiesEditor from '@/components/agent/AgentCapabilitiesEditor'
import AgentModelSelector from '@/components/agent/AgentModelSelector'
import {
  clearUnboundDefaultModel,
  modelsValidationError,
  questionsValidationError,
} from '@/components/agent/agentRules'
import { AGENT_ICONS } from '@/components/agent/constants'
import { splitQuestions } from '@/components/agent/questions'

interface AgentFormValues {
  name: string
  icon: string
  description: string
  sort: number
  systemPrompt: string
  welcomeMessage: string
  questionsText: string
  defaultModelId: number
}

interface AgentFormDrawerProps {
  onClose: () => void
  /** 创建成功：调用方负责关闭抽屉并跳转详情 */
  onSaved: (agent: AgentDetail) => void
}

/** 新建智能体：一次提交基本信息、提示词、模型与能力挂载 */
export default function AgentFormDrawer({ onClose, onSaved }: AgentFormDrawerProps) {
  const { message } = App.useApp()
  const [models, setModels] = useState<AgentModelRef[]>([])
  const [skills, setSkills] = useState<AgentSkill[]>([])
  const [toolKeys, setToolKeys] = useState<string[]>([])
  const formRef = useRef<ProFormInstance<AgentFormValues> | undefined>(undefined)

  /** 模型集合变化后，默认模型若已被移出集合就一并清掉，避免提交非法组合 */
  const replaceModels = (next: AgentModelRef[]) => {
    setModels(next)
    clearUnboundDefaultModel(
      next,
      () => formRef.current?.getFieldValue('defaultModelId') as number | undefined,
      () => formRef.current?.setFieldValue('defaultModelId', undefined),
    )
  }

  const handleFinish = async (values: AgentFormValues) => {
    const questions = splitQuestions(values.questionsText)
    const questionsError = questionsValidationError(questions)
    if (questionsError) {
      message.error(questionsError)
      return false
    }
    const modelsError = modelsValidationError(models, values.defaultModelId)
    if (modelsError) {
      message.error(modelsError)
      return false
    }
    const payload: AgentCreatePayload = {
      name: values.name.trim(),
      description: values.description ?? '',
      icon: values.icon ?? AGENT_ICONS[0].value,
      systemPrompt: values.systemPrompt,
      modelIds: models.map((model) => model.modelId),
      defaultModelId: values.defaultModelId,
      skillIds: skills.map((skill) => skill.id),
      toolKeys,
      welcomeMessage: values.welcomeMessage ?? '',
      suggestedQuestions: questions,
      sort: values.sort ?? 0,
    }
    try {
      const created = await createAgent(payload)
      message.success('智能体已创建')
      onSaved(created)
      return true
    } catch (error) {
      message.error(apiErrorMessage(error))
      return false
    }
  }

  return (
    <DrawerForm<AgentFormValues>
      open
      formRef={formRef}
      title="新建智能体"
      size={760}
      layout="vertical"
      initialValues={{
        name: '',
        icon: AGENT_ICONS[0].value,
        description: '',
        sort: 0,
        systemPrompt: '',
        welcomeMessage: '',
        questionsText: '',
        defaultModelId: undefined,
      }}
      submitter={{
        searchConfig: { submitText: '创建智能体', resetText: '取消' },
        resetButtonProps: { onClick: onClose },
      }}
      onOpenChange={(open) => {
        if (!open) onClose()
      }}
      onFinish={handleFinish}
    >
      <Typography.Title level={5} style={{ marginTop: 0 }}>
        基本信息
      </Typography.Title>
      <ProFormText
        name="name"
        label="名称"
        placeholder="如：代码助手"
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
        extra="预设图标或 emoji；本期不做图片上传。"
      />
      <ProFormTextArea
        name="description"
        label="简介"
        placeholder="一句话说明这个智能体能做什么"
        fieldProps={{ maxLength: 512, rows: 2 }}
        extra="0–512 字符，用于列表展示。"
      />
      <ProFormDigit
        name="sort"
        label="排序值"
        min={0}
        max={9999}
        extra="0–9999，升序展示。"
      />

      <Divider />
      <Typography.Title level={5} style={{ marginTop: 0 }}>
        提示词
      </Typography.Title>
      <ProFormTextArea
        name="systemPrompt"
        label="系统提示词"
        placeholder="定义角色、边界与输出要求"
        fieldProps={{ rows: 4 }}
        rules={[{ required: true, message: '请输入系统提示词' }]}
        extra="必填，UTF-8 下不超过 16 KB。"
      />
      <ProFormTextArea
        name="welcomeMessage"
        label="欢迎语"
        placeholder="用户打开对话时看到的第一句话"
        fieldProps={{ maxLength: 2048, rows: 2 }}
        extra="0–2048 字符。"
      />
      <ProFormTextArea
        name="questionsText"
        label="推荐问题"
        placeholder="每行一条，最多 6 条"
        fieldProps={{ rows: 3 }}
        extra="每行一条，最多 6 条，每条 200 字符以内。"
      />

      <Divider />
      <Typography.Title level={5} style={{ marginTop: 0 }}>
        模型
      </Typography.Title>
      <AgentModelSelector
        models={models}
        onChange={replaceModels}
        placeholder="从已绑定模型中选择一个默认模型"
      />

      <Divider />
      <Typography.Title level={5} style={{ marginTop: 0 }}>
        能力挂载
      </Typography.Title>
      <AgentCapabilitiesEditor
        skills={skills}
        onSkillsChange={setSkills}
        toolKeys={toolKeys}
        onToolKeysChange={setToolKeys}
      />
    </DrawerForm>
  )
}
