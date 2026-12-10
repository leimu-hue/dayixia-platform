# 接口设计文档：渠道管理-后端

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1210.78 | 2026-12-10 | leimu-hue | 初始版本：渠道类型与渠道账号管理接口 |
| 1.26.1210.80 | 2026-12-10 | leimu-hue | 渠道账号增加绑定智能体接口与 `boundAgent` 字段 |

## 一、接口清单

**统一鉴权方式**：

- 所有接口挂在 `/api/admin/ai/channel-types` 与 `/api/admin/ai/channel-accounts` 下，复用 `/api/admin/**` 的管理员规则；登录态解析与跨站校验由全局安全过滤链统一处理，本模块不新增过滤器、不自定义鉴权注解。
- 登录用户角色必须为管理员（`admin`）；普通用户访问返回 40301。
- 本期不暴露面向普通用户的渠道账号 HTTP 接口；渠道消息接入由后续适配器使用内部 `ChannelAccountCatalog` / 凭证解密能力。

**统一返回结构**：成功统一 HTTP 200；错误按语义返回对应 HTTP 状态码，body 仍为统一结构。

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码，0 表示成功，非 0 见响应码表 |
| msg | string | 提示信息（国际化文案，成功时为空串） |
| data | object/array/null | 业务数据 |

**分页约定**：`page` 小于 1 归一化为 1；`size` 缺省 10，截断到 1–100；响应中的 `page`、`size` 为归一化后的值。

**通用约定**：

- `channelType` 为字符串，内置 `PLATFORM`、`QQ`；后续类型由 `GET /channel-types` 返回。
- `accountKey` 创建后不可修改；同类型下未删除账号内唯一。
- 凭证为 JSON 对象，字段由渠道类型描述符声明；接口只返回 `credentialConfigured`，不返回明文、密文或脱敏片段。
- `extParams` 为 JSON 对象，未配置时返回 `{}`；禁止 key、token、secret、password 等敏感键名。
- 平台账号 `builtIn=true`、`manageable=false`，只读。

**接口清单**：

| 模块 | 类型 | 接口 | 协议 | 鉴权 | 用途与场景描述 |
|------|------|------|------|------|---------------|
| 渠道类型 | GET | /api/admin/ai/channel-types | HTTPS | 需管理员 | 查询支持的渠道类型与凭证字段 |
| 渠道账号 | GET | /api/admin/ai/channel-accounts | HTTPS | 需管理员 | 分页查询渠道账号，支持类型 / 状态 / 关键字筛选 |
| 渠道账号 | GET | /api/admin/ai/channel-accounts/{id} | HTTPS | 需管理员 | 查看渠道账号详情 |
| 渠道账号 | POST | /api/admin/ai/channel-accounts | HTTPS | 需管理员 | 新建渠道账号 |
| 渠道账号 | PUT | /api/admin/ai/channel-accounts/{id} | HTTPS | 需管理员 | 编辑渠道账号，凭证留空表示不修改 |
| 渠道账号 | PUT | /api/admin/ai/channel-accounts/{id}/status | HTTPS | 需管理员 | 启用 / 停用渠道账号 |
| 渠道账号 | DELETE | /api/admin/ai/channel-accounts/{id} | HTTPS | 需管理员 | 逻辑删除渠道账号 |
| 渠道账号 | PUT | /api/admin/ai/channel-accounts/{id}/agent-binding | HTTPS | 需管理员 | 绑定 / 改绑 / 解绑智能体 |

**全局响应码**：

