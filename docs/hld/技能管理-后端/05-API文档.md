# 接口设计文档：搭一下 · 技能管理-后端

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1206.35 | 2026-12-06 | leimu-hue | 初始版本 |
| 1.26.1208.36 | 2026-12-08 | leimu-hue | 评审修订：鉴权补 Cookie 与 X-XSRF-TOKEN、候选清单字段、42208/42211 语义、{*path} |

## 一、接口清单

**统一鉴权方式**：

- 所有接口挂在 `/api/admin/ai/skills` 下，登录态由访问令牌承载：服务端按「先 HttpOnly Cookie（`dx_access`）、后请求头」解析，请求头 `Authorization: Bearer <accessToken>` 作为命令行与集成测试的兼容载体。
- 所有写请求（POST / PUT / DELETE）必须回传请求头 `X-XSRF-TOKEN`，取值来自服务端下发的 `XSRF-TOKEN` Cookie；缺失或不匹配返回 HTTP 403（40301）。与 `令牌治理-后端/05-API文档.md` 的跨站校验口径一致。
- 登录用户角色必须为管理员（`admin`）；普通用户访问返回 40301。
- 本期不暴露面向普通用户的技能目录 / 加载 HTTP 接口；运行期由智能体/对话模块通过内部服务读取，是否可见由智能体挂载关系决定。

**统一返回结构**：成功统一 HTTP 200；错误按语义返回对应 HTTP 状态码，body 仍为统一结构。

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码，0 表示成功，非 0 见全局响应码表 |
| msg | string | 提示信息（国际化文案，成功时为空串） |
| data | object/array/null | 业务数据 |

**分页约定**：`page` 小于 1 归一化为 1；`size` 缺省 10，截断到 1–100；响应中的 `page`、`size` 为归一化后的值。

**状态约定**：`status = 1` 启用，`0` 停用。技能不保存模型/用户调用开关；能否被调用由智能体挂载关系决定。

**全局响应码**：

| 响应码 | HTTP 状态 | 说明 | 处理建议 |
|--------|----------|------|----------|
| 0 | 200 | 成功 | - |
| 40001 | 400 | 参数校验失败 | 按提示修正参数 |
| 40002 | 400 | 文件类型不支持 | 只支持 zip / md / markdown |
| 40003 | 400 | 文件大小超过限制 | 压缩到 10 MB 以内 |
| 40101 | 401 | 未登录或登录凭证无效 | 跳转登录页 |
| 40102 | 401 | 登录已过期 | 跳转登录页重新登录 |
| 40103 | 401 | 账号或密码错误 | 重新输入 |
| 40104 | 401 | 账号已被禁用 | 联系管理员 |
| 40105 | 401 | 登录已失效，请重新登录 | 跳转登录页重新登录 |
| 40301 | 403 | 无权限 | 返回首页或提示无权限 |
| 40302 | 403 | 不能操作自己 | 更换操作对象 |
| 40401 | 404 | 用户不存在 | 刷新后重试 |
| 40402 | 404 | 文件不存在 | 刷新后重试 |
| 40403 | 404 | 接入通道不存在 | 刷新列表后重试 |
| 40404 | 404 | 模型不存在 | 刷新后重试 |
| 40405 | 404 | 技能不存在 | 刷新列表后重试 |
| 40901 | 409 | 用户名已存在 | 更换用户名 |
| 40902 | 409 | 邮箱已存在 | 更换邮箱 |
| 40903 | 409 | 通道名称已存在 | 更换通道名称 |
| 40904 | 409 | 该通道下模型标识已存在 | 更换模型标识 |
| 40905 | 409 | 通道下仍有模型，不能删除 | 先删除通道下的模型 |
| 40906 | 409 | 技能名称已存在 | 更换名称或开启覆盖 |
| 42201 | 422 | 原密码错误 | 重新输入原密码 |
| 42202 | 422 | 默认模型不能停用或删除 | 先切换默认模型 |
| 42203 | 422 | 通道下存在默认模型，请先切换默认模型 | 先切换默认模型 |
| 42204 | 422 | 默认模型必须支持文本输出 | 调整输出模态或先切换默认 |
| 42205 | 422 | 仅支持文本输出的模型可以连通性测试 | 更换模型 |
| 42206 | 422 | 模型或所属通道未启用 | 先启用模型与通道 |
| 42207 | 422 | 技能包不合法 | 按提示修正 frontmatter / 文件结构 |
| 42208 | 422 | 指定的 path 无法定位唯一技能 | 按候选清单重新指定 `path` |
| 42209 | 422 | 不支持的技能来源 | 使用 GitHub / HTTPS 的 zip 或 md |
| 42210 | 422 | 技能来源不允许访问 | 换公开地址或调整允许列表 |
| 42211 | 422 | 技能未启用 | 先启用技能 |
| 42212 | 422 | 上传来源不支持重新同步 | 只有 GitHub / 远程地址来源支持同步 |
| 42213 | 422 | 同步内容与当前技能名不一致 | 保持名称或重新导入为新技能 |
| 50000 | 500 | 系统繁忙，请稍后重试 | 稍后重试 |
| 50001 | 500 | 技能文件存储异常 | 检查技能文件根目录与文件完整性，联系管理员 |
| 50201 | 502 | 技能导入失败 | 检查上游地址与网络 |
| 50401 | 504 | 技能导入超时 | 稍后重试或改用压缩包 |

