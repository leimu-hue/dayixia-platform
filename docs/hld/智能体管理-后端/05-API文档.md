# 接口设计文档：智能体管理-后端

## 一、接口清单

**统一鉴权方式**：

- 所有接口挂在 `/api/admin/ai/agents` 与 `/api/admin/ai/tools` 下，复用 `/api/admin/**` 的管理员规则；登录态解析与跨站校验由全局安全过滤链统一处理，本模块不新增过滤器、不自定义鉴权注解。
- 登录用户角色必须为管理员（`admin`）；普通用户访问返回 40301。
- 本期不暴露面向普通用户的智能体 HTTP 接口；平台与 QQ 等渠道适配器通过内部 `AgentSpecProvider` 按渠道账号解析。

**统一返回结构**：成功统一 HTTP 200；错误按语义返回对应 HTTP 状态码，body 仍为统一结构。

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码，0 表示成功，非 0 见响应码表 |
| msg | string | 提示信息（国际化文案，成功时为空串） |
| data | object/array/null | 业务数据 |

**分页约定**：`page` 小于 1 归一化为 1；`size` 缺省 10，截断到 1–100；响应中的 `page`、`size` 为归一化后的值。

**状态约定**：

- 智能体 `status = 1` 启用，`0` 停用；新建默认启用。
- 渠道账号 `channelType` 为 `PLATFORM` 或 `QQ`；平台账号固定 `accountKey = platform-default`，QQ 账号为机器人账号。
- 一个渠道账号当前最多绑定一个智能体；一个智能体可绑定多个渠道账号。
- 渠道绑定以渠道账号为唯一主体；切换绑定即把该账号从原智能体改绑到新智能体。
- 工具名取自代码中的 `@Tool#name`，全小写下划线：`read_file`、`write_file`、`edit_file`、`find_files`、`grep`、`list_dir`。
- 工具以「组」为挂载单位：同一组必须整组提交。`skill` 与 `skill_resource` 同组，只提交其中一个返回 40013。
- 工具可标记「需要沙箱」：目录返回 `requiresSandbox`。本期沙箱未开通，此类工具不可挂载，提交返回 40014。

**接口清单**：

| 模块 | 类型 | 接口 | 协议 | 鉴权 | 用途与场景描述 |
|------|------|------|------|------|---------------|
| 管理 | GET | /api/admin/ai/agents | HTTPS | 需管理员 | 分页查询智能体，支持关键字与状态筛选 |
| 管理 | GET | /api/admin/ai/agents/{id} | HTTPS | 需管理员 | 查看智能体详情与挂载关系 |
| 管理 | POST | /api/admin/ai/agents | HTTPS | 需管理员 | 新建智能体 |
| 管理 | PUT | /api/admin/ai/agents/{id}/basic | HTTPS | 需管理员 | 保存基本信息 |
| 管理 | PUT | /api/admin/ai/agents/{id}/prompt | HTTPS | 需管理员 | 保存提示词、欢迎语与推荐问题 |
| 管理 | PUT | /api/admin/ai/agents/{id}/models | HTTPS | 需管理员 | 保存模型集合与默认模型 |
| 管理 | PUT | /api/admin/ai/agents/{id}/capabilities | HTTPS | 需管理员 | 保存技能与工具挂载 |
| 管理 | PUT | /api/admin/ai/agents/{id}/status | HTTPS | 需管理员 | 启用 / 停用智能体 |
| 管理 | DELETE | /api/admin/ai/agents/{id} | HTTPS | 需管理员 | 逻辑删除智能体 |
| 管理 | GET | /api/admin/ai/tools | HTTPS | 需管理员 | 查询平台内置工具目录 |

**关联接口**：渠道绑定由渠道管理模块的 `PUT /api/admin/ai/channel-accounts/{id}/agent-binding` 发起，规则与落库由智能体模块执行；本文件只返回智能体侧的 `bound` 标记，不返回渠道账号明细。渠道账号列表与绑定接口见 `docs/hld/渠道管理-后端/05-API文档.md`。

**全局响应码**：

