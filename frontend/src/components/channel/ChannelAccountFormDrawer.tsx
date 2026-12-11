import {
  DrawerForm,
  ProFormDependency,
  ProFormDigit,
  ProFormGroup,
  ProFormSelect,
  ProFormText,
  ProFormTextArea,
  type ProFormRef,
} from '@ant-design/pro-components'
import { Typography, message } from 'antd'
import { useRef } from 'react'
import { createChannelAccount, updateChannelAccount } from '@/api/channel'
import { ApiError, apiErrorMessage } from '@/api/client'
import type {
  ChannelAccount,
  ChannelAccountCreatePayload,
  ChannelAccountUpdatePayload,
  ChannelCredentialField,
  ChannelTypeDescriptor,
} from '@/api/types/channel'
import { ErrorCode } from '@/api/types/common'
import { trimText } from '@/components/common/formValues'
import { MONO_FONT_FAMILY } from '@/components/channel/constants'
import { collectChannelCredential } from '@/components/channel/credential'
import {
  formatChannelExtParams,
  validateChannelExtParams,
} from '@/components/channel/extParams'

interface ChannelAccountFormValues {
  channelType: string
  accountKey: string
  displayName: string
  credential?: Record<string, string | undefined>
  extParamsText: string
  sort: number
}

interface ChannelAccountFormDrawerProps {
  /** 传入表示编辑，undefined 表示新建 */
  account: ChannelAccount | undefined
  /** 渠道类型目录：筛选可管理类型，渲染动态凭证字段 */
  descriptors: ChannelTypeDescriptor[]
  onClose: () => void
  /** 保存成功：调用方负责关闭抽屉并刷新列表 */
  onSaved: () => void
}

/** 账号标识正则来自服务端描述符：非法表达式不让表单整体崩掉 */
function compilePattern(pattern: string): RegExp | null {
  try {
    return new RegExp(pattern)
  } catch {
    return null
  }
}

/** 凭证区提示：新建与编辑、已配置与未配置的语义不同 */
function credentialHint(
  descriptor: ChannelTypeDescriptor,
  account: ChannelAccount | undefined,
): string {
  if (account) {
    return account.credentialConfigured
      ? '已配置凭证；所有字段留空表示保持原凭证，填写则整体替换。'
      : '尚未配置凭证；填写必填字段后保存即可。'
  }
  return descriptor.credentialRequired
    ? '该类型必须配置凭证；保存时校验必填字段。凭证加密保存，不会回显。'
    : '可选凭证；不填写表示不配置。凭证加密保存，不会回显。'
}

/** 凭证字段：类型描述符声明了字段才渲染，必填项在新建时强制校验 */
function renderCredentialField(
  field: ChannelCredentialField,
  account: ChannelAccount | undefined,
) {
  return (
    <ProFormText.Password
      key={field.key}
      name={['credential', field.key]}
      label={field.label}
      placeholder={
        account?.credentialConfigured ? '留空表示不修改' : `请输入${field.label}`
      }
      fieldProps={{
        maxLength: field.maxLength,
        autoComplete: 'new-password',
      }}
      extra={`长度 1–${field.maxLength} 字符。`}
      rules={[
        {
          required: !account && field.required,
          message: `请输入${field.label}`,
        },
        { max: field.maxLength, message: `${field.label}不能超过 ${field.maxLength} 个字符` },
      ]}
    />
  )
}

