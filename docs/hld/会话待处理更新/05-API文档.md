# 接口设计文档：搭一下 · 会话待处理更新

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1231.165 | 2026-12-31 | leimu-hue | 初始版本 |

## 一、接口清单

### 1.1 对接通用约定

统一响应结构、鉴权与 Cookie、跨站校验、分页、错误映射及全局响应码见 `docs/apis/通用响应与请求.md`。本次不新增 HTTP 路由、不修改既有接口路径与出入参字段，仅调整既有接口的行为时机与平台通知触发结果。

### 1.2 本次接口影响说明

| 影响点 | 变更前 | 变更后 |
|--------|--------|--------|
| 技能停用/删除/启用 | 立即失效会话冻结并立即写技能失效通知 | 只记录活跃会话待处理；下一轮发送消息时应用并写通知；启用/重新挂载清除对应待处理 |
| 智能体能力/模型/状态/删除 | 无会话侧通知 | 活跃会话记录待处理，下一轮发送时写入 `AGENT_CHANGED` 或 `DEFAULT_MODEL_CHANGED` 通知 |
| 模型停用/删除/默认切换 | 无会话侧通知 | 停用/删除按默认模型反查活跃会话记录 `DEFAULT_MODEL_CHANGED`；平台默认模型切换不写会话待处理 |
| 渠道账号停用/绑定变更 | 无会话侧通知 | 活跃会话记录 `AGENT_CHANGED`，下一轮发送时写入 |
| 发送消息 | 解析智能体后执行技能核对并写用户消息 | 先应用该会话待处理更新（含通知写入），再解析最新智能体并写用户消息；请求与响应字段不变 |
| 消息列表 | 平台通知仅可能出现 `CHAT_FAILED`、`SKILL_INVALIDATED` | 可能新增 `AGENT_CHANGED`、`DEFAULT_MODEL_CHANGED` 平台通知 |

### 1.3 平台通知 `noticeData` 约定

`noticeType=SKILL_INVALIDATED` 保持原固定六字段：

| 字段 | 类型 | 说明 |
|------|------|------|
| skillId | long | 技能 ID |
| skillName | string | 技能名称快照 |
| versionId | long | 冻结技能版本 ID |
| revision | int | 冻结版本修订号，未知为 0 |
| reason | string | `SKILL_DISABLED` / `SKILL_DELETED` / `AGENT_UNMOUNTED` |
| message | string | 本地化展示文案 |

`noticeType=AGENT_CHANGED` / `DEFAULT_MODEL_CHANGED` 固定三字段：

| 字段 | 类型 | 说明 |
|------|------|------|
| targetId | long | 目标 ID：智能体 ID / 模型 ID / 渠道账号 ID |
| targetName | string | 目标名称快照 |
| reason | string | `AGENT_CHANGED`：`AGENT_DISABLED` / `AGENT_DELETED` / `AGENT_SWITCHED` / `AGENT_UNBOUND` / `CHANNEL_ACCOUNT_DISABLED`；`DEFAULT_MODEL_CHANGED`：`MODEL_SWITCHED` / `MODEL_DISABLED` / `MODEL_DELETED` |

### 1.4 受影响接口列表

