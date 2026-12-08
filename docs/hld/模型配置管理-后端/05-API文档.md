# 接口设计文档：搭一下 · 模型配置管理-后端

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1206.28 | 2026-12-06 | leimu-hue | 初始版本 |
| 1.26.1206.29 | 2026-12-06 | leimu-hue | 通道与模型接口增加 extParams 扩展参数及通用约定 |

## 一、接口清单

**统一鉴权方式**：所有接口均挂在 `/api/admin/ai/` 前缀下，需在请求头携带 `Authorization: Bearer <accessToken>`，且登录用户角色必须为管理员（`admin`）；普通用户访问返回 40301。

**统一返回结构**：成功统一返回 HTTP 200；错误按语义返回对应 HTTP 状态码（见全局响应码表），body 仍为统一结构。

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码，0 表示成功，非 0 见全局响应码表 |
| msg | string | 提示信息（国际化文案，成功时为空串） |
| data | object/array/null | 业务数据 |

**扩展参数（extParams）通用约定**：

- 通道与模型的 `extParams` 均为 JSON 对象，未配置时返回 `{}`。
- 键名需匹配 `^[A-Za-z][A-Za-z0-9_.-]{0,63}$`；顶层键不超过 32 个；序列化后不超过 4096 字符；值允许字符串/数字/布尔/对象/数组，嵌套不超过 3 层。
- 键名不得包含 key、token、secret、password（大小写不敏感）；凭证只能通过通道的 `apiKey` 字段提交，不允许写进扩展参数。
- 保留键（不区分大小写）不可使用：通道 `extParams` 不得出现 baseUrl、apiKey、protocol、name；模型 `extParams` 不得出现 model、modelKey、temperature、maxTokens、messages、stream。
- 编辑接口中：字段省略或传 `null` 表示不修改；传 `{}` 表示清空；传对象表示整体替换（不做字段级合并）。

**全局响应码**：

| 响应码 | HTTP 状态 | 说明 | 处理建议 |
|--------|----------|------|----------|
| 0 | 200 | 成功 | - |
| 40001 | 400 | 参数校验失败 | 按提示修正参数 |
| 40002 | 400 | 文件类型不支持 | 重新选择图片（jpg/png/webp） |
| 40003 | 400 | 文件大小超过限制 | 压缩后重试（≤2MB） |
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
| 40404 | 404 | 模型不存在 | 刷新列表后重试 |
| 40900 | 409 | 数据已存在，请检查后重试 | 避免重复提交 |
| 40901 | 409 | 用户名已存在 | 更换用户名 |
| 40902 | 409 | 邮箱已存在 | 更换邮箱 |
| 40903 | 409 | 通道名称已存在 | 更换通道名称 |
| 40904 | 409 | 该通道下模型标识已存在 | 更换模型标识 |
| 40905 | 409 | 通道下仍有模型，不能删除 | 先删除通道下的模型 |
| 42201 | 422 | 原密码错误 | 重新输入原密码 |
| 42202 | 422 | 默认模型不能停用或删除 | 先切换默认模型 |
| 42203 | 422 | 通道下存在默认模型，请先切换默认模型 | 先切换默认模型 |
| 42204 | 422 | 默认模型必须支持文本输出 | 调整输出模态或先切换默认 |
| 42205 | 422 | 仅支持文本输出的模型可以连通性测试 | 更换模型 |
| 42206 | 422 | 模型或所属通道未启用 | 先启用模型与通道 |
| 50000 | 500 | 系统繁忙，请稍后重试 | 稍后重试 |

**接口清单**：