| 响应码 | HTTP 状态 | 说明 | 处理建议 |
|--------|----------|------|----------|
| 0 | 200 | 成功 | - |
| 40001 | 400 | 参数校验失败 | 按提示修正参数 |
| 40004 | 400 | 智能体工具不存在 | 从工具目录重新选择 |
| 40005 | 400 | 工作区路径不合法 | 使用相对会话根路径 |
| 40006 | 400 | 文件匹配模式不合法 | 修正 glob |
| 40007 | 400 | 搜索模式不合法 | 修正模式或改字面量 |
| 40008 | 400 | 待替换文本不能为空 | 提供非空 `old_string` |
| 40009 | 400 | 智能体必须绑定模型 | 至少选择一个模型 |
| 40013 | 400 | 工具组未完整选择 | 勾选整组工具，或全部取消 |
| 40014 | 400 | 工具需要沙箱但沙箱未开通 | 取消选择，或等沙箱能力开通 |
| 40012 | 400 | 默认模型不在已绑定模型集合内 | 重新选择默认模型 |
| 40101 | 401 | 未登录或登录凭证无效 | 跳转登录页 |
| 40102 | 401 | 登录已过期 | 跳转登录页重新登录 |
| 40103 | 401 | 账号或密码错误 | 重新输入 |
| 40104 | 401 | 账号已被禁用 | 联系管理员 |
| 40105 | 401 | 登录已失效，请重新登录 | 跳转登录页重新登录 |
| 40301 | 403 | 无权限 | 返回首页或提示无权限 |
| 40403 | 404 | 接入通道不存在 | 刷新列表后重试 |
| 40404 | 404 | 模型不存在 | 刷新后重试 |
| 40405 | 404 | 技能不存在 | 刷新列表后重试 |
| 40406 | 404 | 智能体不存在 | 刷新列表后重试 |
| 40407 | 404 | 渠道账号未绑定智能体 | 先在渠道管理页绑定智能体 |
| 40408 | 404 | 文件不存在 | 刷新目录后重试 |
| 40409 | 404 | 渠道账号不存在 | 刷新渠道账号后重试 |
| 40903 | 409 | 通道名称已存在 | 更换通道名称 |
| 40904 | 409 | 该通道下模型标识已存在 | 更换模型标识 |
| 40906 | 409 | 技能名称已存在 | 更换名称 |
| 40907 | 409 | 智能体名称已存在 | 更换名称 |
| 40908 | 409 | 渠道账号绑定冲突 | 刷新后重试 |
| 42202 | 422 | 默认模型不能停用或删除 | 先切换默认模型 |
| 42203 | 422 | 通道下存在默认模型，请先切换默认模型 | 先切换默认模型 |
| 42206 | 422 | 模型或所属通道未启用 | 先启用模型与通道 |
| 42211 | 422 | 技能未启用 | 先启用技能 |
| 42214 | 422 | 智能体未启用 | 先启用智能体 |
| 42215 | 422 | 渠道账号未启用 | 先启用渠道账号或更换账号 |
| 42216 | 422 | 智能体绑定的模型不可用 | 启用模型 / 通道或更换模型 |
| 42217 | 422 | 智能体挂载的技能不可用 | 启用技能或取消挂载 |
| 42218 | 422 | 智能体挂载的技能全部不可用 | 至少启用一个技能或取消挂载 |
| 42219 | 422 | 被渠道账号绑定的智能体不能停用或删除 | 先取消绑定或改绑 |
| 42220 | 422 | 模型已被智能体使用，不能停用或删除 | 先调整智能体模型 |
| 42221 | 422 | 技能已被智能体挂载，不能停用或删除 | 先取消挂载 |
| 42222 | 422 | 文件超过大小限制 | 拆分文件 |
| 42223 | 422 | 不支持二进制文件 | 只处理文本 |
| 42224 | 422 | 未找到待替换文本 | 检查 `old_string` |
| 42225 | 422 | 待替换文本出现多次 | 开启全量替换或提供更精确文本 |
| 42226 | 422 | 正则扫描超时 | 缩小范围、简化模式或改字面量 |
| 50000 | 500 | 系统繁忙，请稍后重试 | 稍后重试 |
| 50001 | 500 | 技能资源存取异常 | 检查文件资源存储与技能版本完整性 |
| 50002 | 500 | 技能暂存写入失败 | 检查文件资源存储后重试 |
| 50004 | 500 | 工作区操作失败 | 检查磁盘与根目录权限 |

42215 用于渠道账号未启用；42216–42226 为智能体与文件工具新增；50004 为工作区错误新占用（50002 已归技能暂存写入）。

## 二、接口定义

### 2.1 分页查询智能体

**接口名称**：分页查询智能体

**描述**：返回未删除智能体，按排序值、ID 升序。只返回摘要字段、默认模型、模型数、技能 / 工具计数与 `bound` 标记，不返回系统提示词、推荐问题全文或渠道账号明细。

**URI**：/api/admin/ai/agents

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

