/**
 * 技能管理出入参类型，字段严格对应技能导入与同步增强专题的 API 契约。
 */

import type { EnabledStatus } from '@/api/types/common'

/** 技能来源，对齐后端 ai.skill.api.enums.SkillSourceType */
export const SkillSourceType = {
  Upload: 'UPLOAD',
  Github: 'GITHUB',
  Url: 'URL',
} as const

export type SkillSourceType = (typeof SkillSourceType)[keyof typeof SkillSourceType]

/** 技能摘要（API 文档 2.1）：不含正文与资源内容 */
export interface Skill {
  id: number
  name: string
  description: string
  whenToUse: string
  status: EnabledStatus
  sort: number
  sourceType: SkillSourceType
  /** 本地上传为空串 */
  sourceUrl: string
  /** 资源文件数 */
  fileCount: number
  /** 正文与资源总字节数 */
  totalSize: number
  /** 覆盖导入版本号 */
  revision: number
  /** 当前已发布版本 ID；未发布为 0 */
  currentVersionId: number
  /** 唯一编辑版本 ID；不存在为 0 */
  editVersionId: number
  createTime: string
  updateTime: string
}

/** 技能版本状态 */
export const SkillVersionStatus = {
  Published: 'PUBLISHED',
  Edit: 'EDIT',
} as const

export type SkillVersionStatus = (typeof SkillVersionStatus)[keyof typeof SkillVersionStatus]

/** 技能版本摘要 */
export interface SkillVersion {
  id: number
  revision: number
  status: SkillVersionStatus
  current: boolean
  description: string
  entrySize: number
  fileCount: number
  totalSize: number
  activeSessionCount: number
  baseVersionId: number
  baseRevision: number
  publishNote: string
  publishedTime: string
  createTime: string
}

/** 技能版本资源索引 */
export type SkillVersionFile = SkillFile

/** 技能版本详情：内容与来源均为不可变快照 */
export interface SkillVersionDetail extends SkillVersion {
  skillId: number
  name: string
  whenToUse: string
  metadata: Record<string, unknown>
  entryContent: string
  entrySha256: string
  packageDigest: string
  sourceType: SkillSourceType
  sourceUrl: string
  sourceRef: string
  sourcePath: string
  files: SkillVersionFile[]
}

/** 版本列表分页参数 */
export interface SkillVersionPageQuery {
  page: number
  size: number
  status?: SkillVersionStatus
}

/** 版本列表分页结果 */
export interface SkillVersionPageResult {
  total: number
  page: number
  size: number
  list: SkillVersion[]
}

/** 版本对比接口返回的摘要 */
export interface SkillVersionSummary {
  id: number
  revision: number
  status: SkillVersionStatus
  description: string
}

/** 版本资源变更类型 */
export const SkillVersionResourceChangeType = {
  Added: 'ADDED',
  Removed: 'REMOVED',
  Modified: 'MODIFIED',
} as const

export type SkillVersionResourceChangeType =
  (typeof SkillVersionResourceChangeType)[keyof typeof SkillVersionResourceChangeType]

/** 版本资源变更 */
export interface SkillVersionResourceChange {
  path: string
  change: SkillVersionResourceChangeType
  baseSize: number
  targetSize: number
}

/** 版本对比结果 */
export interface SkillVersionCompare {
  base: SkillVersionSummary
  target: SkillVersionSummary
  entryChanged: boolean
  entryDiff: string
  diffTruncated: boolean
  resourceChanges: SkillVersionResourceChange[]
}

/** 创建或覆盖编辑版本的请求 */
export interface EnsureSkillEditVersionPayload {
  baseVersionId?: number
  overwrite?: boolean
}

/** 发布编辑版本请求 */
export interface PublishSkillEditVersionPayload {
  note?: string
}

/** 技能资源索引（API 文档 2.2） */
export interface SkillFile {
  path: string
  /** UTF-8 字节数 */
  size: number
  sha256: string
}

/** 技能详情（API 文档 2.2）：在摘要基础上追加正文、来源细节与资源清单 */
export interface SkillDetail extends Skill {
  /** 指令正文（Markdown） */
  content: string
  /** frontmatter 元数据，无则为空对象 */
  metadata: Record<string, unknown>
  /** 分支 / 标签 / 提交 */
  sourceRef: string
  /** 仓库内子路径 */
  sourcePath: string
  packageDigest: string
  files: SkillFile[]
}

/** 技能分页查询参数（API 文档 2.1） */
export interface SkillPageQuery {
  page: number
  size: number
  /** 名称或描述关键字，最长 64 */
  keyword?: string
  status?: EnabledStatus
  /** 省略表示全部来源 */
  sourceType?: SkillSourceType
}

/** 技能分页返回（API 文档 2.1） */
export interface SkillPageResult {
  total: number
  page: number
  size: number
  list: Skill[]
}

/** 导入警告（接口文档 3.1）：message 是英文技术说明，界面只展示中文口径 + 路径 */
export interface SkillImportWarning {
  /** SKIPPED_FILE / IGNORED_SYSTEM_FILE / NAME_DIR_MISMATCH / NESTED_SKILL / MISSING_ANCHOR / SCAN_ROOT_EMPTY */
  code: string
  path: string
  /** 英文技术说明，不展示给最终用户 */
  message: string
}

