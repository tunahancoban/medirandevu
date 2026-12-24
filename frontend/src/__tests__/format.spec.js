import { describe, expect, it } from 'vitest'
import { idFromQuery } from '@/utils/format'

describe('idFromQuery', () => {
  it('reads a positive whole number', () => {
    expect(idFromQuery('7')).toBe(7)
  })

  it('gives null for anything else, so a hand-edited URL cannot break the filters', () => {
    for (const value of [undefined, null, '', 'abc', '0', '-3', '2.5', ['7', '8']]) {
      expect(idFromQuery(value)).toBeNull()
    }
  })
})