| 响应码 | HTTP 状态 | 说明 | 处理建议 |
|--------|----------|------|----------|
| 0 | 200 | 成功 | - |
| 40001 | 400 | 参数校验失败 | 按提示修正参数 |
| 40010 | 400 | 渠道类型不支持 | 从类型目录重新选择 |
| 40011 | 400 | 渠道凭证不合法 | 按类型描述符补全凭证字段 |
| 40101 | 401 | 未登录或登录凭证无效 | 跳转登录页 |
| 40102 | 401 | 登录已过期 | 跳转登录页重新登录 |
| 40103 | 401 | 账号或密码错误 | 重新输入 |
| 40104 | 401 | 账号已被禁用 | 联系管理员 |
| 40105 | 401 | 登录已失效，请重新登录 | 跳转登录页重新登录 |
| 40301 | 403 | 无权限 | 返回首页或提示无权限 |
| 40406 | 404 | 智能体不存在 | 刷新智能体列表后重试 |
| 40409 | 404 | 渠道账号不存在 | 刷新列表后重试 |
| 40908 | 409 | 渠道账号绑定冲突 | 刷新后重试 |
| 40909 | 409 | 同类型下账号标识已存在 | 更换账号标识 |
| 42214 | 422 | 智能体未启用 | 先启用智能体 |
| 42215 | 422 | 渠道账号未启用 | 启用账号或更换账号 |
| 42216 | 422 | 智能体绑定的模型不可用 | 启用模型 / 通道或更换模型 |
| 42227 | 422 | 渠道账号已被智能体绑定 | 先在渠道管理解绑或改绑 |
| 42228 | 422 | 平台内置账号只读 | 不要修改、启停或删除平台账号 |
| 50000 | 500 | 系统繁忙，请稍后重试 | 稍后重试 |
| 50003 | 500 | 渠道凭证加解密失败 | 检查主密钥与密文完整性 |

## 二、接口定义

### 2.1 查询渠道类型目录

**接口名称**：查询渠道类型目录

**描述**：返回平台支持的渠道类型、是否内置、是否可管理、账号标识正则与凭证字段定义，供管理台渲染筛选器与表单。

**URI**：/api/admin/ai/channel-types

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数**：无

**请求体**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data | array | 渠道类型列表，顺序固定 |
| data[].type | string | 类型编码：`PLATFORM` / `QQ` |
| data[].displayName | string | 类型展示名 |
| data[].builtIn | boolean | 是否内置类型 |
| data[].manageable | boolean | 是否允许管理端创建 / 编辑 / 删除 |
| data[].credentialRequired | boolean | 是否必须配置凭证 |
| data[].accountKeyPattern | string | 账号标识正则 |
| data[].credentialFields | array | 凭证字段定义；无凭证时为空数组 |
| data[].credentialFields[].key | string | 字段 key |
| data[].credentialFields[].label | string | 字段展示名 |
| data[].credentialFields[].required | boolean | 是否必填 |
| data[].credentialFields[].maxLength | int | 最大长度 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |

**调用示例**：

```text
GET /api/admin/ai/channel-types
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": [
    {
      "type": "PLATFORM",
      "displayName": "平台",
      "builtIn": true,
      "manageable": false,
      "credentialRequired": false,
      "accountKeyPattern": "^platform-default$",
      "credentialFields": []
    },
    {
      "type": "QQ",
      "displayName": "QQ 机器人",
      "builtIn": false,
      "manageable": true,
      "credentialRequired": true,
      "accountKeyPattern": "^[A-Za-z0-9_.:-]{1,128}$",
      "credentialFields": [
        { "key": "appId", "label": "App ID", "required": true, "maxLength": 128 },
        { "key": "appSecret", "label": "App Secret", "required": true, "maxLength": 2048 },
        { "key": "token", "label": "Token", "required": false, "maxLength": 2048 }
      ]
    }
  ]
}
```

### 2.2 分页查询渠道账号

**接口名称**：分页查询渠道账号

**描述**：返回未删除渠道账号，按渠道类型、排序值、ID 升序。只返回账号元数据与绑定标记，不返回凭证密文。

**URI**：/api/admin/ai/channel-accounts

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Query String）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| page | int | 否 | 页码，默认 1，小于 1 归一化为 1 |
| size | int | 否 | 页大小，默认 10，截断到 1–100 |
| channelType | string | 否 | 渠道类型；不传返回全部 |
| status | int | 否 | 0-停用，1-启用 |
| keyword | string | 否 | 账号标识或展示名关键字，最长 64 |

