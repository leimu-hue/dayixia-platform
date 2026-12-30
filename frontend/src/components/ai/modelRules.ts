import { Modality } from '@/api/types/ai'

/**
 * 模型的派生判断与展示口径：多处调用点共用，避免同一条业务规则各写一遍。
 */

/** 模型最大上下文默认值：256K */
export const DEFAULT_CONTEXT_WINDOW_TOKENS = 262144

/** 模型最大上下文上限 */
/** 最大上下文上限 */
export const MAX_CONTEXT_WINDOW_TOKENS = 10000000

/** 常用最大上下文档位：token 值与展示文案 */
export const CONTEXT_WINDOW_PRESETS = [
  { value: 4096, label: '4K（4,096）' },
  { value: 8192, label: '8K（8,192）' },
  { value: 16384, label: '16K（16,384）' },
  { value: 32768, label: '32K（32,768）' },
  { value: 65536, label: '64K（65,536）' },
  { value: 131072, label: '128K（131,072）' },
  { value: 262144, label: '256K（262,144）' },
  { value: 524288, label: '512K（524,288）' },
  { value: 1048576, label: '1M（1,048,576）' },
  { value: 2097152, label: '2M（2,097,152）' },
] as const

/** 判断最大上下文是否命中常用档位 */
export function isContextWindowPreset(tokens: number): boolean {
  return CONTEXT_WINDOW_PRESETS.some((preset) => preset.value === tokens)
}

/**
 * 输出是否含文本。
 *
 * 决定温度与最大输出能否配置、模型能否做连通性测试，也是「设为默认」的前置条件。
 * 后端口径见 docs/hld/模型配置管理-后端/05-API文档.md（42204 / 42205）。
 */
export function hasTextOutput(modalities: readonly Modality[] | undefined): boolean {
  return modalities?.includes(Modality.Text) ?? false
}

/** 最大输出展示：0 表示不指定上限，展示为「默认」而不是字面上的 0 */
export function formatMaxTokens(maxTokens: number): string {
  return maxTokens > 0 ? String(maxTokens) : '默认'
}

/** 最大上下文展示：按十进制整数展示 */
export function formatContextWindowTokens(tokens: number | undefined | null): string {
  return tokens && tokens > 0 ? String(tokens) : '—'
}

/** 最大上下文校验：必须为正整数且不超过上限 */
export function contextWindowTokensValidationError(
  value: number | null | undefined,
): string | null {
  if (value === null || value === undefined || !Number.isInteger(value) || value <= 0) {
    return '最大上下文必须为正整数'
  }
  if (value > MAX_CONTEXT_WINDOW_TOKENS) {
    return `最大上下文不能超过 ${MAX_CONTEXT_WINDOW_TOKENS}`
  }
  return null
}
