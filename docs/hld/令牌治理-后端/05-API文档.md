# 接口设计文档：搭一下 · 令牌治理-后端

## 变更日志

| 版本 | 日期 | 作者 | 变更内容 |
|------|------|------|----------|
| 1.26.1207.41 | 2026-12-07 | leimu-hue | 初始版本：令牌改 Cookie 下发、新增续期入口、登录失败限流、新增 2 个错误码 |

## 一、接口清单

### 1.1 统一鉴权方式

| 项 | 口径 |
|----|------|
| 主用载体 | 访问令牌由服务端写入 HttpOnly Cookie（`dx_access`），浏览器同源请求自动携带，页面脚本不可读 |
| 兼容载体 | 服务端按「先 Cookie、后请求头」顺序解析；请求头 `Authorization: Bearer <accessToken>` 保留，供命令行、集成测试与后续第三方客户端使用 |
| 匿名接口 | `/api/auth/register`、`/api/auth/login`、`/api/auth/refresh`、`/api/auth/logout`、`/api/files/avatars/{filename}` |
| 跨站校验 | 所有写请求（POST/PUT/PATCH/DELETE）必须回传请求头 `X-XSRF-TOKEN`，取值来自服务端下发的 `XSRF-TOKEN` Cookie；缺失或不匹配返回 HTTP 403 |
| 会话无状态 | 服务端不保存会话；登录态由访问令牌承载，续期由刷新令牌承载 |

Cookie 约定（服务端下发，前端只读校验值、不读令牌值）：

| Cookie 名 | 内容 | Path | HttpOnly | SameSite | Secure | Max-Age |
|-----------|------|------|----------|----------|--------|---------|
| dx_access | 访问令牌（JWT，含 `typ=access`） | `/` | 是 | Lax | 生产 true | 900 秒 |
| dx_refresh | 刷新令牌（32 字节随机数，URL 安全 Base64） | `/api/auth` | 是 | Lax | 生产 true | 2592000 秒（30 天） |
| XSRF-TOKEN | 跨站校验值 | `/` | 否 | Lax | 生产 true | 会话级（不下发 Max-Age） |

说明：

1. `dx_refresh` 路径限定为 `/api/auth`，只在认证入口四个接口上携带，业务接口与静态资源不会收到该 Cookie。
2. `Secure` 由配置项 `dayixia.auth.cookie-secure` 控制，生产启用；本地以 `http://` 调试时关闭，否则浏览器直接丢弃 Cookie。
3. 前端不解析任何 Cookie 内容；唯一读取项为 `XSRF-TOKEN`，仅用于复制到请求头。

### 1.2 统一返回结构

与用户模块一致，成功统一 HTTP 200：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码，0 表示成功，非 0 见 1.3 |
| msg | string | 提示信息（国际化文案，成功时为空串） |
| data | object/null | 业务数据；本次四个认证接口的 `data` 均为用户资料，令牌不出现在响应体 |

令牌投递方式的破坏性变更：

| 项 | 变更前 | 变更后 |
|----|--------|--------|
| 令牌位置 | `data.accessToken`、`data.tokenType`、`data.expiresIn` | 响应头 `Set-Cookie` 三枚 |
| 前端持有 | 写入浏览器本地存储 | 不持有，浏览器自动携带 |
| 出参结构 | `data.user.*` 与令牌字段平铺 | 仅保留 `data.user.*`，包装层不变 |

### 1.3 全局响应码

本次新增 2 个码，其余沿用既有码表：

| 响应码 | HTTP 状态 | 说明 | 处理建议 |
|--------|----------|------|----------|
| 40106 | 401 | 续期凭据无效，请重新登录 | 清理登录态并跳转登录页，不重试续期 |
| 42901 | 429 | 登录尝试过于频繁，请稍后再试 | 提示用户稍后重试，不自动重试 |

沿用码中本次语义有变化的部分：

