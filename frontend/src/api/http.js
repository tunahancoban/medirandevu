/**
 * The only place that talks to the backend.
 *
 * Security notes:
 * - The JWT lives in an HttpOnly cookie set by auth-service. JavaScript never reads,
 *   stores or sends it by hand; the browser attaches it because requests are same-origin.
 * - Only relative /api/ paths are accepted, so a request (and the cookie) can never be
 *   sent to another origin by mistake.
 */

const DEFAULT_MESSAGES = {
  0: 'Sunucuya ulaşılamadı. Bağlantınızı kontrol edip tekrar deneyin.',
  400: 'İstek geçersiz.',
  401: 'Oturumunuz sona erdi. Lütfen tekrar giriş yapın.',
  403: 'Bu işlem için yetkiniz yok.',
  404: 'Aradığınız kayıt bulunamadı.',
  409: 'İşlem mevcut kayıtlarla çakışıyor.',
  503: 'Servis şu anda kullanılamıyor. Biraz sonra tekrar deneyin.',
}

export class ApiError extends Error {
  /**
   * @param {number} status HTTP status, 0 when the server could not be reached
   * @param {object|null} problem RFC 9457 body from the backend, if any
   */
  constructor(status, problem = null) {
    super(problem?.detail || DEFAULT_MESSAGES[status] || 'Beklenmeyen bir hata oluştu.')
    this.name = 'ApiError'
    this.status = status
    this.title = problem?.title ?? null
    // Field -> message map sent with 400 "Validation failed"
    this.fieldErrors = problem?.errors && typeof problem.errors === 'object' ? problem.errors : {}
  }
}

let unauthorizedHandler = null

/** Called on a 401 from any request that did not opt out, i.e. the session expired. */
export function onUnauthorized(handler) {
  unauthorizedHandler = handler
}

/**
 * @param {string} path  e.g. '/api/doctors/1'
 * @param {object} [options]
 * @param {string} [options.method]
 * @param {object} [options.body]   sent as JSON
 * @param {object} [options.query]  null/undefined values are left out
 * @param {boolean} [options.expect401] the caller handles 401 itself (login, session probe)
 */
export async function request(path, { method = 'GET', body, query, expect401 = false } = {}) {
  if (typeof path !== 'string' || !path.startsWith('/api/')) {
    throw new Error(`Only /api/ paths may be requested, got: ${path}`)
  }

  const url = new URL(path, window.location.origin)
  for (const [key, value] of Object.entries(query ?? {})) {
    if (value !== null && value !== undefined && value !== '') url.searchParams.set(key, String(value))
  }

  const init = {
    method,
    headers: { Accept: 'application/json' },
    credentials: 'same-origin',
    cache: 'no-store',
    redirect: 'error',
  }
  if (body !== undefined) {
    init.headers['Content-Type'] = 'application/json'
    init.body = JSON.stringify(body)
  }

  let response
  try {
    response = await fetch(url, init)
  } catch {
    throw new ApiError(0)
  }

  if (!response.ok) {
    if (response.status === 401 && !expect401 && unauthorizedHandler) unauthorizedHandler()
    throw new ApiError(response.status, await readJson(response))
  }
  return response.status === 204 ? null : readJson(response)
}

async function readJson(response) {
  const type = response.headers.get('content-type') ?? ''
  if (!type.includes('json')) return null
  try {
    return await response.json()
  } catch {
    return null
  }
}
