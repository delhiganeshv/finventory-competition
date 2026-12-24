import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError, apiRequest, NetworkError, onSessionExpired, sessionChanged } from '../src/api/client'

function json(data: unknown, status = 200, type = 'application/json') {
  return new Response(JSON.stringify(data), { status, headers: { 'Content-Type': type } })
}

afterEach(() => vi.unstubAllGlobals())

describe('API client', () => {
  it('uses same-origin credentials, JSON and a fresh CSRF token for each mutation', async () => {
    const fetch = vi.fn()
      .mockResolvedValueOnce(json({ headerName: 'X-CSRF-TOKEN', token: 'first' }))
      .mockResolvedValueOnce(json({ id: 1 }, 201))
      .mockResolvedValueOnce(json({ headerName: 'X-CSRF-TOKEN', token: 'second' }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
    vi.stubGlobal('fetch', fetch)
    expect(await apiRequest('/accounts', { method: 'POST', json: { name: 'Test' } })).toEqual({ id: 1 })
    expect(await apiRequest('/accounts/1', { method: 'DELETE' })).toBeUndefined()
    expect(fetch.mock.calls.map(call => call[0])).toEqual(['/api/v1/auth/csrf', '/api/v1/accounts', '/api/v1/auth/csrf', '/api/v1/accounts/1'])
    expect(fetch.mock.calls[1][1]).toMatchObject({ credentials: 'same-origin', body: '{"name":"Test"}' })
    expect(fetch.mock.calls[1][1].headers.get('Content-Type')).toBe('application/json')
    expect(fetch.mock.calls[1][1].headers.get('X-CSRF-TOKEN')).toBe('first')
    expect(fetch.mock.calls[3][1].headers.get('X-CSRF-TOKEN')).toBe('second')
  })

  it('preserves Problem Details, avoids mutation retries and signals current 401 responses', async () => {
    const problem = { status: 403, code: 'ACCESS_DENIED', detail: 'Denied', errors: [{ field: 'name', code: 'INVALID_VALUE' }] }
    const fetch = vi.fn()
      .mockResolvedValueOnce(json({ headerName: 'X-CSRF-TOKEN', token: 'test' }))
      .mockResolvedValueOnce(json(problem, 403, 'application/problem+json'))
      .mockResolvedValueOnce(json({ code: 'AUTHENTICATION_REQUIRED' }, 401, 'application/problem+json'))
    vi.stubGlobal('fetch', fetch)
    const expired = vi.fn()
    onSessionExpired(expired)
    await expect(apiRequest('/accounts', { method: 'POST', json: {} })).rejects.toMatchObject({ problem })
    expect(fetch).toHaveBeenCalledTimes(2)
    expect(expired).not.toHaveBeenCalled()
    await expect(apiRequest('/users/me')).rejects.toBeInstanceOf(ApiError)
    expect(expired).toHaveBeenCalledOnce()
  })

  it('preserves cancellation, reports transport failures, and ignores stale-session 401s', async () => {
    const controller = new AbortController()
    const cancellation = new DOMException('Cancelled', 'AbortError')
    const fetch = vi.fn().mockRejectedValueOnce(cancellation).mockRejectedValueOnce(new TypeError('offline'))
    vi.stubGlobal('fetch', fetch)
    controller.abort()
    await expect(apiRequest('/users/me', { signal: controller.signal })).rejects.toBe(cancellation)
    await expect(apiRequest('/users/me')).rejects.toBeInstanceOf(NetworkError)
    const expired = vi.fn()
    onSessionExpired(expired)
    fetch.mockImplementationOnce(async () => {
      sessionChanged()
      return json({}, 401, 'application/problem+json')
    })
    await expect(apiRequest('/users/me')).rejects.toBeInstanceOf(ApiError)
    expect(expired).not.toHaveBeenCalled()
  })
})