**接口清单**：

| 模块 | 类型 | 接口 | 协议 | 鉴权 | 用途与场景描述 |
|------|------|------|------|------|---------------|
| 管理 | GET | /api/admin/ai/skills | HTTPS | 需管理员 | 分页查询技能，支持关键字、状态、来源筛选 |
| 管理 | GET | /api/admin/ai/skills/{id} | HTTPS | 需管理员 | 查看技能详情、正文与资源清单 |
| 管理 | POST | /api/admin/ai/skills/import | HTTPS | 需管理员 | 上传 ZIP / Markdown 导入技能 |
| 管理 | POST | /api/admin/ai/skills/import/remote | HTTPS | 需管理员 | 从 GitHub / HTTPS 地址导入技能 |
| 管理 | PUT | /api/admin/ai/skills/{id} | HTTPS | 需管理员 | 编辑描述、使用提示与排序 |
| 管理 | PUT | /api/admin/ai/skills/{id}/status | HTTPS | 需管理员 | 启用 / 停用技能 |
| 管理 | DELETE | /api/admin/ai/skills/{id} | HTTPS | 需管理员 | 逻辑删除技能 |
| 管理 | POST | /api/admin/ai/skills/{id}/resync | HTTPS | 需管理员 | 从原来源重新同步远程技能 |
| 管理 | GET | /api/admin/ai/skills/{id}/files/{*path} | HTTPS | 需管理员 | 预览技能文本资源 |

## 二、接口定义

### 2.1 分页查询技能

**接口名称**：分页查询技能

**描述**：返回未删除技能，按排序值、名称升序。只返回摘要字段，不返回正文与资源内容。

**URI**：/api/admin/ai/skills

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Query String）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| page | int | 否 | 页码，默认 1，小于 1 归一化为 1 |
| size | int | 否 | 页大小，默认 10，截断到 1–100 |
| keyword | string | 否 | 名称或描述关键字，最长 64 |
| status | int | 否 | 0-停用，1-启用 |
| sourceType | string | 否 | UPLOAD / GITHUB / URL |

**请求体**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 分页结果 |
| data.total | long | 总条数 |
| data.page | int | 归一化页码 |
| data.size | int | 归一化页大小 |
| data.list | array | 技能摘要列表 |
| data.list[].id | long | 技能 ID |
| data.list[].name | string | 技能名称 |
| data.list[].description | string | 描述 |
| data.list[].whenToUse | string | 使用提示 |
| data.list[].status | int | 0-停用，1-启用 |
| data.list[].sort | int | 排序值 |
| data.list[].sourceType | string | UPLOAD / GITHUB / URL |
| data.list[].sourceUrl | string | 来源地址，上传为空串 |
| data.list[].fileCount | int | 资源文件数 |
| data.list[].totalSize | int | 正文与资源总字节数 |
| data.list[].revision | int | 覆盖导入版本号 |
| data.list[].createTime | string | 创建时间（yyyy-MM-dd HH:mm:ss） |
| data.list[].updateTime | string | 更新时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |

