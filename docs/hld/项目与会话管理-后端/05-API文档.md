# 接口设计文档：搭一下 + 项目与会话管理-后端

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1215.104 | 2026-12-15 | leimu-hue | 初始版本 |
| 1.26.1216.1 | 2026-12-16 | - | 消息接口使用平台类型并补充模型映射口径 |
| 1.26.1216.2 | 2026-12-16 | - | 纯工具调用消息正文改为空串而非 null |
| 1.26.1216.3 | 2026-12-16 | - | 消息响应增加平台通知子类型及结构化数据 |
| 1.26.1216.5 | 2026-12-16 | - | 明确流式消息状态及思考内容不对外返回 |
| 1.26.1217.109 | 2026-12-17 | leimu-hue | 消息接口增加技能版本元信息与技能失效通知子类型 |
| 1.26.1217.110 | 2026-12-17 | leimu-hue | 技能失效通知由 Spring 事件同步触发写入，接口字段与消息契约不变 |
| 1.26.1218.1 | 2026-12-18 | - | 被未删除智能体挂载的技能禁止停用与删除；发送消息保留既有挂载技能全部不可用错误 |

> 本文自包含：统一响应、鉴权、分页、枚举、错误码与全部接口契约均写在本文，可单独交付前端、测试或联调方，无需阅读其它文档。

## 一、接口清单

### 1.1 对接通用约定（本文自包含）

**协议**：全部业务接口使用 HTTPS。

**统一响应结构**：除二进制图片流成功响应外，所有接口返回统一结构：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 业务响应码，`0` 表示成功，非 0 见 1.2 错误码表 |
| msg | string | 提示信息，按请求语言返回；成功时为空串 `""` |
| data | object / array / null | 业务数据；无数据为 `null` |

成功返回 HTTP 200 且 `code=0`；失败时 HTTP 状态码见错误码表，响应体仍为统一结构且 `data=null`。成功示例：`{ "code": 0, "msg": "", "data": { "id": 1 } }`；失败示例：`{ "code": 40101, "msg": "未登录或登录凭证无效", "data": null }`。

**鉴权与安全**：

- 用户侧 `/api/projects/**` 所有接口均需登录，登录态由平台既有登录凭证携带；本模块不新增自定义请求头、Cookie 或跨站校验字段，沿用全局安全过滤链。登录凭证无效或未登录返回 40101。
- 管理端 `/api/admin/projects/**` 所有接口复用 `/api/admin/**` 管理员规则：登录用户必须为管理员，普通用户访问返回 40301。
- 用户只能访问自己名下的项目、会话、消息与文件；访问他人资源统一返回资源不存在（项目/会话/文件不存在），不暴露资源是否存在。
- 管理端只提供只读查询，不提供任何新建、编辑、删除、重试导入或查看消息正文/文件内容的接口。
- 跨站校验、登录态 Cookie/令牌解析与退出失效规则沿用平台既有登录模块，本文接口不重复定义。

**分页约定**：`page` 小于 1 归一化为 1；`size` 缺省 10，截断到 1–100；响应中的 `page`、`size` 为归一化后的值。分页响应结构固定为 `total`（long，总条数）、`page`（int，当前页）、`size`（int，页大小）、`list`（array，当前页数据）。消息列表使用游标分页，不使用该页码分页参数。

**时间、标识与文本约定**：

- 所有时间为服务端本地时间字符串，格式 `yyyy-MM-dd HH:mm:ss`，时区为服务端本地时区；无值返回 `null`。
- `id`、`ownerUserId`、`sessionCount` 等业务标识与计数均为整数类型（long/int），不是字符串。
- 所有文本按 UTF-8 传输；项目名称去除首尾空白后长度 1–64；项目描述长度 0–512；会话标题长度 1–100；用户消息正文字符串 UTF-8 编码长度不超过 32KB。

**枚举值**：

| 字段 | 取值 | 含义 |
|------|------|------|
| 项目 `initSource` | `BLANK` / `ZIP` / `GITHUB` | 初始内容来源：空白 / 上传 zip / GitHub 公开仓库 |
| 项目 `initStatus` | `IMPORTING` / `READY` / `FAILED` | 初始内容状态：导入中 / 已就绪 / 导入失败 |
| 会话 `status` | `ACTIVE` / `HISTORY` | 进行中（唯一） / 历史只读 |
| 消息 `type` | `USER_INPUT` / `MODEL_OUTPUT` / `TOOL_RESULT` / `PLATFORM_NOTICE` | 用户输入 / 模型输出 / 工具结果 / 平台生成并展示给用户的消息 |
| 平台通知 `noticeType` | `CHAT_FAILED` / `AGENT_CHANGED` / `DEFAULT_MODEL_CHANGED` 等 | `PLATFORM_NOTICE` 的事件类型；为可扩展代码，客户端应兼容未知值 |
| 消息 `status` | `STREAMING` / `SUCCESS` / `FAILED` | 模型输出生成中 / 成功 / 失败；失败平台提示使用 `PLATFORM_NOTICE` |
| 文件 `type` | `FILE` / `DIR` | 文件 / 目录 |

消息 `type` 是平台对持久化消息的统一定义，不代表大模型协议角色。`MODEL_OUTPUT.content` 与 API `content` 仅包含最终用户可见文本；供应商私有思考内容不持久化、不对外返回。`STREAMING` 表示模型输出仍在生成，`content` 可能是最近一次批量刷新的部分正文。平台通知通过 `noticeType` 区分事件，`noticeData` 为对应事件的结构化对象；客户端不应假设通知子类型集合固定。

**状态口径**：

- 同一项目同一时刻只有一个 `status=ACTIVE` 的未删除会话；其余未删除会话为 `HISTORY`。
- 项目 `initStatus=IMPORTING` 或 `FAILED` 时不能发送消息；`FAILED` 且 `initSource` 非 `BLANK` 时可调用重试导入。
- 会话创建或新建时默认使用当前平台内置渠道账号；会话不绑定智能体，发送消息时由服务端按该渠道账号当前绑定的智能体执行，用户无需也无法指定智能体。
- 同一会话同一时刻只允许一个生成中请求；重复提交同一用户消息且原轮次已完成时返回原轮次消息，不再重新生成。
- 技能被未删除智能体挂载时不允许停用与删除（返回 42221 / `SKILL_IN_USE_BY_AGENT`）；智能体挂载技能全部不可用时发送消息返回既有错误 `AGENT_SKILL_ALL_UNAVAILABLE`（42218）。技能停用/删除后未挂载导致的会话冻结失效，进行中会话收到 `noticeType=SKILL_INVALIDATED` 的平台通知并在下一轮模型上下文作为系统项生效；技能工具结果消息返回所用技能版本元信息。

### 1.2 错误码与处理建议

