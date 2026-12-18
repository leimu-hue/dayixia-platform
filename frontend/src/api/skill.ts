import { IMPORT_TIMEOUT_MS, request } from '@/api/client'
import type {
  SkillBatch,
  SkillBatchCommitPayload,
  SkillBatchCommitResult,
  SkillBatchListResult,
  SkillBatchRemotePayload,
  SkillDetail,
  SkillPageQuery,
  SkillPageResult,
  SkillResyncResult,
  SkillResource,
  SkillVersion,
  SkillVersionCompare,
  SkillVersionDetail,
  SkillVersionPageQuery,
  SkillVersionPageResult,
  EnsureSkillEditVersionPayload,
  PublishSkillEditVersionPayload,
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

/**
 * 上传技能包创建暂存批次。
 *
 * <p>只建立暂存批次并扫描候选，不写入正式技能库；同一管理员已有未完成批次时返回 42233。
 */
export function prepareSkillBatchUpload(file: File): Promise<SkillBatch> {
  const form = new FormData()
  form.append('file', file)
  return request<SkillBatch>('/admin/ai/skills/imports/upload', { method: 'POST', body: form }, IMPORT_TIMEOUT_MS)
}

/** 从 GitHub / HTTPS 地址创建暂存批次：取源与扫描一次完成，后续查询不再访问外部来源 */
export function prepareSkillBatchRemote(payload: SkillBatchRemotePayload): Promise<SkillBatch> {
  return request<SkillBatch>(
    '/admin/ai/skills/imports/remote',
    { method: 'POST', body: JSON.stringify(payload) },
    IMPORT_TIMEOUT_MS,
  )
}

/** 查询可继续的暂存批次：打开导入弹窗先调它，最多 1 条 */
export function fetchResumableSkillBatches(): Promise<SkillBatchListResult> {
  return request<SkillBatchListResult>('/admin/ai/skills/imports')
}

/** 查询暂存批次与候选清单：候选超过单页上限时按页取回 */
export function fetchSkillBatch(
  batchId: string,
  candidatePage = 1,
  candidateSize?: number,
): Promise<SkillBatch> {
  const query = new URLSearchParams()
  query.set('candidatePage', String(candidatePage))
  if (candidateSize !== undefined) query.set('candidateSize', String(candidateSize))
  return request<SkillBatch>(`/admin/ai/skills/imports/${batchId}?${query.toString()}`)
}

/** 放弃暂存批次：释放活跃槽位，已写入平台的技能不受影响 */
export function abandonSkillBatch(batchId: string): Promise<null> {
  return request<null>(`/admin/ai/skills/imports/${batchId}`, { method: 'DELETE' })
}

/** 批量提交暂存技能：逐项独立判定，单项失败不影响其它项 */
export function commitSkillBatch(
  batchId: string,
  payload: SkillBatchCommitPayload,
): Promise<SkillBatchCommitResult> {
  return request<SkillBatchCommitResult>(
    `/admin/ai/skills/imports/${batchId}/commit`,
    { method: 'POST', body: JSON.stringify(payload) },
    IMPORT_TIMEOUT_MS,
  )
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

/** 按原来源重新同步远程技能（2.8）：上传来源会返回 42212；结果与导入结果结构分离 */
export function resyncSkill(id: number): Promise<SkillResyncResult> {
  return request<SkillResyncResult>(`/admin/ai/skills/${id}/resync`, { method: 'POST' }, IMPORT_TIMEOUT_MS)
}

/** 预览技能文本资源（2.8）：路径必须属于该技能，单文件不超过 1 MB */
export function fetchSkillResource(id: number, path: string): Promise<SkillResource> {
  return request<SkillResource>(`/admin/ai/skills/${id}/files/${encodeResourcePath(path)}`)
}

/** 查询技能版本列表 */
export function fetchSkillVersions(
  id: number,
  params: SkillVersionPageQuery,
): Promise<SkillVersionPageResult> {
  const query = new URLSearchParams()
  query.set('page', String(params.page))
  query.set('size', String(params.size))
  if (params.status) query.set('status', params.status)
  return request<SkillVersionPageResult>(`/admin/ai/skills/${id}/versions?${query.toString()}`)
}

/** 查询技能版本快照 */
export function fetchSkillVersion(id: number, versionId: number): Promise<SkillVersionDetail> {
  return request<SkillVersionDetail>(`/admin/ai/skills/${id}/versions/${versionId}`)
}

/** 预览技能版本资源 */
export function fetchSkillVersionResource(
  id: number,
  versionId: number,
  path: string,
): Promise<SkillResource> {
  return request<SkillResource>(
    `/admin/ai/skills/${id}/versions/${versionId}/files/${encodeResourcePath(path)}`,
  )
}

/** 对比技能版本；省略基线时由服务端按基线/当前版本规则自动选择 */
export function compareSkillVersions(
  id: number,
  versionId: number,
  baseVersionId?: number,
): Promise<SkillVersionCompare> {
  const query = new URLSearchParams()
  if (baseVersionId !== undefined) query.set('baseVersionId', String(baseVersionId))
  const suffix = query.size > 0 ? `?${query.toString()}` : ''
  return request<SkillVersionCompare>(
    `/admin/ai/skills/${id}/versions/${versionId}/compare${suffix}`,
  )
}

/** 从当前或指定的已发布版本创建 / 覆盖唯一编辑版本 */
export function ensureSkillEditVersion(
  id: number,
  payload: EnsureSkillEditVersionPayload = {},
): Promise<SkillVersionDetail> {
  return request<SkillVersionDetail>(`/admin/ai/skills/${id}/edit-version`, {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

/** 发布唯一编辑版本 */
export function publishSkillEditVersion(
  id: number,
  payload: PublishSkillEditVersionPayload = {},
): Promise<SkillVersion> {
  return request<SkillVersion>(`/admin/ai/skills/${id}/edit-version/publish`, {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

/** 放弃唯一编辑版本 */
export function discardSkillEditVersion(id: number): Promise<null> {
  return request<null>(`/admin/ai/skills/${id}/edit-version`, { method: 'DELETE' })
}