| 响应码 | HTTP 状态 | 本次口径 |
|--------|----------|----------|
| 40101 | 401 | 未携带访问令牌，或续期请求未携带刷新令牌 |
| 40102 | 401 | 访问令牌已过期（含 60 秒时钟偏移容忍后仍过期），前端据此发起续期 |
| 40105 | 401 | 令牌已被撤销（登出、改密、禁用、他人踢出），前端纳入失效集合并跳登录页 |
| 40301 | 403 | 跨站校验头缺失或不匹配时复用本码，不新增错误码；文案沿用「无权限」 |
| 50000 | 500 | 刷新令牌写入失败时返回 |

### 1.4 接口清单

| 模块 | 类型 | 接口 | 协议 | 鉴权 | 变更类型 | 用途与场景描述 |
|------|------|------|------|------|----------|---------------|
| 认证 | POST | /api/auth/register | HTTPS | 无需鉴权 | 出参变更 | 注册并自动登录，令牌改由 Cookie 下发 |
| 认证 | POST | /api/auth/login | HTTPS | 无需鉴权 | 出参变更 + 新增限流 | 登录签发双令牌，失败按账号与来源限流 |
| 认证 | POST | /api/auth/refresh | HTTPS | 无需鉴权（凭刷新 Cookie） | 新增 | 访问令牌到期后静默续期，轮换刷新令牌 |
| 认证 | POST | /api/auth/logout | HTTPS | 无需鉴权 | 出参不变 + 新增清理 | 撤销当前令牌族并清除 Cookie |
| 个人 / 管理端 | GET、PUT、POST | /api/user/**、/api/admin/** | HTTPS | 需登录 | 鉴权载体变更 | 入参出参与响应码全不变，令牌改由 Cookie 携带，字段定义见 `docs/hld/用户模块-后端/05-API文档.md` |

## 二、接口定义

### 2.1 注册

**接口名称**：用户注册（Cookie 化）

**描述**：以用户名、邮箱、密码创建账号，成功后自动登录。服务端签发访问令牌与刷新令牌并写入 Cookie，响应体只回用户资料。首次写请求前，客户端若尚无 `XSRF-TOKEN`，可从本次响应头取得。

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
| data.user.id | long | 用户 ID |
| data.user.username | string | 用户名 |
| data.user.email | string | 邮箱 |
| data.user.nickname | string | 昵称 |
| data.user.avatar | string | 头像 URL，空串表示未设置 |
| data.user.role | string | 角色：user / admin |

**响应头**：

| 响应头 | 说明 |
|--------|------|
| Set-Cookie: dx_access | 访问令牌，属性见表 1.1 |
| Set-Cookie: dx_refresh | 刷新令牌，Path 为 `/api/auth` |
| Set-Cookie: XSRF-TOKEN | 跨站校验值，前端后续写请求回传 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 直接进入平台，无需保存令牌 |
| 40001 | 参数校验失败 | 按提示修正用户名、邮箱或密码 |
| 40900 | 数据已存在，请检查后重试 | 避免重复提交 |
| 40901 | 用户名已存在 | 更换用户名 |
| 40902 | 邮箱已存在 | 更换邮箱 |
| 40301 | 跨站校验头缺失 | 由请求拦截器补齐后重试 |

**调用示例**：

```text
POST /api/auth/register
Content-Type: application/json

{"username":"dayixia_001","email":"dayixia@example.com","password":"abc12345"}
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "user": {
      "id": 1001,
      "username": "dayixia_001",
      "email": "dayixia@example.com",
      "nickname": "dayixia_001",
      "avatar": "",
      "role": "user"
    }
  }
}
```

### 2.2 登录

**接口名称**：用户登录（Cookie 化 + 失败限流）

**描述**：以用户名或邮箱登录。限流前置校验在密码比对之前执行：同一「账号 + 来源地址」在 15 分钟内失败达到 5 次即拒绝，不再校验密码；登录成功清零。成功后签发双令牌并写入 Cookie。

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
| account | string | 是 | 登录标识：用户名或邮箱，不超过 128 字符 |
| password | string | 是 | 密码，不超过 64 字符 |

**返回参数**：同 2.1，`data.user` 字段结构一致。

**响应头**：同 2.1，下发 `dx_access`、`dx_refresh`、`XSRF-TOKEN`。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 进入平台 |
| 40001 | 参数校验失败 | 修正输入 |
| 40103 | 账号或密码错误 | 重新输入；该次失败计入限流 |
| 40104 | 账号已被禁用 | 联系管理员；该次失败不计入限流 |
| 42901 | 登录尝试过于频繁 | 提示稍后再试，不自动重试 |
| 40301 | 跨站校验头缺失 | 补齐后重试 |

**调用示例**：

```text
POST /api/auth/login
Content-Type: application/json

{"account":"dayixia_001","password":"abc12345"}
```

**返回示例**：

```text
HTTP/1.1 200 OK
Set-Cookie: dx_access=eyJhbGciOi...; Path=/; HttpOnly; SameSite=Lax; Max-Age=900
Set-Cookie: dx_refresh=K7f2...; Path=/api/auth; HttpOnly; SameSite=Lax; Max-Age=2592000
Set-Cookie: XSRF-TOKEN=3f9a...; Path=/; SameSite=Lax
Content-Type: application/json

{"code":0,"msg":"","data":{"user":{"id":1001,"username":"dayixia_001","email":"dayixia@example.com","nickname":"dayixia_001","avatar":"","role":"user"}}}
```

### 2.3 续期

**接口名称**：刷新访问令牌

**描述**：访问令牌到期后由前端静默调用。刷新令牌取自 Cookie，请求体为空。服务端校验摘要与状态后作废旧令牌、同族签发新一对，并重写三枚 Cookie。若传入令牌已被作废，判定为重放，整族吊销并返回 40106。

**URI**：/api/auth/refresh

**协议**：HTTPS

**请求方法**：POST

**鉴权**：无需鉴权；凭 `dx_refresh` Cookie 识别会话

**请求参数（Query String）**：无

**请求体（Body）**：无

**请求体字段说明**：无请求体；来源信息（客户端地址、客户端标识）由服务端从请求上下文读取，不由调用方提交。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data.user.* | object | 用户资料，结构同 2.1 |

**响应头**：重写 `dx_access`、`dx_refresh`、`XSRF-TOKEN`，旧值即被浏览器替换。

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功 | 重放原请求 |
| 40101 | 未携带刷新令牌 | 清登录态并跳登录页 |
| 40106 | 续期凭据无效（摘要不存在、已过期、已作废） | 清登录态并跳登录页，不重试 |
| 40301 | 跨站校验头缺失 | 补齐后重试；续期请求本身不得递归续期 |

并发与重放约定：

| 场景 | 服务端行为 | 前端行为 |
|------|------------|----------|
| 多请求同时收到 40102 | 只有首个续期成功，其余按重放处理吊销整族，落败请求收到 40106 | 单飞机制合并为一次续期，其余请求等待同一结果，正常路径不会触发重放 |
| 续期请求自身返回 40106 | 不签发新令牌 | 停止续期，清登录态并跳转，禁止再次续期 |
| 刷新令牌已过期 | 标记 `EXPIRED` 后返回 40106 | 同上 |

**调用示例**：

```text
POST /api/auth/refresh
Cookie: dx_refresh=K7f2...
X-XSRF-TOKEN: 3f9a...
```

**返回示例**：

```text
HTTP/1.1 200 OK
Set-Cookie: dx_access=eyJhbGciOi...（新）; Path=/; HttpOnly; SameSite=Lax; Max-Age=900
Set-Cookie: dx_refresh=Q1mz...（新）; Path=/api/auth; HttpOnly; SameSite=Lax; Max-Age=2592000

{"code":0,"msg":"","data":{"user":{"id":1001,"username":"dayixia_001","email":"dayixia@example.com","nickname":"dayixia_001","avatar":"","role":"user"}}}
```

### 2.4 登出

**接口名称**：用户登出（整族撤销 + Cookie 清理）

**描述**：撤销当前访问令牌与 Cookie 中刷新令牌所属的整个令牌族，并清除三枚 Cookie。无令牌时幂等返回成功。前端收到成功响应后跳转登录页。

**URI**：/api/auth/logout

**协议**：HTTPS

**请求方法**：POST

**鉴权**：无需鉴权（携带有效凭证时执行撤销）

**请求参数（Query String）**：无

**请求体（Body）**：无

**请求体字段说明**：无。

**返回参数**：

| 属性 | 类型 | 说明 |
|------|------|------|
| code | long | 响应码 |
| msg | string | 提示信息 |
| data | null | 无业务数据 |

**响应头**：

| 响应头 | 说明 |
|--------|------|
| Set-Cookie: dx_access=; Max-Age=0; Path=/ | 清除访问令牌 |
| Set-Cookie: dx_refresh=; Max-Age=0; Path=/api/auth | 清除刷新令牌 |
| Set-Cookie: XSRF-TOKEN=; Max-Age=0; Path=/ | 清除校验值 |

**响应码说明**：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 0 | 成功（含未登录幂等） | 清本地登录态并跳登录页 |
| 40301 | 跨站校验头缺失 | 补齐后重试 |

**调用示例**：

```text
POST /api/auth/logout
Cookie: dx_access=eyJhbGciOi...; dx_refresh=Q1mz...
X-XSRF-TOKEN: 3f9a...
```

**返回示例**：

```text
HTTP/1.1 200 OK
Set-Cookie: dx_access=; Max-Age=0; Path=/
Set-Cookie: dx_refresh=; Max-Age=0; Path=/api/auth
Set-Cookie: XSRF-TOKEN=; Max-Age=0; Path=/

{"code":0,"msg":"","data":null}
```

### 2.5 既有业务接口的鉴权载体调整

**接口名称**：受保护业务接口（鉴权载体变更）

**描述**：`/api/user/**` 与 `/api/admin/**` 共 6 个接口的路径、请求参数、返回参数、响应码均不变，仅令牌来源由请求头改为 Cookie 优先。字段级定义不重复书写，见 `docs/hld/用户模块-后端/05-API文档.md`。本节只登记调用方需要感知的差异。

**URI**：/api/user/me、/api/user/password、/api/user/avatar、/api/admin/users、/api/admin/users/{id}/status

**协议**：HTTPS

**请求方法**：GET、PUT、POST

**鉴权**：需登录；服务端先读 `dx_access` Cookie，缺失时读 `Authorization` 请求头

**请求参数（Query String）**：不适用，各接口按原契约。

**请求体（Body）**：不适用，各接口按原契约。

**请求体字段说明**：不适用，各接口按原契约。

**返回参数**：不适用，各接口按原契约。

**响应码说明**（差异部分）：

| 响应码 | 说明 | 处理建议 |
|--------|------|----------|
| 40101 | 未携带令牌（Cookie 与请求头均无） | 跳登录页 |
| 40102 | 访问令牌过期 | 触发一次续期并重放原请求 |
| 40105 | 令牌已撤销 | 清登录态并跳登录页 |
| 40301 | 跨站校验头缺失（仅写请求） | 补齐后重试 |

**调用示例**：

```text
GET /api/user/me
Cookie: dx_access=eyJhbGciOi...

GET /api/user/me
Authorization: Bearer eyJhbGciOi...      （命令行、集成测试走请求头兜底）
```

**返回示例**：

```json
{
  "code": 0,
  "msg": "",
  "data": {
    "id": 1001,
    "username": "dayixia_001",
    "email": "dayixia@example.com",
    "nickname": "dayixia_001",
    "avatar": "/api/files/avatars/1001.png",
    "role": "user"
  }
}
```

说明：`/api/user/me` 的 `data` 为资料平铺结构（与登录返回的 `data.user` 同字段），包装差异由原契约决定，本次不改。