/** 新建 / 编辑渠道账号：类型与账号标识创建后不可修改，凭证留空表示不修改 */
export default function ChannelAccountFormDrawer({
  account,
  descriptors,
  onClose,
  onSaved,
}: ChannelAccountFormDrawerProps) {
  const formRef = useRef<ProFormRef<ChannelAccountFormValues> | undefined>(undefined)
  const manageableTypes = descriptors.filter((descriptor) => descriptor.manageable)

  const initialValues: ChannelAccountFormValues = account
    ? {
        channelType: account.channelType,
        accountKey: account.accountKey,
        displayName: account.displayName,
        credential: {},
        extParamsText: formatChannelExtParams(account.extParams),
        sort: account.sort,
      }
    : {
        channelType: manageableTypes[0]?.type ?? '',
        accountKey: '',
        displayName: '',
        credential: {},
        extParamsText: '',
        sort: 0,
      }

  const handleFinish = async (values: ChannelAccountFormValues) => {
    const descriptor = descriptors.find((item) => item.type === values.channelType)
    if (!descriptor) {
      message.error('渠道类型不支持，请重新选择')
      return false
    }
    const extCheck = validateChannelExtParams(values.extParamsText)
    if (!extCheck.ok) {
      message.error(extCheck.reason)
      return false
    }
    const credentialCheck = collectChannelCredential(
      values.credential,
      descriptor,
      Boolean(account),
    )
    if (credentialCheck.error) {
      message.error(credentialCheck.error)
      return false
    }

    const displayName = trimText(values.displayName)
    const extParams = extCheck.value
    const sort = values.sort ?? 0

    try {
      if (account) {
        const payload: ChannelAccountUpdatePayload = { displayName, extParams, sort }
        if (credentialCheck.credential) payload.credential = credentialCheck.credential
        await updateChannelAccount(account.id, payload)
        message.success('渠道账号已更新')
      } else {
        const payload: ChannelAccountCreatePayload = {
          channelType: descriptor.type,
          accountKey: trimText(values.accountKey),
          displayName,
          extParams,
          sort,
        }
        if (credentialCheck.credential) payload.credential = credentialCheck.credential
        await createChannelAccount(payload)
        message.success('渠道账号已创建')
      }
      onSaved()
      return true
    } catch (error) {
      if (error instanceof ApiError && error.code === ErrorCode.ChannelAccountKeyExists) {
        formRef.current?.setFields([{ name: 'accountKey', errors: [error.message] }])
      } else {
        message.error(apiErrorMessage(error))
      }
      return false
    }
  }

  return (
    <DrawerForm<ChannelAccountFormValues>
      open
      title={account ? '编辑渠道账号' : '新建渠道账号'}
      size={620}
      formRef={formRef}
      layout="vertical"
      initialValues={initialValues}
      submitter={{
        searchConfig: { submitText: '保存', resetText: '取消' },
        resetButtonProps: { onClick: onClose },
      }}
      onOpenChange={(open) => {
        if (!open) onClose()
      }}
      onFinish={handleFinish}
    >
      <ProFormSelect
        name="channelType"
        label="渠道类型"
        options={manageableTypes.map((descriptor) => ({
          label: descriptor.displayName,
          value: descriptor.type,
        }))}
        disabled={Boolean(account)}
        allowClear={false}
        extra={
          account
            ? '渠道类型创建后不可修改；需要更换类型时新建账号并重新绑定。'
            : '只列出允许管理端创建的渠道类型。'
        }
        rules={[{ required: true, message: '请选择渠道类型' }]}
      />

      <ProFormDependency name={['channelType']}>
        {(values) => {
          const type =
            typeof values['channelType'] === 'string' ? values['channelType'] : ''
          const descriptor = descriptors.find((item) => item.type === type)
          if (!descriptor) return null
          const pattern = compilePattern(descriptor.accountKeyPattern)
          return (
            <>
              <ProFormText
                name="accountKey"
                label="账号标识"
                placeholder="如：bot-10001"
                fieldProps={{ maxLength: 128, autoComplete: 'off' }}
                disabled={Boolean(account)}
                extra={
                  account
                    ? '账号标识创建后不可修改。'
                    : `创建后不可修改；同一渠道类型下唯一。格式：${descriptor.accountKeyPattern}`
                }
                rules={[
                  { required: true, message: '请输入账号标识' },
                  { max: 128, message: '账号标识不能超过 128 个字符' },
                  ...(pattern
                    ? [{ pattern, message: `账号标识需匹配 ${descriptor.accountKeyPattern}` }]
                    : []),
                ]}
              />

              {descriptor.credentialFields.length > 0 ? (
                <ProFormGroup title="凭证" tooltip={credentialHint(descriptor, account)}>
                  {descriptor.credentialFields.map((field) =>
                    renderCredentialField(field, account),
                  )}
                </ProFormGroup>
              ) : (
                <Typography.Paragraph type="secondary">
                  该渠道类型不需要凭证。
                </Typography.Paragraph>
              )}
            </>
          )
        }}
      </ProFormDependency>

      <ProFormText
        name="displayName"
        label="展示名"
        placeholder="如：QQ 机器人 10001"
        fieldProps={{ maxLength: 128 }}
        extra="1–128 字符；留空使用账号标识。"
        rules={[{ max: 128, message: '展示名不能超过 128 个字符' }]}
      />

      <ProFormTextArea
        name="extParamsText"
        label="扩展参数"
        placeholder='{ "sandbox": false }'
        fieldProps={{ rows: 3, style: { fontFamily: MONO_FONT_FAMILY } }}
        extra="JSON 对象；键名不能包含 key、token、secret、password；留空表示清空。"
        rules={[
          {
            validator: async (_rule, value: unknown) => {
              const check = validateChannelExtParams(typeof value === 'string' ? value : '')
              if (!check.ok) throw new Error(check.reason)
            },
          },
        ]}
      />

      <ProFormDigit
        name="sort"
        label="排序值"
        min={0}
        max={9999}
        fieldProps={{ precision: 0, style: { width: '100%' } }}
        extra="0–9999，数值越小越靠前。"
        rules={[{ type: 'number', min: 0, max: 9999, message: '排序值范围 0–9999' }]}
      />
    </DrawerForm>
  )
}