**请求体**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data.total | long | 总条数 |
| data.page | int | 归一化页码 |
| data.size | int | 归一化页大小 |
| data.list | array | 智能体摘要列表 |
| data.list[].id | long | 智能体 ID |
| data.list[].name | string | 名称 |
| data.list[].description | string | 简介 |
| data.list[].icon | string | 图标 key 或 emoji |
| data.list[].status | int | 0-停用，1-启用 |
| data.list[].sort | int | 排序值 |
| data.list[].modelId | long | 默认模型 ID |
| data.list[].modelName | string | 默认模型展示名；模型已删除时为「已删除」 |
| data.list[].modelCount | int | 已绑定模型数量 |
| data.list[].skillCount | int | 当前挂载技能数 |
| data.list[].toolCount | int | 当前挂载工具数 |
| data.list[].bound | boolean | 是否被任一渠道账号绑定 |
| data.list[].updateTime | string | 更新时间（yyyy-MM-dd HH:mm:ss） |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正分页或筛选参数 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |

**调用示例**：

```text
GET /api/admin/ai/agents?page=1&size=10&keyword=代码&status=1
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
        "name": "代码助手",
        "description": "面向日常编码与文件整理。",
        "icon": "code",
        "status": 1,
        "sort": 0,
        "modelId": 3,
        "modelName": "gpt-4.1",
        "modelCount": 2,
        "skillCount": 2,
        "toolCount": 4,
        "bound": true,
        "updateTime": "2026-12-10 10:00:00"
      }
    ]
  }
}
```

### 2.2 查询智能体详情

**接口名称**：查询智能体详情

**描述**：返回智能体完整配置、技能与工具挂载关系、当前渠道绑定；推荐问题为字符串数组。

**URI**：/api/admin/ai/agents/{id}

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 智能体 ID |

**请求体**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data.id | long | 智能体 ID |
| data.name | string | 名称 |
| data.description | string | 简介 |
| data.icon | string | 图标 key 或 emoji |
| data.systemPrompt | string | 系统提示词 |
| data.modelId | long | 默认模型 ID |
| data.modelName | string | 默认模型展示名；缺失时为「已删除」 |
| data.modelCount | int | 已绑定模型数量 |
| data.models | array | 已绑定模型列表 |
| data.models[].modelId | long | 模型 ID |
| data.models[].modelName | string | 模型展示名；缺失时为「已删除」 |
| data.models[].isDefault | boolean | 是否默认模型 |
| data.models[].status | int | 模型状态：0-停用，1-启用 |
| data.welcomeMessage | string | 欢迎语 |
| data.suggestedQuestions | array[string] | 推荐问题 |
| data.skills | array | 挂载技能 |
| data.skills[].id | long | 技能 ID |
| data.skills[].name | string | 技能名称 |
| data.toolKeys | array[string] | 工具名列表，取值见工具目录；同组工具总是成对出现 |
| data.status | int | 0-停用，1-启用 |
| data.sort | int | 排序值 |
| data.bound | boolean | 是否被任一渠道账号绑定 |
| data.createTime | string | 创建时间 |
| data.updateTime | string | 更新时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40406 | 智能体不存在 | 刷新列表后重试 |

**调用示例**：

```text
GET /api/admin/ai/agents/1
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 1,
    "name": "代码助手",
    "description": "面向日常编码与文件整理。",
    "icon": "code",
    "systemPrompt": "你是一个严谨的代码助手。",
    "modelId": 3,
    "modelName": "gpt-4.1",
    "modelCount": 2,
    "models": [
      { "modelId": 3, "modelName": "gpt-4.1", "isDefault": true, "status": 1 },
      { "modelId": 2, "modelName": "deepseek-v3", "isDefault": false, "status": 1 }
    ],
    "welcomeMessage": "你好，我可以帮你整理代码。",
    "suggestedQuestions": ["帮我读取 README", "搜索 TODO"],
    "skills": [
      { "id": 2, "name": "admin-page-builder" }
    ],
    "toolKeys": ["read_file", "write_file", "edit_file", "grep"],
    "status": 1,
    "sort": 0,
    "bound": true,
    "createTime": "2026-12-10 09:00:00",
    "updateTime": "2026-12-10 10:00:00"
  }
}
```

### 2.3 新建智能体

**接口名称**：新建智能体

**描述**：一次提交基本信息与模型、技能、工具挂载关系。新建默认启用，不自动绑定渠道账号；名称在未删除智能体范围内唯一。

