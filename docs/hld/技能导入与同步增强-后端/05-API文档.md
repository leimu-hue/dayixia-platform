# 接口设计文档：搭一下 + 技能管理三职责重构

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1210.77 | 2026-12-10 | leimu-hue | 定义重构后技能获取、候选、提交、管理与分发 API，移除旧导入兼容契约 |
| 1.26.1211.1 | 2026-12-11 | leimu-hue | 补充头像调用方说明：上传与读取 URI 不变，内部改用通用资源引用 |

## 一、接口清单

### 1.1 对接通用约定

- 全部管理接口位于 `/api/admin/ai/skills`，需要管理员登录态。
- 写请求需提供 `X-XSRF-TOKEN`，与 `XSRF-TOKEN` Cookie 相等。
- 统一响应 `{ "code": ..., "msg": ..., "data": ... }`；成功 HTTP 200、`code=0`。
- 上传使用 `multipart/form-data`，JSON 请求使用 `application/json;charset=UTF-8`。
- 本文只定义管理端 HTTP 契约；智能体加载通过既有内部服务/工具契约，不新增公开管理 URI。
- `dayixia-file-resource` 是后端内部 Maven 模块，仅通过 Java `api` 包供业务模块调用；不暴露 HTTP 端点、不属于本接口文档的管理 URI 清单。
- 头像上传与匿名读取仍由用户模块既有 URI 提供，契约不变；本专题只把其存储与旧引用清理接入 `dayixia-file-resource`。具体字段见 `docs/apis/用户模块.md`。

### 1.2 本模块响应码

| 响应码 | HTTP | 说明 |
|--------|------|------|
| 0 | 200 | 成功 |
| 40001 | 400 | 参数校验失败 |
| 40002 | 400 | 文件类型不支持；只接受 ZIP 或名为 `SKILL.md` 的 Markdown 文件 |
| 40003 | 400 | 来源包、解压内容或资源容量超限 |
| 40101 | 401 | 未登录 |
| 40301 | 403 | 无权限或跨站校验失败 |
| 40405 | 404 | 技能或资源不存在 |
| 40906 | 409 | 技能名称冲突 |
| 42207 | 422 | 技能包非法、路径不安全或文本内容非法 |
| 42208 | 422 | 重新同步时无法定位唯一技能 |
| 42209 | 422 | 来源类型不支持 |
| 42210 | 422 | 来源不允许访问 |
| 42212 | 422 | 上传来源不支持重新同步 |
| 42213 | 422 | 同步内容改名 |
| 42214 | 422 | 批次不存在或已清理 |
| 42215 | 422 | 批次已过期 |
| 42216 | 422 | 批次状态不允许操作 |
| 42217 | 422 | 候选越权或提交数超限 |
| 42218 | 422 | 操作者已有活跃批次 |
| 50001 | 500 | 资源存储异常 |
| 50201 | 502 | 远端获取失败 |
| 50401 | 504 | 远端获取超时 |

### 1.3 接口清单

| 模块 | 类型 | URI | 协议 | 鉴权 | 用途 |
|------|------|-----|------|------|------|
| 技能管理 | GET | `/api/admin/ai/skills` | HTTPS | 管理员 | 分页查询技能 |
| 技能管理 | GET | `/api/admin/ai/skills/{id}` | HTTPS | 管理员 | 查询技能详情 |
| 技能获取/解析 | POST | `/api/admin/ai/skills/imports/upload` | HTTPS | 管理员 | 上传 ZIP/Markdown 获取资源并建立候选批次 |
| 技能获取/解析 | POST | `/api/admin/ai/skills/imports/remote` | HTTPS | 管理员 | 从远端获取包并建立候选批次 |
| 技能批次 | GET | `/api/admin/ai/skills/imports` | HTTPS | 管理员 | 查询可继续批次 |
| 技能批次 | GET | `/api/admin/ai/skills/imports/{batchId}` | HTTPS | 管理员 | 查询批次与候选分页 |
| 技能批次 | DELETE | `/api/admin/ai/skills/imports/{batchId}` | HTTPS | 管理员 | 放弃批次并登记原始包资源清理 |
| 技能批次 | POST | `/api/admin/ai/skills/imports/{batchId}/commit` | HTTPS | 管理员 | 选择候选并逐项注册 |
| 技能管理 | PUT | `/api/admin/ai/skills/{id}` | HTTPS | 管理员 | 编辑描述、使用提示、排序 |
| 技能管理 | PUT | `/api/admin/ai/skills/{id}/status` | HTTPS | 管理员 | 启用/停用 |
| 技能管理 | DELETE | `/api/admin/ai/skills/{id}` | HTTPS | 管理员 | 删除技能并登记资源清理 |
| 技能管理 | POST | `/api/admin/ai/skills/{id}/resync` | HTTPS | 管理员 | 重新获取、解析并更新单个远端技能 |
| 技能管理 | GET | `/api/admin/ai/skills/{id}/files/{*path}` | HTTPS | 管理员 | 预览文本引用文件 |