| 响应码 | HTTP 状态 | 说明 | 处理建议 |
|--------|----------|------|----------|
| 0 | 200 | 成功 | - |
| 40001 | 400 | 参数校验失败 | 按返回的 `msg` 修正参数后重试 |
| 40003 | 400 | 文件大小超过限制 | 压缩上传 zip 到 50MB 以内 |
| 40015 | 400 | 消息内容超过长度限制 | 缩短消息后重发 |
| 40101 | 401 | 未登录或登录凭证无效 | 跳转登录页重新登录 |
| 40301 | 403 | 无权限 | 使用管理员账号或返回首页 |
| 40407 | 404 | 当前渠道账号未绑定智能体 | 联系管理员在渠道管理侧绑定智能体 |
| 40409 | 404 | 渠道账号不存在 | 联系管理员检查平台渠道账号配置 |
| 40410 | 404 | 项目不存在 | 刷新项目列表后重试 |
| 40411 | 404 | 会话不存在 | 刷新会话列表后重试 |
| 40412 | 404 | 项目文件不存在 | 刷新文件树后重试 |
| 40910 | 409 | 项目名称已存在 | 更换项目名称 |
| 40911 | 409 | 该会话正在生成回复 | 等待当前回复结束后再发送 |
| 42206 | 422 | 模型或所属通道未启用 | 联系管理员启用模型或所属通道 |
| 42214 | 422 | 智能体已停用或不可用 | 联系管理员检查智能体状态 |
| 42215 | 422 | 渠道账号不可用 | 联系管理员检查渠道账号状态 |
| 42216 | 422 | 智能体模型不可用 | 联系管理员检查智能体模型配置 |
| 42218 | 422 | 智能体挂载的技能全部不可用 | 联系管理员启用技能或解除智能体挂载 |
| 42234 | 422 | 历史会话只读，不能继续对话 | 新建会话或切换到进行中会话 |
| 42235 | 422 | 项目初始内容导入中 | 等待导入完成后再发送消息 |
| 42236 | 422 | 项目初始内容导入失败 | 先重试导入或删除项目 |
| 42237 | 422 | 项目数量已达上限 | 删除不需要的项目后再创建 |
| 42238 | 422 | 会话数量已达上限 | 删除不需要的会话后再新建 |
| 42239 | 422 | 项目文件总大小超过上限 | 清理项目目录或删除项目后重试 |
| 42240 | 422 | 导入内容不合法 | 检查 zip 结构与大小限额，重新创建项目 |
| 42241 | 422 | 导入来源不允许访问 | 改用公开 GitHub 仓库地址或上传 zip |
| 42242 | 422 | 工具调用轮数超过上限 | 简化问题后重新发送新消息 |
| 42243 | 422 | 文件超过预览大小上限 | 下载或使用其它工具查看，文本预览仅支持 2MB 以内 |
| 42244 | 422 | 文件不支持预览 | 仅支持白名单文本与 png/jpg/jpeg/gif/webp 图片 |
| 42245 | 422 | 当前状态不允许该操作 | 刷新项目状态后按允许操作重试 |
| 50000 | 500 | 系统繁忙，请稍后重试 | 稍后重试或联系管理员 |
| 50202 | 502 | 初始内容导入失败 | 使用重试导入或更换来源 |
| 50203 | 502 | 对话生成失败 | 稍后重新发送新消息；不支持自动重试旧请求 |
| 50402 | 504 | 初始内容导入超时 | 稍后重试导入或更换来源 |

### 1.3 接口清单

| 模块 | 类型 | 接口 | 协议 | 鉴权 | 用途与场景描述 |
|------|------|------|------|------|----------------|
| 用户项目 | GET | /api/projects | HTTPS | 需登录 | 分页查询我的项目，支持名称关键字搜索，按更新时间倒序 |
| 用户项目 | POST | /api/projects | HTTPS | 需登录 | 创建空白项目 |
| 用户项目 | POST | /api/projects/zip | HTTPS | 需登录 | 上传 zip 创建项目，异步导入 |
| 用户项目 | POST | /api/projects/github | HTTPS | 需登录 | 用 GitHub 公开仓库链接创建项目，异步导入 |
| 用户项目 | GET | /api/projects/{id} | HTTPS | 需登录 | 查询我的项目详情与进行中会话标识 |
| 用户项目 | PUT | /api/projects/{id} | HTTPS | 需登录 | 修改项目名称与描述 |
| 用户项目 | DELETE | /api/projects/{id} | HTTPS | 需登录 | 逻辑删除项目，异步清理项目目录 |
| 用户项目 | POST | /api/projects/{id}/init/retry | HTTPS | 需登录 | 重试失败的初始内容导入 |
| 用户会话 | GET | /api/projects/{id}/sessions | HTTPS | 需登录 | 查询项目会话列表，进行中在前 |
| 用户会话 | POST | /api/projects/{id}/sessions | HTTPS | 需登录 | 新建会话；当前进行中会话为空时复用 |
| 用户会话 | PUT | /api/projects/{id}/sessions/{sid} | HTTPS | 需登录 | 重命名进行中或历史会话 |
| 用户会话 | DELETE | /api/projects/{id}/sessions/{sid} | HTTPS | 需登录 | 删除会话；删除进行中会话时自动补建空会话 |
| 用户消息 | GET | /api/projects/{id}/sessions/{sid}/messages | HTTPS | 需登录 | 按游标分页查询会话消息历史 |
| 用户消息 | POST | /api/projects/{id}/sessions/{sid}/messages | HTTPS | 需登录 | 发送消息，非流式完成一轮对话并返回本轮消息 |
| 用户文件 | GET | /api/projects/{id}/files | HTTPS | 需登录 | 只读查询项目目录列表（相对路径） |
| 用户文件 | GET | /api/projects/{id}/files/content | HTTPS | 需登录 | 只读预览项目文本文件 |
| 用户文件 | GET | /api/projects/{id}/files/raw | HTTPS | 需登录 | 只读获取项目图片二进制流 |
| 管理端项目 | GET | /api/admin/projects | HTTPS | 需管理员 | 管理员分页查询全部项目，支持项目名与属主筛选 |
| 管理端项目 | GET | /api/admin/projects/{id} | HTTPS | 需管理员 | 管理员查看项目详情与会话列表，不含消息与文件 |

## 二、接口定义

### 2.1 分页查询我的项目

**接口名称**：分页查询我的项目

**描述**：返回当前登录用户名下未删除项目摘要，按更新时间倒序。只返回项目摘要，不返回文件内容与消息。

**URI**：/api/projects

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需登录

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| page | int | 否 | 页码，默认 1；小于 1 归一化为 1 | 1 |
| size | int | 否 | 页大小，默认 10；截断到 1–100 | 10 |
| keyword | string | 否 | 项目名称关键字，最长 64 字符；为空不过滤 | 示例 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 分页数据 |
| data.total | long | 总条数 |
| data.page | int | 当前页码 |
| data.size | int | 页大小 |
| data.list | array | 项目摘要列表 |
| data.list[].id | long | 项目 ID |
| data.list[].name | string | 项目名称 |
| data.list[].description | string | 项目描述 |
| data.list[].initStatus | string | 初始内容状态：IMPORTING / READY / FAILED |
| data.list[].initSource | string | 初始内容来源：BLANK / ZIP / GITHUB |
| data.list[].sessionCount | int | 未删除会话数 |
| data.list[].createTime | string | 创建时间 |
| data.list[].updateTime | string | 更新时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正分页或关键字参数 |
| 40101 | 未登录 | 跳转登录页 |

