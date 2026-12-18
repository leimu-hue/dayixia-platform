# 接口设计文档：搭一下 + 技能版本管理-后端

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1217.109 | 2026-12-17 | p-huanghq | 初始版本 |
| 1.26.1217.109 | 2026-12-17 | p-huanghq | 版本模型调整为已发布版本与唯一 edit 编辑版本；接口改为版本查看/对比与编辑版本创建/覆盖、发布、放弃；内容编辑统一走导入/同步，不提供在线保存接口 |
| 1.26.1217.110 | 2026-12-17 | p-huanghq | 会话失效通知与消息接口说明迁出至项目与会话管理专题；技能停用/删除通过 Spring 事件通知会话领域 |
| 1.26.1217.112 | 2026-12-17 | p-huanghq | 发布接口说明改为技能级缓存锁保护的事务内执行，接口契约不变 |

## 一、接口清单

### 1.1 对接通用约定（本文自包含）

**响应结构**：全部接口返回统一 JSON 结构。

| 字段 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码，0 表示成功，非 0 为业务错误码 |
| msg | string | 提示信息，失败时为按当前语言本地化的错误文案 |
| data | object / array / null | 业务数据，无数据时为 null |

**协议与鉴权**：全部业务接口走 HTTPS。本文接口位于 `/api/admin/**`，要求管理员登录态；服务端按「先 `dx_access` Cookie，后 `Authorization: Bearer` 请求头」顺序解析访问令牌，并校验 `admin` 角色。

| Cookie | 内容 | Path | HttpOnly | SameSite | Secure | Max-Age |
|--------|------|------|----------|----------|--------|---------|
| dx_access | 访问令牌 | `/` | 是 | Lax | 生产 true | 900 秒 |
| dx_refresh | 刷新令牌 | `/api/auth` | 是 | Lax | 生产 true | 2592000 秒（30 天） |
| XSRF-TOKEN | 跨站校验值 | `/` | 否 | Lax | 生产 true | 会话级 |

**请求头**：

| 请求头 | 必填 | 说明 |
|--------|------|------|
| X-XSRF-TOKEN | 所有写请求必填 | 取值必须等于 `XSRF-TOKEN` Cookie；GET 请求不校验跨站头 |
| Content-Type | 有请求体时必填 | JSON 用 `application/json;charset=UTF-8` |
| Authorization | 否 | `Bearer <accessToken>`，Cookie 不可用时的兜底载体 |
| X-Request-Id | 否 | 8–64 位字母、数字、`_`、`-`；非法值被丢弃并重新生成，以响应头 `X-Request-Id` 为准 |

**分页约定**：带分页参数的接口统一用 Query 参数 `page`（默认 1，小于 1 归一化为 1）、`size`（默认 10，截断到 1–100）；响应 `data` 结构为：

| 属性 | 类型 | 说明 |
|------|------|------|
| data.total | long | 满足条件的总条数 |
| data.page | int | 归一化后的页码 |
| data.size | int | 归一化后的页大小 |
| data.list | array | 当前页数据，无数据时为 `[]` |

**参数通用规则**：

| 类别 | 规则 |
|------|------|
| Path | `{id}`、`{versionId}` 为 long；`{*path}` 为可含 `/` 的相对路径，需逐段 URL 编码并保留 `/` 分隔符 |
| Query | 整型或枚举参数非法时返回 40001；版本状态 `status` 仅允许 `PUBLISHED` / `EDIT` |
| Body | 写请求传 JSON 对象；说明字段 `note` 可省略，长度不超过 255 字符 |
| 时间 | 出参时间字符串统一 `yyyy-MM-dd HH:mm:ss` |

**错误映射**：参数校验失败、参数缺失或类型不匹配 → 40001（HTTP 400）；未登录 / 令牌过期 / 令牌撤销 → 40101 / 40102 / 40105（HTTP 401）；角色不足 → 40301（HTTP 403）；未捕获异常 → 50000（HTTP 500）。

### 1.2 错误码与处理建议

