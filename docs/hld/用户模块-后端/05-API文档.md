# 接口设计文档：搭一下 · 用户模块-后端

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1203.2 | 2026-12-03 | leimu-hue | 初始版本 |
| 1.26.1203.4 | 2026-12-03 | leimu-hue | 注册增加邮箱、登录改用户名或邮箱（account）；新增 2.9 上传头像与 2.10 获取头像文件；补充错误码 |
| 1.26.1206.35 | 2026-12-06 | leimu-hue | 登出改为无需鉴权：未登录幂等返回成功，携带有效令牌时撤销该凭证 |

## 一、接口清单

**统一鉴权方式**：除注册、登录、登出外，均需在请求头携带 `Authorization: Bearer <accessToken>`；管理端接口额外要求管理员角色。

> 令牌治理改造后：访问令牌改由 HttpOnly Cookie（`dx_access`）携带，请求头方式作为兼容路径保留；注册、登录、登出、续期的出入参与 Cookie 属性以 `docs/hld/令牌治理-后端/05-API文档.md` 为准，本文对应的字段表与示例为该改造之前的口径。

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
| 40900 | 409 | 数据已存在，请检查后重试 | 避免重复提交 |
| 40901 | 409 | 用户名已存在 | 更换用户名 |
| 40902 | 409 | 邮箱已存在 | 更换邮箱 |
| 42201 | 422 | 原密码错误 | 重新输入原密码 |
| 50000 | 500 | 系统繁忙，请稍后重试 | 稍后重试 |

| 模块 | 类型 | 接口 | 协议 | 鉴权 | 用途与场景描述 |
|------|------|------|------|------|---------------|
| 认证 | POST | /api/auth/register | HTTPS | 无需鉴权 | 用户名+邮箱+密码注册，注册成功自动登录 |
| 认证 | POST | /api/auth/login | HTTPS | 无需鉴权 | 用户名或邮箱+密码登录并签发访问令牌 |
| 认证 | POST | /api/auth/logout | HTTPS | 无需鉴权 | 撤销当前凭证，未登录时幂等返回成功；客户端丢弃令牌 |
| 个人 | GET | /api/user/me | HTTPS | 需登录 | 查询当前登录用户信息 |
| 个人 | PUT | /api/user/me | HTTPS | 需登录 | 修改昵称与头像 |
| 个人 | PUT | /api/user/password | HTTPS | 需登录 | 修改密码 |
| 个人 | POST | /api/user/avatar | HTTPS | 需登录 | 上传头像图片，返回访问 URL |
| 文件 | GET | /api/files/avatars/{filename} | HTTPS | 无需鉴权 | 读取头像图片文件 |
| 管理端 | GET | /api/admin/users | HTTPS | 需管理员 | 分页查询用户列表 |
| 管理端 | PUT | /api/admin/users/{id}/status | HTTPS | 需管理员 | 启用/禁用账号 |

## 二、接口定义

### 2.1 注册

**接口名称**：用户注册

**描述**：用户以用户名、邮箱与密码创建账号。用户名与邮箱均全局唯一（含已注销账号）；注册成功即签发访问令牌，用户可直接进入平台。

**URI**：/api/auth/register

**协议**：HTTPS

**请求方法**：POST

**鉴权**：无需鉴权

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "username": "dayixia_001",
  "email": "dayixia@example.com",
  "password": "abc12345"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| username | string | 是 | 用户名，3–32 位，仅字母/数字/下划线 |
| email | string | 是 | 邮箱，标准邮箱格式，不超过 128 字符，全局唯一 |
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
| data.user.email | string | 邮箱 |
| data.user.nickname | string | 昵称 |
| data.user.avatar | string | 头像 URL，空串表示未设置 |
| data.user.role | string | 角色：user / admin |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 保存令牌，进入平台 |
| 40001 | 参数校验失败 | 按提示修正用户名、邮箱或密码 |
| 40900 | 数据已存在，请检查后重试 | 避免重复提交 |
| 40901 | 用户名已存在 | 更换用户名 |
| 40902 | 邮箱已存在 | 更换邮箱 |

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
      "email": "dayixia@example.com",
      "nickname": "",
      "avatar": "",
      "role": "user"
    }
  }
}
```

### 2.2 登录

**接口名称**：用户登录

**描述**：以用户名或邮箱（account）与密码登录，成功后签发访问令牌。登录标识不存在与密码错误合并为同一提示，防止账号枚举。

**URI**：/api/auth/login

**协议**：HTTPS

**请求方法**：POST

**鉴权**：无需鉴权

**请求参数（Query String）**：无

**请求体（Body）**：

```json
{
  "account": "dayixia_001",
  "password": "abc12345"
}
```

**请求体字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| account | string | 是 | 登录标识：用户名或邮箱 |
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
| data.user.email | string | 邮箱 |
| data.user.nickname | string | 昵称 |
| data.user.avatar | string | 头像 URL |
| data.user.role | string | 角色：user / admin |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 保存令牌，进入平台 |
| 40001 | 参数校验失败 | 按提示修正 |
| 40103 | 账号或密码错误 | 重新输入 |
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
      "email": "dayixia@example.com",
      "nickname": "小搭",
      "avatar": "https://cdn.example.com/avatar/1.png",
      "role": "user"
    }
  }
}
```