**URI**：/api/admin/ai/agents

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**请求参数（Body）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| name | string | 是 | 名称，1–64 字符 |
| description | string | 否 | 简介，0–512 字符 |
| icon | string | 否 | 图标 key 或 emoji，0–64 字符 |
| systemPrompt | string | 是 | 系统提示词，UTF-8 ≤16 KB |
| modelIds | array[long] | 是 | 模型 ID 列表，至少 1 个；所有模型与通道必须启用且输出含文本 |
| defaultModelId | long | 是 | 默认模型 ID，必须属于 `modelIds` |
| skillIds | array[long] | 否 | 技能 ID 列表；只能选未删除且已启用技能；默认空数组 |
| toolKeys | array[string] | 否 | 工具名列表，取自工具目录；未知名称返回 40004；同组工具必须齐全，否则返回 40013；需沙箱工具未开通返回 40014；默认空数组 |
| welcomeMessage | string | 否 | 欢迎语，0–2048 字符 |
| suggestedQuestions | array[string] | 否 | 推荐问题，最多 6 条，每条 0–200 字符 |
| sort | int | 否 | 排序值 0–9999，默认 0 |

**返回参数**：同 2.2 详情。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正名称、长度或分页外参数 |
| 40004 | 工具不存在 | 从 `/api/admin/ai/tools` 重新选择 |
| 40009 | 未选择模型 | 至少选择一个模型 |
| 40012 | 默认模型不在模型集合内 | 重新选择默认模型 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40404 | 模型不存在 | 刷新模型列表 |
| 40405 | 技能不存在 | 刷新技能列表 |
| 40907 | 名称已存在 | 更换名称 |
| 42216 | 模型不可用 | 启用模型 / 通道或更换模型 |
| 42217 | 技能不可用 | 启用技能或取消挂载 |

**调用示例**：

```text
POST /api/admin/ai/agents
Content-Type: application/json
```

```json
{
  "name": "代码助手",
  "description": "面向日常编码与文件整理。",
  "icon": "code",
  "systemPrompt": "你是一个严谨的代码助手。",
  "modelIds": [3, 2],
  "defaultModelId": 3,
  "skillIds": [2],
  "toolKeys": ["read_file", "write_file", "edit_file", "grep"],
  "welcomeMessage": "你好，我可以帮你整理代码。",
  "suggestedQuestions": ["帮我读取 README", "搜索 TODO"],
  "sort": 0
}
```

**返回示例**：同 2.2。

### 2.4 保存基本信息

**接口名称**：保存智能体基本信息

**描述**：只更新名称、描述、图标与排序；不影响提示词、模型、能力与绑定关系。名称在未删除智能体范围内唯一。本段整体替换，未传字段按默认值处理。

**URI**：/api/admin/ai/agents/{id}/basic

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 智能体 ID |

**请求参数（Body）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| name | string | 是 | 名称，1–64 字符 |
| description | string | 否 | 简介，0–512 字符，默认空串 |
| icon | string | 否 | 图标 key 或 emoji，0–64 字符，默认空串 |
| sort | int | 否 | 排序值 0–9999，默认 0 |

**返回参数**：同 2.2 详情。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正名称、长度或排序 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40406 | 智能体不存在 | 刷新列表后重试 |
| 40907 | 名称已存在 | 更换名称 |

**调用示例**：

```text
PUT /api/admin/ai/agents/1/basic
```

```json
{ "name": "代码助手", "description": "面向日常编码与文件整理。", "icon": "code", "sort": 0 }
```

### 2.5 保存提示词

**接口名称**：保存智能体提示词与欢迎信息

**描述**：只更新系统提示词、欢迎语与推荐问题；其他字段与绑定关系不变。本段整体替换，推荐问题未传按空数组处理。

**URI**：/api/admin/ai/agents/{id}/prompt

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Body）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| systemPrompt | string | 是 | 系统提示词，UTF-8 ≤16 KB |
| welcomeMessage | string | 否 | 欢迎语，0–2048 字符，默认空串 |
| suggestedQuestions | array[string] | 否 | 推荐问题，最多 6 条，每条 0–200 字符；空数组清空 |

**返回参数**：同 2.2 详情。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正提示词或推荐问题 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40406 | 智能体不存在 | 刷新列表后重试 |

### 2.6 保存模型

**接口名称**：保存智能体模型集合与默认模型

**描述**：整体替换模型集合与默认模型；至少一个模型，所有模型必须未删除、启用、所属通道启用且输出含文本；默认模型必须属于集合。其他字段与绑定关系不变。

**URI**：/api/admin/ai/agents/{id}/models

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Body）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| modelIds | array[long] | 是 | 模型 ID 列表，至少 1 个；重复自动去重 |
| defaultModelId | long | 是 | 默认模型 ID，必须属于 `modelIds` |

