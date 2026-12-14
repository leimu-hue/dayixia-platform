/** 智能体管理的展示口径：只放与接口无关的界面常量。 */

/** 预设图标：与原型一致，本期不做图片上传 */
export const AGENT_ICONS = [
  { value: '🧑‍💻', label: '🧑‍💻 代码' },
  { value: '🔍', label: '🔍 检索' },
  { value: '🧪', label: '🧪 测试' },
  { value: '📄', label: '📄 文档' },
  { value: '📊', label: '📊 数据' },
  { value: '🗂️', label: '🗂️ 整理' },
  { value: '📱', label: '📱 应用' },
  { value: '✨', label: '✨ 通用' },
] as const

/** 列表页默认页大小 */
export const AGENT_PAGE_SIZE = 12
