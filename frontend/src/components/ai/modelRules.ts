import { Modality } from '@/api/types/ai'

/**
 * 模型的派生判断与展示口径：多处调用点共用，避免同一条业务规则各写一遍。
 */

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