| 响应码 | HTTP 状态 | 说明 | 处理建议 |
|--------|----------|------|----------|
| 0 | 200 | 成功 | - |
| 40001 | 400 | 参数校验失败 | 修正分页、路径或说明字段后重试 |
| 40101 | 401 | 未登录或登录凭证无效 | 跳转登录页重新登录 |
| 40102 | 401 | 访问令牌过期 | 刷新令牌后重试 |
| 40301 | 403 | 无权限或跨站校验失败 | 使用管理员账号或重新获取页面令牌 |
| 40405 | 404 | 技能或资源不存在 | 刷新技能列表后重试 |
| 40413 | 404 | 技能版本不存在、已清理或不属于该技能；技能无编辑版本时放弃 | 刷新版本列表后重试 |
| 40900 | 409 | 数据并发冲突（版本发布/导入切换冲突） | 刷新技能详情与版本列表后重试 |
| 42207 | 422 | 技能包内容不合法（正文为空/超长、资源路径非法或超限等） | 按提示修正技能包后重试 |
| 42246 | 422 | 版本状态不允许该操作（无编辑版本发布、编辑内容与当前版本一致、基线冲突未确认覆盖、对比无基线等） | 刷新版本状态后按提示重试 |
| 50000 | 500 | 系统繁忙，请稍后重试 | 稍后重试或联系管理员 |
| 50001 | 500 | 技能文件存储异常 | 联系管理员检查技能资源存储 |

### 1.3 接口清单

| 模块 | 类型 | 接口 | 协议 | 用途与场景描述 |
|------|------|------|------|---------------|
| 技能版本 | GET | `/api/admin/ai/skills/{id}/versions` | HTTPS | 分页查询版本摘要（含编辑版本与已发布版本，支持状态筛选） |
| 技能版本 | GET | `/api/admin/ai/skills/{id}/versions/{versionId}` | HTTPS | 查看指定版本详情（编辑版本草稿或已发布版本） |
| 技能版本 | GET | `/api/admin/ai/skills/{id}/versions/{versionId}/files/{*path}` | HTTPS | 预览指定版本的文本资源内容 |
| 技能版本 | GET | `/api/admin/ai/skills/{id}/versions/{versionId}/compare` | HTTPS | 对比目标版本与基线版本的指令差异与资源变更 |
| 技能版本编辑 | POST | `/api/admin/ai/skills/{id}/edit-version` | HTTPS | 以当前或指定历史已发布版本快照创建/覆盖编辑版本（历史版本带入） |
| 技能版本编辑 | POST | `/api/admin/ai/skills/{id}/edit-version/publish` | HTTPS | 发布编辑版本为下一个已发布版本并切换当前版本 |
| 技能版本编辑 | DELETE | `/api/admin/ai/skills/{id}/edit-version` | HTTPS | 放弃编辑版本并清理草稿资源 |

### 1.4 既有接口行为变更说明

| 接口 | 变更点 |
|------|--------|
| `POST /api/admin/ai/skills/imports/{batchId}/commit`、`POST /api/admin/ai/skills/{id}/resync` | 行为变更：新建技能导入创建技能与编辑版本（不创建已发布版本，`currentVersionId=0`）；覆盖导入与重新同步只创建或覆盖编辑版本，不切换当前版本、不直接发布；返回结果中的 `changed` 表示已写入/覆盖编辑版本；管理员需发布编辑版本后才生成新的已发布版本 |
| `GET /api/admin/ai/skills`、`GET /api/admin/ai/skills/{id}` | 响应追加 `currentVersionId`（当前已发布版本 ID，未发布为 0）与 `editVersionId`（编辑版本 ID，无编辑版本为 0）；`revision` 表示当前已发布版本号，未发布为 0；技能详情正文与资源取当前已发布版本，未发布时为空 |
| `PUT /api/admin/ai/skills/{id}` | 本期下线：不提供描述、使用提示、元数据的在线字段编辑，统一由技能包导入/同步或历史版本带入写入编辑版本；该路由返回 404 |
| `PUT /api/admin/ai/skills/{id}/status` | 停用要求技能未被未删除智能体挂载，命中返回 42221；停用成功时在同一事务内通过 Spring 事件发布 `SkillDisabledEvent`，会话侧冻结失效与 `SKILL_INVALIDATED` 通知由项目与会话管理专题监听处理 |
| `DELETE /api/admin/ai/skills/{id}` | 删除同样要求技能未被未删除智能体挂载，命中返回 42221；删除成功后该技能全部版本（含编辑版本）不可再查看，并在同一事务内发布 `SkillDeletedEvent` 供会话领域处理 |
| 领域边界 | 编辑版本创建/覆盖、发布、放弃只修改技能版本与当前快照，不直接读写会话冻结表或消息表；会话技能目录、加载、失效通知与历史回放契约见 `docs/hld/项目与会话管理-后端/05-API文档.md` |