**调用示例**：

```text
GET /api/admin/ai/skills?page=1&size=10&keyword=admin&status=1
Authorization: Bearer <accessToken>
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "total": 1,
    "page": 1,
    "size": 10,
    "list": [
      {
        "id": 1,
        "name": "admin-page-builder",
        "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。",
        "whenToUse": "用户要求搭建带增删改查的管理后台页面时。",
        "status": 1,
        "sort": 0,
        "sourceType": "GITHUB",
        "sourceUrl": "https://github.com/dayixia/skills/tree/main/admin-page-builder",
        "fileCount": 3,
        "totalSize": 18422,
        "revision": 2,
        "createTime": "2026-12-06 10:00:00",
        "updateTime": "2026-12-06 11:00:00"
      }
    ]
  }
}
```

### 2.2 查询技能详情

**接口名称**：查询技能详情

**描述**：返回技能元数据、指令正文与资源清单（路径、大小、摘要），不返回资源内容。正文从技能文件存储按索引读取。

**URI**：/api/admin/ai/skills/{id}

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 技能 ID |

**返回参数**：在 2.1 摘要字段基础上追加：

| 属性 | 类型 | 说明 |
|------|------|------|
| data.content | string | 指令正文（Markdown） |
| data.metadata | object | frontmatter 元数据，无则为 `{}` |
| data.sourceRef | string | 分支 / 标签 / 提交 |
| data.sourcePath | string | 仓库内子路径 |
| data.packageDigest | string | 包摘要 |
| data.files | array | 资源清单 |
| data.files[].path | string | 相对路径 |
| data.files[].size | int | UTF-8 字节数 |
| data.files[].sha256 | string | 内容摘要 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40405 | 技能不存在 | 刷新列表后重试 |
| 50001 | 技能文件存储异常 | 检查文件根目录与文件完整性 |

**调用示例**：

```text
GET /api/admin/ai/skills/1
Authorization: Bearer <accessToken>
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 1,
    "name": "admin-page-builder",
    "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。",
    "whenToUse": "用户要求搭建带增删改查的管理后台页面时。",
    "content": "# 后台管理页面生成\n\n1. 先确认实体、字段与权限。\n",
    "metadata": { "author": "dayixia", "version": "1.0.0" },
    "status": 1,
    "sort": 0,
    "sourceType": "GITHUB",
    "sourceUrl": "https://github.com/dayixia/skills/tree/main/admin-page-builder",
    "sourceRef": "main",
    "sourcePath": "admin-page-builder",
    "packageDigest": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
    "fileCount": 3,
    "totalSize": 18422,
    "revision": 2,
    "files": [
      { "path": "references/form-validation.md", "size": 2412, "sha256": "9f2c..." },
      { "path": "references/table-patterns.md", "size": 3180, "sha256": "7a1b..." }
    ],
    "createTime": "2026-12-06 10:00:00",
    "updateTime": "2026-12-06 11:00:00"
  }
}
```

### 2.3 上传导入技能

**接口名称**：上传 ZIP / Markdown 导入技能

**描述**：上传 `.zip` 技能包或单个 `.md` 文件；服务端在内存中解析，解析通过后写入技能文件存储并登记索引。同名技能已存在时默认拒绝，`overwrite=true` 时覆盖。

**URI**：/api/admin/ai/skills/import

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**Content-Type**：`multipart/form-data`