| 模块 | 类型 | 接口 | 协议 | 鉴权 | 用途与场景描述 |
|------|------|------|------|------|---------------|
| 通道 | GET | /api/admin/ai/channels | HTTPS | 需管理员 | 查询全部接入通道，含模型数与脱敏密钥 |
| 通道 | POST | /api/admin/ai/channels | HTTPS | 需管理员 | 新增接入通道 |
| 通道 | PUT | /api/admin/ai/channels/{id} | HTTPS | 需管理员 | 编辑接入通道，密钥留空表示不修改 |
| 通道 | PUT | /api/admin/ai/channels/{id}/status | HTTPS | 需管理员 | 启用 / 停用通道 |
| 通道 | DELETE | /api/admin/ai/channels/{id} | HTTPS | 需管理员 | 删除通道（通道下无模型时） |
| 模型 | GET | /api/admin/ai/models | HTTPS | 需管理员 | 分页查询模型，支持通道、关键字与状态筛选 |
| 模型 | POST | /api/admin/ai/models | HTTPS | 需管理员 | 在指定通道下新增模型 |
| 模型 | PUT | /api/admin/ai/models/{id} | HTTPS | 需管理员 | 编辑模型 |
| 模型 | PUT | /api/admin/ai/models/{id}/status | HTTPS | 需管理员 | 启用 / 停用模型 |
| 模型 | PUT | /api/admin/ai/models/{id}/default | HTTPS | 需管理员 | 设为平台默认模型 |
| 模型 | DELETE | /api/admin/ai/models/{id} | HTTPS | 需管理员 | 删除模型 |
| 模型 | POST | /api/admin/ai/models/{id}/test | HTTPS | 需管理员 | 对模型发起连通性测试 |

## 二、接口定义

### 2.1 查询接入通道列表

**接口名称**：查询全部接入通道

**描述**：返回未删除的接入通道，按品牌、排序值、ID 升序。密钥字段只返回脱敏值与「是否已配置」，不返回明文与密文。

**URI**：/api/admin/ai/channels

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Query String）**：无

**请求体（Body）**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | array | 通道列表 |
| data[].id | long | 通道 ID |
| data[].brand | string | 厂商/品牌 |
| data[].name | string | 通道名称 |
| data[].protocol | string | 协议：OPENAI_COMPATIBLE |
| data[].baseUrl | string | 接口基址 |
| data[].apiKeyMasked | string | 脱敏密钥，如 `****3f9a`；未配置为空串 |
| data[].apiKeyConfigured | boolean | 是否已配置密钥 |
| data[].extParams | object | 连接/协议级扩展参数，无配置时为 `{}` |
| data[].status | int | 状态：0-停用，1-启用 |
| data[].sort | int | 排序值 |
| data[].modelCount | int | 通道下未删除模型数量 |
| data[].createTime | string | 创建时间（yyyy-MM-dd HH:mm:ss） |
| data[].updateTime | string | 更新时间（yyyy-MM-dd HH:mm:ss） |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40101 | 未登录或登录凭证无效 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |

**调用示例**：

```text
GET /api/admin/ai/channels
Authorization: Bearer <accessToken>
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": [
    {
      "id": 1,
      "brand": "小米",
      "name": "小米 MiMo 主通道",
      "protocol": "OPENAI_COMPATIBLE",
      "baseUrl": "https://api.xiaomimimo.com/v1",
      "apiKeyMasked": "****3f9a",
      "apiKeyConfigured": true,
      "extParams": {
        "apiVersion": "2024-06-01",
        "headers": { "x-tenant": "dayixia" }
      },
      "status": 1,
      "sort": 0,
      "modelCount": 3,
      "createTime": "2026-12-06 10:00:00",
      "updateTime": "2026-12-06 10:00:00"
    }
  ]
}
```

### 2.2 新增接入通道

**接口名称**：新增接入通道

**描述**：创建一条接入通道。通道名称全局唯一；密钥必填并以密文落库；创建后状态为启用。

**URI**：/api/admin/ai/channels

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "brand": "小米",
  "name": "小米 MiMo 主通道",
  "protocol": "OPENAI_COMPATIBLE",
  "baseUrl": "https://api.xiaomimimo.com/v1",
  "apiKey": "sk-xxxxxxxxxxxxxxxx",
  "extParams": {
    "apiVersion": "2024-06-01",
    "headers": { "x-tenant": "dayixia" }
  },
  "sort": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| brand | string | 是 | 厂商/品牌，1–32 字符 |