**返回参数**：同 2.2 详情。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正模型集合 |
| 40009 | 未选择模型 | 至少选择一个模型 |
| 40012 | 默认模型不在集合内 | 重新选择默认模型 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40404 | 模型不存在 | 刷新模型列表 |
| 40406 | 智能体不存在 | 刷新列表后重试 |
| 42216 | 模型不可用 | 启用模型 / 通道或更换模型 |

**调用示例**：

```text
PUT /api/admin/ai/agents/1/models
```

```json
{ "modelIds": [3, 2], "defaultModelId": 3 }
```

### 2.7 保存能力挂载

**接口名称**：保存智能体技能与工具挂载

**描述**：整体替换技能与工具挂载；技能只能选未删除且已启用，工具名必须出现在工具目录且同组工具齐全；空数组表示清空。其他字段与绑定关系不变。

**URI**：/api/admin/ai/agents/{id}/capabilities

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Body）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| skillIds | array[long] | 否 | 技能 ID 列表；默认空数组 |
| toolKeys | array[string] | 否 | 工具名列表，取自工具目录；未知名称返回 40004；同组工具必须齐全，否则返回 40013；需沙箱工具未开通返回 40014；默认空数组 |

**返回参数**：同 2.2 详情。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40004 | 工具不存在 | 从工具目录重新选择 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40405 | 技能不存在 | 刷新技能列表 |
| 40406 | 智能体不存在 | 刷新列表后重试 |
| 42217 | 技能不可用 | 启用技能或取消挂载 |

**调用示例**：

```text
PUT /api/admin/ai/agents/1/capabilities
```

```json
{ "skillIds": [2], "toolKeys": ["read_file", "write_file", "edit_file", "grep"] }
```

### 2.8 启用 / 停用智能体

**接口名称**：启用 / 停用智能体

**描述**：停用后不能作为渠道账号绑定目标；被任一渠道账号绑定的智能体禁止停用。启用不受绑定态影响。

**URI**：/api/admin/ai/agents/{id}/status

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 智能体 ID |

**请求参数（Body）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| status | int | 是 | 0-停用，1-启用 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data | null | 无业务数据 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 状态值非法 | 只传 0 / 1 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40406 | 智能体不存在 | 刷新列表后重试 |
| 42219 | 被渠道账号绑定，不能停用 | 先取消绑定或改绑 |

**调用示例**：

```text
PUT /api/admin/ai/agents/1/status
```

```json
{ "status": 0 }
```

**返回示例**：

```json
{ "code": 0, "msg": "", "data": null }
```

### 2.9 删除智能体

**接口名称**：删除智能体

**描述**：逻辑删除智能体与挂载关系；被任一渠道账号绑定的智能体禁止删除；删除后名称可复用。

**URI**：/api/admin/ai/agents/{id}

**协议**：HTTPS

**请求方法**：DELETE

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 智能体 ID |

**请求体**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data | null | 无业务数据 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40406 | 智能体不存在 | 刷新列表后重试 |
| 42219 | 被渠道账号绑定，不能删除 | 先取消绑定或改绑 |

**调用示例**：

```text
DELETE /api/admin/ai/agents/1
```

**返回示例**：

```json
{ "code": 0, "msg": "", "data": null }
```

### 2.10 查询工具目录

**接口名称**：查询工具目录

**描述**：返回平台内置工具，供新建 / 编辑智能体时选择。目录由启动期扫描代码中的 `@Tool` 生成，不读数据库；`name` 即保存与挂载时使用的稳定值。返回按「组」组织，同组工具必须整组选择。

**URI**：/api/admin/ai/tools

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数**：无

**请求体**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data | array | 工具组列表，按组名升序 |
| data[].group | string | 组标识，仅用于分组展示与校验，不参与保存 |
| data[].description | string | 组说明 |
| data[].requiresSandbox | boolean | 组内工具是否需要沙箱；未开通时不可选 |
| data[].tools | array | 组内工具，勾选即整组保存 |
| data[].tools[].name | string | 工具名（`@Tool#name`），保存时使用 |
| data[].tools[].description | string | 工具说明 |
| data[].tools[].requiresSandbox | boolean | 该工具是否需要沙箱 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |

**调用示例**：

```text
GET /api/admin/ai/tools
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": [
    {
      "group": "read_file",
      "description": "读取会话工作区中的文本文件",
      "requiresSandbox": false,
      "tools": [
        { "name": "read_file", "description": "读取会话工作区中的文本文件", "requiresSandbox": false }
      ]
    },
    {
      "group": "skill",
      "description": "技能",
      "requiresSandbox": false,
      "tools": [
        { "name": "skill", "description": "加载已挂载技能的完整指令", "requiresSandbox": false },
        { "name": "skill_resource", "description": "读取技能附带的文本资源", "requiresSandbox": false }
      ]
    }
  ]
}
```