**请求体**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data.total | long | 总条数 |
| data.page | int | 归一化页码 |
| data.size | int | 归一化页大小 |
| data.list | array | 渠道账号列表 |
| data.list[].id | long | 渠道账号 ID |
| data.list[].channelType | string | 渠道类型 |
| data.list[].accountKey | string | 账号标识 |
| data.list[].displayName | string | 展示名 |
| data.list[].status | int | 0-停用，1-启用 |
| data.list[].sort | int | 排序值 |
| data.list[].builtIn | boolean | 是否内置账号 |
| data.list[].manageable | boolean | 是否允许管理 |
| data.list[].credentialConfigured | boolean | 是否已配置凭证 |
| data.list[].extParams | object | 扩展参数，无配置为 `{}` |
| data.list[].bound | boolean | 是否被智能体绑定 |
| data.list[].boundAgentId | long | 绑定的智能体 ID；未绑定为 null |
| data.list[].boundAgentName | string | 绑定的智能体名称；未绑定为 null |
| data.list[].createTime | string | 创建时间 |
| data.list[].updateTime | string | 更新时间 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正分页、类型、状态或关键字 |
| 40010 | 渠道类型不支持 | 从类型目录重新选择 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |

**调用示例**：

```text
GET /api/admin/ai/channel-accounts?page=1&size=10&channelType=QQ&status=1
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "total": 2,
    "page": 1,
    "size": 10,
    "list": [
      {
        "id": 1,
        "channelType": "PLATFORM",
        "accountKey": "platform-default",
        "displayName": "平台用户端",
        "status": 1,
        "sort": 0,
        "builtIn": true,
        "manageable": false,
        "credentialConfigured": false,
        "extParams": {},
        "bound": true,
        "boundAgentId": 1,
        "boundAgentName": "代码助手",
        "createTime": "2026-12-10 09:00:00",
        "updateTime": "2026-12-10 09:00:00"
      },
      {
        "id": 2,
        "channelType": "QQ",
        "accountKey": "bot-10001",
        "displayName": "QQ 机器人 10001",
        "status": 1,
        "sort": 0,
        "builtIn": false,
        "manageable": true,
        "credentialConfigured": true,
        "extParams": { "sandbox": false },
        "bound": true,
        "boundAgentId": 1,
        "boundAgentName": "代码助手",
        "createTime": "2026-12-10 09:30:00",
        "updateTime": "2026-12-10 10:20:00"
      }
    ]
  }
}
```

### 2.3 查询渠道账号详情

**接口名称**：查询渠道账号详情

**描述**：返回单个渠道账号的完整配置；不返回凭证明文、密文或脱敏片段。

**URI**：/api/admin/ai/channel-accounts/{id}

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 渠道账号 ID |

**请求体**：无

**返回参数**：同 2.2 列表项；`data` 为单个对象。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40409 | 渠道账号不存在 | 刷新列表后重试 |

**调用示例**：

```text
GET /api/admin/ai/channel-accounts/2
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 2,
    "channelType": "QQ",
    "accountKey": "bot-10001",
    "displayName": "QQ 机器人 10001",
    "status": 1,
    "sort": 0,
    "builtIn": false,
    "manageable": true,
    "credentialConfigured": true,
    "extParams": { "sandbox": false },
    "bound": true,
    "boundAgentId": 1,
    "boundAgentName": "代码助手",
    "createTime": "2026-12-10 09:30:00",
    "updateTime": "2026-12-10 10:20:00"
  }
}
```

### 2.4 新建渠道账号

**接口名称**：新建渠道账号

**描述**：创建 QQ 等可管理渠道账号。平台账号由种子数据提供，不允许创建。账号标识创建后不可修改；凭证按类型描述符校验后加密落库。

**URI**：/api/admin/ai/channel-accounts

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需管理员