**调用示例**：

```text
GET /api/projects?page=1&size=10&keyword=示例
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
        "id": 101,
        "name": "示例项目",
        "description": "用于整理资料",
        "initStatus": "READY",
        "initSource": "BLANK",
        "sessionCount": 1,
        "createTime": "2026-12-15 10:00:00",
        "updateTime": "2026-12-15 10:00:00"
      }
    ]
  }
}
```

### 2.2 创建空白项目

**接口名称**：创建空白项目

**描述**：在当前用户隐式工作区下创建空白项目，项目初始内容状态直接为已就绪，并自动创建首个进行中空会话。项目数量达到 20 个未删除上限时拒绝。

**URI**：/api/projects

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需登录

**请求参数（Query String）**：无。

**请求体（Body）**：

```json
{
  "name": "示例项目",
  "description": "用于整理资料"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| name | string | 否 | 项目名称；去首尾空白后为空则使用“未命名项目”，非空时长度 1–64 |
| description | string | 否 | 项目描述，长度 0–512，缺省空串 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 项目详情 |
| data.id | long | 项目 ID |
| data.name | string | 项目名称 |
| data.description | string | 项目描述 |
| data.initSource | string | 初始内容来源：BLANK |
| data.initStatus | string | 初始内容状态：READY |
| data.sessionCount | int | 未删除会话数，新建后为 1 |
| data.activeSessionId | long | 当前进行中会话 ID |
| data.initErrorCode | int | 导入失败错误码，0 表示无 |
| data.initError | string | 导入失败本地化文案，无错误为空串 |
| data.createTime | string | 创建时间 |
| data.updateTime | string | 更新时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正名称或描述 |
| 40101 | 未登录 | 跳转登录页 |
| 40910 | 项目名称已存在 | 更换名称 |
| 42237 | 项目数量已达上限 | 删除不需要项目后重试 |
| 40409 / 42215 | 平台渠道账号不存在或不可用 | 联系管理员检查平台渠道账号 |

**调用示例**：

```text
POST /api/projects
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 101,
    "name": "示例项目",
    "description": "用于整理资料",
    "initSource": "BLANK",
    "initStatus": "READY",
    "sessionCount": 1,
    "activeSessionId": 501,
    "initErrorCode": 0,
    "initError": "",
    "createTime": "2026-12-15 10:00:00",
    "updateTime": "2026-12-15 10:00:00"
  }
}
```

### 2.3 上传 zip 创建项目

**接口名称**：上传 zip 创建项目

**描述**：上传 zip 压缩包创建项目；创建请求在校验大小与 zip 魔数后立即返回项目详情，初始内容状态为 `IMPORTING`，后台异步解压与落盘，成功转 `READY`、失败转 `FAILED` 并允许重试。zip 文件上限 50MB，解压后总大小 100MB、文件数 5000、单文件 10MB。

**URI**：/api/projects/zip

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需登录

**请求参数（Query String）**：无。

**请求体（Body）**：`multipart/form-data` 表单（非 JSON）：

```text
file=<压缩包二进制>
name=示例项目
description=从压缩包创建
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| file | file（binary） | 是 | zip 文件，不能为空，大小 ≤ 50MB，且必须为合法 ZIP 魔数 |
| name | string | 否 | 项目名称；去首尾空白后为空则使用“未命名项目”，非空时长度 1–64 |
| description | string | 否 | 项目描述，长度 0–512 |

**返回参数**：同 2.2 项目详情结构；创建成功时 `initSource` 为 `ZIP`、`initStatus` 为 `IMPORTING`、`initErrorCode` 为 0、`initError` 为空串。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 检查名称、描述或文件是否为空 |
| 40003 | 文件大小超过限制 | 压缩到 50MB 以内 |
| 40101 | 未登录 | 跳转登录页 |
| 40910 | 项目名称已存在 | 更换名称 |
| 42237 | 项目数量已达上限 | 删除不需要项目后重试 |
| 42240 | 导入内容不合法 | 检查文件是否为合法 zip |
| 40409 / 42215 | 平台渠道账号不存在或不可用 | 联系管理员检查平台渠道账号 |

**调用示例**：

```text
POST /api/projects/zip
Content-Type: multipart/form-data; boundary=----demo
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 102,
    "name": "示例项目",
    "description": "从压缩包创建",
    "initSource": "ZIP",
    "initStatus": "IMPORTING",
    "sessionCount": 1,
    "activeSessionId": 502,
    "initErrorCode": 0,
    "initError": "",
    "createTime": "2026-12-15 10:01:00",
    "updateTime": "2026-12-15 10:01:00"
  }
}
```

### 2.4 用 GitHub 公开仓库创建项目

**接口名称**：用 GitHub 公开仓库创建项目

**描述**：填写 GitHub 公开仓库链接创建项目；链接只接受 `https://github.com/{owner}/{repo}`（允许末尾 `/` 与 `.git` 后缀）。创建后初始内容状态为 `IMPORTING`，后台异步拉取默认分支 zipball 并导入；仅支持公开仓库，不下载私有仓库。

**URI**：/api/projects/github

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需登录

**请求参数（Query String）**：无。

**请求体（Body）**：

```json
{
  "url": "https://github.com/octocat/Hello-World",
  "name": "Hello World",
  "description": "公开仓库导入示例"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| url | string | 是 | GitHub 公开仓库链接，格式 `https://github.com/{owner}/{repo}`，允许末尾 `/` 或 `.git` |
| name | string | 否 | 项目名称；去首尾空白后为空则使用“未命名项目”，非空时长度 1–64 |
| description | string | 否 | 项目描述，长度 0–512 |

**返回参数**：同 2.2 项目详情结构；创建成功时 `initSource` 为 `GITHUB`、`initStatus` 为 `IMPORTING`、`initErrorCode` 为 0、`initError` 为空串。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败或链接格式不合法 | 使用 `https://github.com/{owner}/{repo}` 格式 |
| 40101 | 未登录 | 跳转登录页 |
| 40910 | 项目名称已存在 | 更换名称 |
| 42237 | 项目数量已达上限 | 删除不需要项目后重试 |
| 40409 / 42215 | 平台渠道账号不存在或不可用 | 联系管理员检查平台渠道账号 |

**调用示例**：

```text
POST /api/projects/github
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 103,
    "name": "Hello World",
    "description": "公开仓库导入示例",
    "initSource": "GITHUB",
    "initStatus": "IMPORTING",
    "sessionCount": 1,
    "activeSessionId": 503,
    "initErrorCode": 0,
    "initError": "",
    "createTime": "2026-12-15 10:02:00",
    "updateTime": "2026-12-15 10:02:00"
  }
}
```