## 三、错误码与消息词条

### 3.1 新增错误码

| 响应码 | ErrorCode 枚举 | messages.properties | messages_zh_CN.properties |
|--------|----------------|---------------------|---------------------------|
| 40004 | `AGENT_TOOL_UNKNOWN` | Agent tool not found: {0} | 智能体工具不存在：{0} |
| 40005 | `AGENT_WORKSPACE_PATH_INVALID` | Workspace path is invalid | 工作区路径不合法 |
| 40006 | `AGENT_TOOL_GLOB_INVALID` | Invalid file glob pattern | 文件匹配模式不合法 |
| 40007 | `AGENT_TOOL_PATTERN_INVALID` | Invalid search pattern | 搜索模式不合法 |
| 40008 | `AGENT_TOOL_EDIT_EMPTY_OLD` | old_string must not be empty | 待替换文本不能为空 |
| 40009 | `AGENT_MODEL_REQUIRED` | Agent model is required | 智能体必须绑定模型 |
| 40012 | `AGENT_DEFAULT_MODEL_INVALID` | Default model must be one of the bound models | 默认模型必须属于已绑定模型集合 |
| 40013 | `AGENT_TOOL_GROUP_INCOMPLETE` | Tool group is incomplete: {0} | 工具组未完整选择：{0} |
| 40014 | `AGENT_TOOL_SANDBOX_UNAVAILABLE` | Tool requires a sandbox that is not enabled: {0} | 工具需要沙箱但沙箱未开通：{0} |
| 40406 | `AGENT_NOT_FOUND` | Agent not found | 智能体不存在 |
| 40407 | `AGENT_NOT_BOUND` | No agent bound to the channel account | 渠道账号未绑定智能体 |
| 40408 | `AGENT_TOOL_FILE_NOT_FOUND` | File not found | 文件不存在 |
| 40409 | `CHANNEL_ACCOUNT_NOT_FOUND` | Channel account not found | 渠道账号不存在 |
| 40907 | `AGENT_NAME_EXISTS` | Agent name already exists | 智能体名称已存在 |
| 40908 | `AGENT_BINDING_CONFLICT` | Channel account binding conflict, please refresh and retry | 渠道账号绑定冲突，请刷新后重试 |
| 42214 | `AGENT_NOT_AVAILABLE` | Agent is not enabled | 智能体未启用 |
| 42215 | `CHANNEL_ACCOUNT_NOT_AVAILABLE` | Channel account is not enabled | 渠道账号未启用 |
| 42216 | `AGENT_MODEL_UNAVAILABLE` | Agent model is unavailable | 智能体绑定的模型不可用 |
| 42217 | `AGENT_SKILL_NOT_AVAILABLE` | Agent skill is unavailable: {0} | 智能体挂载的技能不可用：{0} |
| 42218 | `AGENT_SKILL_ALL_UNAVAILABLE` | All mounted skills are unavailable | 智能体挂载的技能全部不可用 |
| 42219 | `AGENT_CHANNEL_BOUND_PROTECTED` | Agent bound to a channel cannot be disabled or deleted | 被渠道账号绑定的智能体不能停用或删除 |
| 42220 | `AI_MODEL_IN_USE_BY_AGENT` | Model is in use by an agent and cannot be disabled or deleted | 模型已被智能体使用，不能停用或删除 |
| 42221 | `SKILL_IN_USE_BY_AGENT` | Skill is mounted by an agent and cannot be disabled or deleted | 技能已被智能体挂载，不能停用或删除 |
| 42222 | `AGENT_TOOL_FILE_TOO_LARGE` | File exceeds the size limit | 文件超过大小限制 |
| 42223 | `AGENT_TOOL_BINARY_UNSUPPORTED` | Binary file is not supported | 不支持二进制文件 |
| 42224 | `AGENT_TOOL_EDIT_NO_MATCH` | old_string was not found | 未找到待替换文本 |
| 42225 | `AGENT_TOOL_EDIT_MULTIPLE_MATCH` | old_string occurs multiple times; enable replace_all or provide a more specific text | 待替换文本出现多次，请开启全量替换或提供更精确的文本 |
| 42226 | `AGENT_TOOL_REGEX_TIMEOUT` | Regex search timed out | 正则扫描超时 |
| 50004 | `AGENT_WORKSPACE_ERROR` | Workspace operation failed | 工作区操作失败 |