**请求参数（Body）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| channelType | string | 是 | 渠道类型；必须可管理 |
| accountKey | string | 是 | 账号标识，1–128，匹配类型正则 |
| displayName | string | 否 | 展示名，1–128；为空回落账号标识 |
| credential | object | 条件 | 凭证 JSON 对象；必填类型必须提供 |
| credential.* | string | 条件 | 凭证字段值，长度 1–2048；字段由类型描述符声明 |
| extParams | object | 否 | 扩展参数，默认 `{}` |
| sort | int | 否 | 排序值 0–9999，默认 0 |

**返回参数**：同 2.3 详情。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正账号标识、展示名或排序 |
| 40010 | 渠道类型不支持 | 从类型目录重新选择 |
| 40011 | 渠道凭证不合法 | 按类型描述符补全凭证 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40909 | 账号标识已存在 | 更换账号标识 |
| 42228 | 平台内置账号只读 | 不要创建平台账号 |

**调用示例**：

```text
POST /api/admin/ai/channel-accounts
Content-Type: application/json
```

```json
{
  "channelType": "QQ",
  "accountKey": "bot-10001",
  "displayName": "QQ 机器人 10001",
  "credential": {
    "appId": "102000001",
    "appSecret": "******",
    "token": "******"
  },
  "extParams": { "sandbox": false },
  "sort": 0
}
```

**返回示例**：同 2.3。

### 2.5 编辑渠道账号

**接口名称**：编辑渠道账号

**描述**：编辑展示名、凭证、扩展参数与排序；渠道类型与账号标识不可修改。凭证字段省略或传 `null` 表示保持原凭证；传对象表示整体替换。

**URI**：/api/admin/ai/channel-accounts/{id}

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 渠道账号 ID |

**请求参数（Body）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| displayName | string | 否 | 展示名，1–128；不传保持原值；空白回落账号标识 |
| credential | object/null | 否 | 凭证对象；`null` 或省略保持原凭证；对象整体替换 |
| credential.* | string | 条件 | 凭证字段值，长度 1–2048 |
| extParams | object/null | 否 | `null` 保持；`{}` 清空；对象整体替换 |
| sort | int | 否 | 排序值 0–9999；不传保持原值 |

**返回参数**：同 2.3 详情。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正展示名、扩展参数或排序 |
| 40011 | 渠道凭证不合法 | 按类型描述符补全凭证 |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40409 | 渠道账号不存在 | 刷新列表后重试 |
| 42228 | 平台内置账号只读 | 不要编辑平台账号 |

**调用示例**：

```text
PUT /api/admin/ai/channel-accounts/2
Content-Type: application/json
```

```json
{
  "displayName": "QQ 机器人 10001（生产）",
  "credential": {
    "appId": "102000001",
    "appSecret": "******",
    "token": "******"
  },
  "extParams": { "sandbox": false },
  "sort": 10
}
```

**返回示例**：同 2.3。

### 2.6 启用 / 停用渠道账号

**接口名称**：启用 / 停用渠道账号

**描述**：平台账号不允许启停；QQ 账号停用后绑定保留，智能体运行时返回「渠道账号未启用」。

**URI**：/api/admin/ai/channel-accounts/{id}/status

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 渠道账号 ID |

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
| 40409 | 渠道账号不存在 | 刷新列表后重试 |
| 42228 | 平台内置账号只读 | 不要启停平台账号 |

**调用示例**：

```text
PUT /api/admin/ai/channel-accounts/2/status
```

```json
{ "status": 0 }
```

**返回示例**：

```json
{ "code": 0, "msg": "", "data": null }
```

### 2.7 删除渠道账号

**接口名称**：删除渠道账号

**描述**：逻辑删除渠道账号；平台账号与已被智能体绑定的账号禁止删除；删除后账号标识可重新使用。

**URI**：/api/admin/ai/channel-accounts/{id}

**协议**：HTTPS

**请求方法**：DELETE

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 渠道账号 ID |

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
| 40409 | 渠道账号不存在 | 刷新列表后重试 |
| 42227 | 渠道账号已被智能体绑定 | 先在渠道管理解绑或改绑 |
| 42228 | 平台内置账号只读 | 不要删除平台账号 |