## 二、接口定义

### 2.1 分页查询技能版本

**接口名称**：分页查询技能版本

**描述**：返回指定未删除技能的版本摘要，支持按版本状态筛选。排序规则：编辑版本（若存在）优先，其后已发布版本按版本号倒序。编辑版本返回 `revision=0`、`status=EDIT`、`current=false`、`activeSessionCount=0`、`baseVersionId` 为开始编辑时的基线已发布版本；已发布版本 `revision>=1`、`status=PUBLISHED`。停用技能仍可查询；已删除技能返回技能不存在；已清理版本与已放弃编辑版本不返回。

**URI**：/api/admin/ai/skills/{id}/versions

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 技能 ID | 1 |

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| page | int | 否 | 页码，默认 1，小于 1 归一化为 1 | 1 |
| size | int | 否 | 页大小，默认 10，截断到 1–100 | 10 |
| status | string | 否 | 版本状态筛选：`PUBLISHED`-已发布，`EDIT`-编辑版本；不传返回全部未删除版本 | PUBLISHED |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 分页数据 |
| data.total | long | 版本总数 |
| data.page | int | 归一化后的页码 |
| data.size | int | 归一化后的页大小 |
| data.list | array | 版本摘要列表，编辑版本优先、已发布版本按版本号倒序 |
| data.list[].id | long | 版本 ID |
| data.list[].revision | int | 版本号；`0` 固定表示编辑版本（前端展示为 `edit`）；已发布版本从 1 开始 |
| data.list[].status | string | 版本状态：`EDIT`-编辑版本，`PUBLISHED`-已发布 |
| data.list[].current | boolean | 是否为当前已发布版本；编辑版本恒为 false |
| data.list[].description | string | 版本快照描述（编辑版本为编辑中描述） |
| data.list[].entrySize | int | 入口 `SKILL.md` 的 UTF-8 字节数 |
| data.list[].fileCount | int | 资源文件数（不含 `SKILL.md`） |
| data.list[].totalSize | int | 入口与资源总字节数 |
| data.list[].activeSessionCount | long | 当前冻结该版本且处于进行中状态的未删除会话数（由会话领域 `SkillPinQuery` 汇总）；历史只读会话与编辑版本均为 0 |
| data.list[].baseVersionId | long | 编辑版本或回滚带入的基线已发布版本 ID；无则为 0 |
| data.list[].baseRevision | int | 基线版本号；无则为 0 |
| data.list[].publishNote | string | 发布说明或回滚带入说明；编辑版本为创建时为空串 |
| data.list[].publishedTime | string | 发布为当前版本的时间；编辑版本为创建/占位时间 |
| data.list[].createTime | string | 版本创建时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败（技能 ID、分页或状态值非法） | 修正参数后重试 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 使用管理员账号 |
| 40405 | 技能不存在或已删除 | 刷新技能列表后重试 |

**调用示例**：

```text
GET /api/admin/ai/skills/1/versions?page=1&size=10
Cookie: dx_access=eyJhbGciOi...
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "total": 3,
    "page": 1,
    "size": 10,
    "list": [
      {
        "id": 104,
        "revision": 0,
        "status": "EDIT",
        "current": false,
        "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。",
        "entrySize": 19120,
        "fileCount": 4,
        "totalSize": 47820,
        "activeSessionCount": 0,
        "baseVersionId": 103,
        "baseRevision": 3,
        "publishNote": "",
        "publishedTime": "2026-12-17 10:05:00",
        "createTime": "2026-12-17 10:05:00"
      },
      {
        "id": 103,
        "revision": 3,
        "status": "PUBLISHED",
        "current": true,
        "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。",
        "entrySize": 18240,
        "fileCount": 4,
        "totalSize": 46210,
        "activeSessionCount": 0,
        "baseVersionId": 102,
        "baseRevision": 2,
        "publishNote": "优化分页与空状态描述",
        "publishedTime": "2026-12-17 09:30:00",
        "createTime": "2026-12-17 09:20:00"
      },
      {
        "id": 102,
        "revision": 2,
        "status": "PUBLISHED",
        "current": false,
        "description": "生成后台管理页面时使用，覆盖查询、分页与表单。",
        "entrySize": 17600,
        "fileCount": 2,
        "totalSize": 45120,
        "activeSessionCount": 4,
        "baseVersionId": 101,
        "baseRevision": 1,
        "publishNote": "补充表单校验与表格约定",
        "publishedTime": "2026-12-16 15:10:00",
        "createTime": "2026-12-16 15:00:00"
      }
    ]
  }
}
```