消息 key 与 `ErrorCode` 枚举名一一对应；`{0}` 由服务端填充，列表中的 `: {0}` 只在需要定位具体对象时使用。`CHANNEL_ACCOUNT_NOT_FOUND` 与 `CHANNEL_ACCOUNT_NOT_AVAILABLE` 由渠道管理模块定义，智能体绑定与运行时复用。

响应码分配说明：

- 50004 为智能体文件工具新占用的码：50002 已被 `SKILL_STAGING_ERROR` 使用，50003 已被 `CHANNEL_CREDENTIAL_CIPHER_ERROR` 使用，不得复用。
- 40004–40009、40012–40014、40407、40408、40907、42217–42226 为本专题新分配，现有 `ErrorCode` 中尚未定义，随代码实现一并加入枚举与两份 `messages*.properties`（`40406`、`40409`、`40908`、`42214`–`42216` 已存在）。
- `SKILL_STORAGE_ERROR`（50001）现由技能模块通过统一文件资源服务读写技能包版本时返回，语义是「技能资源存取异常」，智能体模块只复用不改写。

### 3.2 复用错误码

| 响应码 | ErrorCode 枚举 | 中文消息 | 使用场景 |
|--------|----------------|----------|----------|
| 40001 | `PARAM_INVALID` | 参数校验失败：{0} | 字段长度、枚举、分页等 |
| 40101 | `NOT_LOGGED_IN` | 未登录或登录凭证无效 | 未登录 |
| 40102 | `LOGIN_EXPIRED` | 登录已过期 | 凭证过期 |
| 40103 | `LOGIN_FAILED` | 账号或密码错误 | 登录失败 |
| 40104 | `ACCOUNT_DISABLED` | 账号已被禁用 | 账号停用 |
| 40105 | `TOKEN_REVOKED` | 登录已失效，请重新登录 | 凭证吊销 |
| 40301 | `NO_PERMISSION` | 无权限 | 非管理员 |
| 40403 | `AI_CHANNEL_NOT_FOUND` | 接入通道不存在 | 通道缺失 |
| 40404 | `AI_MODEL_NOT_FOUND` | 模型不存在 | 模型缺失 |
| 40405 | `SKILL_NOT_FOUND` | 技能不存在：{0} | 技能缺失 |
| 40903 | `AI_CHANNEL_NAME_EXISTS` | 通道名称已存在 | 通道名称冲突 |
| 40904 | `AI_MODEL_KEY_EXISTS` | 该通道下模型标识已存在 | 模型标识冲突 |
| 40906 | `SKILL_NAME_EXISTS` | 技能名称已存在 | 技能名称冲突 |
| 42202 | `AI_DEFAULT_MODEL_PROTECTED` | 默认模型不能停用或删除 | 默认模型保护 |
| 42203 | `AI_CHANNEL_HAS_DEFAULT_MODEL` | 通道下存在默认模型，请先切换默认模型 | 通道停用保护 |
| 42206 | `AI_MODEL_NOT_AVAILABLE` | 模型或所属通道未启用 | 模型不可用 |
| 42211 | `SKILL_NOT_AVAILABLE` | 技能未启用 | 技能不可用 |
| 50000 | `SYSTEM_BUSY` | 系统繁忙，请稍后重试 | 未预期异常 |
| 50001 | `SKILL_STORAGE_ERROR` | 技能资源存取异常 | 技能版本资源读写失败 |

### 3.3 工具返回给模型的错误文本

工具不返回 HTTP 响应码，统一返回稳定英文短句，格式 `Error: <code> <message>`：

| 错误码 | 工具侧文本 |
|--------|------------|
| 40005 | `Error: AGENT_WORKSPACE_PATH_INVALID path is invalid` |
| 40006 | `Error: AGENT_TOOL_GLOB_INVALID invalid glob pattern` |
| 40007 | `Error: AGENT_TOOL_PATTERN_INVALID invalid pattern` |
| 40008 | `Error: AGENT_TOOL_EDIT_EMPTY_OLD old_string must not be empty` |
| 40408 | `Error: AGENT_TOOL_FILE_NOT_FOUND file not found` |
| 42222 | `Error: AGENT_TOOL_FILE_TOO_LARGE file is too large` |
| 42223 | `Error: AGENT_TOOL_BINARY_UNSUPPORTED binary file is not supported` |
| 42224 | `Error: AGENT_TOOL_EDIT_NO_MATCH old_string was not found` |
| 42225 | `Error: AGENT_TOOL_EDIT_MULTIPLE_MATCH old_string occurs multiple times` |
| 42226 | `Error: AGENT_TOOL_REGEX_TIMEOUT regex search timed out` |
| 50004 | `Error: AGENT_WORKSPACE_ERROR workspace operation failed` |
| 50000 | `Error: SYSTEM_BUSY tool execution failed` |