**调用示例**：

```text
DELETE /api/admin/ai/channel-accounts/2
```

**返回示例**：

```json
{ "code": 0, "msg": "", "data": null }
```

### 2.8 绑定 / 改绑 / 解绑智能体

**接口名称**：设置渠道账号的智能体绑定

**描述**：以渠道账号为主体设置绑定。`bound=true` 时把该账号绑定到指定智能体；账号已有其他绑定则在同一事务内逻辑删除旧绑定再插入新绑定；已绑定同一智能体时幂等成功。`bound=false` 时解绑，幂等。设置绑定要求智能体存在、未删除、已启用，模型与通道启用且输出含文本；渠道账号未启用时不允许新绑定，但允许解绑。平台账号同样可绑定。智能体下拉复用 `GET /api/admin/ai/agents?status=1&size=100`，前端按 `name` 搜索。

**URI**：/api/admin/ai/channel-accounts/{id}/agent-binding

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员

**请求参数（Path）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | long | 是 | 渠道账号 ID |

**请求参数（Body）**：

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| bound | boolean | 是 | true 绑定 / 改绑；false 解绑 |
| agentId | long | 条件必填 | `bound=true` 时必填；`bound=false` 时忽略 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| data | null | 无业务数据；列表 / 详情重新查询即可拿到最新绑定 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 传 `bound`；绑定时补 `agentId` |
| 40101 | 未登录 | 跳转登录页 |
| 40301 | 无权限 | 仅管理员可访问 |
| 40406 | 智能体不存在 | 刷新智能体列表后重试 |
| 40409 | 渠道账号不存在 | 刷新列表后重试 |
| 40908 | 渠道账号绑定冲突 | 刷新后重试 |
| 42214 | 智能体未启用 | 先启用智能体 |
| 42215 | 渠道账号未启用 | 先启用渠道账号；解绑不受限 |
| 42216 | 模型不可用 | 启用模型 / 通道或更换模型 |

**调用示例（绑定平台账号到代码助手）**：

```text
PUT /api/admin/ai/channel-accounts/1/agent-binding
```

```json
{ "agentId": 1, "bound": true }
```

**调用示例（解绑）**：

```json
{ "bound": false }
```

**返回示例**：

```json
{ "code": 0, "msg": "", "data": null }
```

## 三、错误码与消息词条

### 3.1 新增错误码

| 响应码 | ErrorCode 枚举 | messages.properties | messages_zh_CN.properties |
|--------|----------------|---------------------|---------------------------|
| 40010 | `CHANNEL_TYPE_INVALID` | Channel type is not supported | 渠道类型不支持 |
| 40011 | `CHANNEL_CREDENTIAL_INVALID` | Channel credential is invalid | 渠道凭证不合法 |
| 40409 | `CHANNEL_ACCOUNT_NOT_FOUND` | Channel account not found | 渠道账号不存在 |
| 40909 | `CHANNEL_ACCOUNT_KEY_EXISTS` | Channel account key already exists | 同类型下账号标识已存在 |
| 42215 | `CHANNEL_ACCOUNT_NOT_AVAILABLE` | Channel account is not enabled | 渠道账号未启用 |
| 42227 | `CHANNEL_ACCOUNT_BOUND` | Channel account is bound to an agent | 渠道账号已被智能体绑定 |
| 42228 | `CHANNEL_ACCOUNT_BUILT_IN_PROTECTED` | Built-in channel account is read-only | 平台内置账号只读 |
| 50003 | `CHANNEL_CREDENTIAL_CIPHER_ERROR` | Channel credential cipher error | 渠道凭证加解密失败 |

消息 key 与 `ErrorCode` 枚举名一一对应；`{0}` 由服务端填充。

### 3.2 复用错误码