### 2.2 查询技能版本详情

**接口名称**：查询技能版本详情

**描述**：返回指定技能的指定未删除版本详情，包含版本状态、版本快照元数据、指令正文、资源清单、来源快照、基线版本、发布信息与当前进行中冻结会话数（由会话领域 `SkillPinQuery` 汇总）。可查询编辑版本草稿与已发布版本；版本已清理、已放弃或不属于该技能返回版本不存在；技能已删除返回技能不存在。

**URI**：/api/admin/ai/skills/{id}/versions/{versionId}

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 技能 ID | 1 |
| versionId | long | 是 | 版本 ID | 103 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 版本详情 |
| data.id | long | 版本 ID |
| data.skillId | long | 技能 ID |
| data.name | string | 技能名称 |
| data.revision | int | 版本号；`0` 表示编辑版本，`>=1` 为已发布版本号 |
| data.status | string | 版本状态：`EDIT` / `PUBLISHED` |
| data.current | boolean | 是否为当前已发布版本；编辑版本为 false |
| data.description | string | 版本快照描述 |
| data.whenToUse | string | 版本快照使用提示 |
| data.metadata | object | 版本快照 frontmatter 元数据，无内容为空对象 |
| data.entryContent | string | 指令正文（`SKILL.md` 内容） |
| data.entrySize | int | 指令正文 UTF-8 字节数 |
| data.entrySha256 | string | 指令正文 SHA-256 摘要 |
| data.fileCount | int | 资源文件数（不含 `SKILL.md`） |
| data.totalSize | int | 入口与资源总字节数 |
| data.packageDigest | string | 版本包内容摘要（SHA-256） |
| data.sourceType | string | 来源类型快照：UPLOAD / GITHUB / URL |
| data.sourceUrl | string | 来源地址快照，上传来源为空串 |
| data.sourceRef | string | 分支 / 标签 / 提交快照，无则为空串 |
| data.sourcePath | string | 来源内路径快照，根级或单文件直链为空串 |
| data.files | array | 版本资源文件清单 |
| data.files[].path | string | 资源相对路径 |
| data.files[].size | int | 资源 UTF-8 字节数 |
| data.files[].sha256 | string | 资源 SHA-256 摘要 |
| data.activeSessionCount | long | 当前冻结该版本且进行中的未删除会话数（由会话领域 `SkillPinQuery` 汇总）；编辑版本为 0 |
| data.baseVersionId | long | 基线已发布版本 ID；无则为 0 |
| data.baseRevision | int | 基线版本号；无则为 0 |
| data.publishNote | string | 发布说明或回滚带入说明 |
| data.publishedTime | string | 发布为当前版本的时间；编辑版本为创建/占位时间 |
| data.createTime | string | 版本创建时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正参数后重试 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 使用管理员账号 |
| 40405 | 技能不存在或已删除 | 刷新技能列表后重试 |
| 40413 | 技能版本不存在、已清理、已放弃或不属于该技能 | 刷新版本列表后重试 |
| 50001 | 技能文件存储异常 | 联系管理员 |

**调用示例**：

```text
GET /api/admin/ai/skills/1/versions/103
Cookie: dx_access=eyJhbGciOi...
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 103,
    "skillId": 1,
    "name": "admin-page-builder",
    "revision": 3,
    "status": "PUBLISHED",
    "current": true,
    "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。",
    "whenToUse": "用户要求搭建带增删改查的管理后台页面时。",
    "metadata": { "author": "dayixia", "version": "1.2.0", "license": "MIT" },
    "entryContent": "# 管理后台页面生成\n...",
    "entrySize": 18240,
    "entrySha256": "8f1c6e0b6f0f9b6c7a5e4d3c2b1a0f9e8d7c6b5a4f3e2d1c0b9a8f7e6d5c4b3a",
    "fileCount": 3,
    "totalSize": 46210,
    "packageDigest": "3a7d1c5e9f2b4c6d8e0f1a3b5c7d9e1f2a4b6c8d0e2f4a6b8c0d2e4f6a8b0c2d",
    "sourceType": "GITHUB",
    "sourceUrl": "https://github.com/dayixia/skills/tree/main/admin-page-builder",
    "sourceRef": "main",
    "sourcePath": "admin-page-builder",
    "files": [
      {
        "path": "references/table-patterns.md",
        "size": 3180,
        "sha256": "1b2c3d4e5f60718293a4b5c6d7e8f90123456789abcdef0123456789abcdef01"
      }
    ],
    "activeSessionCount": 0,
    "baseVersionId": 102,
    "baseRevision": 2,
    "publishNote": "优化分页与空状态描述",
    "publishedTime": "2026-12-17 09:30:00",
    "createTime": "2026-12-17 09:20:00"
  }
}
```

