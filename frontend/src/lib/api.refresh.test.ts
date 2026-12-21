import { afterEach, describe, expect, it, vi } from 'vitest'
import { apiFetch, setAccessToken, setSessionClearedHandler } from './api'

describe('refresh coordination', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    setAccessToken(null)
    setSessionClearedHandler(null)
  })

  it('shares one refresh across parallel unauthorized requests', async () => {
    setAccessToken('expired')
    let refreshCalls = 0
    const fetchMock = vi.fn(async (input: RequestInfo, init?: RequestInit) => {
      const url = String(input)
      if (url.includes('/auth/refresh')) {
        refreshCalls += 1
        await new Promise((resolve) => setTimeout(resolve, 20))
        return new Response(JSON.stringify({
          success: true,
          data: { accessToken: 'fresh', tokenType: 'Bearer', expiresInSeconds: 900, user: {} },
          error: null,
        }), { status: 200 })
      }
      const auth = new Headers(init?.headers).get('Authorization')
      if (auth === 'Bearer expired') {
        return new Response(JSON.stringify({
          success: false,
          error: { code: 'UNAUTHORIZED', message: 'Authentication is required', fields: [] },
        }), { status: 401 })
      }
      return new Response(JSON.stringify({ success: true, data: { ok: true }, error: null }), { status: 200 })
    })
    vi.stubGlobal('fetch', fetchMock)

    const [first, second] = await Promise.all([
      apiFetch<{ ok: boolean }>('/company'),
      apiFetch<{ ok: boolean }>('/overview'),
    ])
    expect(first.ok).toBe(true)
    expect(second.ok).toBe(true)
    expect(refreshCalls).toBe(1)
  })

  it('clears the session when refresh fails and does not retry forever', async () => {
    setAccessToken('expired')
    const cleared = vi.fn()
    setSessionClearedHandler(cleared)
    const fetchMock = vi.fn(async (input: RequestInfo) => {
      const url = String(input)
      if (url.includes('/auth/refresh')) {
        return new Response(JSON.stringify({
          success: false,
          error: { code: 'UNAUTHORIZED', message: 'Refresh token is invalid', fields: [] },
        }), { status: 401 })
      }
      return new Response(JSON.stringify({
        success: false,
        error: { code: 'UNAUTHORIZED', message: 'Authentication is required', fields: [] },
      }), { status: 401 })
    })
    vi.stubGlobal('fetch', fetchMock)

    await expect(apiFetch('/company')).rejects.toThrow('Authentication is required')
    expect(cleared).toHaveBeenCalledTimes(1)
    expect(fetchMock.mock.calls.filter(([url]) => String(url).includes('/auth/refresh'))).toHaveLength(1)
    expect(fetchMock.mock.calls.filter(([url]) => String(url).includes('/company'))).toHaveLength(1)
  })
})