| 模块 | 类型 | 接口 | 协议 | 用途与场景描述 |
|------|------|------|------|----------------|
| 技能管理 | PUT | `/api/admin/ai/skills/{id}/status` | HTTPS | 启停技能；停用记录待处理，启用清除停用待处理 |
| 技能管理 | DELETE | `/api/admin/ai/skills/{id}` | HTTPS | 删除技能；记录待处理，不再清理历史会话冻结 |
| 智能体管理 | PUT | `/api/admin/ai/agents/{id}/capabilities` | HTTPS | 替换技能/工具挂载；卸载记录技能待处理，重新挂载清除 |
| 智能体管理 | PUT | `/api/admin/ai/agents/{id}/models` | HTTPS | 替换模型；默认模型变化记录 `DEFAULT_MODEL_CHANGED` |
| 智能体管理 | PUT | `/api/admin/ai/agents/{id}/status` | HTTPS | 启停智能体；停用记录、启用清除待处理 |
| 智能体管理 | DELETE | `/api/admin/ai/agents/{id}` | HTTPS | 删除智能体；记录 `AGENT_CHANGED` 待处理 |
| 模型管理 | PUT | `/api/admin/ai/models/{id}/status` | HTTPS | 启停模型；停用/启用影响默认该模型的活跃会话待处理 |
| 模型管理 | PUT | `/api/admin/ai/models/{id}/default` | HTTPS | 切换平台默认模型；只发布领域事件，不写会话待处理 |
| 模型管理 | DELETE | `/api/admin/ai/models/{id}` | HTTPS | 删除模型；记录 `DEFAULT_MODEL_CHANGED` 待处理 |
| 渠道账号 | PUT | `/api/admin/ai/channel-accounts/{id}/status` | HTTPS | 启停渠道账号；停用记录、启用清除 `AGENT_CHANGED` 待处理 |
| 渠道账号 | PUT | `/api/admin/ai/channel-accounts/{id}/agent-binding` | HTTPS | 绑定/解绑智能体；覆盖记录 `AGENT_CHANGED` 待处理 |
| 消息 | POST | `/api/projects/{id}/sessions/{sid}/messages` | HTTPS | 发送消息；先应用待处理更新再解析智能体与写用户消息 |
| 消息 | GET | `/api/projects/{id}/sessions/{sid}/messages` | HTTPS | 查询消息；可能返回新增通知类型与通知数据 |

## 二、接口定义

### 2.1 技能停用/启用

**接口名称**：修改技能状态

**描述**：请求与返回结构不变（见 `docs/apis/技能模块.md`）。停用成功时不再立即失效会话冻结或写通知，只对活跃会话记录 `SKILL_INVALIDATED` 待处理（原因 `SKILL_DISABLED`）；重新启用成功时清除对应停用待处理。历史只读会话不受影响。

**URI**：`/api/admin/ai/skills/{id}/status`

**协议**：HTTPS

**请求方法**：PUT

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "status": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| status | int | 是 | 0-停用，1-启用 |

**返回参数**：沿用现有统一响应结构，无新增字段。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 42221 | 技能被未删除智能体挂载，不能停用或删除 | 先解除智能体挂载 |

**调用示例**：

```text
PUT /api/admin/ai/skills/12/status
```

**返回示例**：

```json
{
  "success": true,
  "code": 0,
  "msg": ""
}
```

### 2.2 技能删除

**接口名称**：删除技能

**描述**：请求与返回结构不变（见 `docs/apis/技能模块.md`）。删除成功后对活跃会话记录 `SKILL_INVALIDATED` 待处理（原因 `SKILL_DELETED`），下一轮发送时写入通知；不再标记历史会话冻结过期。

**URI**：`/api/admin/ai/skills/{id}`

**协议**：HTTPS

**请求方法**：DELETE

**请求参数（Query String）**：无

**请求体（Body）**：无

**返回参数**：沿用现有统一响应结构，无新增字段。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 42221 | 技能被未删除智能体挂载，不能停用或删除 | 先解除智能体挂载 |

**调用示例**：

```text
DELETE /api/admin/ai/skills/12
```

**返回示例**：

```json
{
  "success": true,
  "code": 0,
  "msg": ""
}
```

### 2.3 智能体能力挂载替换

**接口名称**：修改智能体能力

**描述**：请求与返回结构不变（见 `docs/apis/智能体管理.md`）。能力替换后，新集合中缺失的已挂载技能对活跃会话记录 `SKILL_INVALIDATED`（原因 `AGENT_UNMOUNTED`）；原先因卸载记录但本次重新挂载的技能清除对应待处理。普通工具调整不产生通知。

**URI**：`/api/admin/ai/agents/{id}/capabilities`

**协议**：HTTPS

**请求方法**：PUT

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "skillIds": [1, 2],
  "toolKeys": ["read_file"]
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| skillIds | array&lt;long&gt; | 是 | 最新挂载技能 ID 集合，可为空数组 |
| toolKeys | array&lt;string&gt; | 是 | 最新工具名集合，可为空数组 |

**返回参数**：沿用现有智能体详情结构。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 按返回 msg 修正 |
| 40404 | 智能体不存在 | 刷新列表 |

**调用示例**：

```text
PUT /api/admin/ai/agents/7/capabilities
```

**返回示例**：

```json
{
  "success": true,
  "code": 0,
  "msg": "",
  "data": {
    "id": 7
  }
}
```