**请求参数（Form）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| file | file | 是 | `.zip` / `.md` / `.markdown`，≤10 MB |
| path | string | 否 | 包内技能子路径；包内有多个技能时必填，未填则返回候选清单且不写入 |
| overwrite | boolean | 否 | 是否覆盖同名技能，默认 false |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data.skill | object | 导入后的技能摘要，字段同 2.1；需要指定 `path` 时为 null |
| data.created | boolean | 是否新建 |
| data.changed | boolean | 内容是否发生变化；摘要相同且覆盖时为 false |
| data.needPath | boolean | 包内存在多个技能且未指定 `path` 时为 true，此时不写入任何数据 |
| data.candidates | array | 候选技能清单；无候选时为空数组 |
| data.candidates[].path | string | 候选技能根路径，可直接作为下次请求的 `path` |
| data.candidates[].name | string | 候选技能的 frontmatter `name` |
| data.warnings | array | 导入警告 |
| data.warnings[].code | string | 警告码：SKIPPED_FILE / IGNORED_SYSTEM_FILE / NAME_DIR_MISMATCH / RESOURCE_OUTSIDE_BUNDLE |
| data.warnings[].path | string | 相关路径，无则为空串 |
| data.warnings[].message | string | 英文技术说明，不展示给最终用户 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40002 | 文件类型不支持 | 只支持 zip / md |
| 40003 | 文件超过 10 MB | 压缩后重试 |
| 40906 | 技能名称已存在 | 换名称或开启覆盖 |
| 42207 | 技能包不合法 | 检查 SKILL.md 与资源路径 |
| 42208 | 指定的 path 无法定位唯一技能 | 按候选清单重新指定 path |
| 50001 | 技能文件写入失败 | 检查存储根目录权限与磁盘空间 |

**多技能包处理**：包内存在多个 `SKILL.md` 且请求未带 `path` 时返回成功（HTTP 200），`data.needPath = true`、`data.created = false`、`data.skill = null`、`data.candidates` 列出候选路径（最多 5 个），不写入数据库与文件存储。管理员带 `path` 重新提交即可；此时前端复用已选中的本地文件，无需重新选择。

**调用示例**：

```text
POST /api/admin/ai/skills/import
Authorization: Bearer <accessToken>
Content-Type: multipart/form-data

file=@admin-page-builder.zip
path=admin-page-builder
overwrite=false
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "skill": {
      "id": 1,
      "name": "admin-page-builder",
      "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。",
      "whenToUse": "用户要求搭建带增删改查的管理后台页面时。",
      "status": 1,
      "sort": 0,
      "sourceType": "UPLOAD",
      "sourceUrl": "",
      "fileCount": 3,
      "totalSize": 18422,
      "revision": 1,
      "createTime": "2026-12-06 10:00:00",
      "updateTime": "2026-12-06 10:00:00"
    },
    "created": true,
    "changed": true,
    "warnings": [
      { "code": "SKIPPED_FILE", "path": "assets/logo.png", "message": "unsupported file type" }
    ]
  }
}
```

### 2.4 远程导入技能

**接口名称**：从 GitHub / HTTPS 地址导入技能

**描述**：服务端下载远程技能包后走同一套解析流程。只支持公开地址；主机必须在允许列表内。`overwrite` 与上传导入语义一致：同名技能已存在时默认拒绝，`true` 时覆盖。

**URI**：/api/admin/ai/skills/import/remote

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**Content-Type**：`application/json`

**请求体**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| url | string | 是 | GitHub 仓库 / tree / blob / raw 地址，或 HTTPS 的 `.zip` / `.md` 直链，≤512 |
| ref | string | 否 | 分支 / 标签 / 提交，≤128；优先于 URL 中的 ref |
| path | string | 否 | 仓库内技能子路径，≤255；优先于 URL 中的 path；包内多个技能时必填，未填则返回候选清单且不写入 |
| overwrite | boolean | 否 | 是否覆盖同名技能，默认 false |

**返回参数**：同 2.3。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | URL / ref / path 格式错误 | 修正参数 |
| 40906 | 技能名称已存在 | 换名称或开启覆盖 |
| 42207 | 技能包不合法 | 检查仓库内容 |
| 42208 | 指定的 path 无法定位唯一技能 | 按候选清单重新指定 path |
| 42209 | 不支持的来源 | 换 GitHub / HTTPS 地址 |
| 42210 | 来源主机不允许 / 私网地址 | 换公开地址 |
| 50201 | 下载失败 / 上游错误 | 检查地址与网络 |
| 50401 | 下载超时 | 稍后重试或改用压缩包 |
| 50001 | 技能文件写入失败 | 检查存储根目录权限与磁盘空间 |

**调用示例**：

```text
POST /api/admin/ai/skills/import/remote
Authorization: Bearer <accessToken>
Content-Type: application/json

{
  "url": "https://github.com/dayixia/skills/tree/main/admin-page-builder",
  "overwrite": true
}
```