### 1.4 头像调用方

头像接口不属于技能管理 URI，也不由文件资源模块提供；本节只说明接入后的契约不变项。

| 操作 | URI | 变化 |
|------|-----|------|
| 上传头像 | `POST /api/user/avatar` | 契约不变；返回 URL 的引用段改为不透明资源引用，保留图片后缀 |
| 读取头像 | `GET /api/files/avatars/{ref}.{ext}` | 契约不变；`{ref}` 为 URL 安全的资源引用，`{ext}` 为图片后缀；非法或不存在按文件不存在处理 |
| 保存资料 | `PUT /api/user/me` | 契约不变；替换或清空头像时旧引用由用户模块同事务登记清理 |

## 二、接口定义

### 2.1 上传包并创建候选批次

**接口名称**：上传技能包并创建批次

**描述**：上传 ZIP 或名为 `SKILL.md` 的 Markdown 文件，平台先将原始包保存为资源，再扫描并返回候选。单文件来源不接受任意 Markdown 文件名的技能兜底。

**URI**：`/api/admin/ai/skills/imports/upload`

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员；写请求需 XSRF 校验。

**请求参数（Query String）**：无。

**请求体（Body）**：`multipart/form-data`。

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| file | file | 是 | `.zip` 或名为 `SKILL.md` 的 Markdown 文件 |

**返回参数**：`data` 为 `SkillImportBatch`；字段见 2.4。

**响应码说明**：`0`、`40001`、`40002`、`40003`、`42207`、`42218`、`50001`。

**调用示例**：

```text
POST /api/admin/ai/skills/imports/upload
Content-Type: multipart/form-data
file=@skills.zip
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "batchId": "6f1c2a7e4b9d4f0a8c3e5d7b1a9f2c4e",
    "status": "SELECTABLE",
    "sourceType": "UPLOAD",
    "sourceFileName": "skills.zip",
    "candidateTotal": 2,
    "candidatePage": 1,
    "candidates": [
      { "candidateId": "c-1", "path": "skills/forms", "name": "form-builder", "fileCount": 3, "status": "READY", "warnings": [] },
      { "candidateId": "c-2", "path": "skills/tables", "name": "table-helper", "fileCount": 2, "status": "READY", "warnings": [] }
    ],
    "expiresAt": "2026-12-11T12:00:00+08:00"
  }
}
```

### 2.2 远端获取并创建候选批次

**接口名称**：远端技能包获取并创建批次

**描述**：支持 GitHub 仓库/目录/文件来源或 HTTPS ZIP/`SKILL.md` 直链；平台执行来源校验和流式获取，保存后扫描候选。同批次查询、提交和重试不重复访问远端。

**URI**：`/api/admin/ai/skills/imports/remote`

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员；写请求需 XSRF 校验。

**请求参数（Query String）**：无。

**请求体（Body）**：

