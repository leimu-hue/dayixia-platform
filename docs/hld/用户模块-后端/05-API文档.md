# 接口设计文档：搭一下 · 用户模块-后端

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1203.2 | 2026-12-03 | leimu-hue | 初始版本 |

## 一、接口清单

**统一鉴权方式**：除注册、登录外，均需在请求头携带 `Authorization: Bearer <accessToken>`；管理端接口额外要求管理员角色。

**统一返回结构**：成功统一返回 HTTP 200；错误按语义返回对应 HTTP 状态码（见全局响应码表），body 仍为统一结构。

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码，0 表示成功，非 0 见全局响应码表 |
| msg | string | 提示信息（国际化文案，成功时为空串） |
| data | object/array/null | 业务数据 |

**全局响应码**：

| 响应码 | HTTP 状态 | 说明 | 处理建议 |
|--------|----------|------|----------|
| 0 | 200 | 成功 | - |
| 40001 | 400 | 参数校验失败 | 按提示修正参数 |
| 40101 | 401 | 未登录或登录凭证无效 | 跳转登录页 |
| 40102 | 401 | 登录已过期 | 跳转登录页重新登录 |
| 40103 | 401 | 用户名或密码错误 | 重新输入 |
| 40104 | 401 | 账号已被禁用 | 联系管理员 |
| 40301 | 403 | 无权限 | 返回首页或提示无权限 |
| 40302 | 403 | 不能操作自己 | 更换操作对象 |
| 40401 | 404 | 用户不存在 | 刷新后重试 |
| 40901 | 409 | 用户名已存在 | 更换用户名 |
| 42201 | 422 | 原密码错误 | 重新输入原密码 |
| 50000 | 500 | 系统繁忙，请稍后重试 | 稍后重试 |

| 模块 | 类型 | 接口 | 协议 | 鉴权 | 用途与场景描述 |
|------|------|------|------|------|---------------|
| 认证 | POST | /api/auth/register | HTTPS | 无需鉴权 | 用户名+密码注册，注册成功自动登录 |
| 认证 | POST | /api/auth/login | HTTPS | 无需鉴权 | 登录并签发访问令牌 |
| 认证 | POST | /api/auth/logout | HTTPS | 需登录 | 登出，客户端丢弃令牌 |
| 个人 | GET | /api/user/me | HTTPS | 需登录 | 查询当前登录用户信息 |
| 个人 | PUT | /api/user/me | HTTPS | 需登录 | 修改昵称与头像 |
| 个人 | PUT | /api/user/password | HTTPS | 需登录 | 修改密码 |
| 管理端 | GET | /api/admin/users | HTTPS | 需管理员 | 分页查询用户列表 |
| 管理端 | PUT | /api/admin/users/{id}/status | HTTPS | 需管理员 | 启用/禁用账号 |

## 二、接口定义

### 2.1 注册

**接口名称**：用户注册

**描述**：用户以用户名与密码创建账号。用户名全局唯一（含已注销账号）；注册成功即签发访问令牌，用户可直接进入平台。

**URI**：/api/auth/register

**协议**：HTTPS

**请求方法**：POST

**鉴权**：无需鉴权

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "username": "dayixia_001",
  "password": "abc12345"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| username | string | 是 | 用户名，3–32 位，仅字母/数字/下划线 |
| password | string | 是 | 密码，8–64 位，至少含字母与数字 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data.accessToken | string | 访问令牌 |
| data.tokenType | string | 令牌类型，固定 "Bearer" |
| data.expiresIn | long | 有效期（秒） |
| data.user.id | long | 用户 ID |
| data.user.username | string | 用户名 |
| data.user.nickname | string | 昵称 |
| data.user.avatar | string | 头像 URL，空串表示未设置 |
| data.user.role | string | 角色：user / admin |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 保存令牌，进入平台 |
| 40001 | 参数校验失败 | 按提示修正用户名或密码 |
| 40901 | 用户名已存在 | 更换用户名 |

