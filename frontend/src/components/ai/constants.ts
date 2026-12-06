import type { ConnectivityCategory, Modality, ModelProtocol } from '@/api/types/ai'

/**
 * AI 模型配置的展示口径：枚举值到中文文案的唯一映射。
 * 表格、表单、通道概览与测试结果共用，其他 AI 相关页面也可直接引用。
 */

/** 模态选项：输入与输出共用 */
export const MODALITY_OPTIONS: { label: string; value: Modality }[] = [
  { label: '文本', value: 'TEXT' },
  { label: '图片', value: 'IMAGE' },
  { label: '音频', value: 'AUDIO' },
  { label: '视频', value: 'VIDEO' },
]

export const MODALITY_LABELS: Record<Modality, string> = {
  TEXT: '文本',
  IMAGE: '图片',
  AUDIO: '音频',
  VIDEO: '视频',
}

/** 协议选项：本期只有 OpenAI 兼容 */
export const PROTOCOL_OPTIONS: { label: string; value: ModelProtocol }[] = [
  { label: 'OpenAI 兼容', value: 'OPENAI_COMPATIBLE' },
]

export const PROTOCOL_LABELS: Record<ModelProtocol, string> = {
  OPENAI_COMPATIBLE: 'OpenAI 兼容',
}

/** 连通性测试结果分类文案 */
export const CONNECTIVITY_LABELS: Record<ConnectivityCategory, string> = {
  SUCCESS: '成功',
  AUTH_FAILED: '鉴权失败',
  MODEL_NOT_FOUND: '模型不存在',
  TIMEOUT: '超时',
  NETWORK: '网络异常',
  SERVER_ERROR: '服务端错误',
  UNKNOWN: '未知异常',
}

/** 等宽字体：模型标识、密钥、Base URL 等机器可读内容统一用它 */
export const MONO_FONT_FAMILY = 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace'
