import type { ChannelCredential, ChannelTypeDescriptor } from '@/api/types/channel'

export interface ChannelCredentialCheck {
  /** 要提交的凭证对象；省略表示保持原凭证或不配置 */
  credential?: ChannelCredential
  /** 可直接展示的校验失败原因 */
  error?: string
}

/**
 * 凭证取值：把表单里的凭证字段整理成要整体替换的对象。
 *
 * - 全部留空：新增按类型是否要求凭证判断，编辑表示保持原凭证。
 * - 填了任意字段：必须补齐必填字段，后端会整体替换。
 */
export function collectChannelCredential(
  source: Record<string, string | undefined> | undefined,
  descriptor: ChannelTypeDescriptor,
  editing: boolean,
): ChannelCredentialCheck {
  if (descriptor.credentialFields.length === 0) return {}
  const entered: ChannelCredential = {}
  for (const field of descriptor.credentialFields) {
    const value = source?.[field.key]
    if (typeof value === 'string' && value.trim()) entered[field.key] = value
  }
  const anyEntered = Object.keys(entered).length > 0
  if (!anyEntered) {
    if (!editing && descriptor.credentialRequired) return { error: '请填写凭证字段' }
    return {}
  }
  const missing = descriptor.credentialFields.filter(
    (field) => field.required && !entered[field.key],
  )
  if (missing.length > 0) {
    return { error: `请填写凭证字段：${missing.map((field) => field.label).join('、')}` }
  }
  return { credential: entered }
}