**调用示例**：

```text
POST /api/auth/register
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "tokenType": "Bearer",
    "expiresIn": 7200,
    "user": {
      "id": 1,
      "username": "dayixia_001",
      "nickname": "",
      "avatar": "",
      "role": "user"
    }
  }
}
```

### 2.2 登录

**接口名称**：用户登录

**描述**：以用户名与密码登录，成功后签发访问令牌。用户名不存在与密码错误合并为同一提示，防止账号枚举。

**URI**：/api/auth/login

**协议**：HTTPS

**请求方法**：POST

**鉴权**：无需鉴权

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "username": "dayixia_001",
  "password": "abc12345"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| username | string | 是 | 用户名 |
| password | string | 是 | 密码 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data.accessToken | string | 访问令牌 |
| data.tokenType | string | 令牌类型，固定 "Bearer" |
| data.expiresIn | long | 有效期（秒） |
| data.user.id | long | 用户 ID |
| data.user.username | string | 用户名 |
| data.user.nickname | string | 昵称 |
| data.user.avatar | string | 头像 URL |
| data.user.role | string | 角色：user / admin |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 保存令牌，进入平台 |
| 40001 | 参数校验失败 | 按提示修正 |
| 40103 | 用户名或密码错误 | 重新输入 |
| 40104 | 账号已被禁用 | 联系管理员 |

**调用示例**：

```text
POST /api/auth/login
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "tokenType": "Bearer",
    "expiresIn": 7200,
    "user": {
      "id": 1,
      "username": "dayixia_001",
      "nickname": "小搭",
      "avatar": "https://cdn.example.com/avatar/1.png",
      "role": "user"
    }
  }
}
```

### 2.3 登出

**接口名称**：用户登出

**描述**：用户主动退出登录。令牌为无状态凭证，服务端不维护会话，客户端收到成功响应后丢弃令牌即可。

**URI**：/api/auth/logout

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需登录（Bearer）

**请求参数（Query String）**：无

**请求体（Body）**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 无业务数据 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 前端清除本地令牌并跳转登录页 |
| 40101 | 未登录或登录凭证无效 | 直接跳转登录页 |

**调用示例**：

```text
POST /api/auth/logout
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

### 2.4 查询当前用户信息

**接口名称**：查询当前登录用户信息

**描述**：查询当前登录用户的基本信息，用于前端渲染登录态（头部用户卡片、权限判断）。

**URI**：/api/user/me

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需登录（Bearer）

**请求参数（Query String）**：无

**请求体（Body）**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data.id | long | 用户 ID |
| data.username | string | 用户名 |
| data.nickname | string | 昵称 |
| data.avatar | string | 头像 URL |
| data.role | string | 角色：user / admin |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40101 | 未登录或登录凭证无效 | 跳转登录页 |
| 40102 | 登录已过期 | 跳转登录页 |
| 40401 | 用户不存在 | 刷新后重试 |

**调用示例**：

```text
GET /api/user/me
Authorization: Bearer <accessToken>
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 1,
    "username": "dayixia_001",
    "nickname": "小搭",
    "avatar": "https://cdn.example.com/avatar/1.png",
    "role": "user"
  }
}
```

### 2.5 修改个人资料

**接口名称**：修改个人资料

**描述**：当前登录用户修改昵称与头像；修改后立即生效并刷新缓存。

**URI**：/api/user/me

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需登录（Bearer）

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "nickname": "小搭",
  "avatar": "https://cdn.example.com/avatar/1.png"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| nickname | string | 是 | 昵称，1–32 个字符 |
| avatar | string | 是 | 头像 URL，不超过 255 字符，可传空串表示清空 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | object | 更新后的用户信息，结构同 2.4 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 刷新用户信息展示 |
| 40001 | 参数校验失败 | 按提示修正 |
| 40101 / 40102 | 未登录 / 登录已过期 | 跳转登录页 |
| 40401 | 用户不存在 | 刷新后重试 |

**调用示例**：

```text
PUT /api/user/me
Authorization: Bearer <accessToken>
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 1,
    "username": "dayixia_001",
    "nickname": "小搭",
    "avatar": "https://cdn.example.com/avatar/1.png",
    "role": "user"
  }
}
```

### 2.6 修改密码

**接口名称**：修改密码

**描述**：当前登录用户校验原密码后设置新密码。新密码即时生效；修改后建议前端引导重新登录。

**URI**：/api/user/password

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需登录（Bearer）

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "oldPassword": "abc12345",
  "newPassword": "xyz67890"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| oldPassword | string | 是 | 原密码 |
| newPassword | string | 是 | 新密码，8–64 位，至少含字母与数字 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 无业务数据 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 提示修改成功 |
| 40001 | 参数校验失败 | 按提示修正新密码格式 |
| 40101 / 40102 | 未登录 / 登录已过期 | 跳转登录页 |
| 42201 | 原密码错误 | 重新输入原密码 |

**调用示例**：

```text
PUT /api/user/password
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

