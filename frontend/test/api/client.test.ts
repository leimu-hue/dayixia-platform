import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

/**
 * 请求层行为测试：Cookie 凭据携带、跨站校验头注入、失效续期与请求重放。
 *
 * 令牌只存在于 HttpOnly Cookie，测试通过改写 document.cookie 模拟服务端下发的校验值。
 */

const CSRF_COOKIE = 'XSRF-TOKEN'

function jsonResponse(body: unknown): Response {
  return { json: async () => body } as Response
}

function clearCookies(): void {
  document.cookie = `${CSRF_COOKIE}=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/`
}

/** 重置模块级状态（续期单飞、登录态确认标记）后重新加载请求层 */
async function loadClient() {
  vi.resetModules()
  return await import('@/api/client')
}

beforeEach(() => {
  clearCookies()
  sessionStorage.clear()
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCookies()
  sessionStorage.clear()
})

describe('request', () => {
  it('访问令牌失效时续期一次并重放原请求', async () => {
    const calls: string[] = []
    const fetchMock = vi.fn(async (input: string) => {
      const url = String(input)
      calls.push(url)
      if (url.endsWith('/api/auth/refresh')) {
        return jsonResponse({ code: 0, msg: '', data: { user: { id: 1 } } })
      }
      return calls.filter((item) => item.endsWith('/api/user/me')).length === 1
        ? jsonResponse({ code: 40102, msg: '登录已过期', data: null })
        : jsonResponse({ code: 0, msg: '', data: { id: 1 } })
    })
    vi.stubGlobal('fetch', fetchMock)
    const { request } = await loadClient()

    await expect(request('/user/me')).resolves.toEqual({ id: 1 })
    expect(calls).toHaveLength(3)
    expect(calls[1]).toMatch(/\/api\/auth\/refresh$/)
  })

  it('并发失效共用同一次续期，其余请求等待同一结果', async () => {
    let refreshCount = 0
    let protectedCount = 0
    const fetchMock = vi.fn(async (input: string) => {
      const url = String(input)
      if (url.endsWith('/api/auth/refresh')) {
        refreshCount += 1
        return jsonResponse({ code: 0, msg: '', data: { user: { id: 1 } } })
      }
      protectedCount += 1
      return protectedCount <= 2
        ? jsonResponse({ code: 40101, msg: '未登录', data: null })
        : jsonResponse({ code: 0, msg: '', data: { url } })
    })
    vi.stubGlobal('fetch', fetchMock)
    const { request } = await loadClient()

    await Promise.all([request('/user/me'), request('/user/avatar')])

    expect(refreshCount).toBe(1)
  })

  it('续期失败时不重放原请求并抛出可展示异常', async () => {
    const fetchMock = vi.fn(async (input: string) => {
      const url = String(input)
      return url.endsWith('/api/auth/refresh')
        ? jsonResponse({ code: 40106, msg: '续期凭据无效，请重新登录', data: null })
        : jsonResponse({ code: 40101, msg: '未登录', data: null })
    })
    vi.stubGlobal('fetch', fetchMock)
    const { ApiError, request } = await loadClient()

    await expect(request('/user/me')).rejects.toBeInstanceOf(ApiError)
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it('启动探活失败时不跳登录页也不写入失效提示', async () => {
    let meCalls = 0
    const fetchMock = vi.fn(async (input: string) => {
      const url = String(input)
      if (url.endsWith('/api/auth/refresh')) {
        return jsonResponse({ code: 40106, msg: '续期凭据无效，请重新登录', data: null })
      }
      meCalls += 1
      return meCalls === 1
        ? jsonResponse({ code: 0, msg: '', data: { id: 1 } })
        : jsonResponse({ code: 40101, msg: '登录已过期', data: null })
    })
    vi.stubGlobal('fetch', fetchMock)
    const { ApiError, request } = await loadClient()

    await expect(request('/user/me')).resolves.toEqual({ id: 1 })
    await expect(
      request('/user/me', undefined, undefined, { suppressLoginRedirect: true }),
    ).rejects.toBeInstanceOf(ApiError)
    expect(sessionStorage.getItem('dayixia_login_notice')).toBeNull()
  })

  it('写请求携带同源凭据与跨站校验头', async () => {
    document.cookie = `${CSRF_COOKIE}=token-value; path=/`
    const fetchMock = vi.fn<(input: string, init?: RequestInit) => Promise<Response>>()
    fetchMock.mockResolvedValue(jsonResponse({ code: 0, msg: '', data: null }))
    vi.stubGlobal('fetch', fetchMock)
    const { request } = await loadClient()

    await request('/user/password', { method: 'PUT', body: JSON.stringify({}) })

    const init = fetchMock.mock.calls[0]?.[1]
    expect(init?.credentials).toBe('include')
    expect((init?.headers as Headers).get('X-XSRF-TOKEN')).toBe('token-value')
    expect((init?.headers as Headers).get('Content-Type')).toBe('application/json')
  })

  it('读请求不携带跨站校验头', async () => {
    document.cookie = `${CSRF_COOKIE}=token-value; path=/`
    const fetchMock = vi.fn<(input: string, init?: RequestInit) => Promise<Response>>()
    fetchMock.mockResolvedValue(jsonResponse({ code: 0, msg: '', data: null }))
    vi.stubGlobal('fetch', fetchMock)
    const { request } = await loadClient()

    await request('/user/me')

    const init = fetchMock.mock.calls[0]?.[1]
    expect((init?.headers as Headers).has('X-XSRF-TOKEN')).toBe(false)
  })

  it('业务失败直接抛错，不触发续期', async () => {
    const fetchMock = vi.fn(async () => jsonResponse({ code: 40901, msg: '用户名已存在', data: null }))
    vi.stubGlobal('fetch', fetchMock)
    const { request } = await loadClient()

    await expect(request('/auth/register', { method: 'POST' })).rejects.toMatchObject({
      code: 40901,
      message: '用户名已存在',
    })
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('支持按请求覆盖超时时间', async () => {
    const timeoutSpy = vi.spyOn(AbortSignal, 'timeout')
    const fetchMock = vi.fn(async () => jsonResponse({ code: 0, msg: '', data: {} }))
    vi.stubGlobal('fetch', fetchMock)
    const { request } = await loadClient()

    await request('/admin/ai/skills/import/remote', { method: 'POST' }, 180_000)

    expect(timeoutSpy).toHaveBeenCalledWith(180_000)
  })

  it('未指定超时时使用默认值', async () => {
    const timeoutSpy = vi.spyOn(AbortSignal, 'timeout')
    const fetchMock = vi.fn(async () => jsonResponse({ code: 0, msg: '', data: {} }))
    vi.stubGlobal('fetch', fetchMock)
    const { request } = await loadClient()

    await request('/user/me')

    expect(timeoutSpy).toHaveBeenCalledWith(15_000)
  })

  it('超时信号触发时映射为超时错误', async () => {
    const fetchMock = vi.fn(async () => {
      throw new DOMException('The operation timed out', 'TimeoutError')
    })
    vi.stubGlobal('fetch', fetchMock)
    const { request } = await loadClient()

    await expect(request('/user/me')).rejects.toMatchObject({
      code: -1,
      message: '请求超时，请稍后重试',
    })
  })
})
