# 接口设计文档：搭一下 · 对话运行时优化

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1230.162 | 2026-12-30 | leimu-hue | 初始版本 |

## 一、接口清单

### 1.1 对接通用约定

统一响应结构、鉴权与 Cookie、跨站校验与请求头、分页、参数通用规则、错误映射及全局响应码见 `通用响应与请求.md`；本文只登记本次变动涉及的约定、对象与响应码。管理端接口全部挂 `/api/admin/ai/` 前缀下，均需管理员权限。

### 1.2 本模块约定

**模型最大上下文**：
- `contextWindowTokens` 为模型支持的最大上下文 token 数，默认 `262144`（256×1024），范围 `1–10000000`。
- 新增模型省略该字段时按默认 `262144` 处理；编辑模型省略或传 `null` 时保持原值不变。

**智能体压缩配置**：
- `compactionConfig` 为智能体上下文压缩配置对象，字段如下：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| triggerType | string / null | 是 | 触发方式：`CONTEXT_PERCENT` 按模型最大上下文百分比，`TOKEN_COUNT` 按预估 token 数量，`null` 表示不启用压缩 |
| triggerValue | int | 按条件 | 触发阈值：`CONTEXT_PERCENT` 时 1–100；`TOKEN_COUNT` 时正整数；未启用时为 0 |
| compactionMode | string | 按条件 | 压缩方式：`WINDOW` 窗口保留，`MODEL_SUMMARY` 模型摘要；未启用时可省略，按 `WINDOW` 处理 |
| windowSize | int | 按条件 | 保留窗口条数，正整数；未启用时可省略，按 40 处理；启用时必填 |
| compactionPrompt | string | 按条件 | 模型压缩提示词；启用且 `compactionMode=MODEL_SUMMARY` 时必填，去除首尾空白后非空且 UTF-8 ≤ 16KB；窗口压缩可为空串；不支持占位符，仅替换摘要调用系统提示词 |

- 压缩配置保存时校验：`triggerType=CONTEXT_PERCENT` 必须满足 `triggerValue` 在 1–100 且默认模型 `contextWindowTokens>0`；`triggerType=TOKEN_COUNT` 必须满足 `triggerValue>0`；启用时 `windowSize>0`；启用且 `compactionMode=MODEL_SUMMARY` 时 `compactionPrompt` 必填且 UTF-8 ≤ 16KB，窗口压缩下提供时同样校验长度。
- 存量智能体默认配置：`triggerType=TOKEN_COUNT`、`triggerValue=24000`、`compactionMode=WINDOW`、`windowSize=40`、`compactionPrompt` 为空串。

### 1.3 本模块响应码

| 响应码 | HTTP | 说明 | 处理建议 |
|--------|------|------|----------|
| 40001 | 400 | 参数、最大上下文或压缩配置不合法 | 按返回消息修正对应字段 |
| 40101 / 40102 | 401 | 未登录 / 登录已过期 | 跳转登录页 |
| 40301 | 403 | 非管理员 | 返回首页 |
| 40404 | 404 | 模型不存在 | 刷新模型列表后重试 |
| 40406 | 404 | 智能体不存在 | 刷新智能体列表后重试 |
| 40904 | 409 | 该通道下模型标识已存在 | 更换模型标识 |
| 42204 | 422 | 默认模型必须支持文本输出 | 调整模型输出模态或切换默认模型 |
| 42216 | 422 | 智能体绑定的模型不可用 | 更换模型或先启用模型与通道 |
| 42249 | 422 | 上下文百分比压缩要求默认模型已配置有效最大上下文 | 先为默认模型配置最大上下文后重试 |

工具执行超时内部错误码 `AGENT_TOOL_TIMEOUT(42248)` 仅作为工具结果文本返回给模型，不作为管理端接口错误码；对话失败仍按既有 `AI_CHAT_FAILED` / `AI_CHAT_TOOL_LIMIT` 返回。

### 1.4 接口列表