### 2.3 预览技能版本资源

**接口名称**：预览技能版本资源

**描述**：按指定版本资源清单中的路径读取文本内容，单文件不超过 1 MB；内容从该版本资源读取并校验大小与摘要。编辑版本草稿与已发布版本均可预览。路径必须属于该版本，拒绝绝对路径、盘符、反斜杠与路径穿越。

**URI**：/api/admin/ai/skills/{id}/versions/{versionId}/files/{*path}

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 技能 ID | 1 |
| versionId | long | 是 | 版本 ID | 104 |
| path | string | 是 | 资源相对路径，可包含 `/`，需逐段 URL 编码并保留 `/` 分隔符 | references/table-patterns.md |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 资源文本 |
| data.path | string | 规范化后的资源相对路径 |
| data.content | string | 资源文本内容（UTF-8 解码） |
| data.size | int | 资源 UTF-8 字节数 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正参数后重试 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 使用管理员账号 |
| 40405 | 技能不存在、已删除或资源不存在 | 刷新版本详情或技能列表后重试 |
| 40413 | 技能版本不存在、已清理或不属于该技能 | 刷新版本列表后重试 |
| 50001 | 技能文件存储异常或摘要校验失败 | 联系管理员 |

**调用示例**：

```text
GET /api/admin/ai/skills/1/versions/104/files/references/table-patterns.md
Cookie: dx_access=eyJhbGciOi...
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "path": "references/table-patterns.md",
    "content": "# 表格约定\n",
    "size": 3180
  }
}
```

### 2.4 对比技能版本

**接口名称**：对比技能版本

**描述**：只读对比目标版本与基线版本的入口正文行级差异与资源新增/修改/删除列表。目标版本可为编辑版本或已发布版本；`baseVersionId` 不传时优先取目标版本 `baseVersionId` 对应未删除版本，不可用时回退到技能当前已发布版本；基线与目标相同或不存在返回错误。差异文本超过 64KB 截断并标记 `diffTruncated=true`；不返回资源正文与内部存储路径。

**URI**：/api/admin/ai/skills/{id}/versions/{versionId}/compare

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 技能 ID | 1 |
| versionId | long | 是 | 目标版本 ID（编辑版本或已发布版本） | 104 |

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| baseVersionId | long | 否 | 基线版本 ID；不传按描述规则自动选择 | 103 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 对比结果 |
| data.base | object | 基线版本摘要：`id`、`revision`、`status`、`description` |
| data.target | object | 目标版本摘要：`id`、`revision`、`status`、`description` |
| data.entryChanged | boolean | 入口正文是否发生变化 |
| data.entryDiff | string | 入口正文统一差异文本，带行号与 `+` / `-` / 空格前缀；未变化为空串 |
| data.diffTruncated | boolean | 入口差异文本是否因 64KB 上限被截断 |
| data.resourceChanges | array | 资源变化列表，未变化资源不返回，按路径升序 |
| data.resourceChanges[].path | string | 资源相对路径 |
| data.resourceChanges[].change | string | 变化类型：`ADDED` / `REMOVED` / `MODIFIED` |
| data.resourceChanges[].baseSize | int | 基线资源字节数；新增为 0 |
| data.resourceChanges[].targetSize | int | 目标资源字节数；删除为 0 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正参数后重试 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 使用管理员账号 |
| 40405 | 技能不存在或已删除 | 刷新技能列表后重试 |
| 40413 | 目标版本或指定基线版本不存在、已清理或不属于该技能 | 刷新版本列表后重试 |
| 42246 | 没有可对比的基线版本（基线与目标相同或不可用） | 指定其他有效基线版本后重试 |
| 50001 | 技能文件存储异常或摘要校验失败 | 联系管理员 |

