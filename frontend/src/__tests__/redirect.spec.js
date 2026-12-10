import { describe, expect, it } from 'vitest'
import { safeRedirect } from '@/utils/redirect'

describe('safeRedirect', () => {
  it.each(['/appointments', '/doctors/3?x=1', '/profile#top'])('keeps internal path %s', (path) => {
    expect(safeRedirect(path, '/')).toBe(path)
  })

  it.each([
    'https://evil.com',
    '//evil.com',
    '/\\evil.com',
    '\\\\evil.com',
    'javascript:alert(1)',
    'evil.com',
    '',
    undefined,
    ['/appointments'],
  ])('falls back for unsafe value %s', (value) => {
    expect(safeRedirect(value, '/home')).toBe('/home')
  })
})
