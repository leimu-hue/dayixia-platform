import {
  ModalForm,
  ProFormDigit,
  ProFormSelect,
  ProFormText,
  type ProFormRef,
} from '@ant-design/pro-components'
import { App } from 'antd'
import { useRef, useState } from 'react'
import { createChannel, updateChannel } from '@/api/ai'
import { ApiError, apiErrorMessage } from '@/api/client'
import { ModelProtocol, type AiChannel, type ChannelUpdatePayload } from '@/api/types/ai'
import { trimText } from '@/components/common/form/formValues'
import { PROTOCOL_OPTIONS } from '@/components/ai/constants'
import ExtParamsField from '@/components/common/form/ExtParamsField'
import { formatExtParams, validateExtParams } from '@/components/common/form/extParams'

/** Base URL 校验：http(s) 开头且不含空白；正则提到模块级避免每次渲染重建 */
const BASE_URL_PATTERN = /^\s*https?:\/\/\S+\s*$/

interface ChannelFormValues {
  brand: string
  name: string
  protocol: ModelProtocol
  baseUrl: string
  apiKey: string
  extParamsText: string
  sort: number
}

interface ChannelFormModalProps {
  /** 传入表示编辑，undefined 表示新增 */
  channel: AiChannel | undefined
  onClose: () => void
  /** 保存成功：调用方负责关闭弹窗并刷新列表 */
  onSaved: (channel: AiChannel) => void
}

/** 新增 / 编辑接入通道；编辑时 API Key 留空保持原密钥不变 */
export default function ChannelFormModal({ channel, onClose, onSaved }: ChannelFormModalProps) {
  const formRef = useRef<ProFormRef<ChannelFormValues> | undefined>(undefined)
  const { message } = App.useApp()
  const [submitting, setSubmitting] = useState(false)

  const initialValues: ChannelFormValues = channel
    ? {
        brand: channel.brand,
        name: channel.name,
        protocol: channel.protocol,
        baseUrl: channel.baseUrl,
        apiKey: '',
        extParamsText: formatExtParams(channel.extParams),
        sort: channel.sort,
      }
    : {
        brand: '',
        name: '',
        protocol: ModelProtocol.OpenAiCompatible,
        baseUrl: '',
        apiKey: '',
        extParamsText: '',
        sort: 0,
      }

  const handleFinish = async (values: ChannelFormValues) => {
    const check = validateExtParams(values.extParamsText, 'aiChannel')
    if (!check.ok) {
      message.error(check.reason)
      return false
    }
    // 编辑时空密钥不提交，后端才会保留原密文
    const apiKey = trimText(values.apiKey)
    const base: Omit<ChannelUpdatePayload, 'apiKey'> = {
      brand: trimText(values.brand),
      name: trimText(values.name),
      protocol: values.protocol,
      baseUrl: trimText(values.baseUrl),
      extParams: check.value,
      sort: values.sort ?? 0,
    }
    setSubmitting(true)
    try {
      const saved = channel
        ? await updateChannel(channel.id, apiKey ? { ...base, apiKey } : base)
        : await createChannel({ ...base, apiKey })
      message.success(channel ? '通道已更新' : '通道已创建')
      onSaved(saved)
      return true
    } catch (error) {
      if (error instanceof ApiError && error.code === 40903) {
        formRef.current?.setFields([{ name: 'name', errors: [error.message] }])
      } else {
        message.error(apiErrorMessage(error))
      }
      return false
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <ModalForm<ChannelFormValues>
      open
      title={channel ? '编辑接入通道' : '新增接入通道'}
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
      <ProFormText
        name="brand"
        label="品牌"
        placeholder="如：小米"
        fieldProps={{ maxLength: 32 }}
        extra="仅用于列表分组展示，同品牌可以有多个通道。"
        rules={[
          { required: true, message: '请输入品牌' },
          { max: 32, message: '品牌不能超过 32 个字符' },
        ]}
      />
      <ProFormText
        name="name"
        label="通道名称"
        placeholder="如：小米 MiMo 主通道"
        fieldProps={{ maxLength: 64 }}
        extra="全局唯一；已删除通道的名称不释放。"
        rules={[
          { required: true, message: '请输入通道名称' },
          { max: 64, message: '通道名称不能超过 64 个字符' },
        ]}
      />
      <ProFormSelect
        name="protocol"
        label="协议"
        options={PROTOCOL_OPTIONS}
        extra="本期只支持 OpenAI 兼容协议。"
        rules={[{ required: true, message: '请选择协议' }]}
      />
      <ProFormText
        name="baseUrl"
        label="Base URL"
        placeholder="https://api.example.com/v1"
        fieldProps={{ maxLength: 255 }}
        extra="含版本路径；末尾斜杠保存时自动去掉。"
        rules={[
          { required: true, message: '请输入 Base URL' },
          { max: 255, message: 'Base URL 不能超过 255 个字符' },
          {
            pattern: BASE_URL_PATTERN,
            message: 'Base URL 需以 http:// 或 https:// 开头',
          },
        ]}
      />
      <ProFormText
        name="apiKey"
        label="API Key"
        placeholder="sk-..."
        fieldProps={{ maxLength: 256, autoComplete: 'off' }}
        extra={
          channel
            ? '留空表示保持原密钥不变；填写则覆盖。'
            : '新增通道必须配置密钥，加密存储，列表只显示末 4 位。'
        }
        rules={
          channel
            ? [{ max: 256, message: 'API Key 不能超过 256 个字符' }]
            : [
                { required: true, message: '请输入 API Key' },
                { max: 256, message: 'API Key 不能超过 256 个字符' },
              ]
        }
      />
      <ExtParamsField scope="aiChannel" />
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