### 2.4 智能体模型替换

**接口名称**：修改智能体模型

**描述**：请求与返回结构不变（见 `docs/apis/智能体管理.md`）。默认模型发生变化时，对绑定该智能体的活跃会话记录 `DEFAULT_MODEL_CHANGED`（原因 `MODEL_SWITCHED`），下一轮发送时写通知；仅增删候选模型未改变默认模型时不写会话待处理。

**URI**：`/api/admin/ai/agents/{id}/models`

**协议**：HTTPS

**请求方法**：PUT

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "modelIds": [3, 4],
  "defaultModelId": 3
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| modelIds | array&lt;long&gt; | 是 | 绑定模型 ID 集合 |
| defaultModelId | long | 是 | 默认模型 ID，必须属于 modelIds |

**返回参数**：沿用现有智能体详情结构。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正请求 |
| 42210 | 模型不可用或默认模型非法 | 检查模型状态与绑定 |

**调用示例**：

```text
PUT /api/admin/ai/agents/7/models
```

**返回示例**：

```json
{
  "success": true,
  "code": 0,
  "msg": "",
  "data": {
    "id": 7
  }
}
```

### 2.5 智能体启停与删除

**接口名称**：修改智能体状态、删除智能体

**描述**：请求与返回结构不变。停用成功对绑定该智能体的活跃会话记录 `AGENT_CHANGED`（原因 `AGENT_DISABLED`），重新启用清除该待处理；删除成功记录 `AGENT_CHANGED`（原因 `AGENT_DELETED`）。被渠道账号绑定时仍按原保护拒绝。

**URI**：`/api/admin/ai/agents/{id}/status`、`/api/admin/ai/agents/{id}`

**协议**：HTTPS

**请求方法**：PUT、DELETE

**请求参数（Query String）**：无

**请求体（Body）**（状态接口）：

