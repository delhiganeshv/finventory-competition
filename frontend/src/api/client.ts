const apiBase = '/api/v1'

export interface ProblemDetails {
  type?: string
  title?: string
  status: number
  detail?: string
  instance?: string
  code?: string
  errors?: { field: string; code: string }[]
}

export class ApiError extends Error {
  constructor(readonly problem: ProblemDetails) {
    super(problem.detail ?? problem.title ?? `Request failed (${problem.status}).`)
    this.name = 'ApiError'
  }
}

export class NetworkError extends Error {
  constructor(cause: unknown) {
    super('Unable to reach Finventory. Check your connection and try again.', { cause })
    this.name = 'NetworkError'
  }
}

type ApiOptions = Omit<RequestInit, 'credentials' | 'body'> & {
  json?: unknown
  body?: URLSearchParams | Blob
  download?: boolean
  sessionExpiry?: boolean
}

interface CsrfToken { headerName: string; token: string }
let sessionVersion = 0
let sessionExpired: (() => void) | undefined

export function onSessionExpired(handler: () => void) {
  sessionExpired = handler
}

export function sessionChanged() {
  sessionVersion++
}

export function fetchCsrfToken(signal?: AbortSignal) {
  return apiRequest<CsrfToken>('/auth/csrf', { signal, sessionExpiry: false, cache: 'no-store' })
}

export async function apiRequest<T = void>(path: `/${string}`, options: ApiOptions = {}): Promise<T> {
  const { json, body, download, sessionExpiry = true, ...init } = options
  const version = sessionVersion
  const method = (init.method ?? 'GET').toUpperCase()
  const headers = new Headers(init.headers)
  headers.set('Accept', download ? '*/*' : 'application/json, application/problem+json')
  if (json !== undefined) headers.set('Content-Type', 'application/json')

  // Fetch a token in the current session for every unsafe request. Never replay mutations.
  if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
    const csrf = await fetchCsrfToken(init.signal ?? undefined)
    if (version !== sessionVersion) throw new DOMException('Session changed.', 'AbortError')
    headers.set(csrf.headerName, csrf.token)
  }

  let response: Response
  let contents: string
  try {
    response = await fetch(apiBase + path, {
      ...init, method, headers, credentials: 'same-origin',
      body: json === undefined ? body : JSON.stringify(json),
    })
    if (response.status === 401 && sessionExpiry && version === sessionVersion) sessionExpired?.()
    if (response.ok && download) return await response.blob() as T
    contents = await response.text()
  } catch (error) {
    if (init.signal?.aborted || (error instanceof DOMException && error.name === 'AbortError')) throw error
    throw new NetworkError(error)
  }

  if (!response.ok) {
    let problem: ProblemDetails = { status: response.status }
    if (response.headers.get('Content-Type')?.includes('application/problem+json')) {
      try { problem = { ...JSON.parse(contents), status: response.status } } catch { /* Use status fallback. */ }
    }
    throw new ApiError(problem)
  }
  return (contents ? JSON.parse(contents) : undefined) as T
}