| 模块 | 类型 | 接口 | 协议 | 鉴权 | 用途与场景描述 |
|------|------|------|------|------|----------------|
| 模型 | GET | `/api/admin/ai/models` | HTTPS | 需管理员 | 分页查询模型，返回新增 `contextWindowTokens` |
| 模型 | POST | `/api/admin/ai/models` | HTTPS | 需管理员 | 新增模型，接受并校验最大上下文 |
| 模型 | PUT | `/api/admin/ai/models/{id}` | HTTPS | 需管理员 | 编辑模型，接受并校验最大上下文 |
| 智能体 | GET | `/api/admin/ai/agents/{id}` | HTTPS | 需管理员 | 查询智能体详情，返回压缩配置 |
| 智能体 | PUT | `/api/admin/ai/agents/{id}/compaction` | HTTPS | 需管理员 | 保存智能体压缩配置（新增） |
| 智能体 | PUT | `/api/admin/ai/agents/{id}/models` | HTTPS | 需管理员 | 保存模型集合与默认模型，新增默认模型最大上下文联动校验 |

## 二、接口定义

### 2.1 分页查询模型

**接口名称**：分页查询模型

**描述**：按通道、关键字、状态与输出模态分页查询，返回项新增模型最大上下文 `contextWindowTokens`；其余排序、筛选与分页规则保持既有约定。

**URI**：/api/admin/ai/models

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| channelId | long | 否 | 通道 ID；省略表示全部通道 | 1 |
| page | int | 否 | 页码，默认 1，小于 1 归一化为 1 | 1 |
| size | int | 否 | 页大小，默认 10，范围 1–100 | 10 |
| keyword | string | 否 | 模型标识或展示名前缀 | MiMo |
| status | int | 否 | 0-停用，1-启用 | 1 |
| outputModality | string | 否 | 输出模态筛选：`TEXT` / `IMAGE` / `AUDIO` / `VIDEO` | TEXT |

**请求体**：无

**返回参数**：分页结构同既有通用约定；模型项新增字段如下，其余字段保持既有模型列表字段。

| 属性 | 类型 | 说明 |
|------|------|------|
| data.list[].contextWindowTokens | int | 模型最大上下文 token 数，默认 262144 |
| data.list[].temperature | number | 温度，0.00–2.00 |
| data.list[].maxTokens | int | 最大输出长度，0 表示模型默认上限 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 筛选参数非法 | 修正参数 |
| 40101 / 40301 | 未登录 / 无管理员权限 | 跳转登录页或返回首页 |

**调用示例**：

```text
GET /api/admin/ai/models?page=1&size=10&status=1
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
        "id": 10,
        "channelId": 1,
        "channelName": "OpenAI 主通道",
        "modelKey": "gpt-4.1",
        "displayName": "gpt-4.1",
        "inputModalities": ["TEXT"],
        "outputModalities": ["TEXT"],
        "temperature": 1.00,
        "maxTokens": 0,
        "contextWindowTokens": 262144,
        "extParams": {},
        "isDefault": true,
        "status": 1,
        "sort": 0,
        "createTime": "2026-12-06 11:00:00",
        "updateTime": "2026-12-06 11:00:00"
      }
    ]
  }
}
```

### 2.2 新增模型

**接口名称**：新增模型

**描述**：在指定通道下新增模型。请求体新增可选的模型最大上下文 `contextWindowTokens`，省略时默认 262144；其余规则保持既有约定。

**URI**：/api/admin/ai/models

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**请求参数（Query String）**：无

**请求体**：

