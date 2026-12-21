import { afterEach, describe, expect, it, vi } from 'vitest'
import { apiFetchBlob, setAccessToken } from './api'

describe('apiFetchBlob', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    setAccessToken(null)
  })

  it('refreshes an expired access token once and retries the logo download', async () => {
    setAccessToken('expired')
    const fetchMock = vi.fn(async (input: RequestInfo, init?: RequestInit) => {
      const url = String(input)
      if (url.includes('/auth/refresh')) {
        return new Response(JSON.stringify({
          success: true,
          data: { accessToken: 'fresh', tokenType: 'Bearer', expiresInSeconds: 900, user: {} },
          error: null,
        }), { status: 200 })
      }
      const auth = new Headers(init?.headers).get('Authorization')
      if (url.includes('/company/logo') && auth === 'Bearer expired') {
        return new Response('unauthorized', { status: 401 })
      }
      return new Response('logo', { status: 200 })
    })
    vi.stubGlobal('fetch', fetchMock)

    const blob = await apiFetchBlob('/company/logo')
    expect(await blob.text()).toBe('logo')
    expect(fetchMock.mock.calls.filter(([url]) => String(url).includes('/auth/refresh'))).toHaveLength(1)
    expect(fetchMock.mock.calls.filter(([url]) => String(url).includes('/company/logo'))).toHaveLength(2)
  })
})