| 响应码 | ErrorCode 枚举 | 中文消息 | 使用场景 |
|--------|----------------|----------|----------|
| 40001 | `PARAM_INVALID` | 参数校验失败：{0} | 字段长度、枚举、分页、扩展参数 |
| 40101 | `NOT_LOGGED_IN` | 未登录或登录凭证无效 | 未登录 |
| 40102 | `LOGIN_EXPIRED` | 登录已过期 | 凭证过期 |
| 40103 | `LOGIN_FAILED` | 账号或密码错误 | 登录失败 |
| 40104 | `ACCOUNT_DISABLED` | 账号已被禁用 | 账号停用 |
| 40105 | `TOKEN_REVOKED` | 登录已失效，请重新登录 | 凭证吊销 |
| 40301 | `NO_PERMISSION` | 无权限 | 非管理员 |
| 40406 | `AGENT_NOT_FOUND` | 智能体不存在 | 绑定智能体 |
| 40908 | `AGENT_BINDING_CONFLICT` | 渠道账号绑定冲突，请刷新后重试 | 并发改绑 |
| 42214 | `AGENT_NOT_AVAILABLE` | 智能体未启用 | 绑定智能体 |
| 42216 | `AGENT_MODEL_UNAVAILABLE` | 智能体绑定的模型不可用 | 绑定智能体 |
| 50000 | `SYSTEM_BUSY` | 系统繁忙，请稍后重试 | 未预期异常 |

## 四、接口与模型使用的对应关系

| 接口 / 运行时能力 | 直接读取 | 校验与内部依赖 | 影响的模型 / 关系 |
|-------------------|----------|----------------|------------------|
| 类型目录 | `ChannelTypeCatalog` | 无 | 不写 |
| 分页查询 | `ai_channel_account` 摘要列 | `ChannelAccountReferenceChecker.countActiveByChannelAccountIds`、`ChannelAccountBindingLookup.findBoundAgents` | 不写 |
| 详情 | `ai_channel_account` 详情列 | `ChannelAccountReferenceChecker.countActiveByChannelAccountId`、`ChannelAccountBindingLookup.findBoundAgents` | 不写 |
| 新建 | 请求体 | `ChannelTypeCatalog`、`ChannelCredentialCodec`、`SecretCipher`、唯一索引 | 插入 `ai_channel_account` |
| 编辑 | 请求体 + 现有行 | 同上；先锁账号行 | 更新 `ai_channel_account` |
| 启停 | `ai_channel_account.status` | 平台账号保护 | 更新 `ai_channel_account.status` |
| 删除 | `ai_channel_account` | 平台保护 + 绑定计数 | 逻辑删除 `ai_channel_account` |
| 绑定智能体 | `ai_channel_account` | 账号存在 / 启用校验；`ChannelAccountBindingCommand.bind` / `unbind` | 智能体模块写 `ai_agent_binding` |
| 智能体运行时 | `ai_channel_account` | `ChannelAccountCatalog.checkAvailable` | 只读，产出 `AgentSpec` |

字段映射：

| 输出字段 | 来源 |
|----------|------|
| `ChannelAccountVO.channelType` | `ai_channel_account.channel_type` |
| `ChannelAccountVO.accountKey` | `ai_channel_account.account_key` |
| `ChannelAccountVO.displayName` | `ai_channel_account.display_name` |
| `ChannelAccountVO.status` | `ai_channel_account.status` |
| `ChannelAccountVO.sort` | `ai_channel_account.sort` |
| `ChannelAccountVO.builtIn` / `manageable` | `ChannelTypeCatalog` 描述符 |
| `ChannelAccountVO.credentialConfigured` | `credential_cipher` 是否非空 |
| `ChannelAccountVO.extParams` | `ext_params` 解码 |
| `ChannelAccountVO.bound` | `ChannelAccountReferenceChecker` 计数 |
| `ChannelAccountVO.boundAgentId` / `boundAgentName` | `ChannelAccountBindingLookup.findBoundAgents` |
| `ChannelAccountVO.createTime` / `updateTime` | 审计字段 |
