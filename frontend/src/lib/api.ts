import type { ApiResponse, TokenResponse } from './types'

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? '/api/v1'

let accessToken: string | null = null
let refreshPromise: Promise<string | null> | null = null
let sessionClearedHandler: (() => void) | null = null

export function setAccessToken(token: string | null) {
  accessToken = token
}

export function setSessionClearedHandler(handler: (() => void) | null) {
  sessionClearedHandler = handler
}

function clearAuthenticatedSession() {
  setAccessToken(null)
  sessionClearedHandler?.()
}

export function getAccessToken() {
  return accessToken
}

export class ApiClientError extends Error {
  status: number
  code: string
  fields: { field: string; message: string }[]

  constructor(status: number, code: string, message: string, fields: { field: string; message: string }[] = []) {
    super(message)
    this.status = status
    this.code = code
    this.fields = fields
  }
}

async function parseResponse<T>(response: Response): Promise<T> {
  const text = await response.text()
  let payload: ApiResponse<T> | null = null
  try {
    payload = text ? (JSON.parse(text) as ApiResponse<T>) : null
  } catch {
    throw new ApiClientError(response.status, 'REQUEST_FAILED', 'The server returned an unexpected response')
  }
  if (!response.ok || !payload?.success) {
    throw new ApiClientError(
      response.status,
      payload?.error?.code ?? 'REQUEST_FAILED',
      payload?.error?.message ?? 'Request failed',
      payload?.error?.fields ?? [],
    )
  }
  return payload.data
}

async function refreshAccessToken(): Promise<string | null> {
  if (!refreshPromise) {
    refreshPromise = fetch(`${API_BASE}/auth/refresh`, {
      method: 'POST',
      credentials: 'include',
    })
      .then(async (response) => {
        if (!response.ok) {
          clearAuthenticatedSession()
          return null
        }
        const data = await parseResponse<TokenResponse>(response)
        setAccessToken(data.accessToken)
        return data.accessToken
      })
      .catch(() => {
        clearAuthenticatedSession()
        return null
      })
      .finally(() => {
        refreshPromise = null
      })
  }
  return refreshPromise
}

function authorizedHeaders(init?: HeadersInit, body?: BodyInit | null) {
  const headers = new Headers(init)
  if (!(body instanceof FormData) && !headers.has('Content-Type') && body) {
    headers.set('Content-Type', 'application/json')
  }
  if (accessToken) {
    headers.set('Authorization', `Bearer ${accessToken}`)
  }
  return headers
}

export async function apiFetch<T>(path: string, init: RequestInit = {}, retry = true): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers: authorizedHeaders(init.headers, init.body ?? null),
    credentials: 'include',
  })
  if (response.status === 401 && retry && !path.startsWith('/auth/login') && !path.startsWith('/auth/refresh')) {
    const next = await refreshAccessToken()
    if (next) {
      return apiFetch<T>(path, init, false)
    }
  }
  return parseResponse<T>(response)
}

export async function apiFetchPage<T>(path: string, init: RequestInit = {}, retry = true): Promise<{
  data: T
  meta: { page: number; size: number; totalElements: number; totalPages: number } | null
}> {
  const response = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers: authorizedHeaders(init.headers, init.body ?? null),
    credentials: 'include',
  })
  if (response.status === 401 && retry && !path.startsWith('/auth/login') && !path.startsWith('/auth/refresh')) {
    const next = await refreshAccessToken()
    if (next) {
      return apiFetchPage<T>(path, init, false)
    }
  }
  const text = await response.text()
  let payload: ApiResponse<T> | null = null
  try {
    payload = text ? (JSON.parse(text) as ApiResponse<T>) : null
  } catch {
    throw new ApiClientError(response.status, 'REQUEST_FAILED', 'The server returned an unexpected response')
  }
  if (!response.ok || !payload?.success) {
    throw new ApiClientError(
      response.status,
      payload?.error?.code ?? 'REQUEST_FAILED',
      payload?.error?.message ?? 'Request failed',
      payload?.error?.fields ?? [],
    )
  }
  return { data: payload.data, meta: payload.meta ?? null }
}

export async function apiFetchBlob(path: string, retry = true): Promise<Blob> {
  const response = await fetch(`${API_BASE}${path}`, {
    headers: authorizedHeaders(),
    credentials: 'include',
  })
  if (response.status === 401 && retry && !path.startsWith('/auth/login') && !path.startsWith('/auth/refresh')) {
    const next = await refreshAccessToken()
    if (next) {
      return apiFetchBlob(path, false)
    }
  }
  if (!response.ok) {
    throw new ApiClientError(response.status, 'REQUEST_FAILED', 'Unable to load file')
  }
  return response.blob()
}

export function apiUpload<T>(path: string, body: FormData, onProgress?: (percent: number) => void, retry = true): Promise<T> {
  return new Promise((resolve, reject) => {
    const request = new XMLHttpRequest()
    request.open('POST', `${API_BASE}${path}`)
    request.withCredentials = true
    if (accessToken) {
      request.setRequestHeader('Authorization', `Bearer ${accessToken}`)
    }
    request.upload.onprogress = (event) => {
      if (event.lengthComputable && onProgress) {
        onProgress(Math.round((event.loaded / event.total) * 100))
      }
    }
    request.onload = async () => {
      if (request.status === 401 && retry) {
        const next = await refreshAccessToken()
        if (next) {
          try {
            resolve(await apiUpload<T>(path, body, onProgress, false))
          } catch (error) {
            reject(error)
          }
          return
        }
      }
      try {
        const payload = JSON.parse(request.responseText) as ApiResponse<T>
        if (request.status >= 400 || !payload.success) {
          reject(new ApiClientError(
            request.status,
            payload.error?.code ?? 'REQUEST_FAILED',
            payload.error?.message ?? 'Upload failed',
            payload.error?.fields ?? [],
          ))
          return
        }
        resolve(payload.data)
      } catch {
        reject(new ApiClientError(request.status, 'REQUEST_FAILED', 'The server returned an unexpected response'))
      }
    }
    request.onerror = () => reject(new ApiClientError(0, 'REQUEST_FAILED', 'Upload failed'))
    request.send(body)
  })
}

export { refreshAccessToken }