```json
{
  "status": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| status | int | 是 | 0-停用，1-启用 |

**返回参数**：沿用现有统一响应结构。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 42219 | 被渠道账号绑定的智能体不能停用或删除 | 先解绑渠道账号 |

**调用示例**：

```text
PUT /api/admin/ai/agents/7/status
DELETE /api/admin/ai/agents/7
```

**返回示例**：

```json
{
  "success": true,
  "code": 0,
  "msg": ""
}
```

### 2.6 模型状态、默认切换与删除

**接口名称**：修改模型状态、设置默认模型、删除模型

**描述**：请求与返回结构不变（见 `docs/apis/模型配置管理.md`）。模型停用或启用时，按智能体默认模型反查活跃会话并记录/清除 `DEFAULT_MODEL_CHANGED`；删除记录 `MODEL_DELETED`。平台默认模型切换只发布领域事件，不写任何会话待处理。

**URI**：`/api/admin/ai/models/{id}/status`、`/api/admin/ai/models/{id}/default`、`/api/admin/ai/models/{id}`

**协议**：HTTPS

**请求方法**：PUT、PUT、DELETE

**请求参数（Query String）**：无

**请求体（Body）**（状态接口）：

```json
{
  "status": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| status | int | 是 | 0-停用，1-启用 |

**返回参数**：沿用现有统一响应结构。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 42212 | 默认模型不能停用或删除 | 先切换默认模型 |
| 42221 | 模型已被智能体使用，不能停用或删除 | 先调整智能体模型 |

**调用示例**：

```text
PUT /api/admin/ai/models/10/status
PUT /api/admin/ai/models/10/default
DELETE /api/admin/ai/models/10
```

**返回示例**：

```json
{
  "success": true,
  "code": 0,
  "msg": ""
}
```

### 2.7 渠道账号状态与绑定

**接口名称**：修改渠道账号状态、设置智能体绑定

**描述**：请求与返回结构不变（见 `docs/apis/渠道管理.md`）。渠道账号停用记录 `AGENT_CHANGED`（原因 `CHANNEL_ACCOUNT_DISABLED`），重新启用清除对应待处理。绑定变化统一覆盖记录 `AGENT_CHANGED`：换绑为 `AGENT_SWITCHED`，解绑为 `AGENT_UNBOUND`。

**URI**：`/api/admin/ai/channel-accounts/{id}/status`、`/api/admin/ai/channel-accounts/{id}/agent-binding`

**协议**：HTTPS

**请求方法**：PUT、PUT

**请求参数（Query String）**：无

**请求体（Body）**（绑定接口）：

```json
{
  "bound": true,
  "agentId": 7
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| bound | boolean | 是 | 是否绑定智能体 |
| agentId | long | bound=true 时必填 | 绑定的智能体 ID |

**返回参数**：沿用现有统一响应结构。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40409 | 渠道账号不存在 | 刷新列表 |
| 42215 | 渠道不可用 | 联系管理员检查渠道状态 |

**调用示例**：

```text
PUT /api/admin/ai/channel-accounts/2/agent-binding
```

**返回示例**：

```json
{
  "success": true,
  "code": 0,
  "msg": ""
}
```

### 2.8 发送消息

**接口名称**：发送消息

**描述**：请求与返回字段不变（见 `docs/apis/项目与会话管理.md`）。会话抢占生成标志并校验项目文件上限后，先应用该会话待处理更新：技能失效条件更新并写入 `SKILL_INVALIDATED` 通知，智能体/模型变化写入对应通知；随后才解析最新智能体并写入本轮用户消息。因此通知消息 ID 小于本轮用户消息 ID，并进入本轮模型历史系统项。待处理应用异常时本次发送失败，待处理记录保留。

**URI**：`/api/projects/{id}/sessions/{sid}/messages`

**协议**：HTTPS

**请求方法**：POST

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "content": "你好",
  "clientMessageId": "msg-1"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| content | string | 是 | 用户输入正文，去空白后非空且不超过大小上限 |
| clientMessageId | string | 否 | 幂等键，长度不超过 64 |

**返回参数**：沿用现有 `MessageSendResult` 结构，`messages` 按时间顺序返回本轮消息及之前追加的通知消息。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 42225 | 该会话正在生成回复 | 等待当前轮次结束 |
| 42215 | 渠道不可用 | 检查渠道账号状态 |
| 42227 | 智能体不可用/未绑定等 | 检查智能体与绑定配置 |

**调用示例**：

```text
POST /api/projects/2/sessions/10/messages
```

**返回示例**：

```json
{
  "success": true,
  "code": 0,
  "msg": "",
  "data": {
    "messages": [
      {
        "type": "PLATFORM_NOTICE",
        "noticeType": "SKILL_INVALIDATED",
        "noticeData": "{\"skillId\":1,\"skillName\":\"demo\",\"versionId\":2,\"revision\":1,\"reason\":\"SKILL_DISABLED\",\"message\":\"技能「demo」版本 v1 已停用，本会话不再可用\"}",
        "content": "技能「demo」版本 v1 已停用，本会话不再可用",
        "status": "SUCCESS"
      },
      {
        "type": "USER_INPUT",
        "content": "你好",
        "status": "SUCCESS"
      }
    ]
  }
}
```

### 2.9 查询消息列表

**接口名称**：分页查询会话消息

**描述**：请求与返回结构不变（见 `docs/apis/项目与会话管理.md`）。平台通知可能新增 `AGENT_CHANGED`、`DEFAULT_MODEL_CHANGED` 子类型，`noticeData` 按 1.3 约定返回；未知通知子类型客户端仍按普通平台通知展示。

**URI**：`/api/projects/{id}/sessions/{sid}/messages`

**协议**：HTTPS

**请求方法**：GET

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| beforeId | long | 否 | 游标，仅查询该消息 ID 之前记录 | 100 |
| size | int | 否 | 页大小，受服务端上限约束 | 20 |

**请求体（Body）**：无

**返回参数**：沿用现有消息分页结构。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40410 | 项目不存在 | 返回项目列表 |

**调用示例**：

```text
GET /api/projects/2/sessions/10/messages?size=20
```

**返回示例**：

```json
{
  "success": true,
  "code": 0,
  "msg": "",
  "data": {
    "list": [
      {
        "id": 101,
        "type": "PLATFORM_NOTICE",
        "noticeType": "AGENT_CHANGED",
        "noticeData": "{\"targetId\":7,\"targetName\":\"代码助手\",\"reason\":\"AGENT_SWITCHED\"}",
        "content": "执行者已切换为「代码助手」，本会话后续对话将使用新的智能体",
        "status": "SUCCESS"
      }
    ],
    "hasMore": false,
    "nextBeforeId": null
  }
}
```
