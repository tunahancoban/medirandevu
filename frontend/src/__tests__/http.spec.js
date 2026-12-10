import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, onUnauthorized, request } from '@/api/http'

function jsonResponse(status, body, type = 'application/json') {
  return new Response(body === null ? null : JSON.stringify(body), {
    status,
    headers: body === null ? {} : { 'Content-Type': type },
  })
}

describe('request', () => {
  let fetchMock

  beforeEach(() => {
    fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    onUnauthorized(null)
  })
  afterEach(() => vi.unstubAllGlobals())

  it('sends same-origin requests with cookies and JSON, never an Authorization header', async () => {
    fetchMock.mockResolvedValue(jsonResponse(200, { ok: true }))

    await request('/api/appointments', { method: 'POST', body: { doctorId: 1 } })

    const [url, init] = fetchMock.mock.calls[0]
    expect(url.origin).toBe(window.location.origin)
    expect(url.pathname).toBe('/api/appointments')
    expect(init.credentials).toBe('same-origin')
    expect(init.headers['Content-Type']).toBe('application/json')
    expect(init.headers.Authorization).toBeUndefined()
    expect(init.body).toBe('{"doctorId":1}')
  })

  it.each(['https://evil.com/api/x', '//evil.com/api/x', '/other/path', 'api/x'])(
    'refuses non-/api/ path %s',
    async (path) => {
      await expect(request(path)).rejects.toThrow('Only /api/ paths')
      expect(fetchMock).not.toHaveBeenCalled()
    },
  )

  it('encodes query parameters and drops empty ones', async () => {
    fetchMock.mockResolvedValue(jsonResponse(200, []))

    await request('/api/doctors', { query: { departmentId: '1&role=ADMIN', empty: '', missing: null } })

    const url = fetchMock.mock.calls[0][0]
    expect(url.searchParams.get('departmentId')).toBe('1&role=ADMIN')
    expect(url.searchParams.has('role')).toBe(false)
    expect(url.searchParams.has('empty')).toBe(false)
    expect(url.searchParams.has('missing')).toBe(false)
  })

  it('turns a ProblemDetail body into an ApiError with field errors', async () => {
    fetchMock.mockResolvedValue(
      jsonResponse(
        400,
        { title: 'Validation failed', detail: 'İstek alanlarından bazıları geçersiz', errors: { phone: 'boş olamaz' } },
        'application/problem+json',
      ),
    )

    const error = await request('/api/patients/me', { method: 'POST', body: {} }).catch((e) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error.status).toBe(400)
    expect(error.message).toBe('İstek alanlarından bazıları geçersiz')
    expect(error.fieldErrors).toEqual({ phone: 'boş olamaz' })
  })

  it('uses a default message when the error has no body', async () => {
    fetchMock.mockResolvedValue(jsonResponse(503, null))
    await expect(request('/api/doctors')).rejects.toMatchObject({ status: 503, message: expect.stringContaining('Servis') })
  })

  it('reports a network failure as status 0', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))
    await expect(request('/api/doctors')).rejects.toMatchObject({ status: 0 })
  })

  it('calls the unauthorized handler on 401, unless the caller expects it', async () => {
    const handler = vi.fn()
    onUnauthorized(handler)
    fetchMock.mockResolvedValue(jsonResponse(401, null))

    await expect(request('/api/appointments/me')).rejects.toMatchObject({ status: 401 })
    expect(handler).toHaveBeenCalledTimes(1)

    await expect(request('/api/auth/me', { expect401: true })).rejects.toMatchObject({ status: 401 })
    expect(handler).toHaveBeenCalledTimes(1)
  })

  it('returns null for 204 No Content', async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 204 }))
    await expect(request('/api/auth/logout', { method: 'POST' })).resolves.toBeNull()
  })
})