### 2.3 登出

**接口名称**：用户登出

**描述**：用户主动退出登录。携带有效令牌时服务端撤销该凭证；未登录或令牌已失效时幂等返回成功，不视为错误。令牌为无状态凭证，服务端不维护会话，客户端收到成功响应后丢弃令牌即可。

**URI**：/api/auth/logout

**协议**：HTTPS

**请求方法**：POST

**鉴权**：无需鉴权（可选携带 Bearer 令牌，携带有效令牌时撤销该凭证）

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

**调用示例**：

```text
POST /api/auth/logout
Authorization: Bearer <accessToken>   # 可选：携带有效令牌时撤销该凭证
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
| data.email | string | 邮箱 |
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
| avatar | string | 是 | 头像 URL，不超过 255 字符，可传空串表示清空；可通过 2.9 上传获取 |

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

**描述**：管理员分页查询平台用户，支持按用户名或邮箱关键字与账号状态筛选，按创建时间倒序返回。

**URI**：/api/admin/users

**协议**：HTTPS

**请求方法**：GET

**鉴权**：需管理员角色（Bearer）

**请求参数（Query String）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| page | int | 否 | 页码，默认 1，小于 1 按 1 处理 | 1 |
| size | int | 否 | 页大小，默认 10，最大 100 | 10 |
| keyword | string | 否 | 用户名或邮箱关键字（前缀匹配） | dayixia |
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
| data.list[].email | string | 邮箱 |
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
        "email": "dayixia@example.com",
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

### 2.9 上传头像

**接口名称**：上传头像图片

**描述**：当前登录用户上传头像图片（jpg/png/webp，不超过 2MB），服务端保存后返回访问 URL。该 URL 随 2.5 修改个人资料写入头像字段后生效。

**URI**：/api/user/avatar

**协议**：HTTPS

**请求方法**：POST

**鉴权**：需登录（Bearer）

**请求参数（Query String）**：无

**请求体（Body）**：multipart/form-data

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| file | file | 是 | 头像图片文件，仅 jpg/png/webp，不超过 2MB |

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data.url | string | 头像访问 URL（形如 /api/files/avatars/{文件名}） |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 获取 URL 后随资料保存写入头像字段 |
| 40001 | 参数校验失败（文件为空） | 重新选择文件 |
| 40002 | 文件类型不支持 | 仅支持 jpg/png/webp |
| 40003 | 文件大小超过限制 | 压缩至 2MB 以内后重试 |
| 40101 / 40102 | 未登录 / 登录已过期 | 跳转登录页 |

**调用示例**：

```text
POST /api/user/avatar
Authorization: Bearer <accessToken>
Content-Type: multipart/form-data
（form 字段 file 携带图片二进制内容）
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "url": "/api/files/avatars/5f2a9c1e7b3d4a86.png"
  }
}
```

### 2.10 获取头像文件

**接口名称**：获取头像图片文件

**描述**：按文件名读取头像图片，供浏览器图片标签展示。无需鉴权（图片标签无法携带请求头）；文件名由服务端生成并经白名单校验，文件名非法与文件缺失统一按"文件不存在"处理。

**URI**：/api/files/avatars/{filename}

**协议**：HTTPS

**请求方法**：GET

**鉴权**：无需鉴权

**请求参数（Path）**：

| 参数名 | 类型 | 必填 | 说明 | 示例 |
|--------|------|------|------|------|
| filename | string | 是 | 头像文件名（上传接口返回 URL 的末段） | 5f2a9c1e7b3d4a86.png |

**请求体（Body）**：无

**返回参数**：成功返回图片二进制内容（Content-Type 按扩展名：image/jpeg、image/png、image/webp）；失败返回统一响应结构。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0（HTTP 200，body 为图片字节） | 成功 | - |
| 40402 | 文件不存在（含文件名非法） | 提示重新上传头像 |

**调用示例**：

```text
GET /api/files/avatars/5f2a9c1e7b3d4a86.png
```