| name | string | 是 | 通道名称，1–64 字符，全局唯一 |
| protocol | string | 是 | 协议，本期仅 `OPENAI_COMPATIBLE` |
| baseUrl | string | 是 | `http://` 或 `https://` 开头，≤255 字符；末尾斜杠由服务端去掉 |
| apiKey | string | 是 | API Key，1–256 字符；只存密文 |
| extParams | object | 否 | 连接/协议级扩展参数，默认 `{}`；规则见「扩展参数通用约定」 |
| sort | int | 否 | 排序值 0–9999，默认 0 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 新建通道（字段同 2.1 的通道对象） |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 按提示修正 |
| 40903 | 通道名称已存在 | 更换名称 |

**调用示例**：

```text
POST /api/admin/ai/channels
Authorization: Bearer <accessToken>
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 1,
    "brand": "小米",
    "name": "小米 MiMo 主通道",
    "protocol": "OPENAI_COMPATIBLE",
    "baseUrl": "https://api.xiaomimimo.com/v1",
    "apiKeyMasked": "****3f9a",
    "apiKeyConfigured": true,
    "extParams": {
      "apiVersion": "2024-06-01",
      "headers": { "x-tenant": "dayixia" }
    },
    "status": 1,
    "sort": 0,
    "modelCount": 0,
    "createTime": "2026-12-06 10:00:00",
    "updateTime": "2026-12-06 10:00:00"
  }
}
```

### 2.3 编辑接入通道

**接口名称**：编辑接入通道

**描述**：修改通道的基础信息与密钥。`apiKey` 为空或省略时保持原密钥不变；传入非空值则重新加密覆盖。

**URI**：/api/admin/ai/channels/{id}

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Query String）**：无

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 通道 ID | 1 |

**请求体（Body）**：

