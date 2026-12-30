import type { AgentModelRef } from '@/api/types/agent'

/**
 * 智能体表单的纯校验规则：新建与编辑共用同一口径，避免文案与判断漂移。
 */

/** 推荐问题数量上限 */
const MAX_SUGGESTED_QUESTIONS = 6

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
