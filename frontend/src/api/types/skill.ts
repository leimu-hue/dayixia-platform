/**
 * 技能管理出入参类型，字段严格对应 docs/hld/技能管理-后端/05-API文档.md。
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
  createTime: string
  updateTime: string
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

/** 导入警告（API 文档 2.3） */
export interface SkillImportWarning {
  /** SKIPPED_FILE / IGNORED_SYSTEM_FILE / NAME_DIR_MISMATCH / RESOURCE_OUTSIDE_BUNDLE */
  code: string
  path: string
  /** 英文技术说明，不展示给最终用户 */
  message: string
}

/** 多技能包候选（API 文档 2.3）：path 可直接作为下次请求的包内子路径 */
export interface SkillImportCandidate {
  path: string
  name: string
}

/** 导入 / 重新同步结果（API 文档 2.3、2.9） */
export interface SkillImportResult {
  /** 需要指定 path 时为 null */
  skill: Skill | null
  created: boolean
  /** 摘要相同且覆盖时为 false */
  changed: boolean
  /** 包内存在多个技能且未指定 path 时为 true，此时未写入任何数据 */
  needPath: boolean
  candidates: SkillImportCandidate[]
  warnings: SkillImportWarning[]
}

/** 上传导入入参（API 文档 2.3） */
export interface SkillUploadPayload {
  file: File
  /** 包内技能子路径；包内有多个技能时必填 */
  path?: string
  overwrite: boolean
}

/** 远程导入入参（API 文档 2.4） */
export interface SkillRemoteImportPayload {
  /** GitHub 仓库 / tree / blob / raw 地址，或 HTTPS 的 zip / md 直链 */
  url: string
  /** 分支 / 标签 / 提交，优先于 URL 中的 ref */
  ref?: string
  /** 仓库内技能子路径，优先于 URL 中的 path */
  path?: string
  overwrite: boolean
}

/** 编辑技能元数据入参（API 文档 2.5）：省略表示不修改 */
export interface SkillUpdatePayload {
  /** 1–1024 字符 */
  description?: string
  /** 0–2048 字符 */
  whenToUse?: string
  /** 0–9999 */
  sort?: number
}

/** 技能资源文本内容（API 文档 2.8） */
export interface SkillResource {
  path: string
  content: string
  /** UTF-8 字节数 */
  size: number
}
