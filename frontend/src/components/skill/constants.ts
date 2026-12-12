import { EnabledStatus } from '@/api/types/common'
import {
  SkillBatchItemStatus,
  SkillBatchStatus,
  SkillCandidateStatus,
  SkillSourceType,
} from '@/api/types/skill'

/**
 * 技能管理的展示口径：枚举值到中文文案的唯一映射，列表、详情与导入弹窗共用。
 * 文案用 Record<枚举, string>（漏 key 编译报错），选项从同一份常量对象派生，不另手写取值。
 */

/** 来源文案：列表标签与筛选下拉共用 */
export const SOURCE_TYPE_LABELS: Record<SkillSourceType, string> = {
  [SkillSourceType.Upload]: '本地上传',
  [SkillSourceType.Github]: 'GitHub',
  [SkillSourceType.Url]: '远程地址',
}

/** 来源选项：顺序与常量对象声明顺序一致 */
export const SOURCE_TYPE_OPTIONS = Object.values(SkillSourceType).map((value) => ({
  value,
  label: SOURCE_TYPE_LABELS[value],
}))

/** 状态筛选项：与接口取值同源；「全部」由下拉的清除表示，不设哨兵值 */
export const STATUS_OPTIONS: { label: string; value: EnabledStatus }[] = [
  { label: '已启用', value: EnabledStatus.Enabled },
  { label: '已停用', value: EnabledStatus.Disabled },
]

/** 导入警告码文案：message 是英文技术说明，界面只展示中文口径 + 路径 */
export const IMPORT_WARNING_LABELS: Record<string, string> = {
  SKIPPED_FILE: '跳过了不支持的文件类型',
  IGNORED_SYSTEM_FILE: '忽略了系统文件',
  NAME_DIR_MISMATCH: '目录名与 frontmatter 中的 name 不一致',
  NESTED_SKILL: '存在被上层技能目录覆盖的嵌套技能',
  MISSING_ANCHOR: '目录内没有 SKILL.md',
  SCAN_ROOT_EMPTY: '扫描根在来源内没有命中文件',
}

/** 批次状态文案（与后端 7 态枚举同源）：状态标签与继续卡片共用 */
export const BATCH_STATUS_LABELS: Record<SkillBatchStatus, string> = {
  [SkillBatchStatus.Preparing]: '准备中',
  [SkillBatchStatus.Selectable]: '待勾选',
  [SkillBatchStatus.Partial]: '部分成功',
  [SkillBatchStatus.Committed]: '已提交',
  [SkillBatchStatus.Expired]: '已过期',
  [SkillBatchStatus.Abandoned]: '已放弃',
  [SkillBatchStatus.Failed]: '准备失败',
}

/** 批次状态标签色：语义色取自 antd Tag 预设 */
export const BATCH_STATUS_COLORS: Record<SkillBatchStatus, string> = {
  [SkillBatchStatus.Preparing]: 'processing',
  [SkillBatchStatus.Selectable]: 'default',
  [SkillBatchStatus.Partial]: 'warning',
  [SkillBatchStatus.Committed]: 'success',
  [SkillBatchStatus.Expired]: 'default',
  [SkillBatchStatus.Abandoned]: 'default',
  [SkillBatchStatus.Failed]: 'error',
}

/** 候选解析状态文案：`INVALID` 表示说明文件无法解析，不可勾选 */
export const CANDIDATE_STATUS_LABELS: Record<SkillCandidateStatus, string> = {
  [SkillCandidateStatus.Ready]: '可提交',
  [SkillCandidateStatus.Invalid]: '说明文件无法解析',
}

/** 逐项提交结果文案：空串表示从未提交，与后端 `NONE("")` 对应 */
export const ITEM_STATUS_LABELS: Record<SkillBatchItemStatus, string> = {
  [SkillBatchItemStatus.None]: '未提交',
  [SkillBatchItemStatus.Created]: '新建',
  [SkillBatchItemStatus.Updated]: '已覆盖',
  [SkillBatchItemStatus.Unchanged]: '无变化',
  [SkillBatchItemStatus.Conflict]: '同名冲突',
  [SkillBatchItemStatus.Failed]: '失败',
}

/** 逐项结果标签色 */
export const ITEM_STATUS_COLORS: Record<SkillBatchItemStatus, string> = {
  [SkillBatchItemStatus.None]: 'default',
  [SkillBatchItemStatus.Created]: 'success',
  [SkillBatchItemStatus.Updated]: 'success',
  [SkillBatchItemStatus.Unchanged]: 'default',
  [SkillBatchItemStatus.Conflict]: 'warning',
  [SkillBatchItemStatus.Failed]: 'error',
}

/** 逐项结果的失败定位：`CONFLICT` / `FAILED` 属于需要重试的项 */
export function isItemRetryable(status: SkillBatchItemStatus): boolean {
  return status === SkillBatchItemStatus.Conflict || status === SkillBatchItemStatus.Failed
}

/** 候选单页上限：与后端 `max-candidates` 默认值一致，仅用于文案提示 */
export const CANDIDATE_PAGE_SIZE = 5

/** 导入允许的文件：与后端 40002 的校验口径一致 */
export const IMPORT_ACCEPT = '.zip,.md,.markdown'

/** 单文件大小上限 10 MB，前端先拦一次，避免白跑一次上传 */
export const IMPORT_MAX_BYTES = 10 * 1024 * 1024

/** 等宽字体：技能名称、来源地址、资源路径等机器可读内容统一用它 */
export const MONO_FONT_FAMILY = 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace'

/** 技能入口文件名：后端按此名取正文，前端只用它把正文交给 Markdown 渲染（正文恒为 Markdown） */
export const SKILL_ENTRY_FILE = 'SKILL.md'
