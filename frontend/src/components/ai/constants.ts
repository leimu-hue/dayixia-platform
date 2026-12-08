import { ConnectivityCategory, Modality, ModelProtocol } from '@/api/types/ai'

/**
 * AI 模型配置的展示口径：枚举值到中文文案的唯一映射。
 * 文案用 Record<枚举, string>（漏 key 编译报错），选项从同一份常量对象派生，不另手写取值。
 */

/** 模态文案：输入与输出共用 */
export const MODALITY_LABELS: Record<Modality, string> = {
  [Modality.Text]: '文本',
  [Modality.Image]: '图片',
  [Modality.Audio]: '音频',
  [Modality.Video]: '视频',
}

/** 模态选项：顺序与常量对象声明顺序一致 */
export const MODALITY_OPTIONS = Object.values(Modality).map((value) => ({
  value,
  label: MODALITY_LABELS[value],
}))

/** 协议文案：本期只有 OpenAI 兼容 */
export const PROTOCOL_LABELS: Record<ModelProtocol, string> = {
  [ModelProtocol.OpenAiCompatible]: 'OpenAI 兼容',
}

export const PROTOCOL_OPTIONS = Object.values(ModelProtocol).map((value) => ({
  value,
  label: PROTOCOL_LABELS[value],
}))

/** 连通性测试结果分类文案 */
export const CONNECTIVITY_LABELS: Record<ConnectivityCategory, string> = {
  [ConnectivityCategory.Success]: '成功',
  [ConnectivityCategory.AuthFailed]: '鉴权失败',
  [ConnectivityCategory.ModelNotFound]: '模型不存在',
  [ConnectivityCategory.Timeout]: '超时',
  [ConnectivityCategory.Network]: '网络异常',
  [ConnectivityCategory.ServerError]: '服务端错误',
  [ConnectivityCategory.Unknown]: '未知异常',
}

/** 等宽字体：模型标识、密钥、Base URL 等机器可读内容统一用它 */
export const MONO_FONT_FAMILY = 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace'