## 四、接口与模型使用的对应关系

| 接口 / 运行时能力 | 直接读取 | 校验与内部依赖 | 影响的模型 / 关系 |
|-------------------|----------|----------------|------------------|
| 分页查询 | `ai_agent` 摘要列、默认模型、关系计数、`ai_agent_binding` 是否存在 | `ModelCatalog.findDisplayNames` | 不写 |
| 详情 | `ai_agent`、模型 / 技能 / 工具关系、`ai_agent_binding` 是否存在 | `ModelCatalog.findDisplayNames` | 不写 |
| 新建 | 请求体 | `ModelCatalog.checkAvailable` + `lockForReference`（全部模型 ID 升序）；`SkillAvailabilityChecker.checkByIds` + `lockForReference`；`ToolRegistry.validateSelection` | 插入 `ai_agent`、`ai_agent_model`、`ai_agent_skill`、`ai_agent_tool` |
| 保存基本信息 | 请求体 + 现有行 | 先锁智能体行；名称唯一 | 更新 `ai_agent` 基本信息列 |
| 保存提示词 | 请求体 + 现有行 | 先锁智能体行 | 更新 `ai_agent` 提示词 / 欢迎语 / 推荐问题列 |
| 保存模型 | 请求体 + 现有行 | 锁智能体行；锁全部模型行；校验默认模型属于集合 | 替换 `ai_agent_model` |
| 保存能力 | 请求体 + 现有行 | 锁智能体行；技能 / 工具校验 | 替换 `ai_agent_skill`、`ai_agent_tool` |
| 启停 | `ai_agent.status` | 有效渠道绑定保护 | 更新 `ai_agent.status` |
| 渠道侧绑定 | `ai_agent_binding` | `ModelCatalog.checkAvailable` + `lockForReference`；`ChannelAccountCatalog.lockForReference` + `checkAvailable`；由渠道管理接口调用 | 逻辑删除该账号旧绑定，插入新绑定 |
| 删除 | `ai_agent` | 有效渠道绑定保护 | 逻辑删除主表与关系表 |
| 工具目录 | `ToolRegistry.listGroups()`（启动期扫描 `@Tool`） | 无 | 不写 |
| 按渠道解析 | `ai_agent_binding`、关系表 | `ChannelAccountCatalog.checkAvailable`、`ModelCatalog.checkAvailable`、`SkillCatalog.listEnabled`、`ToolRegistry.findKnown` | 只读，产出 `AgentSpec` |
| 按 ID 解析 | `ai_agent.id`、关系表 | 同上 | 只读，产出 `AgentSpec` |
| 模型停用 / 删除 | `ai_model` | `ModelReferenceChecker.countByModelId` | 阻断或更新模型 |
| 通道停用 | 通道下模型 | `ModelReferenceChecker.countByModelIds` | 阻断或更新通道 |
| 技能停用 / 删除 | `ai_skill` | `SkillReferenceChecker.countBySkillId` | 阻断或更新技能 |
| 文件工具调用 | `AgentSpec.toolKeys` | `ToolAssembler`、`ToolContexts`、`WorkspaceResolver`、`ToolProperties` | 只读写 workspace，不写数据库；workspace 由工具上下文传入 |

字段映射：

| 输出字段 | 来源 |
|----------|------|
| `AgentSpec.systemPrompt` | `ai_agent.system_prompt` |
| `AgentSpec.modelId` | `ai_agent_model.model_id`，取 `is_default = 1` |
| `AgentSpec.skillNames` | `ai_agent_skill.skill_name`，经启用过滤 |
| `AgentSpec.toolKeys` | `ai_agent_tool.tool_key`，经工具目录过滤 |
| `AgentSpec.welcomeMessage` | `ai_agent.welcome_message` |
| `AgentSpec.suggestedQuestions` | `ai_agent.suggested_questions` 解码 |
| `AgentSpec.knowledgeBaseIds` | 本轮固定空列表 |
| `AgentVO.modelName` | 默认模型经 `ModelCatalog.findDisplayNames` |
| `AgentVO.modelCount` | `ai_agent_model` 当前有效行数 |
| `AgentDetailVO.models` | `ai_agent_model` + `ModelCatalog.findDisplayNames` |
| `AgentVO.skillCount` | `ai_agent_skill` 当前行数 |
| `AgentVO.toolCount` | `ai_agent_tool` 当前行数 |
| `AgentVO.bound` | `ai_agent_binding` 是否存在有效绑定 |