### 2.5 查询项目详情

**接口名称**：查询项目详情

**描述**：查询当前用户名下单个未删除项目的详情，用于入口页状态刷新、导入中轮询与进入项目后初始化页面。返回项目元数据、当前进行中会话标识与导入错误信息；不返回成员列表、消息或文件内容。

**URI**：/api/projects/{id}

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需登录

**请求参数（Query String）**：无。

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 项目详情 |
| data.id | long | 项目 ID |
| data.name | string | 项目名称 |
| data.description | string | 项目描述 |
| data.initSource | string | 初始内容来源：BLANK / ZIP / GITHUB |
| data.initStatus | string | 初始内容状态：IMPORTING / READY / FAILED |
| data.sessionCount | int | 未删除会话数 |
| data.activeSessionId | long | 当前进行中会话 ID；总有值 |
| data.initErrorCode | int | 导入失败错误码，无错误为 0 |
| data.initError | string | 导入失败本地化文案，无错误为空串 |
| data.createTime | string | 创建时间 |
| data.updateTime | string | 更新时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 项目 ID 格式不合法 | 检查路径参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |

**调用示例**：

```text
GET /api/projects/101
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 101,
    "name": "示例项目",
    "description": "用于整理资料",
    "initSource": "BLANK",
    "initStatus": "READY",
    "sessionCount": 1,
    "activeSessionId": 501,
    "initErrorCode": 0,
    "initError": "",
    "createTime": "2026-12-15 10:00:00",
    "updateTime": "2026-12-15 10:05:00"
  }
}
```

### 2.6 修改项目

**接口名称**：修改项目名称与描述

**描述**：修改当前用户名下项目的名称与描述；不改变项目初始内容、文件、会话或智能体解析关系。同一用户下未删除项目名称不能重复，修改为自身当前名称视为成功。

**URI**：/api/projects/{id}

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需登录

**请求参数（Query String）**：无。

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |

**请求体（Body）**：

