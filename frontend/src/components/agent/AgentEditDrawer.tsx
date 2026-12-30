import { useQuery } from '@tanstack/react-query'
import {
  ProForm,
  ProFormDependency,
  ProFormDigit,
  ProFormSelect,
  ProFormText,
  ProFormTextArea,
  type ProFormInstance,
} from '@ant-design/pro-components'
import { App, Button, Drawer, Tabs, Typography } from 'antd'
import { useRef, useState } from 'react'
import {
  updateAgentBasic,
  updateAgentCapabilities,
  updateAgentCompaction,
  updateAgentModels,
  updateAgentPrompt,
} from '@/api/agent'
import { findModelById } from '@/api/ai'
import { apiErrorMessage } from '@/api/errors'
import {
  CompactionMode,
  CompactionTriggerType,
  type AgentCompactionPayload,
  type AgentDetail,
  type AgentModelRef,
  type AgentSkill,
} from '@/api/types/agent'
import AgentCapabilitiesEditor from '@/components/agent/AgentCapabilitiesEditor'
import AgentModelSelector from '@/components/agent/AgentModelSelector'
import {
  clearUnboundDefaultModel,
  compactionValidationError,
  DEFAULT_COMPACTION_WINDOW_SIZE,
  modelsValidationError,
  questionsValidationError,
} from '@/components/agent/agentRules'
import { formatContextWindowTokens } from '@/components/ai/modelRules'
import { AGENT_ICONS } from '@/components/agent/constants'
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

interface CompactionValues {
  triggerType: string
  triggerValue?: number
  compactionMode: CompactionMode
  windowSize: number
  compactionPrompt: string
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
  const [skills, setSkills] = useState<AgentSkill[]>(agent.skills)
  const [toolKeys, setToolKeys] = useState<string[]>(agent.toolKeys)
  const [capabilitySaving, setCapabilitySaving] = useState(false)
  const modelsFormRef = useRef<ProFormInstance<ModelsValues> | undefined>(undefined)
  const compactionFormRef = useRef<ProFormInstance<CompactionValues> | undefined>(undefined)
  const modelsQuery = useQuery({
    queryKey: ['ai', 'models', 'compaction-context', agent.modelId],
    queryFn: () => findModelById(agent.modelId),
    staleTime: 5 * 60 * 1000,
  })
  const defaultModelContextTokens = modelsQuery.data?.contextWindowTokens ?? null

  const submitter = { searchConfig: { submitText: '保存本节' }, resetButtonProps: false as const }