**调用示例**：

```text
GET /api/admin/ai/skills/1/versions/104/compare?baseVersionId=103
Cookie: dx_access=eyJhbGciOi...
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "base": {
      "id": 103,
      "revision": 3,
      "status": "PUBLISHED",
      "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。"
    },
    "target": {
      "id": 104,
      "revision": 0,
      "status": "EDIT",
      "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。"
    },
    "entryChanged": true,
    "entryDiff": "@@ -1,4 +1,5 @@\n # 管理后台页面生成\n \n 1. 先确认实体、字段与权限。\n 2. 列表使用分页查询，表单做前端与后端双重校验。\n+- 表格首屏不超过 20 行，批量操作需二次确认。\n 3. 参考 `references/table-patterns.md` 与 `references/form-validation.md`。",
    "diffTruncated": false,
    "resourceChanges": [
      {
        "path": "references/empty-state.md",
        "change": "ADDED",
        "baseSize": 0,
        "targetSize": 1240
      },
      {
        "path": "references/table-patterns.md",
        "change": "MODIFIED",
        "baseSize": 3180,
        "targetSize": 3320
      }
    ]
  }
}
```

### 2.5 创建或覆盖编辑版本（历史版本带入）

**接口名称**：创建或覆盖编辑版本

**描述**：以已发布版本快照创建或覆盖编辑版本，用于历史版本带入或基于当前已发布版本生成编辑版本；不提供在线字段编辑，常规编辑通过覆盖导入、远程导入与重新同步写入编辑版本。不传 `baseVersionId` 时：已有编辑版本直接返回现有编辑版本；无编辑版本时以当前已发布版本为基线创建编辑版本。传入 `baseVersionId` 时目标须为同技能未删除已发布版本：无编辑版本则以该版本快照创建编辑版本；已有编辑版本且基线不同或 `overwrite=true` 时必须显式 `overwrite=true` 才覆盖编辑版本，否则返回 `42246`。编辑版本固定版本号 0、状态 `EDIT`，不修改任何已发布版本与当前版本快照。

**URI**：/api/admin/ai/skills/{id}/edit-version

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 技能 ID | 1 |

**请求参数（Query String）**：无。

**请求体（Body）**：

```json
{
  "baseVersionId": 102,
  "overwrite": true
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| baseVersionId | long | 否 | 基线已发布版本 ID；省略时使用当前已发布版本或保留现有编辑版本 |
| overwrite | boolean | 否 | 是否覆盖已有编辑版本；默认 false；为 true 时以目标基线版本快照替换现有编辑版本内容与草稿资源 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 编辑版本详情，字段与 2.2 版本详情一致；`revision=0`、`status=EDIT`、`current=false` |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正参数后重试 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 使用管理员账号 |
| 40405 | 技能不存在或已删除 | 刷新技能列表后重试 |
| 40413 | 指定基线版本不存在、已清理或不属于该技能 | 刷新版本列表后重试 |
| 42246 | 技能无当前已发布版本且无编辑版本，或已有基于不同基线的编辑版本未确认覆盖 | 查看版本列表后重试或传 `overwrite=true` |
| 50001 | 技能文件存储异常 | 联系管理员 |

**调用示例**：

```text
POST /api/admin/ai/skills/1/edit-version
Cookie: dx_access=eyJhbGciOi...; XSRF-TOKEN=3f9a...
X-XSRF-TOKEN: 3f9a...
Content-Type: application/json

