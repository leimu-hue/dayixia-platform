import {
  ModalForm,
  ProFormCheckbox,
  ProFormDependency,
  ProFormDigit,
  ProFormSelect,
  ProFormText,
  type ProFormRef,
} from '@ant-design/pro-components'
import { App, Form, Typography, theme } from 'antd'
import { useRef, useState } from 'react'
import { createModel, updateModel } from '@/api/ai'
import { ApiError, apiErrorMessage } from '@/api/errors'
import { Modality, type AiChannel, type AiModel, type ModelUpdatePayload } from '@/api/types/ai'
import { trimText } from '@/components/common/form/formValues'
import { MODALITY_OPTIONS } from '@/components/ai/constants'
import ExtParamsField from '@/components/common/form/ExtParamsField'
import { formatExtParams, validateExtParams } from '@/components/common/form/extParams'
import {
  CONTEXT_WINDOW_PRESETS,
  contextWindowTokensValidationError,
  DEFAULT_CONTEXT_WINDOW_TOKENS,
  hasTextOutput,
  isContextWindowPreset,
  MAX_CONTEXT_WINDOW_TOKENS,
} from '@/components/ai/modelRules'

/** 模型标识校验：字母、数字与 . _ - : / @；正则提到模块级避免每次渲染重建 */
const MODEL_KEY_PATTERN = /^[A-Za-z0-9._:/@-]+$/

/** 最大上下文「自定义」选项值，与常用档位的数字 token 数区分 */
const CUSTOM_CONTEXT_WINDOW = 'custom'

type ContextWindowPresetValue = number | typeof CUSTOM_CONTEXT_WINDOW

interface ModelFormValues {
  modelKey: string
  displayName: string
  inputModalities: Modality[]
  outputModalities: Modality[]
  temperature: number
  maxTokens: number
  contextWindowPreset: ContextWindowPresetValue
  contextWindowCustomTokens: number
  extParamsText: string
  sort: number
}

interface ModelFormModalProps {
  channel: AiChannel
  /** 传入表示编辑，undefined 表示在 channel 下新增 */
  model: AiModel | undefined
  onClose: () => void
  /** 保存成功：调用方负责关闭弹窗并刷新列表 */
  onSaved: () => void
}