```json
{
  "channelId": 1,
  "modelKey": "gpt-4.1",
  "displayName": "gpt-4.1",
  "inputModalities": ["TEXT"],
  "outputModalities": ["TEXT"],
  "temperature": 1.00,
  "maxTokens": 4096,
  "contextWindowTokens": 262144,
  "extParams": { "top_p": 0.9 },
  "sort": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| channelId | long | 是 | 所属通道 ID |
| modelKey | string | 是 | 厂商模型标识，规则保持既有 |
| displayName | string | 是 | 展示名，≤64 字符 |
| inputModalities | array | 是 | 非空，取值 `TEXT` / `IMAGE` / `AUDIO` / `VIDEO` |
| outputModalities | array | 是 | 非空，取值 `TEXT` / `IMAGE` / `AUDIO` / `VIDEO` |
| temperature | number | 否 | 0.00–2.00，默认 1.00 |
| maxTokens | int | 否 | 0–131072，默认 0；仅输出含文本时生效 |
| contextWindowTokens | int | 否 | 最大上下文 token，默认 262144，范围 1–10000000 |
| extParams | object | 否 | 默认 `{}`，规则保持既有 |
| sort | int | 否 | 0–9999，默认 0 |

**返回参数**：返回新建模型对象，字段同 2.1 列表项（含 `contextWindowTokens`）。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数、最大上下文或 extParams 不合法 | 按提示修正 |
| 40403 | 接入通道不存在 | 刷新列表后重试 |
| 40904 | 该通道下模型标识已存在 | 更换标识 |

**调用示例**：

```text
POST /api/admin/ai/models
Content-Type: application/json
X-XSRF-TOKEN: 3f9a...

