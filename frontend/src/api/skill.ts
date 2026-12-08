import { IMPORT_TIMEOUT_MS, request } from '@/api/client'
import type {
  Skill,
  SkillDetail,
  SkillImportResult,
  SkillPageQuery,
  SkillPageResult,
  SkillRemoteImportPayload,
  SkillResource,
  SkillUpdatePayload,
  SkillUploadPayload,
} from '@/api/types/skill'
import type { EnabledStatus } from '@/api/types/common'

/**
 * 资源路径逐段编码：后端用 `{*path}` 接收带 `/` 的相对路径，
 * 冒号、空格等字符必须逐段转义，但分隔符 `/` 要保留。
 */
export function encodeResourcePath(path: string): string {
  return path
    .split('/')
    .map((segment) => encodeURIComponent(segment))
    .join('/')
}

/** 分页查询技能（2.1）：只返回摘要，不含正文与资源 */
export function fetchSkills(params: SkillPageQuery): Promise<SkillPageResult> {
  const query = new URLSearchParams()
  query.set('page', String(params.page))
  query.set('size', String(params.size))
  if (params.keyword) query.set('keyword', params.keyword)
  if (params.status !== undefined) query.set('status', String(params.status))
  if (params.sourceType) query.set('sourceType', params.sourceType)
  return request<SkillPageResult>(`/admin/ai/skills?${query.toString()}`)
}

/** 查询技能详情（2.2）：含指令正文与资源清单 */
export function fetchSkill(id: number): Promise<SkillDetail> {
  return request<SkillDetail>(`/admin/ai/skills/${id}`)
}

/** 上传 ZIP / Markdown 导入技能（2.3） */
export function importSkillPackage(payload: SkillUploadPayload): Promise<SkillImportResult> {
  const form = new FormData()
  form.append('file', payload.file)
  if (payload.path) form.append('path', payload.path)
  form.append('overwrite', String(payload.overwrite))
  return request<SkillImportResult>(
    '/admin/ai/skills/import',
    { method: 'POST', body: form },
    IMPORT_TIMEOUT_MS,
  )
}

/** 从 GitHub / HTTPS 地址导入技能（2.4） */
export function importSkillRemote(payload: SkillRemoteImportPayload): Promise<SkillImportResult> {
  return request<SkillImportResult>(
    '/admin/ai/skills/import/remote',
    {
      method: 'POST',
      body: JSON.stringify(payload),
    },
    IMPORT_TIMEOUT_MS,
  )
}

/** 编辑描述、使用提示与排序（2.5）：名称、正文、资源与来源不可改 */
export function updateSkill(id: number, payload: SkillUpdatePayload): Promise<Skill> {
  return request<Skill>(`/admin/ai/skills/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 启用 / 停用技能（2.6） */
export function updateSkillStatus(id: number, status: EnabledStatus): Promise<null> {
  return request<null>(`/admin/ai/skills/${id}/status`, {
    method: 'PUT',
    body: JSON.stringify({ status }),
  })
}

/** 删除技能（2.7）：逻辑删除，名称可重新导入 */
export function deleteSkill(id: number): Promise<null> {
  return request<null>(`/admin/ai/skills/${id}`, { method: 'DELETE' })
}

/** 按原来源重新同步远程技能（2.9）：上传来源会返回 42212 */
export function resyncSkill(id: number): Promise<SkillImportResult> {
  return request<SkillImportResult>(`/admin/ai/skills/${id}/resync`, { method: 'POST' })
}

/** 预览技能文本资源（2.8）：路径必须属于该技能，单文件不超过 1 MB */
export function fetchSkillResource(id: number, path: string): Promise<SkillResource> {
  return request<SkillResource>(`/admin/ai/skills/${id}/files/${encodeResourcePath(path)}`)
}
