/**
 * Returns `target` only if it is a path on this site, otherwise `fallback`.
 * Guards the ?redirect= query of the login page against open redirects
 * such as "//evil.com", "https://evil.com" or "/\evil.com".
 */
export function safeRedirect(target, fallback = '/') {
  if (typeof target !== 'string' || !target.startsWith('/') || target.startsWith('//') || target.includes('\\')) {
    return fallback
  }
  try {
    const url = new URL(target, window.location.origin)
    if (url.origin !== window.location.origin) return fallback
    return url.pathname + url.search + url.hash
  } catch {
    return fallback
  }
}