```json
{ "url": "https://github.com/dayixia/skills", "ref": "main", "path": "skills" }
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| url | string | 是 | GitHub 来源或 HTTPS ZIP/`SKILL.md` 直链 |
| ref | string | 否 | GitHub 分支/标签/提交 |
| path | string | 否 | 来源内扫描根；GitHub 为仓库路径，直链 ZIP 为包内路径；单文件直链忽略 |

**返回参数**：同 2.1，`sourceType` 为 `GITHUB` 或 `URL`，另返回 `sourceUrl`、`sourceRef`、`scanRoot`。

**响应码说明**：`0`、`40001`、`40003`、`42207`、`42209`、`42210`、`42218`、`50001`、`50201`、`50401`。

**调用示例**：

```text
POST /api/admin/ai/skills/imports/remote
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "batchId": "a1b2c3d4e5f60718293a4b5c6d7e8f90",
    "status": "SELECTABLE",
    "sourceType": "GITHUB",
    "sourceUrl": "https://github.com/dayixia/skills",
    "sourceRef": "main",
    "scanRoot": "skills",
    "candidateTotal": 1,
    "candidatePage": 1,
    "candidates": [
      { "candidateId": "c-1", "path": "form-builder", "name": "form-builder", "fileCount": 3, "status": "READY", "warnings": [] }
    ],
    "expiresAt": "2026-12-11T12:00:00+08:00"
  }
}
```

### 2.3 查询可继续批次

**接口名称**：查询当前管理员可继续批次

**描述**：返回当前管理员占用的活跃导入批次，包含准备中、候选可选或部分成功状态；跨管理员按无批次处理。

**URI**：`/api/admin/ai/skills/imports`

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员。

**请求参数（Query String）**：无。

**请求体（Body）**：无。

**返回参数**：`data.batches` 数组，最多 1 项，元素包含 `batchId`、`status`、`sourceType`、来源展示字段、`candidateTotal`、`expiresAt`。

**响应码说明**：`0`、`40101`、`40301`。

**调用示例**：`GET /api/admin/ai/skills/imports`

**返回示例**：

```json
{ "code": 0, "msg": "", "data": { "batches": [] } }
```

### 2.4 查询批次和候选

**接口名称**：查询导入批次与候选

**描述**：分页查询批次候选和历史逐项结果。

**URI**：`/api/admin/ai/skills/imports/{batchId}`

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员。

**请求参数（Path）**：`batchId`，字符串，必填。

**请求参数（Query String）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| candidatePage | int | 否 | 页码，默认 1 |
| candidateSize | int | 否 | 页面候选数，缺省使用平台配置 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data.batchId | string | 批次标识 |
| data.status | string | 批次状态 |
| data.sourceType/sourceUrl/sourceRef/scanRoot/sourceFileName | string | 来源和展示信息 |
| data.packageFormat | string | ZIP / MARKDOWN |
| data.candidates | array | 当前页候选 |
| data.candidates[].candidateId | string | 服务端候选标识 |
| data.candidates[].path/name | string | 展示路径与技能名 |
| data.candidates[].fileCount | int | 白名单资源数 |
| data.candidates[].status | string | READY / INVALID |
| data.candidates[].lastResult | string | 最近提交结果 |
| data.candidateTotal/candidatePage/hiddenCount | int | 总数、当前页和未展示数 |
| data.expiresAt | string | 有效期截止 |

**响应码说明**：`0`、`42214`、`42215`。

**调用示例**：`GET /api/admin/ai/skills/imports/{batchId}?candidatePage=1`

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "batchId": "6f1c2a7e4b9d4f0a8c3e5d7b1a9f2c4e",
    "status": "PARTIAL",
    "sourceType": "UPLOAD",
    "packageFormat": "ZIP",
    "candidateTotal": 2,
    "candidatePage": 1,
    "hiddenCount": 0,
    "candidates": [
      { "candidateId": "c-1", "path": "skills/forms", "name": "form-builder", "fileCount": 3, "status": "READY", "lastResult": "FAILED" }
    ],
    "expiresAt": "2026-12-11T12:00:00+08:00"
  }
}
```

### 2.5 放弃导入批次