{"baseVersionId":103}
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 104,
    "skillId": 1,
    "name": "admin-page-builder",
    "revision": 0,
    "status": "EDIT",
    "current": false,
    "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。",
    "whenToUse": "用户要求搭建带增删改查的管理后台页面时。",
    "metadata": { "author": "dayixia", "version": "1.2.0", "license": "MIT" },
    "entryContent": "# 管理后台页面生成\n...",
    "entrySize": 18240,
    "entrySha256": "8f1c6e0b6f0f9b6c7a5e4d3c2b1a0f9e8d7c6b5a4f3e2d1c0b9a8f7e6d5c4b3a",
    "fileCount": 1,
    "totalSize": 21420,
    "packageDigest": "3a7d1c5e9f2b4c6d8e0f1a3b5c7d9e1f2a4b6c8d0e2f4a6b8c0d2e4f6a8b0c2d",
    "sourceType": "GITHUB",
    "sourceUrl": "https://github.com/dayixia/skills/tree/main/admin-page-builder",
    "sourceRef": "main",
    "sourcePath": "admin-page-builder",
    "files": [
      { "path": "references/table-patterns.md", "size": 3180, "sha256": "1b2c3d4e5f60718293a4b5c6d7e8f90123456789abcdef0123456789abcdef01" }
    ],
    "activeSessionCount": 0,
    "baseVersionId": 103,
    "baseRevision": 3,
    "publishNote": "",
    "publishedTime": "2026-12-17 10:05:00",
    "createTime": "2026-12-17 10:05:00"
  }
}
```

### 2.6 发布编辑版本

**接口名称**：发布编辑版本

**描述**：将当前编辑版本发布为技能下一个已发布版本（版本号 = 当前最大已发布版本号 + 1；无已发布版本时为 1）。发布校验编辑版本存在且与当前已发布版本存在差异；在技能级缓存锁保护的事务内，将编辑版本行转为 `PUBLISHED` 并记录发布人、发布时间与说明，条件切换技能当前版本指针与当前快照列（含描述、使用提示、元数据、资源、摘要、大小与来源），触发已发布历史版本保留清理；如有历史版本清理，在同一事务发布 `SkillVersionsExpiredEvent`。发布只修改技能版本与当前快照，不直接操作会话冻结表或消息表。停用技能仍可发布。

**URI**：/api/admin/ai/skills/{id}/edit-version/publish

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 技能 ID | 1 |

**请求参数（Query String）**：无。

**请求体（Body）**：

```json
{
  "note": "补充分页与空状态约定，发布为 v4"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| note | string | 否 | 发布说明，最长 255 字符 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 发布后的版本摘要，字段与 2.1 列表项一致；`revision` 为新版本号、`status=PUBLISHED`、`current=true` |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败（说明过长等） | 修正参数后重试 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 使用管理员账号 |
| 40405 | 技能不存在或已删除 | 刷新技能列表后重试 |
| 40900 | 当前版本并发变化 | 刷新版本列表后重试 |
| 42246 | 不存在编辑版本，或编辑版本与当前已发布版本内容/元数据完全一致 | 通过导入/同步更新编辑版本后重试 |
| 50001 | 技能文件存储异常 | 联系管理员 |

**调用示例**：

```text
POST /api/admin/ai/skills/1/edit-version/publish
Cookie: dx_access=eyJhbGciOi...; XSRF-TOKEN=3f9a...
X-XSRF-TOKEN: 3f9a...
Content-Type: application/json

{"note":"补充分页与空状态约定，发布为 v4"}
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 104,
    "revision": 4,
    "status": "PUBLISHED",
    "current": true,
    "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。",
    "entrySize": 19120,
    "fileCount": 1,
    "totalSize": 22300,
    "activeSessionCount": 0,
    "baseVersionId": 103,
    "baseRevision": 3,
    "publishNote": "补充分页与空状态约定，发布为 v4",
    "publishedTime": "2026-12-17 10:20:00",
    "createTime": "2026-12-17 10:05:00"
  }
}
```

### 2.7 放弃编辑版本

**接口名称**：放弃编辑版本

**描述**：放弃当前编辑版本，逻辑删除版本行、删除其资源索引并登记草稿资源清理。不影响任何已发布版本与当前版本；放弃后版本号不回收，之后再次编辑将以当前已发布版本为基线重新创建编辑版本。

**URI**：/api/admin/ai/skills/{id}/edit-version

**协议**：HTTPS

**请求方法**：DELETE

**鉴权**：需管理员

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 技能 ID | 1 |

**请求参数（Query String）**：无。

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 无业务数据 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 使用管理员账号 |
| 40405 | 技能不存在或已删除 | 刷新技能列表后重试 |
| 40413 | 技能不存在可放弃的编辑版本 | 刷新版本列表后重试 |
| 50001 | 技能文件存储异常 | 联系管理员 |

**调用示例**：

```text
DELETE /api/admin/ai/skills/1/edit-version
Cookie: dx_access=eyJhbGciOi...; XSRF-TOKEN=3f9a...
X-XSRF-TOKEN: 3f9a...
```

**返回示例**：

```json
{ "code": 0, "msg": "", "data": null }
```