**返回示例**：同 2.3，`sourceType` 为 `GITHUB`，`sourceUrl` / `sourceRef` / `sourcePath` 为解析后的值。

### 2.5 编辑技能元数据

**接口名称**：编辑技能元数据

**描述**：只修改描述、使用提示与排序值；名称、正文、资源、来源不可通过本接口修改。

**URI**：/api/admin/ai/skills/{id}

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 技能 ID |

**请求体**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| description | string | 否 | 1–1024 字符；省略或 null 表示不修改 |
| whenToUse | string | 否 | 0–2048 字符；省略或 null 表示不修改 |
| sort | int | 否 | 0–9999；省略或 null 表示不修改 |

**返回参数**：更新后的技能摘要，字段同 2.1。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 字段不合法 | 按提示修正 |
| 40405 | 技能不存在 | 刷新后重试 |

**调用示例**：

```text
PUT /api/admin/ai/skills/1
Authorization: Bearer <accessToken>
Content-Type: application/json

{
  "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。",
  "sort": 10
}
```

### 2.6 启用 / 停用技能

**接口名称**：启用 / 停用技能

**描述**：停用后技能不再出现在任何目录中，也不能被加载；重新启用后恢复。

**URI**：/api/admin/ai/skills/{id}/status

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求体**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| status | int | 是 | 0-停用，1-启用 |

**返回参数**：`data` 为 null。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 状态值非法 | 传 0 或 1 |
| 40405 | 技能不存在 | 刷新后重试 |

**调用示例**：

```text
PUT /api/admin/ai/skills/1/status
Authorization: Bearer <accessToken>
Content-Type: application/json

{ "status": 0 }
```

### 2.7 删除技能

**接口名称**：删除技能

**描述**：逻辑删除；删除后名称可以重新导入。资源索引行在同一事务内物理删除，文件目录提交后清理。

**URI**：/api/admin/ai/skills/{id}

**协议**：HTTPS

**请求方法**：DELETE

**鉴权**：需管理员

**返回参数**：`data` 为 null。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40405 | 技能不存在 | 刷新后重试 |

**调用示例**：

```text
DELETE /api/admin/ai/skills/1
Authorization: Bearer <accessToken>
```

### 2.8 预览技能资源

**接口名称**：预览技能文本资源

**描述**：按技能资源索引中的路径读取文本内容；路径必须属于该技能，单文件不超过 1 MB。内容从技能文件存储读取并校验摘要，仅管理员可用。

**URI**：/api/admin/ai/skills/{id}/files/{*path}

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 技能 ID |
| path | string | 是 | 资源相对路径，可包含 `/`，逐段 URL 编码 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data.path | string | 资源路径 |
| data.content | string | 文本内容 |
| data.size | int | UTF-8 字节数 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40405 | 技能或资源不存在 | 刷新详情后重试 |
| 50001 | 技能文件读取失败 | 检查文件根目录与文件完整性 |

**调用示例**：

```text
GET /api/admin/ai/skills/1/files/references/table-patterns.md
Authorization: Bearer <accessToken>
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "path": "references/table-patterns.md",
    "content": "# 表格约定\n\n- 列表默认分页……",
    "size": 3180
  }
}
```

### 2.9 重新同步技能

**接口名称**：按原来源重新同步技能

**描述**：仅 GitHub / HTTPS 远程来源可用；使用首次导入保存的来源地址、实际 ref 与子路径重新拉取。名称必须与当前技能一致；摘要相同返回无变化，不同则替换文件与索引并升版本。

**URI**：/api/admin/ai/skills/{id}/resync

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 技能 ID |

**请求体**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data.skill | object | 同步后的技能摘要，字段同 2.1 |
| data.created | boolean | 固定 false |
| data.changed | boolean | 内容是否变化；摘要相同为 false |
| data.warnings | array | 解析警告，字段同 2.3 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40405 | 技能不存在 | 刷新后重试 |
| 42212 | 上传来源不支持同步 | 只有 GitHub / 远程地址支持 |
| 42213 | 同步内容名称与当前技能不一致 | 保持名称或重新导入 |
| 50201 | 下载失败 / 上游错误 | 检查来源与网络 |
| 50401 | 下载超时 | 稍后重试 |
| 50001 | 技能文件写入失败 | 检查存储根目录权限与磁盘空间 |