**接口名称**：放弃导入批次

**描述**：批次状态改为 ABANDONED，并在状态事务中登记原始包资源待清理记录。成功响应不等待物理资源删除。

**URI**：`/api/admin/ai/skills/imports/{batchId}`

**协议**：HTTPS

**请求方法**：DELETE

**鉴权**：需管理员；写请求需 XSRF 校验。

**请求参数（Path）**：`batchId`，字符串，必填。

**请求体（Body）**：无。

**返回参数**：`data` 为 null。

**响应码说明**：`0`、`42214`、`42216`。

**调用示例**：`DELETE /api/admin/ai/skills/imports/{batchId}`

**返回示例**：`{ "code": 0, "msg": "", "data": null }`

### 2.6 提交候选技能

**接口名称**：批量提交候选技能

**描述**：按批次候选标识逐项解析并注册技能。单项失败不影响其他项；失败结果持久化供重试。

**URI**：`/api/admin/ai/skills/imports/{batchId}/commit`

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员；写请求需 XSRF 校验。

**请求参数（Path）**：`batchId`，字符串，必填。

**请求体（Body）**：

```json
{ "candidateIds": ["c-1", "c-2"], "overwrite": false }
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| candidateIds | array[string] | 是 | 本批次候选标识集合，至少一项；数量不超过配置上限 |
| overwrite | boolean | 否 | 是否覆盖同名技能，缺省 false |

**返回参数**：`data` 包含 `batchId`、`batchStatus`、`total`、`succeeded`、`failed` 和 `items`；逐项包含候选 ID、技能名、CREATED/UPDATED/UNCHANGED/CONFLICT/FAILED、技能摘要及错误信息。

**响应码说明**：`0`、`40001`、`42214`、`42215`、`42216`、`42217`。单项业务失败放入 `items`，批次整体仍返回 HTTP 200。

**调用示例**：`POST /api/admin/ai/skills/imports/{batchId}/commit`

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "batchId": "6f1c2a7e4b9d4f0a8c3e5d7b1a9f2c4e",
    "batchStatus": "PARTIAL",
    "total": 2,
    "succeeded": 1,
    "failed": 1,
    "items": [
      { "candidateId": "c-1", "name": "form-builder", "status": "CREATED", "skill": { "id": 12, "name": "form-builder" }, "errorCode": 0 },
      { "candidateId": "c-2", "name": "table-helper", "status": "CONFLICT", "skill": null, "errorCode": 40906 }
    ]
  }
}
```

### 2.7 技能列表、详情、编辑、启停、删除和资源预览

这些接口保留 `/api/admin/ai/skills` 管理范围及现有语义；完整字段遵循更新后的 `docs/apis/技能模块.md` 第二章。删除技能接口在同一数据库事务中逻辑删除技能并登记其独占正式资源待清理记录，响应不等待资源删除。

| 操作 | 方法与 URI | 说明 |
|------|------------|------|
| 列表 | `GET /api/admin/ai/skills` | 分页、关键字、状态、来源筛选 |
| 详情 | `GET /api/admin/ai/skills/{id}` | 元数据、正文与资源清单 |
| 编辑 | `PUT /api/admin/ai/skills/{id}` | 描述、使用提示、排序 |
| 启停 | `PUT /api/admin/ai/skills/{id}/status` | 更新启用状态 |
| 删除 | `DELETE /api/admin/ai/skills/{id}` | 逻辑删除并异步清理独占资源 |
| 资源预览 | `GET /api/admin/ai/skills/{id}/files/{*path}` | 读取当前技能白名单文本资源 |
| 重新同步 | `POST /api/admin/ai/skills/{id}/resync` | 单技能获取、解析和更新，旧资源异步清理 |

### 2.8 移除的旧契约

旧 `/api/admin/ai/skills/batches/**` 和旧单技能 `/import`、`/import/remote` 入口不作为兼容 API 保留。新管理端按本章的 `/imports/**` 流程一次性切换；仓库 `docs/apis/技能模块.md` 同步移除旧契约。