```json
{
  "brand": "小米",
  "name": "小米 MiMo 主通道",
  "protocol": "OPENAI_COMPATIBLE",
  "baseUrl": "https://api.xiaomimimo.com/v1",
  "apiKey": "",
  "extParams": {
    "apiVersion": "2024-06-01",
    "headers": { "x-tenant": "dayixia" },
    "timeoutSeconds": 60
  },
  "sort": 10
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| brand | string | 是 | 厂商/品牌，1–32 字符 |
| name | string | 是 | 通道名称，1–64 字符，全局唯一 |
| protocol | string | 是 | 协议，本期仅 `OPENAI_COMPATIBLE` |
| baseUrl | string | 是 | 接口基址，≤255 字符 |
| apiKey | string | 否 | 为空或省略表示不修改；非空时 1–256 字符 |
| extParams | object | 否 | 省略或 null 表示不修改；`{}` 表示清空；对象表示整体替换 |
| sort | int | 否 | 排序值 0–9999 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 更新后的通道（字段同 2.1 的通道对象） |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 按提示修正 |
| 40403 | 接入通道不存在 | 刷新列表后重试 |
| 40903 | 通道名称已存在 | 更换名称 |

**调用示例**：

```text
PUT /api/admin/ai/channels/1
Authorization: Bearer <accessToken>
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 1,
    "brand": "小米",
    "name": "小米 MiMo 主通道",
    "protocol": "OPENAI_COMPATIBLE",
    "baseUrl": "https://api.xiaomimimo.com/v1",
    "apiKeyMasked": "****3f9a",
    "apiKeyConfigured": true,
    "extParams": {
      "apiVersion": "2024-06-01",
      "headers": { "x-tenant": "dayixia" },
      "timeoutSeconds": 60
    },
    "status": 1,
    "sort": 10,
    "modelCount": 3,
    "createTime": "2026-12-06 10:00:00",
    "updateTime": "2026-12-06 10:05:00"
  }
}
```

### 2.4 启用 / 停用通道

**接口名称**：通道启停

**描述**：调整通道状态。通道下存在默认模型时不允许停用；停用不改变其下模型的状态字段，但模型在该通道下不可用。

**URI**：/api/admin/ai/channels/{id}/status

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 通道 ID | 1 |

**请求体（Body）**：

```json
{
  "status": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| status | int | 是 | 目标状态：0-停用，1-启用 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 无 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 状态只能是 0 或 1 |
| 40403 | 接入通道不存在 | 刷新列表后重试 |
| 42203 | 通道下存在默认模型 | 先切换默认模型 |

**调用示例**：

```text
PUT /api/admin/ai/channels/1/status
Authorization: Bearer <accessToken>
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": null
}
```

### 2.5 删除接入通道

**接口名称**：删除接入通道

**描述**：逻辑删除通道。通道下存在未删除模型时拒绝删除。

**URI**：/api/admin/ai/channels/{id}

**协议**：HTTPS

**请求方法**：DELETE

**鉴权**：需管理员

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 通道 ID | 1 |

**请求体（Body）**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 无 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40403 | 接入通道不存在 | 刷新列表后重试 |
| 40905 | 通道下仍有模型 | 先删除通道下的模型 |

**调用示例**：

```text
DELETE /api/admin/ai/channels/1
Authorization: Bearer <accessToken>
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": null
}
```

### 2.6 分页查询模型

**接口名称**：分页查询模型

**描述**：按通道、关键字与状态分页查询模型，按排序值、ID 升序。关键字对模型标识与展示名做前缀匹配。

**URI**：/api/admin/ai/models

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| channelId | long | 否 | 通道 ID；省略表示全部通道 | 1 |
| page | int | 否 | 页码，小于 1 按 1 处理，默认 1 | 1 |
| size | int | 否 | 页大小，1–100，默认 10 | 10 |
| keyword | string | 否 | 模型标识或展示名前缀 | MiMo |
| status | int | 否 | 状态：0-停用，1-启用 | 1 |

**请求体（Body）**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data.total | long | 总条数 |
| data.page | int | 当前页码 |
| data.size | int | 页大小 |
| data.list[].id | long | 模型 ID |
| data.list[].channelId | long | 所属通道 ID |
| data.list[].channelName | string | 所属通道名称 |
| data.list[].modelKey | string | 厂商模型标识 |
| data.list[].displayName | string | 展示名 |
| data.list[].inputModalities | array | 输入模态：TEXT/IMAGE/AUDIO/VIDEO |
| data.list[].outputModalities | array | 输出模态：TEXT/IMAGE/AUDIO/VIDEO |
| data.list[].temperature | number | 温度，0.00–2.00 |
| data.list[].maxTokens | int | 最大输出长度，0 表示模型默认上限 |
| data.list[].extParams | object | 调用级扩展参数，无配置时为 `{}` |
| data.list[].isDefault | boolean | 是否为平台默认模型 |
| data.list[].status | int | 状态：0-停用，1-启用 |
| data.list[].sort | int | 排序值 |
| data.list[].createTime | string | 创建时间（yyyy-MM-dd HH:mm:ss） |
| data.list[].updateTime | string | 更新时间（yyyy-MM-dd HH:mm:ss） |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 按提示修正 |
| 40101 | 未登录或登录凭证无效 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |

**调用示例**：

```text
GET /api/admin/ai/models?channelId=1&page=1&size=10&keyword=MiMo&status=1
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
        "id": 10,
        "channelId": 1,
        "channelName": "小米 MiMo 主通道",
        "modelKey": "MiMo-V2.5-Pro",
        "displayName": "MiMo V2.5 Pro",
        "inputModalities": ["TEXT", "IMAGE"],
        "outputModalities": ["TEXT"],
        "temperature": 1.00,
        "maxTokens": 0,
        "extParams": {
          "top_p": 0.9,
          "response_format": "json_object"
        },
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

### 2.7 新增模型

**接口名称**：新增模型

**描述**：在指定通道下新增模型。同一通道下模型标识唯一；输出不含文本时，温度与最大输出长度强制落默认值（1.00 / 0）。

**URI**：/api/admin/ai/models

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "channelId": 1,
  "modelKey": "MiMo-V2.5-Pro",
  "displayName": "MiMo V2.5 Pro",
  "inputModalities": ["TEXT", "IMAGE"],
  "outputModalities": ["TEXT"],
  "temperature": 1.00,
  "maxTokens": 4096,
  "extParams": {
    "top_p": 0.9,
    "reasoning": { "effort": "medium" }
  },
  "sort": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| channelId | long | 是 | 所属通道 ID |
| modelKey | string | 是 | 厂商模型标识，1–64 字符；允许字母数字与 `. _ - : / @` |
| displayName | string | 是 | 展示名，1–64 字符 |
| inputModalities | array | 是 | 输入模态，非空，取值 TEXT/IMAGE/AUDIO/VIDEO |
| outputModalities | array | 是 | 输出模态，非空，取值同上 |
| temperature | number | 否 | 温度 0.00–2.00，默认 1.00；仅输出含文本时生效 |
| maxTokens | int | 否 | 最大输出长度 0–131072，默认 0；仅输出含文本时生效 |
| extParams | object | 否 | 调用级扩展参数，默认 `{}`；规则见「扩展参数通用约定」 |
| sort | int | 否 | 排序值 0–9999，默认 0 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 新建模型（字段同 2.6 的模型对象） |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 按提示修正 |
| 40403 | 接入通道不存在 | 刷新列表后重试 |
| 40904 | 该通道下模型标识已存在 | 更换模型标识 |

**调用示例**：

```text
POST /api/admin/ai/models
Authorization: Bearer <accessToken>
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 10,
    "channelId": 1,
    "channelName": "小米 MiMo 主通道",
    "modelKey": "MiMo-V2.5-Pro",
    "displayName": "MiMo V2.5 Pro",
    "inputModalities": ["TEXT", "IMAGE"],
    "outputModalities": ["TEXT"],
    "temperature": 1.00,
    "maxTokens": 4096,
    "extParams": {
      "top_p": 0.9,
      "reasoning": { "effort": "medium" }
    },
    "isDefault": false,
    "status": 1,
    "sort": 0,
    "createTime": "2026-12-06 11:00:00",
    "updateTime": "2026-12-06 11:00:00"
  }
}
```

### 2.8 编辑模型

**接口名称**：编辑模型

**描述**：修改模型的标识、展示名、双模态与运行参数；所属通道创建后不可变更。默认模型不能改成非文本输出。

**URI**：/api/admin/ai/models/{id}

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 模型 ID | 10 |

**请求体（Body）**：

```json
{
  "modelKey": "MiMo-V2.5-Pro",
  "displayName": "MiMo V2.5 Pro",
  "inputModalities": ["TEXT", "IMAGE"],
  "outputModalities": ["TEXT"],
  "temperature": 0.70,
  "maxTokens": 8192,
  "extParams": {
    "top_p": 0.95,
    "response_format": "json_object"
  },
  "sort": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| modelKey | string | 是 | 厂商模型标识，1–64 字符 |
| displayName | string | 是 | 展示名，1–64 字符 |
| inputModalities | array | 是 | 输入模态，非空 |
| outputModalities | array | 是 | 输出模态，非空 |
| temperature | number | 否 | 温度 0.00–2.00 |
| maxTokens | int | 否 | 最大输出长度 0–131072 |
| extParams | object | 否 | 省略或 null 表示不修改；`{}` 表示清空；对象表示整体替换 |
| sort | int | 否 | 排序值 0–9999 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 更新后的模型（字段同 2.6 的模型对象） |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 按提示修正 |
| 40404 | 模型不存在 | 刷新列表后重试 |
| 40904 | 该通道下模型标识已存在 | 更换模型标识 |
| 42204 | 默认模型必须支持文本输出 | 保留 TEXT 输出或先切换默认 |

**调用示例**：

```text
PUT /api/admin/ai/models/10
Authorization: Bearer <accessToken>
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 10,
    "channelId": 1,
    "channelName": "小米 MiMo 主通道",
    "modelKey": "MiMo-V2.5-Pro",
    "displayName": "MiMo V2.5 Pro",
    "inputModalities": ["TEXT", "IMAGE"],
    "outputModalities": ["TEXT"],
    "temperature": 0.70,
    "maxTokens": 8192,
    "extParams": {
      "top_p": 0.95,
      "response_format": "json_object"
    },
    "isDefault": true,
    "status": 1,
    "sort": 0,
    "createTime": "2026-12-06 11:00:00",
    "updateTime": "2026-12-06 11:10:00"
  }
}
```

### 2.9 启用 / 停用模型

**接口名称**：模型启停

**描述**：调整模型状态。默认模型不允许停用。

**URI**：/api/admin/ai/models/{id}/status

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 模型 ID | 10 |

**请求体（Body）**：

```json
{
  "status": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| status | int | 是 | 目标状态：0-停用，1-启用 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 无 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 状态只能是 0 或 1 |
| 40404 | 模型不存在 | 刷新列表后重试 |
| 42202 | 默认模型不能停用或删除 | 先切换默认模型 |

**调用示例**：

```text
PUT /api/admin/ai/models/10/status
Authorization: Bearer <accessToken>
Content-Type: application/json
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": null
}
```

### 2.10 设为默认模型

**接口名称**：设为平台默认模型

**描述**：将指定模型设为平台唯一默认模型。要求模型与所属通道均已启用、模型输出含文本；切换在单个事务内完成，旧默认自动取消。已是默认时幂等返回成功。

**URI**：/api/admin/ai/models/{id}/default

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 模型 ID | 10 |

**请求体（Body）**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 无 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40404 | 模型不存在 | 刷新列表后重试 |
| 42204 | 默认模型必须支持文本输出 | 更换模型 |
| 42206 | 模型或所属通道未启用 | 先启用模型与通道 |

**调用示例**：

```text
PUT /api/admin/ai/models/10/default
Authorization: Bearer <accessToken>
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": null
}
```

### 2.11 删除模型

**接口名称**：删除模型

**描述**：逻辑删除模型。默认模型不允许删除；删除后模型标识不释放，同一通道下不能重建同名标识。

**URI**：/api/admin/ai/models/{id}

**协议**：HTTPS

**请求方法**：DELETE

**鉴权**：需管理员

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 模型 ID | 10 |

**请求体（Body）**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 无 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40404 | 模型不存在 | 刷新列表后重试 |
| 42202 | 默认模型不能停用或删除 | 先切换默认模型 |

**调用示例**：

```text
DELETE /api/admin/ai/models/10
Authorization: Bearer <accessToken>
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": null
}
```

### 2.12 连通性测试

**接口名称**：模型连通性测试

**描述**：使用模型所属通道的 Base URL 与密钥、模型的厂商模型标识，发起一次最小对话请求（单条 user 消息、最大输出 1、温度 0、非流式）。单次请求总超时 10 秒（`dayixia.ai.connectivity.timeout` 可配），不重试；结果不落库。仅输出含文本的模型可测试，模型与通道的启停状态不影响测试。

**URI**：/api/admin/ai/models/{id}/test

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**路径参数**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 模型 ID | 10 |

**请求体（Body）**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data.success | boolean | 是否调通 |
| data.category | string | 结果分类：SUCCESS / AUTH_FAILED / MODEL_NOT_FOUND / TIMEOUT / NETWORK / SERVER_ERROR / UNKNOWN |
| data.latencyMs | long | 耗时（毫秒） |
| data.detail | string | 脱敏后的技术摘要，≤200 字符；成功时为状态码摘要 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 测试已执行（无论成功或失败，结果在 data 中） | 按 data.success 与 category 判断 |
| 40404 | 模型不存在 | 刷新列表后重试 |
| 42205 | 仅支持文本输出的模型可以连通性测试 | 更换模型 |
| 50000 | 密钥解密失败等系统异常 | 稍后重试并联系管理员 |

**调用示例**：

```text
POST /api/admin/ai/models/10/test
Authorization: Bearer <accessToken>
```

**返回示例（成功）**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "success": true,
    "category": "SUCCESS",
    "latencyMs": 842,
    "detail": "HTTP 200"
  }
}
```

**返回示例（鉴权失败）**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "success": false,
    "category": "AUTH_FAILED",
    "latencyMs": 133,
    "detail": "HTTP 401 Unauthorized"
  }
}
```