**调用示例**：

```text
POST /api/admin/ai/skills/1/resync
Authorization: Bearer <accessToken>
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "skill": {
      "id": 1,
      "name": "admin-page-builder",
      "description": "生成后台管理页面时使用，覆盖查询、分页、表单与权限。",
      "whenToUse": "用户要求搭建带增删改查的管理后台页面时。",
      "status": 1,
      "sort": 0,
      "sourceType": "GITHUB",
      "sourceUrl": "https://github.com/dayixia/skills/tree/main/admin-page-builder",
      "fileCount": 3,
      "totalSize": 18422,
      "revision": 3,
      "createTime": "2026-12-06 10:00:00",
      "updateTime": "2026-12-06 12:00:00"
    },
    "created": false,
    "changed": true,
    "warnings": []
  }
}
```

## 三、错误码与消息词条

新增错误码与中文词条（英文词条同步新增）：

| 错误码 | 中文词条 |
|--------|----------|
| SKILL_NOT_FOUND | 技能不存在：{0} |
| SKILL_NAME_EXISTS | 技能名称已存在 |
| SKILL_PACKAGE_INVALID | 技能包不合法：{0} |
| SKILL_PACKAGE_AMBIGUOUS | 技能包内存在多个技能，请指定 path |
| SKILL_SOURCE_UNSUPPORTED | 不支持的技能来源 |
| SKILL_SOURCE_FORBIDDEN | 技能来源不允许访问 |
| SKILL_NOT_AVAILABLE | 技能未启用 |
| SKILL_SOURCE_NOT_SYNCABLE | 该技能来源不支持重新同步 |
| SKILL_RESYNC_NAME_MISMATCH | 同步内容与当前技能名不一致 |
| SKILL_STORAGE_ERROR | 技能文件存储异常 |
| SKILL_IMPORT_FAILED | 技能导入失败：{0} |
| SKILL_IMPORT_TIMEOUT | 技能导入超时，请稍后重试 |

说明：

- `SKILL_NOT_FOUND` 的 `{0}` 在技能不存在时为技能 ID 或名称；在资源不存在时为资源路径。
- `SKILL_PACKAGE_INVALID` 的 `{0}` 只放字段名、文件路径或限制名，不放技能正文。
- `SKILL_IMPORT_FAILED` 的 `{0}` 只放主机、HTTP 状态或异常类型，不放完整 URL 查询串与响应体。
- `SKILL_STORAGE_ERROR` 只返回通用文案；日志记录 `storageKey`、相对路径与摘要校验结果，不返回服务器文件路径。

## 四、接口与模型使用的对应关系

| 场景 | 接口 / 组件 | 说明 |
|------|-------------|------|
| 管理台列表 | GET /api/admin/ai/skills | 摘要，不含正文 |
| 管理台详情 | GET /api/admin/ai/skills/{id} | 含正文与资源清单 |
| 管理台导入 | POST /import、/import/remote | 返回 `created` / `changed` / `warnings`；多技能包返回 `needPath` 与 `candidates`，不写入 |
| 管理台同步 | POST /api/admin/ai/skills/{id}/resync | 按原来源重新拉取；上传来源返回 42212 |
| 管理台资源预览 | GET /api/admin/ai/skills/{id}/files/{*path} | 返回文本 |
| 智能体目录 | `SkillCatalogService.renderCatalog(mountedNames)` | 内部方法，按挂载集合过滤 |
| 智能体加载 | `SkillCatalogService.loadEnabled(name, mountedNames)` / `SkillTools.skill(name)` | 返回 `<skill_content>` |
| 智能体读资源 | `SkillCatalogService.readResource(name, path, mountedNames)` / `SkillTools.skillResource(name, path)` | 返回文本或 `Error:` 文本 |
| 显式点名 | `SkillCatalogService.renderForNames(names, mountedNames)` | 由对话层按挂载集合校验后调用，不在本模块暴露 HTTP |