/** 新增 / 编辑模型；所属通道创建后不可变更，故只读展示 */
export default function ModelFormModal({ channel, model, onClose, onSaved }: ModelFormModalProps) {
  const formRef = useRef<ProFormRef<ModelFormValues> | undefined>(undefined)
  const [submitting, setSubmitting] = useState(false)
  const { token } = theme.useToken()
  const { message } = App.useApp()

  const initialContextWindowTokens = model?.contextWindowTokens ?? DEFAULT_CONTEXT_WINDOW_TOKENS
  const initialContextWindowPreset: ContextWindowPresetValue = isContextWindowPreset(
    initialContextWindowTokens,
  )
    ? initialContextWindowTokens
    : CUSTOM_CONTEXT_WINDOW

  const initialValues: ModelFormValues = model
    ? {
        modelKey: model.modelKey,
        displayName: model.displayName,
        inputModalities: model.inputModalities,
        outputModalities: model.outputModalities,
        temperature: model.temperature,
        maxTokens: model.maxTokens,
        contextWindowPreset: initialContextWindowPreset,
        contextWindowCustomTokens: initialContextWindowTokens,
        extParamsText: formatExtParams(model.extParams),
        sort: model.sort,
      }
    : {
        modelKey: '',
        displayName: '',
        inputModalities: [Modality.Text],
        outputModalities: [Modality.Text],
        temperature: 1,
        maxTokens: 0,
        contextWindowPreset: initialContextWindowPreset,
        contextWindowCustomTokens: initialContextWindowTokens,
        extParamsText: '',
        sort: 0,
      }

  const handleFinish = async (values: ModelFormValues) => {
    const check = validateExtParams(values.extParamsText, 'aiModel')
    if (!check.ok) {
      message.error(check.reason)
      return false
    }
    const contextWindowTokens =
      values.contextWindowPreset === CUSTOM_CONTEXT_WINDOW
        ? values.contextWindowCustomTokens
        : values.contextWindowPreset
    const contextError = contextWindowTokensValidationError(contextWindowTokens)
    if (contextError) {
      const field =
        values.contextWindowPreset === CUSTOM_CONTEXT_WINDOW
          ? 'contextWindowCustomTokens'
          : 'contextWindowPreset'
      formRef.current?.setFields([{ name: field, errors: [contextError] }])
      return false
    }
    const payload: ModelUpdatePayload = {
      modelKey: trimText(values.modelKey),
      displayName: trimText(values.displayName),
      inputModalities: values.inputModalities,
      outputModalities: values.outputModalities,
      temperature: values.temperature ?? 1,
      maxTokens: values.maxTokens ?? 0,
      contextWindowTokens,
      extParams: check.value,
      sort: values.sort ?? 0,
    }
    setSubmitting(true)
    try {
      if (model) {
        await updateModel(model.id, payload)
      } else {
        await createModel({
          channelId: channel.id,
          ...payload,
          contextWindowTokens,
        })
      }
      message.success(model ? '模型已更新' : '模型已创建')
      onSaved()
      return true
    } catch (error) {
      if (error instanceof ApiError && error.code === 40904) {
        formRef.current?.setFields([{ name: 'modelKey', errors: [error.message] }])
      } else {
        message.error(apiErrorMessage(error))
      }
      return false
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <ModalForm<ModelFormValues>
      open
      title={model ? '编辑模型' : '新增模型'}
      width={560}
      formRef={formRef}
      initialValues={initialValues}
      modalProps={{ okText: '保存', cancelText: '取消', mask: { closable: false }, onCancel: onClose }}
      submitter={{ submitButtonProps: { loading: submitting } }}
      onFinish={handleFinish}
      onOpenChange={(open) => {
        if (!open) onClose()
      }}
    >
      <Form.Item label="所属通道" extra="所属通道创建后不可变更。">
        <Typography.Text
          style={{
            display: 'block',
            padding: '5px 11px',
            borderRadius: token.borderRadius,
            background: token.colorFillQuaternary,
          }}
        >
          {channel.name}（{channel.brand}）
        </Typography.Text>
      </Form.Item>
      <ProFormText
        name="modelKey"
        label="模型标识"
        placeholder="如：MiMo-V2.5-Pro"
        fieldProps={{ maxLength: 64 }}
        extra="厂商接口里的 model 名，同通道下唯一。"
        rules={[
          { required: true, message: '请输入模型标识' },
          { max: 64, message: '模型标识不能超过 64 个字符' },
          {
            pattern: MODEL_KEY_PATTERN,
            message: '模型标识只允许字母、数字与 . _ - : / @',
          },
        ]}
      />
      <ProFormText
        name="displayName"
        label="展示名"
        placeholder="如：MiMo V2.5 Pro"
        fieldProps={{ maxLength: 64 }}
        rules={[
          { required: true, message: '请输入展示名' },
          { max: 64, message: '展示名不能超过 64 个字符' },
        ]}
      />
      <ProFormCheckbox.Group
        name="inputModalities"
        label="输入模态"
        options={MODALITY_OPTIONS}
        rules={[{ required: true, message: '请至少选择一项输入模态' }]}
      />
      <ProFormCheckbox.Group
        name="outputModalities"
        label="输出模态"
        options={MODALITY_OPTIONS}
        extra="输出含文本时才可配置温度与最大输出长度。"
        rules={[{ required: true, message: '请至少选择一项输出模态' }]}
      />
      <ProFormDependency name={['outputModalities']}>
        {(values) => {
          // 依赖回调的入参是宽松的记录类型，收窄成表单字段再取用
          const { outputModalities } = values as { outputModalities?: Modality[] }
          const textOutput = hasTextOutput(outputModalities)
          return (
            <>
              <ProFormDigit
                name="temperature"
                label="温度"
                min={0}
                max={2}
                disabled={!textOutput}
                fieldProps={{ precision: 2, step: 0.01, style: { width: '100%' } }}
                rules={[
                  { required: true, message: '请输入温度' },
                  { type: 'number', min: 0, max: 2, message: '温度范围 0.00–2.00' },
                ]}
              />
              <ProFormDigit
                name="maxTokens"
                label="最大输出长度"
                min={0}
                max={131072}
                disabled={!textOutput}
                fieldProps={{ precision: 0, style: { width: '100%' } }}
                extra="0 表示不指定输出上限，由模型默认值决定；请求不携带该参数。"
                rules={[
                  { required: true, message: '请输入最大输出长度' },
                  {
                    type: 'number',
                    min: 0,
                    max: 131072,
                    message: '最大输出长度范围 0–131072',
                  },
                ]}
              />
            </>
          )
        }}
      </ProFormDependency>
      <ProFormSelect
        name="contextWindowPreset"
        label="最大上下文（token）"
        options={[
          ...CONTEXT_WINDOW_PRESETS,
          { value: CUSTOM_CONTEXT_WINDOW, label: '自定义' },
        ]}
        extra="常用档位可直接选择；默认 256K（262,144）。"
        rules={[{ required: true, message: '请选择最大上下文' }]}
      />
      <ProFormDependency name={['contextWindowPreset']}>
        {(values) => {
          const { contextWindowPreset } = values as {
            contextWindowPreset?: ContextWindowPresetValue
          }
          if (contextWindowPreset !== CUSTOM_CONTEXT_WINDOW) return null
          return (
            <ProFormDigit
              name="contextWindowCustomTokens"
              label="自定义最大上下文（token）"
              min={1}
              max={MAX_CONTEXT_WINDOW_TOKENS}
              fieldProps={{
                precision: 0,
                controls: false,
                placeholder: '请输入正整数',
                style: { width: '100%' },
              }}
              extra={`范围 1–${MAX_CONTEXT_WINDOW_TOKENS} 的正整数。`}
              rules={[
                { required: true, message: '请输入最大上下文' },
                {
                  type: 'number',
                  min: 1,
                  max: MAX_CONTEXT_WINDOW_TOKENS,
                  message: '最大上下文必须为 1–10000000 的正整数',
                },
              ]}
            />
          )
        }}
      </ProFormDependency>
      <ExtParamsField scope="aiModel" rows={4} />
      <ProFormDigit
        name="sort"
        label="排序"
        min={0}
        max={9999}
        fieldProps={{ precision: 0, style: { width: '100%' } }}
        extra="数值越小越靠前。"
        rules={[{ type: 'number', min: 0, max: 9999, message: '排序值范围 0–9999' }]}
      />
    </ModalForm>
  )
}