{"channelId":1,"modelKey":"gpt-4.1","displayName":"gpt-4.1","inputModalities":["TEXT"],"outputModalities":["TEXT"],"contextWindowTokens":262144}
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 10,
    "channelId": 1,
    "channelName": "OpenAI 主通道",
    "modelKey": "gpt-4.1",
    "displayName": "gpt-4.1",
    "inputModalities": ["TEXT"],
    "outputModalities": ["TEXT"],
    "temperature": 1.00,
    "maxTokens": 0,
    "contextWindowTokens": 262144,
    "extParams": {},
    "isDefault": false,
    "status": 1,
    "sort": 0,
    "createTime": "2026-12-06 11:00:00",
    "updateTime": "2026-12-06 11:00:00"
  }
}
```

### 2.3 编辑模型

**接口名称**：编辑模型

**描述**：修改模型配置；请求体新增可选 `contextWindowTokens`，省略或传 `null` 保持原值，传入时校验 1–10000000；所属通道创建后不可变更。

**URI**：/api/admin/ai/models/{id}

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 模型 ID | 10 |

**请求体**：

```json
{
  "modelKey": "gpt-4.1",
  "displayName": "gpt-4.1",
  "inputModalities": ["TEXT"],
  "outputModalities": ["TEXT"],
  "temperature": 0.70,
  "maxTokens": 8192,
  "contextWindowTokens": 262144,
  "extParams": { "top_p": 0.95 },
  "sort": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| modelKey | string | 是 | 规则同新增模型 |
| displayName | string | 是 | ≤64 字符 |
| inputModalities | array | 是 | 非空 |
| outputModalities | array | 是 | 非空 |
| temperature | number | 否 | 0.00–2.00 |
| maxTokens | int | 否 | 0–131072 |
| contextWindowTokens | int | 否 | 最大上下文 token，1–10000000；省略或 `null` 保持原值 |
| extParams | object | 否 | 省略或 `null` 不修改；`{}` 清空；传对象整体替换 |
| sort | int | 否 | 0–9999 |

**返回参数**：返回更新后的模型对象，字段同 2.1 列表项（含 `contextWindowTokens`）。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数、最大上下文或 extParams 不合法 | 按提示修正 |
| 40404 | 模型不存在 | 刷新列表后重试 |
| 40904 | 该通道下模型标识已存在 | 更换标识 |
| 42204 | 默认模型必须支持文本输出 | 保留 TEXT 输出或先切换默认模型 |

**调用示例**：

```text
PUT /api/admin/ai/models/10
Content-Type: application/json
X-XSRF-TOKEN: 3f9a...

{"modelKey":"gpt-4.1","displayName":"gpt-4.1","inputModalities":["TEXT"],"outputModalities":["TEXT"],"temperature":0.70,"maxTokens":8192,"contextWindowTokens":262144,"extParams":{"top_p":0.95},"sort":0}
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 10,
    "channelId": 1,
    "modelKey": "gpt-4.1",
    "displayName": "gpt-4.1",
    "inputModalities": ["TEXT"],
    "outputModalities": ["TEXT"],
    "temperature": 0.70,
    "maxTokens": 8192,
    "contextWindowTokens": 262144,
    "extParams": { "top_p": 0.95 },
    "isDefault": false,
    "status": 1,
    "sort": 0,
    "createTime": "2026-12-06 11:00:00",
    "updateTime": "2026-12-06 12:00:00"
  }
}
```

### 2.4 查询智能体详情

**接口名称**：查询智能体详情

**描述**：返回智能体完整配置，响应新增 `compactionConfig` 压缩配置对象；其他字段、模型与技能挂载关系规则保持既有约定。

**URI**：/api/admin/ai/agents/{id}

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 | 示例 |
|------|------|------|------|------|
| id | long | 是 | 智能体 ID | 1 |

**请求体**：无

**返回参数**：在既有智能体详情字段基础上新增压缩配置。

| 属性 | 类型 | 说明 |
|------|------|------|
| data.compactionConfig | object | 压缩配置对象，字段见 1.2 |
| data.compactionConfig.triggerType | string / null | `CONTEXT_PERCENT` / `TOKEN_COUNT` / `null`（未启用） |
| data.compactionConfig.triggerValue | int | 触发阈值，未启用时为 0 |
| data.compactionConfig.compactionMode | string | `WINDOW` / `MODEL_SUMMARY` |
| data.compactionConfig.windowSize | int | 保留窗口条数，默认 40 |
| data.compactionConfig.compactionPrompt | string | 压缩提示词；模型压缩时非空，窗口压缩或未启用时可为空串 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40101 / 40301 | 未登录 / 非管理员 | 跳转登录页或返回首页 |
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
    "modelId": 3,
    "modelName": "gpt-4.1",
    "modelChannelName": "OpenAI 主通道",
    "compactionConfig": {
      "triggerType": "CONTEXT_PERCENT",
      "triggerValue": 80,
      "compactionMode": "MODEL_SUMMARY",
      "windowSize": 40,
      "compactionPrompt": "你是对话摘要助手，请保留关键决策、待办与约束，忽略寒暄与重复内容。"
    },
    "status": 1,
    "sort": 0,
    "bound": true,
    "createTime": "2026-12-10 09:00:00",
    "updateTime": "2026-12-10 10:00:00"
  }
}
```

### 2.5 保存智能体压缩配置

**接口名称**：保存智能体压缩配置

**描述**：整体保存智能体上下文压缩配置。未选择触发方式表示关闭压缩；选择上下文百分比时要求默认模型已配置有效最大上下文；启用模型压缩时必须同时填写压缩提示词；其他保存提示词、模型与能力挂载接口保持既有响应对象并同步返回压缩配置。

**URI**：/api/admin/ai/agents/{id}/compaction

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 智能体 ID | 1 |

**请求体**：

```json
{
  "triggerType": "CONTEXT_PERCENT",
  "triggerValue": 80,
  "compactionMode": "MODEL_SUMMARY",
  "windowSize": 40,
  "compactionPrompt": "你是对话摘要助手，请保留关键决策、待办与约束，忽略寒暄与重复内容。"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| triggerType | string / null | 是 | `CONTEXT_PERCENT` 上下文百分比；`TOKEN_COUNT` 预估 token 数量；`null` 不启用压缩 |
| triggerValue | int | 按条件 | 启用时必填：`CONTEXT_PERCENT` 为 1–100；`TOKEN_COUNT` 为正整数；不启用时传 0 或省略 |
| compactionMode | string | 按条件 | 启用时必填：`WINDOW` 窗口压缩；`MODEL_SUMMARY` 模型压缩；不启用时可省略，默认 `WINDOW` |
| windowSize | int | 按条件 | 启用时必填正整数，表示保留最近消息条数；不启用时可省略，默认 40 |
| compactionPrompt | string | 按条件 | 启用且 `MODEL_SUMMARY` 时必填，去除首尾空白后非空且 UTF-8 ≤ 16KB；`WINDOW` 时可为空串；不支持占位符，仅替换摘要系统提示词 |

**返回参数**：返回更新后的智能体详情对象，字段同 2.4（含 `compactionConfig`）。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 压缩配置枚举、范围、窗口条数或压缩提示词非法（模型压缩提示词为空或超过 16KB） | 按提示修正配置 |
| 40101 / 40301 | 未登录 / 无管理员权限 | 跳转登录页或返回首页 |
| 40406 | 智能体不存在 | 刷新列表后重试 |
| 42249 | 上下文百分比压缩要求默认模型已配置有效最大上下文 | 先为默认模型配置最大上下文后重试 |

**调用示例**：

```text
PUT /api/admin/ai/agents/1/compaction
Content-Type: application/json
X-XSRF-TOKEN: 3f9a...

{"triggerType":"CONTEXT_PERCENT","triggerValue":80,"compactionMode":"MODEL_SUMMARY","windowSize":40,"compactionPrompt":"你是对话摘要助手，请保留关键决策、待办与约束，忽略寒暄与重复内容。"}
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 1,
    "name": "代码助手",
    "modelId": 3,
    "modelName": "gpt-4.1",
    "compactionConfig": {
      "triggerType": "CONTEXT_PERCENT",
      "triggerValue": 80,
      "compactionMode": "MODEL_SUMMARY",
      "windowSize": 40,
      "compactionPrompt": "你是对话摘要助手，请保留关键决策、待办与约束，忽略寒暄与重复内容。"
    },
    "status": 1,
    "sort": 0
  }
}
```

### 2.6 保存智能体模型集合

**接口名称**：保存智能体模型集合

**描述**：整体替换智能体绑定模型与默认模型，接口路径、请求体与既有响应结构不变；新增联动校验：若智能体已配置 `triggerType=CONTEXT_PERCENT` 的压缩配置，新默认模型必须具有有效最大上下文，否则拒绝保存。

**URI**：/api/admin/ai/agents/{id}/models

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 智能体 ID | 1 |

**请求体**：

```json
{
  "modelIds": [3, 2],
  "defaultModelId": 3
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| modelIds | array[long] | 是 | 绑定模型 ID 集合，非空且去重 |
| defaultModelId | long | 是 | 默认模型 ID，必须属于 modelIds |

**返回参数**：返回更新后的智能体详情对象，字段同 2.4（含 `compactionConfig`）。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 模型集合或默认模型参数非法 | 修正参数 |
| 40012 | 默认模型必须属于已绑定模型集合 | 从模型集合中选择默认模型 |
| 40101 / 40301 | 未登录 / 无管理员权限 | 跳转登录页或返回首页 |
| 40404 | 模型不存在 | 刷新模型列表后重试 |
| 40406 | 智能体不存在 | 刷新列表后重试 |
| 42249 | 上下文百分比压缩要求默认模型已配置有效最大上下文 | 更换具备最大上下文的模型或先完善模型配置 |

**调用示例**：

```text
PUT /api/admin/ai/agents/1/models
Content-Type: application/json
X-XSRF-TOKEN: 3f9a...

{"modelIds":[3,2],"defaultModelId":3}
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 1,
    "name": "代码助手",
    "modelId": 3,
    "modelName": "gpt-4.1",
    "compactionConfig": {
      "triggerType": "CONTEXT_PERCENT",
      "triggerValue": 80,
      "compactionMode": "MODEL_SUMMARY",
      "windowSize": 40,
      "compactionPrompt": "你是对话摘要助手，请保留关键决策、待办与约束，忽略寒暄与重复内容。"
    }
  }
}
```