/** 暂存批次状态机：准备 / 查询 / 放弃 / 提交共用同一枚举 */
export const SkillBatchStatus = {
  Preparing: 'PREPARING',
  Selectable: 'SELECTABLE',
  Partial: 'PARTIAL',
  Committed: 'COMMITTED',
  Expired: 'EXPIRED',
  Abandoned: 'ABANDONED',
  Failed: 'FAILED',
} as const

export type SkillBatchStatus = (typeof SkillBatchStatus)[keyof typeof SkillBatchStatus]

/** 候选技能解析状态：与批次状态机、逐项结果状态互不混用 */
export const SkillCandidateStatus = {
  Ready: 'READY',
  Invalid: 'INVALID',
} as const

export type SkillCandidateStatus = (typeof SkillCandidateStatus)[keyof typeof SkillCandidateStatus]

/** 逐项提交结果：空串表示该候选从未提交 */
export const SkillBatchItemStatus = {
  None: '',
  Created: 'CREATED',
  Updated: 'UPDATED',
  Unchanged: 'UNCHANGED',
  Conflict: 'CONFLICT',
  Failed: 'FAILED',
} as const

export type SkillBatchItemStatus = (typeof SkillBatchItemStatus)[keyof typeof SkillBatchItemStatus]

/** 候选技能（接口文档 2.4）：使用候选 ID 提交，path 仅用于展示 */
export interface SkillBatchCandidate {
  candidateId: string
  path: string
  /** 说明文件中的技能名称；解析失败时为空串 */
  name: string
  /** 该技能目录下允许导入的文件数 */
  fileCount: number
  status: SkillCandidateStatus
  message: string
  /** 最近一次提交结果；空串表示未提交 */
  lastResult: SkillBatchItemStatus
  /** 最近一次提交失败码；未提交或成功为 0 */
  lastErrorCode: number
}

/** 暂存批次详情 */
export interface SkillBatch {
  batchId: string
  status: SkillBatchStatus
  sourceType: SkillSourceType
  /** 上传来源原始文件名；远程批次为空串 */
  sourceFileName: string
  /** 归一化来源地址；上传为空串 */
  sourceUrl: string
  /** 实际版本标识；上传与 URL 直链为空串 */
  sourceRef: string
  /** 批次级扫描根：GITHUB 为仓库内子目录，URL 直链为压缩包内子目录；空串表示来源根 */
  scanRoot: string
  /** 有效期截止时间（ISO 8601） */
  expiresAt: string
  candidates: SkillBatchCandidate[]
  candidateTotal: number
  candidatePage: number
  /** 本页未列出的候选数量 */
  hiddenCount: number
  warnings: SkillImportWarning[]
}

/** 可继续批次摘要 */
export interface SkillBatchSummary {
  batchId: string
  status: SkillBatchStatus
  sourceType: SkillSourceType
  sourceFileName: string
  sourceUrl: string
  sourceRef: string
  scanRoot: string
  candidateTotal: number
  expiresAt: string
  updateTime: string
}

/** 可继续批次清单：最多 1 条 */
export interface SkillBatchListResult {
  batches: SkillBatchSummary[]
}

/** 远程准备入参：不含 overwrite，覆盖只在提交时决定 */
export interface SkillBatchRemotePayload {
  /** GitHub 仓库 / tree / blob / raw 地址，或 HTTPS 的 zip / SKILL.md 直链 */
  url: string
  /** 分支 / 标签 / 提交，优先于 URL 中的值 */
  ref?: string
  /** 来源内子目录，作为取源与扫描根；不作为提交项 */
  path?: string
}

/** 批量提交入参：通过候选 ID 选择，不依赖展示路径 */
export interface SkillBatchCommitPayload {
  candidateIds: string[]
  /** 作用于整批，缺省 false */
  overwrite?: boolean
}

/** 逐项提交结果 */
export interface SkillBatchItemResult {
  candidateId: string
  path: string
  name: string
  status: SkillBatchItemStatus
  /** 成功时的技能摘要，失败时为 null */
  skill: Skill | null
  /** 失败码；成功时为 0 */
  errorCode: number
  /** 失败原因（国际化文案） */
  errorMessage: string
  warnings: SkillImportWarning[]
}

/** 批量提交结果 */
export interface SkillBatchCommitResult {
  batchId: string
  /** COMMITTED 表示全部成功；PARTIAL 表示存在失败项，可在有效期内重试 */
  batchStatus: SkillBatchStatus
  total: number
  succeeded: number
  failed: number
  items: SkillBatchItemResult[]
}

/** 重新同步结果（接口文档 2.8）：与导入结果分离，不含候选与 needPath */
export interface SkillResyncResult {
  skill: Skill | null
  /** 摘要相同且覆盖时为 false */
  changed: boolean
  warnings: SkillImportWarning[]
}

/** 技能资源文本内容（API 文档 2.8） */
export interface SkillResource {
  path: string
  content: string
  /** UTF-8 字节数 */
  size: number
}
