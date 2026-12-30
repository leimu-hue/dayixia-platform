import { EnabledStatus } from '@/api/types/common'

/**
 * 跨领域界面常量。
 */

/** 等宽字体：标识、密钥、JSON 等机器可读内容统一用它 */
export const MONO_FONT_FAMILY = 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace'

/** 启用状态文案：列表与详情标签共用 */
export const ENABLED_STATUS_LABELS: Record<EnabledStatus, string> = {
  [EnabledStatus.Enabled]: '已启用',
  [EnabledStatus.Disabled]: '已停用',
}

/** 启用状态标签色 */
export const ENABLED_STATUS_COLORS: Record<EnabledStatus, string> = {
  [EnabledStatus.Enabled]: 'success',
  [EnabledStatus.Disabled]: 'default',
}

/** 启用状态筛选项：与接口取值同源 */
export const ENABLED_STATUS_OPTIONS: { label: string; value: EnabledStatus }[] = [
  { label: '启用', value: EnabledStatus.Enabled },
  { label: '停用', value: EnabledStatus.Disabled },
]