  /** 模型集合变化后，默认模型若已被移出集合就一并清掉，避免提交非法组合 */
  const replaceModels = (next: AgentModelRef[]) => {
    setModels(next)
    clearUnboundDefaultModel(
      next,
      () => modelsFormRef.current?.getFieldValue('defaultModelId') as number | undefined,
      () => modelsFormRef.current?.setFieldValue('defaultModelId', undefined),
    )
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
    const questionsError = questionsValidationError(questions)
    if (questionsError) {
      message.error(questionsError)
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
    const modelsError = modelsValidationError(models, values.defaultModelId)
    if (modelsError) {
      message.error(modelsError)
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

  const saveCompaction = async (values: CompactionValues) => {
    const triggerType = values.triggerType || null
    const compactionMode = values.compactionMode ?? CompactionMode.Window
    const payload: AgentCompactionPayload = {
      triggerType: triggerType as AgentCompactionPayload['triggerType'],
      triggerValue: triggerType ? (values.triggerValue ?? 0) : 0,
      compactionMode,
      windowSize:
        compactionMode === CompactionMode.Window
          ? (values.windowSize ?? DEFAULT_COMPACTION_WINDOW_SIZE)
          : DEFAULT_COMPACTION_WINDOW_SIZE,
      compactionPrompt: values.compactionPrompt ?? '',
    }
    const validationError = compactionValidationError(payload, defaultModelContextTokens)
    if (validationError) {
      message.error(validationError)
      return false
    }
    try {
      const updated = await updateAgentCompaction(agent.id, payload)
      message.success('压缩配置已保存')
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
                <AgentModelSelector models={models} onChange={replaceModels} />
              </ProForm>
            ),
          },
          {
            key: 'compaction',
            label: '压缩配置',
            children: (
              <ProForm<CompactionValues>
                formRef={compactionFormRef}
                layout="vertical"
                initialValues={{
                  triggerType: agent.compactionConfig.triggerType ?? '',
                  triggerValue: agent.compactionConfig.triggerValue,
                  compactionMode: agent.compactionConfig.compactionMode ?? CompactionMode.Window,
                  windowSize:
                    agent.compactionConfig.windowSize ?? DEFAULT_COMPACTION_WINDOW_SIZE,
                  compactionPrompt: agent.compactionConfig.compactionPrompt ?? '',
                }}
                submitter={submitter}
                onFinish={saveCompaction}
              >
                <Typography.Paragraph type="secondary">
                  {modelsQuery.isLoading
                    ? '正在读取默认模型最大上下文…'
                    : `默认模型（${agent.modelName}）最大上下文：${formatContextWindowTokens(defaultModelContextTokens)}`}
                </Typography.Paragraph>
                <ProFormSelect
                  name="triggerType"
                  label="触发方式"
                  allowClear={false}
                  fieldProps={{
                    onChange: () => {
                      // 两种触发方式的取值口径不同，切换时清空旧值，避免把 token 数当成百分比
                      compactionFormRef.current?.setFields([
                        { name: 'triggerValue', value: undefined, errors: [] },
                      ])
                    },
                  }}
                  options={[
                    { label: '不启用压缩', value: '' },
                    { label: '按上下文百分比', value: CompactionTriggerType.ContextPercent },
                    { label: '按预估 token 数量', value: CompactionTriggerType.TokenCount },
                  ]}
                />
                <ProFormDependency name={['triggerType', 'compactionMode']}>
                  {(dependency) => {
                    const fields = dependency as {
                      triggerType?: string
                      compactionMode?: string
                    }
                    const triggerType = String(fields.triggerType ?? '')
                    if (!triggerType) {
                      return (
                        <Typography.Paragraph type="secondary">
                          未启用压缩：保存后本轮对话不进行上下文压缩。
                        </Typography.Paragraph>
                      )
                    }
                    const percent = triggerType === CompactionTriggerType.ContextPercent
                    const mode = String(fields.compactionMode ?? '')
                    return (
                      <>
                        <ProFormDigit
                          name="triggerValue"
                          label={percent ? '触发百分比（%）' : '预估 token 阈值'}
                          min={1}
                          max={percent ? 100 : undefined}
                          fieldProps={{ precision: 0, style: { width: '100%' } }}
                          extra={
                            percent
                              ? '达到模型最大上下文的该百分比时触发压缩，范围 1–100。'
                              : '当前上下文预估 token 达到该数量时触发压缩。'
                          }
                          rules={[
                            { required: true, message: percent ? '请输入触发百分比' : '请输入 token 阈值' },
                            percent
                              ? {
                                  type: 'number' as const,
                                  min: 1,
                                  max: 100,
                                  message: '上下文百分比范围 1–100',
                                }
                              : {
                                  type: 'number' as const,
                                  min: 1,
                                  message: '预估 token 阈值必须为正整数',
                                },
                          ]}
                        />
                        <ProFormSelect
                          name="compactionMode"
                          label="压缩方式"
                          allowClear={false}
                          options={[
                            { label: '窗口压缩（仅保留最近若干条消息）', value: CompactionMode.Window },
                            { label: '模型摘要（对超出窗口的历史生成摘要）', value: CompactionMode.ModelSummary },
                          ]}
                          rules={[{ required: true, message: '请选择压缩方式' }]}
                        />
                        {mode === CompactionMode.Window && (
                          <ProFormDigit
                            name="windowSize"
                            label="保留窗口条数"
                            min={1}
                            fieldProps={{ precision: 0, style: { width: '100%' } }}
                            extra="保留最近若干条消息/事件。"
                            rules={[
                              { required: true, message: '请输入保留窗口条数' },
                              { type: 'number', min: 1, message: '保留窗口条数必须为正整数' },
                            ]}
                          />
                        )}
                        {mode === CompactionMode.ModelSummary && (
                          <ProFormTextArea
                            name="compactionPrompt"
                            label="压缩提示词"
                            fieldProps={{ rows: 6 }}
                            extra="必填；仅替换摘要调用的系统提示词，不支持占位符，UTF-8 不超过 16 KB。"
                            rules={[
                              { required: true, whitespace: true, message: '模型压缩必须填写压缩提示词' },
                            ]}
                          />
                        )}
                      </>
                    )
                  }}
                </ProFormDependency>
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
