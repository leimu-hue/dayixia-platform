import { CompactionMode, CompactionTriggerType } from '@/api/types/agent'
import type { AgentModelRef } from '@/api/types/agent'

/**
 * 智能体表单的纯校验规则：新建与编辑共用同一口径，避免文案与判断漂移。
 */

/** 推荐问题数量上限 */
const MAX_SUGGESTED_QUESTIONS = 6

/** 默认保留窗口条数 */
export const DEFAULT_COMPACTION_WINDOW_SIZE = 40

/** 默认 token 触发阈值 */
export const DEFAULT_COMPACTION_TOKEN_THRESHOLD = 24000

/** 压缩提示词 UTF-8 字节上限 */
export const MAX_COMPACTION_PROMPT_BYTES = 16384

/** 压缩配置校验入参（表单值或接口配置） */
export interface CompactionValidationInput {
  triggerType?: string | null
  triggerValue?: number | null
  compactionMode?: string | null
  windowSize?: number | null
  compactionPrompt?: string | null
}

/** 推荐问题数量校验：超限返回可展示错误，否则返回 null */
export function questionsValidationError(questions: readonly string[]): string | null {
  return questions.length > MAX_SUGGESTED_QUESTIONS ? '推荐问题最多 6 条' : null
}

/** 模型集合校验：至少一个模型，且默认模型必须在集合内 */
export function modelsValidationError(
  models: readonly AgentModelRef[],
  defaultModelId: number | undefined,
): string | null {
  if (models.length === 0) return '请至少选择一个模型'
  if (!models.some((model) => model.modelId === defaultModelId)) {
    return '默认模型必须属于已绑定模型集合'
  }
  return null
}

/** 模型集合变化后，默认模型若已被移出集合就清掉，避免提交非法组合 */
export function clearUnboundDefaultModel(
  nextModels: readonly AgentModelRef[],
  getDefaultModelId: () => number | undefined,
  clearDefaultModelId: () => void,
): void {
  const currentDefault = getDefaultModelId()
  if (
    currentDefault !== undefined &&
    !nextModels.some((model) => model.modelId === currentDefault)
  ) {
    clearDefaultModelId()
  }
}

function utf8ByteLength(text: string): number {
  return new TextEncoder().encode(text).length
}

/** 压缩提示词校验：去除首尾空白后按 UTF-8 字节上限校验 */
export function compactionPromptValidationError(prompt: string | null | undefined): string | null {
  const text = prompt ?? ''
  if (utf8ByteLength(text.trim()) > MAX_COMPACTION_PROMPT_BYTES) {
    return '压缩提示词不能超过 16 KB'
  }
  return null
}

/**
 * 压缩配置校验：与后端保存规则一致。
 *
 * @param input 压缩配置
 * @param defaultModelContextTokens 当前默认模型最大上下文，未配置或无效传 null/0
 */
export function compactionValidationError(
  input: CompactionValidationInput,
  defaultModelContextTokens: number | null | undefined,
): string | null {
  const triggerType = input.triggerType ?? ''
  if (!triggerType) {
    return null
  }
  const mode = input.compactionMode ?? ''
  if (mode !== CompactionMode.Window && mode !== CompactionMode.ModelSummary) {
    return '请选择压缩方式'
  }
  if (mode === CompactionMode.Window) {
    const windowSize = input.windowSize
    if (
      windowSize === null ||
      windowSize === undefined ||
      !Number.isInteger(windowSize) ||
      windowSize <= 0
    ) {
      return '保留窗口条数必须为正整数'
    }
  }
  const triggerValue = input.triggerValue
  if (triggerType === CompactionTriggerType.ContextPercent) {
    if (
      triggerValue === null ||
      triggerValue === undefined ||
      !Number.isInteger(triggerValue) ||
      triggerValue < 1 ||
      triggerValue > 100
    ) {
      return '上下文百分比范围 1–100'
    }
    if (!defaultModelContextTokens || defaultModelContextTokens <= 0) {
      return '请先配置默认模型最大上下文'
    }
  } else if (triggerType === CompactionTriggerType.TokenCount) {
    if (
      triggerValue === null ||
      triggerValue === undefined ||
      !Number.isInteger(triggerValue) ||
      triggerValue <= 0
    ) {
      return '预估 token 阈值必须为正整数'
    }
  } else {
    return '请选择压缩触发方式'
  }
  const prompt = input.compactionPrompt ?? ''
  if (mode === CompactionMode.ModelSummary && prompt.trim().length === 0) {
    return '模型压缩必须填写压缩提示词'
  }
  return compactionPromptValidationError(prompt)
}