### 2.7 用户列表查询

**接口名称**：管理端用户列表查询

**描述**：管理员分页查询平台用户，支持按用户名关键字与账号状态筛选，按创建时间倒序返回。

**URI**：/api/admin/users

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员角色（Bearer）

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| page | int | 否 | 页码，默认 1，小于 1 按 1 处理 | 1 |
| size | int | 否 | 页大小，默认 10，最大 100 | 10 |
| keyword | string | 否 | 用户名关键字（前缀匹配） | dayixia |
| status | int | 否 | 账号状态筛选：0-禁用，1-正常；不传查全部 | 1 |

**请求体（Body）**：无

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data.total | long | 总条数 |
| data.page | int | 当前页码 |
| data.size | int | 当前页大小 |
| data.list[].id | long | 用户 ID |
| data.list[].username | string | 用户名 |
| data.list[].nickname | string | 昵称 |
| data.list[].avatar | string | 头像 URL |
| data.list[].role | string | 角色：user / admin |
| data.list[].status | int | 状态：0-禁用，1-正常 |
| data.list[].lastLoginTime | string | 最近登录时间，格式 yyyy-MM-dd HH:mm:ss |
| data.list[].createTime | string | 创建时间，格式 yyyy-MM-dd HH:mm:ss |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | - |
| 40001 | 参数校验失败 | 修正筛选参数 |
| 40101 / 40102 | 未登录 / 登录已过期 | 跳转登录页 |
| 40301 | 无权限（非管理员） | 返回首页 |

**调用示例**：

```text
GET /api/admin/users?page=1&size=10&keyword=dayixia&status=1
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
        "username": "dayixia_001",
        "nickname": "小搭",
        "avatar": "https://cdn.example.com/avatar/1.png",
        "role": "user",
        "status": 1,
        "lastLoginTime": "2026-12-03 10:00:00",
        "createTime": "2026-12-03 09:00:00"
      }
    ]
  }
}
```

### 2.8 启用 / 禁用账号

**接口名称**：管理端启用/禁用账号

**描述**：管理员调整账号状态。禁用后该账号无法登录；管理员不能操作自己。

**URI**：/api/admin/users/{id}/status

**协议**：HTTPS

**请求方法**：PUT

**鉴权**：需管理员角色（Bearer）

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| id | long | 是 | 目标用户 ID | 2 |

**请求体（Body）**：

```json
{
  "status": 0
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| status | int | 是 | 目标状态：0-禁用，1-正常 |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 无业务数据 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 刷新列表 |
| 40001 | 参数校验失败 | status 仅允许 0 或 1 |
| 40101 / 40102 | 未登录 / 登录已过期 | 跳转登录页 |
| 40301 | 无权限（非管理员） | 返回首页 |
| 40302 | 不能操作自己 | 更换操作对象 |
| 40401 | 用户不存在 | 刷新列表后重试 |

**调用示例**：

```text
PUT /api/admin/users/2/status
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