```json
{
  "name": "新项目名称",
  "description": "更新后的描述"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| name | string | 是 | 项目名称；去首尾空白后长度 1–64，创建时改为必填，不接受空名 |
| description | string | 否 | 项目描述，长度 0–512；不传时保持原描述不变，传空串表示清空 |

**返回参数**：同 2.2 项目详情结构，内容为修改后的项目详情。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 检查名称长度或描述长度 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |
| 40910 | 项目名称已存在 | 更换名称 |

**调用示例**：

```text
PUT /api/projects/101
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 101,
    "name": "新项目名称",
    "description": "更新后的描述",
    "initSource": "BLANK",
    "initStatus": "READY",
    "sessionCount": 1,
    "activeSessionId": 501,
    "initErrorCode": 0,
    "initError": "",
    "createTime": "2026-12-15 10:00:00",
    "updateTime": "2026-12-15 10:10:00"
  }
}
```

### 2.7 删除项目

**接口名称**：删除项目

**描述**：逻辑删除当前用户名下项目及其全部会话，不逐条删除历史消息；项目目录与导入临时目录由后台清理任务异步删除。删除成功后该项目不再出现在列表中，也不可再访问。重复删除同一项目按成功处理。

**URI**：/api/projects/{id}

**协议**：HTTPS

**请求方法**：DELETE

**鉴权**：需登录

**请求参数（Query String）**：无。

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 成功时固定为 null |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功（含已删除时的幂等返回） | - |
| 40001 | 项目 ID 格式不合法 | 检查路径参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在或非本人项目 | 返回项目列表刷新 |

**调用示例**：

```text
DELETE /api/projects/101
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": null
}
```

### 2.8 重试项目初始内容导入

**接口名称**：重试项目初始内容导入

**描述**：仅对来源为上传 zip 或 GitHub、且初始内容状态为导入失败的非空白项目重试导入。重试保留项目 ID、名称与描述，清空已部分落盘的项目目录后重新异步执行导入；上传来源复用已保存的原始 zip，GitHub 来源重新下载默认分支。空白项目、已就绪项目或正在导入的项目调用时拒绝。重试后返回项目详情，初始内容状态为导入中。

**URI**：/api/projects/{id}/init/retry

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需登录

**请求参数（Query String）**：无。

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 102 |

**请求体（Body）**：无。

**返回参数**：同 2.2 项目详情结构；重试成功时 `initStatus` 为 `IMPORTING`、`initErrorCode` 为 0、`initError` 为空串。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 项目 ID 格式不合法 | 检查路径参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |
| 42245 | 当前状态不允许重试（空白项目、已就绪或正在导入） | 刷新项目详情后按状态操作 |

**调用示例**：

```text
POST /api/projects/102/init/retry
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 102,
    "name": "示例项目",
    "description": "从压缩包创建",
    "initSource": "ZIP",
    "initStatus": "IMPORTING",
    "sessionCount": 1,
    "activeSessionId": 502,
    "initErrorCode": 0,
    "initError": "",
    "createTime": "2026-12-15 10:01:00",
    "updateTime": "2026-12-15 10:15:00"
  }
}
```

### 2.9 查询项目会话列表

**接口名称**：查询项目会话列表

**描述**：查询当前用户名下项目内未删除会话列表；进行中会话排在最前，其余历史会话按更新时间倒序。项目初始内容未就绪时仍可查看已有会话元数据，但不能发送消息。

**URI**：/api/projects/{id}/sessions

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需登录

**请求参数（Query String）**：无。

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | array | 会话列表（非分页，最多 50 条） |
| data[].id | long | 会话 ID |
| data[].title | string | 会话标题 |
| data[].status | string | 状态：ACTIVE / HISTORY |
| data[].lastMessageAt | string / null | 最近消息时间，无消息为 null |
| data[].createTime | string | 创建时间 |
| data[].updateTime | string | 更新时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 项目 ID 格式不合法 | 检查路径参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |

**调用示例**：

```text
GET /api/projects/101/sessions
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": [
    {
      "id": 501,
      "title": "整理会议纪要",
      "status": "ACTIVE",
      "lastMessageAt": "2026-12-15 10:20:00",
      "createTime": "2026-12-15 10:00:00",
      "updateTime": "2026-12-15 10:20:00"
    },
    {
      "id": 500,
      "title": "旧会话",
      "status": "HISTORY",
      "lastMessageAt": "2026-12-14 18:00:00",
      "createTime": "2026-12-14 17:00:00",
      "updateTime": "2026-12-14 18:00:00"
    }
  ]
}
```

### 2.10 新建会话

**接口名称**：新建会话

**描述**：为项目创建新的进行中会话；若当前进行中会话存在且没有任何消息（含已删除消息不计），直接复用并返回该会话，不新建；否则将原进行中会话（若有）转为历史只读，再创建新的进行中空会话，标题为“新会话”。项目初始内容状态非已就绪时拒绝新建。每个项目未删除会话最多 50 个。

**URI**：/api/projects/{id}/sessions

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需登录

**请求参数（Query String）**：无。

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 会话信息 |
| data.id | long | 会话 ID |
| data.title | string | 会话标题，新建为“新会话” |
| data.status | string | 固定为 ACTIVE |
| data.lastMessageAt | string / null | 最近消息时间，新建为 null |
| data.createTime | string | 创建时间 |
| data.updateTime | string | 更新时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 项目 ID 格式不合法 | 检查路径参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |
| 42235 | 项目初始内容导入中 | 等待导入完成后重试 |
| 42236 | 项目初始内容导入失败 | 先重试导入或删除项目 |
| 42238 | 会话数量已达上限 | 删除不需要的会话后再新建 |
| 40409 / 42215 | 平台渠道账号不存在或不可用 | 联系管理员检查平台渠道账号 |

**调用示例**：

```text
POST /api/projects/101/sessions
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 501,
    "title": "整理会议纪要",
    "status": "ACTIVE",
    "lastMessageAt": "2026-12-15 10:20:00",
    "createTime": "2026-12-15 10:00:00",
    "updateTime": "2026-12-15 10:20:00"
  }
}
```

### 2.11 重命名会话

**接口名称**：重命名会话

**描述**：修改指定会话标题；进行中与历史会话均可重命名。会话必须属于指定项目且未删除。

**URI**：/api/projects/{id}/sessions/{sid}

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需登录

**请求参数（Query String）**：无。

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |
| sid | long | 是 | 会话 ID | 501 |

**请求体（Body）**：

```json
{
  "title": "整理会议纪要"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| title | string | 是 | 会话标题，去首尾空白后长度 1–100 |

**返回参数**：同 2.9 会话对象结构，返回修改后的会话信息。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败（标题为空或超长、ID 格式不合法） | 修正标题后重试 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |
| 40411 | 会话不存在（含属于他人项目） | 刷新会话列表 |

**调用示例**：

```text
PUT /api/projects/101/sessions/501
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 501,
    "title": "整理会议纪要",
    "status": "ACTIVE",
    "lastMessageAt": "2026-12-15 10:20:00",
    "createTime": "2026-12-15 10:00:00",
    "updateTime": "2026-12-15 10:25:00"
  }
}
```

### 2.12 删除会话

**接口名称**：删除会话

**描述**：逻辑删除指定会话，不删除其历史消息；删除历史会话时当前进行中会话保持不变；删除进行中会话时，系统在同一事务内自动创建新的进行中空会话并返回其 ID，若原会话使用的平台渠道账号仍可用则沿用该账号，否则改用当前默认账号。删除会话不会删除项目文件，项目内已有文件的智能体工具可见性由智能体自行处理。

**URI**：/api/projects/{id}/sessions/{sid}

**协议**：HTTPS

**请求方法**：DELETE

**鉴权**：需登录

**请求参数（Query String）**：无。

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |
| sid | long | 是 | 会话 ID | 501 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 删除结果 |
| data.activeSessionId | long | 删除后项目当前进行中会话 ID |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 项目或会话 ID 格式不合法 | 检查路径参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |
| 40411 | 会话不存在（含不属于该项目） | 刷新会话列表 |
| 42238 | 删除进行中会话后补建新会话时达到会话上限 | 先删除其它历史会话 |
| 40409 / 42215 | 补建新会话时平台渠道账号不可用 | 联系管理员检查平台渠道账号 |

**调用示例**：

```text
DELETE /api/projects/101/sessions/501
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "activeSessionId": 504
  }
}
```

### 2.13 查询会话消息列表

**接口名称**：查询会话消息历史

**描述**：按游标分页查询指定会话的消息历史，包含进行中与历史只读会话。消息按时间正序返回本页数据；`beforeId` 传入当前已加载最旧消息的 ID 可继续向更早历史翻页。模型工具调用步骤、工具结果与后端生成的平台消息均会返回；平台消息使用独立类型，`noticeType` 可取值包括 `CHAT_FAILED`、`AGENT_CHANGED`、`DEFAULT_MODEL_CHANGED`、`SKILL_INVALIDATED`，技能失效通知的 `noticeData` 固定包含 `skillId`、`skillName`、`versionId`、`revision`、`reason`、`message`。技能工具结果消息返回所用技能版本元信息（`skillId`、`skillName`、`skillVersionId`、`skillRevision`）。工具结果正文过长时由服务端截断并标记 `truncated=true`；技能结果展示截断不影响后续模型回放。

**URI**：/api/projects/{id}/sessions/{sid}/messages

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需登录

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| beforeId | long | 否 | 游标：仅返回消息 ID 严格小于该值的更早消息；不传表示从最新消息开始 | 900 |
| size | int | 否 | 本页条数，默认 50，截断到 1–100 | 50 |

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |
| sid | long | 是 | 会话 ID | 501 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 分页数据 |
| data.list | array | 消息列表，按 ID 升序（时间正序）排列 |
| data.list[].id | long | 消息 ID，同时是翻页游标 |
| data.list[].type | string | 平台消息类型：USER_INPUT / MODEL_OUTPUT / TOOL_RESULT / PLATFORM_NOTICE |
| data.list[].noticeType | string | 平台通知子类型；非 `PLATFORM_NOTICE` 消息为空串。常见值：`CHAT_FAILED`、`AGENT_CHANGED`、`DEFAULT_MODEL_CHANGED`、`SKILL_INVALIDATED`；未知值应按普通平台通知展示 |
| data.list[].noticeData | object | 平台通知结构化数据；非通知消息为空对象。`SKILL_INVALIDATED` 固定包含 `skillId`（long）、`skillName`（string）、`versionId`（long）、`revision`（int）、`reason`（string：`SKILL_DISABLED` / `SKILL_DELETED` / `AGENT_UNMOUNTED` / `VERSION_EXPIRED`）、`message`（string，面向用户的说明） |
| data.list[].content | string | 用户可见消息正文；私有思考内容不返回，纯工具调用的 MODEL_OUTPUT 返回空串 |
| data.list[].status | string | 状态：STREAMING / SUCCESS / FAILED；当前专题非流式接口正常仅返回终态 |
| data.list[].toolName | string | TOOL_RESULT 的工具名；其他类型为空串 |
| data.list[].toolCalls | array | MODEL_OUTPUT 的工具调用列表；无工具调用为空数组 |
| data.list[].toolCalls[].id | string | 工具调用 ID，与对应 TOOL_RESULT 的调用标识对应 |
| data.list[].toolCalls[].name | string | 工具名 |
| data.list[].toolCalls[].arguments | string | 调用参数 JSON 文本 |
| data.list[].agentName | string | 执行者智能体名称快照；USER_INPUT 与 PLATFORM_NOTICE 为空串 |
| data.list[].modelName | string | 执行模型名称快照；USER_INPUT 与 PLATFORM_NOTICE 为空串 |
| data.list[].tokenCount | int | 本条最终 MODEL_OUTPUT 的 completion token 数，取不到为 0；不代表会话总用量 |
| data.list[].errorCode | int | 失败错误码，无失败为 0 |
| data.list[].errorMessage | string | 失败摘要，脱敏后返回；无失败为空串 |
| data.list[].skillId | long | 技能工具结果消息所使用的技能 ID；非技能结果消息为 0 |
| data.list[].skillName | string | 技能工具结果消息的技能名称快照；非技能结果消息为空串 |
| data.list[].skillVersionId | long | 技能工具结果消息所使用的技能版本 ID；非技能结果消息为 0 |
| data.list[].skillRevision | int | 技能工具结果消息所使用的技能版本号；非技能结果消息为 0 |
| data.list[].truncated | boolean | 正文或工具结果是否因展示上限被截断；仅 TOOL_RESULT 可能为 true |
| data.list[].createTime | string | 创建时间 |
| data.hasMore | boolean | 是否还有更早消息 |
| data.nextBeforeId | long / null | 继续翻页时传给 `beforeId` 的值（本页最旧消息 ID）；`hasMore=false` 时为 null |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败（ID、游标或分页非法） | 修正查询参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |
| 40411 | 会话不存在（含不属于该项目） | 刷新会话列表 |

**调用示例**：

```text
GET /api/projects/101/sessions/501/messages?beforeId=900&size=50
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "list": [
      {
        "id": 900,
        "type": "USER_INPUT",
        "content": "帮我看看项目里的说明文件",
        "status": "SUCCESS",
        "toolName": "",
        "toolCalls": [],
        "agentName": "",
        "modelName": "",
        "tokenCount": 0,
        "errorCode": 0,
        "errorMessage": "",
        "skillId": 0,
        "skillName": "",
        "skillVersionId": 0,
        "skillRevision": 0,
        "truncated": false,
        "createTime": "2026-12-15 10:20:00"
      },
      {
        "id": 901,
        "type": "MODEL_OUTPUT",
        "content": "",
        "status": "SUCCESS",
        "toolName": "",
        "toolCalls": [
          {
            "id": "call_1",
            "name": "file_read",
            "arguments": "{\"path\":\"README.md\"}"
          }
        ],
        "agentName": "文档助手",
        "modelName": "demo-model",
        "tokenCount": 0,
        "errorCode": 0,
        "errorMessage": "",
        "skillId": 0,
        "skillName": "",
        "skillVersionId": 0,
        "skillRevision": 0,
        "truncated": false,
        "createTime": "2026-12-15 10:20:01"
      },
      {
        "id": 902,
        "type": "TOOL_RESULT",
        "content": "# 示例项目\n...",
        "status": "SUCCESS",
        "toolName": "file_read",
        "toolCalls": [],
        "agentName": "文档助手",
        "modelName": "demo-model",
        "tokenCount": 0,
        "errorCode": 0,
        "errorMessage": "",
        "skillId": 0,
        "skillName": "",
        "skillVersionId": 0,
        "skillRevision": 0,
        "truncated": false,
        "createTime": "2026-12-15 10:20:01"
      },
      {
        "id": 903,
        "type": "MODEL_OUTPUT",
        "content": "这是项目说明的主要结构：……",
        "status": "SUCCESS",
        "toolName": "",
        "toolCalls": [],
        "agentName": "文档助手",
        "modelName": "demo-model",
        "tokenCount": 128,
        "errorCode": 0,
        "errorMessage": "",
        "skillId": 0,
        "skillName": "",
        "skillVersionId": 0,
        "skillRevision": 0,
        "truncated": false,
        "createTime": "2026-12-15 10:20:03"
      },
      {
        "id": 904,
        "type": "PLATFORM_NOTICE",
        "noticeType": "SKILL_INVALIDATED",
        "noticeData": {
          "skillId": 12,
          "skillName": "admin-page-builder",
          "versionId": 31,
          "revision": 2,
          "reason": "SKILL_DISABLED",
          "message": "技能「admin-page-builder」版本 2 已停用，当前会话不再提供该技能内容。"
        },
        "content": "技能「admin-page-builder」版本 2 已停用，当前会话不再提供该技能内容。",
        "status": "SUCCESS",
        "toolName": "",
        "toolCalls": [],
        "agentName": "",
        "modelName": "",
        "tokenCount": 0,
        "errorCode": 0,
        "errorMessage": "",
        "skillId": 0,
        "skillName": "",
        "skillVersionId": 0,
        "skillRevision": 0,
        "truncated": false,
        "createTime": "2026-12-15 10:25:00"
      }
    ],
    "hasMore": true,
    "nextBeforeId": 900
  }
}
```

### 2.14 发送消息

**接口名称**：发送消息

**描述**：向指定项目的进行中会话发送一条用户消息，同步完成一轮非流式对话并返回本轮新增的全部消息（用户输入、模型输出的工具调用步骤、工具结果与最终模型输出）。服务端按会话创建时使用的渠道账号当前绑定的智能体执行，用户不能指定智能体；管理员在两次消息之间换绑智能体后，下一轮由新智能体接手并回放历史。同一会话同一时刻只允许一个生成请求；同一用户消息的幂等键在原轮次完成后再次提交时，直接返回原轮次消息，不重复执行模型。发送前服务端会核对会话技能冻结，失效过期或未挂载的冻结记录并追加 `noticeType=SKILL_INVALIDATED` 的平台消息，该通知在下一轮模型上下文作为系统项生效；技能被未删除智能体挂载时不允许停用与删除（技能管理侧返回 42221），智能体挂载技能全部不可用时发送消息返回既有错误 42218。生成失败时保留本轮用户输入，并追加 `type=PLATFORM_NOTICE`、`noticeType=CHAT_FAILED`、`status=FAILED` 的平台消息；该失败平台消息仅供展示，默认不进入后续模型历史。调用方请求超时应不小于 120 秒。

**URI**：/api/projects/{id}/sessions/{sid}/messages

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需登录

**请求参数（Query String）**：无。

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |
| sid | long | 是 | 会话 ID | 501 |

**请求体（Body）**：

```json
{
  "content": "帮我看看项目里的说明文件",
  "clientMessageId": "8f2c1d0e-4b3a-4f0e-9a10-1234567890ab"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| content | string | 是 | 用户消息正文，去首尾空白后不能为空，UTF-8 编码长度不超过 32KB |
| clientMessageId | string | 否 | 客户端幂等键，长度 1–64；缺省时服务端生成随机唯一键。相同会话内重复提交同一键时按幂等回放处理 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 本轮结果 |
| data.messages | array | 本轮新增消息列表，按时间正序；首项为本轮用户输入，其后为模型输出、工具结果或平台消息（幂等回放时为原轮次全部消息） |
| data.messages[].id | long | 消息 ID |
| data.messages[].type | string | 平台消息类型：USER_INPUT / MODEL_OUTPUT / TOOL_RESULT / PLATFORM_NOTICE |
| data.messages[].noticeType | string | 平台通知子类型；非 `PLATFORM_NOTICE` 消息为空串。常见值：`CHAT_FAILED`、`AGENT_CHANGED`、`DEFAULT_MODEL_CHANGED`、`SKILL_INVALIDATED`；未知值应按普通平台通知展示 |
| data.messages[].noticeData | object | 平台通知结构化数据；非通知消息为空对象。`SKILL_INVALIDATED` 固定包含 `skillId`（long）、`skillName`（string）、`versionId`（long）、`revision`（int）、`reason`（string：`SKILL_DISABLED` / `SKILL_DELETED` / `AGENT_UNMOUNTED` / `VERSION_EXPIRED`）、`message`（string，面向用户的说明） |
| data.messages[].content | string | 用户可见消息正文；私有思考内容不返回，纯工具调用的 MODEL_OUTPUT 返回空串 |
| data.messages[].status | string | 状态：STREAMING / SUCCESS / FAILED；当前发送接口为非流式，正常响应仅含终态 |
| data.messages[].toolName | string | TOOL_RESULT 的工具名；其他类型为空串 |
| data.messages[].toolCalls | array | MODEL_OUTPUT 的工具调用列表；每项含 `id`（string）、`name`（string）、`arguments`（string，JSON 文本）；无调用为空数组 |
| data.messages[].agentName | string | 执行者智能体名称快照；USER_INPUT 与 PLATFORM_NOTICE 为空串 |
| data.messages[].modelName | string | 执行模型名称快照；USER_INPUT 与 PLATFORM_NOTICE 为空串 |
| data.messages[].tokenCount | int | 本条最终 MODEL_OUTPUT 的 completion token 数，取不到为 0；不代表会话总用量 |
| data.messages[].errorCode | int | 失败错误码，无失败为 0 |
| data.messages[].errorMessage | string | 失败摘要，无失败为空串 |
| data.messages[].skillId | long | 技能工具结果消息所使用的技能 ID；非技能结果消息为 0 |
| data.messages[].skillName | string | 技能工具结果消息的技能名称快照；非技能结果消息为空串 |
| data.messages[].skillVersionId | long | 技能工具结果消息所使用的技能版本 ID；非技能结果消息为 0 |
| data.messages[].skillRevision | int | 技能工具结果消息所使用的技能版本号；非技能结果消息为 0 |
| data.messages[].truncated | boolean | 工具结果是否因展示上限被截断 |
| data.messages[].createTime | string | 创建时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正消息参数 |
| 40015 | 消息内容超过长度限制（32KB） | 缩短消息后重发 |
| 40101 | 未登录 | 跳转登录页 |
| 40407 | 渠道账号未绑定智能体 | 联系管理员在渠道侧绑定智能体 |
| 40409 | 渠道账号不存在 | 联系管理员检查平台渠道账号 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |
| 40411 | 会话不存在（含不属于该项目） | 刷新会话列表 |
| 40911 | 会话正在生成回复 | 等待当前回复结束后再发送 |
| 42206 | 模型或所属通道未启用 | 联系管理员启用模型或所属通道 |
| 42214 | 智能体已停用或不可用 | 联系管理员检查智能体状态 |
| 42215 | 渠道账号不可用 | 联系管理员检查渠道账号状态 |
| 42216 | 智能体模型不可用 | 联系管理员检查智能体模型配置 |
| 42218 | 智能体挂载的技能全部不可用 | 联系管理员启用技能或解除智能体挂载 |
| 42234 | 历史会话只读 | 新建会话或切换到进行中会话 |
| 42235 | 项目初始内容导入中 | 等待导入完成后重试 |
| 42236 | 项目初始内容导入失败 | 先重试导入或删除项目 |
| 42239 | 项目文件总大小超过上限（100MB） | 清理项目目录或删除项目后重试 |
| 42242 | 工具调用轮数超过上限 | 简化问题后重新发送新消息 |
| 50203 | 对话生成失败 | 稍后重新发送新消息 |
| 50000 | 系统繁忙 | 稍后重试 |

**调用示例**：

```text
POST /api/projects/101/sessions/501/messages
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "messages": [
      {
        "id": 900,
        "type": "USER_INPUT",
        "content": "帮我看看项目里的说明文件",
        "status": "SUCCESS",
        "toolName": "",
        "toolCalls": [],
        "agentName": "",
        "modelName": "",
        "tokenCount": 0,
        "errorCode": 0,
        "errorMessage": "",
        "skillId": 0,
        "skillName": "",
        "skillVersionId": 0,
        "skillRevision": 0,
        "truncated": false,
        "createTime": "2026-12-15 10:20:00"
      }
    ]
  }
}
```

### 2.15 查询项目文件列表

**接口名称**：只读查询项目文件列表

**描述**：按相对路径查询当前用户项目目录下的直接子项，用于只读浏览项目文件树。不提供上传、删除、重命名、下载或打包导出接口；目录不存在时返回空列表。目录在前、名称升序；符号链接不展示。项目初始内容未就绪时也可返回当前目录内容（可能为空）。

**URI**：/api/projects/{id}/files

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需登录

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| path | string | 否 | 目录相对路径，使用 `/` 分隔；不传或空串表示项目根目录；不允许绝对路径、盘符、反斜杠、`..` 或符号链接 | docs |

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | array | 直接子项列表，目录在前，名称升序 |
| data[].name | string | 文件或目录名称 |
| data[].path | string | 相对项目根的路径，使用 `/` 分隔 |
| data[].type | string | 类型：FILE / DIR |
| data[].size | long | 文件字节数；目录为 0 |
| data[].modifiedAt | string | 最后修改时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 路径非法或目标不是目录 | 返回根目录重新浏览 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |
| 40412 | 目标目录不存在 | 刷新文件树 |

**调用示例**：

```text
GET /api/projects/101/files?path=docs
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": [
    {
      "name": "notes",
      "path": "docs/notes",
      "type": "DIR",
      "size": 0,
      "modifiedAt": "2026-12-15 10:02:00"
    },
    {
      "name": "README.md",
      "path": "docs/README.md",
      "type": "FILE",
      "size": 1024,
      "modifiedAt": "2026-12-15 10:02:00"
    }
  ]
}
```

### 2.16 预览项目文本文件

**接口名称**：只读预览项目文本文件

**描述**：按相对路径读取当前用户项目内单个文本文件内容用于预览。仅支持白名单文本扩展名（`md`、`markdown`、`txt`、`json`、`yaml`、`yml`、`csv`、`tsv`、`xml`、`html`、`css`、`js`、`ts`、`tsx`、`jsx`、`java`、`py`、`go`、`sql`、`sh`、`properties`），文件必须为 UTF-8 编码且大小不超过 2MB；超限直接拒绝，不返回部分内容。

**URI**：/api/projects/{id}/files/content

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需登录

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| path | string | 是 | 文件相对路径，使用 `/` 分隔；不允许绝对路径、盘符、反斜杠、`..` 或符号链接 | docs/README.md |

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 文本预览数据 |
| data.path | string | 文件相对路径 |
| data.content | string | 文件全文（UTF-8 解码） |
| data.truncated | boolean | 固定为 false（超限直接拒绝，不做部分截取） |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 路径为空或非法、ID 格式不合法 | 检查路径参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |
| 40412 | 文件不存在 | 刷新文件树 |
| 42243 | 文件超过预览大小上限（2MB） | 改用其它工具查看，文本预览不支持超过 2MB 的文件 |
| 42244 | 文件不支持预览（扩展名不在白名单、非 UTF-8 或目标为目录） | 仅白名单文本文件可预览 |

**调用示例**：

```text
GET /api/projects/101/files/content?path=docs/README.md
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "path": "docs/README.md",
    "content": "# 示例项目\n\n这里是说明文档。",
    "truncated": false
  }
}
```

### 2.17 获取项目图片文件

**接口名称**：只读获取项目图片二进制流

**描述**：按相对路径读取当前用户项目内的图片文件并直接返回二进制流，供 `<img>` 等预览组件使用。仅支持扩展名 `png`、`jpg`、`jpeg`、`gif`、`webp`；不支持 SVG 与其它类型，不读取或返回符号链接。

**URI**：/api/projects/{id}/files/raw

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需登录

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| path | string | 是 | 图片相对路径，使用 `/` 分隔；不允许绝对路径、盘符、反斜杠、`..` 或符号链接 | assets/logo.png |

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |

**请求体（Body）**：无。

**返回参数**：成功时 HTTP 200，响应头 `Content-Type` 为对应图片媒体类型（`image/png`、`image/jpeg`、`image/gif`、`image/webp`），响应体为图片原始字节流，不使用统一 JSON 结构；失败时响应体仍为统一 JSON 结构（`code`/`msg`/`data=null`）。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功（HTTP 200 返回图片二进制） | - |
| 40001 | 路径为空或非法、ID 格式不合法 | 检查路径参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40410 | 项目不存在（含非本人项目） | 返回项目列表刷新 |
| 40412 | 图片文件不存在 | 刷新文件树 |
| 42244 | 文件不支持预览（非白名单图片格式、SVG 或目标为目录） | 仅支持 png/jpg/jpeg/gif/webp 图片 |

**调用示例**：

```text
GET /api/projects/101/files/raw?path=assets/logo.png
```

**返回示例**：成功响应为二进制图片流，无 JSON 响应示例；失败示例：

```json
{
  "code": 42244,
  "msg": "文件不支持预览",
  "data": null
}
```

### 2.18 管理员分页查询项目

**接口名称**：管理员分页查询项目

**描述**：管理员只读查询全部未删除项目摘要，支持按项目名称关键字与属主用户 ID 筛选，按更新时间倒序。只返回项目元数据、属主用户名与会话数量，不返回消息内容与文件内容，不提供任何写操作。

**URI**：/api/admin/projects

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| page | int | 否 | 页码，默认 1；小于 1 归一化为 1 | 1 |
| size | int | 否 | 页大小，默认 10；截断到 1–100 | 10 |
| keyword | string | 否 | 项目名称关键字，最长 64 字符；为空不过滤 | 示例 |
| ownerUserId | long | 否 | 属主用户 ID 精确筛选；不传不过滤 | 2 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 分页数据 |
| data.total | long | 总条数 |
| data.page | int | 当前页码 |
| data.size | int | 页大小 |
| data.list | array | 项目摘要列表 |
| data.list[].id | long | 项目 ID |
| data.list[].name | string | 项目名称 |
| data.list[].ownerUserId | long | 属主用户 ID |
| data.list[].ownerUsername | string | 属主用户名；用户不存在时为“未知用户” |
| data.list[].initStatus | string | 初始内容状态：IMPORTING / READY / FAILED |
| data.list[].sessionCount | int | 未删除会话数 |
| data.list[].createTime | string | 创建时间 |
| data.list[].updateTime | string | 更新时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正查询参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限（非管理员） | 使用管理员账号 |

**调用示例**：

```text
GET /api/admin/projects?page=1&size=10&keyword=示例&ownerUserId=2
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
        "id": 101,
        "name": "示例项目",
        "ownerUserId": 2,
        "ownerUsername": "demo",
        "initStatus": "READY",
        "sessionCount": 2,
        "createTime": "2026-12-15 10:00:00",
        "updateTime": "2026-12-15 10:20:00"
      }
    ]
  }
}
```

### 2.19 管理员查询项目详情

**接口名称**：管理员查询项目详情

**描述**：管理员只读查看单个未删除项目的基本信息、属主与会话列表（进行中在前、其余按更新时间倒序）。不返回任何消息正文、工具调用、文件内容或文件树，不提供写操作。

**URI**：/api/admin/projects/{id}

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Query String）**：无。

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 项目 ID | 101 |

**请求体（Body）**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 项目详情 |
| data.id | long | 项目 ID |
| data.name | string | 项目名称 |
| data.description | string | 项目描述 |
| data.initSource | string | 初始内容来源：BLANK / ZIP / GITHUB |
| data.initStatus | string | 初始内容状态：IMPORTING / READY / FAILED |
| data.sessionCount | int | 未删除会话数 |
| data.createTime | string | 创建时间 |
| data.updateTime | string | 更新时间 |
| data.owner | object | 属主信息 |
| data.owner.userId | long | 属主用户 ID |
| data.owner.username | string | 属主用户名；用户不存在时为“未知用户” |
| data.sessions | array | 会话列表 |
| data.sessions[].id | long | 会话 ID |
| data.sessions[].title | string | 会话标题 |
| data.sessions[].status | string | 状态：ACTIVE / HISTORY |
| data.sessions[].lastMessageAt | string / null | 最近消息时间，无消息为 null |
| data.sessions[].createTime | string | 创建时间 |
| data.sessions[].updateTime | string | 更新时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 项目 ID 格式不合法 | 检查路径参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限（非管理员） | 使用管理员账号 |
| 40410 | 项目不存在（含已删除项目） | 返回管理端项目列表刷新 |

**调用示例**：

```text
GET /api/admin/projects/101
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 101,
    "name": "示例项目",
    "description": "用于整理资料",
    "initSource": "BLANK",
    "initStatus": "READY",
    "sessionCount": 2,
    "createTime": "2026-12-15 10:00:00",
    "updateTime": "2026-12-15 10:20:00",
    "owner": {
      "userId": 2,
      "username": "demo"
    },
    "sessions": [
      {
        "id": 501,
        "title": "整理会议纪要",
        "status": "ACTIVE",
        "lastMessageAt": "2026-12-15 10:20:00",
        "createTime": "2026-12-15 10:00:00",
        "updateTime": "2026-12-15 10:20:00"
      },
      {
        "id": 500,
        "title": "旧会话",
        "status": "HISTORY",
        "lastMessageAt": "2026-12-14 18:00:00",
        "createTime": "2026-12-14 17:00:00",
        "updateTime": "2026-12-14 18:00:00"
      }
    ]
  }
}
```
