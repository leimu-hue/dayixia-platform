import { ProFormTextArea } from '@ant-design/pro-components'
import type { ReactNode } from 'react'
import { MONO_FONT_FAMILY } from '@/components/ai/constants'
import { validateExtParams, type ExtParamsScope } from '@/components/ai/extParams'

/** 两个作用域的默认占位与说明：调用点只传 scope，不再重复写文案 */
const SCOPE_HINTS: Record<ExtParamsScope, { placeholder: string; extra: string }> = {
  channel: {
    placeholder: '{ "apiVersion": "2024-06-01" }',
    extra: 'JSON 对象，可空；用于厂商私有的连接参数（自定义请求头、API 版本等），同一通道下的模型共享。',
  },
  model: {
    placeholder: '{ "top_p": 0.9, "response_format": "json_object" }',
    extra: 'JSON 对象，可空；用于厂商私有的调用参数，随模型请求发送。',
  },
}

interface ExtParamsFieldProps {
  /** 通道或模型：决定保留键与提示文案 */
  scope: ExtParamsScope
  /** 表单字段名，默认 extParamsText */
  name?: string
  label?: ReactNode
  rows?: number
}

/**
 * 扩展参数输入框：等宽字体 + JSON 规则校验。
 * 通道表单与模型表单共用，后续出现同类 JSON 配置项可直接复用。
 */
export default function ExtParamsField({
  scope,
  name = 'extParamsText',
  label = '扩展参数',
  rows = 3,
}: ExtParamsFieldProps) {
  const hint = SCOPE_HINTS[scope]
  return (
    <ProFormTextArea
      name={name}
      label={label}
      placeholder={hint.placeholder}
      fieldProps={{ rows, style: { fontFamily: MONO_FONT_FAMILY } }}
      extra={hint.extra}
      rules={[
        {
          validator: async (_rule, value: unknown) => {
            const check = validateExtParams(typeof value === 'string' ? value : '', scope)
            if (!check.ok) throw new Error(check.reason)
          },
        },
      ]}
    />
  )
}
