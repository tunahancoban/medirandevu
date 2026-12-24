import { beforeEach, describe, expect, it, vi } from 'vitest'

// A fresh module for every test: theme.js keeps its state in module-level refs
async function load() {
  vi.resetModules()
  return import('@/utils/theme')
}

let systemDark
let listeners

// In-memory localStorage: the test environment does not always provide one
function memoryStorage() {
  const data = new Map()
  return {
    getItem: (key) => (data.has(key) ? data.get(key) : null),
    setItem: (key, value) => data.set(key, String(value)),
    removeItem: (key) => data.delete(key),
    clear: () => data.clear(),
  }
}

beforeEach(() => {
  vi.stubGlobal('localStorage', memoryStorage())
  delete document.documentElement.dataset.theme
  systemDark = false
  listeners = []
  window.matchMedia = vi.fn(() => ({
    get matches() {
      return systemDark
    },
    addEventListener: (_type, fn) => listeners.push(fn),
  }))
})

// The operating system switches between light and dark
function systemChangesTo(dark) {
  systemDark = dark
  listeners.forEach((fn) => fn({ matches: dark }))
}

describe('theme', () => {
  it('follows the system setting when the user has not chosen', async () => {
    systemDark = true
    const { initTheme, theme } = await load()

    initTheme()

    expect(theme.value).toBe('dark')
    expect(document.documentElement.dataset.theme).toBe('dark')
  })

  it('a stored choice wins over the system setting', async () => {
    systemDark = true
    localStorage.setItem('theme', 'light')
    const { initTheme, theme } = await load()

    initTheme()

    expect(theme.value).toBe('light')
    expect(document.documentElement.dataset.theme).toBe('light')
  })

  it('toggling switches the theme and remembers the choice', async () => {
    const { initTheme, toggleTheme, theme } = await load()
    initTheme()

    toggleTheme()

    expect(theme.value).toBe('dark')
    expect(document.documentElement.dataset.theme).toBe('dark')
    expect(localStorage.getItem('theme')).toBe('dark')
  })

  it('keeps following the system until the user chooses', async () => {
    const { initTheme, toggleTheme, theme } = await load()
    initTheme()

    systemChangesTo(true)
    expect(theme.value).toBe('dark')

    toggleTheme() // the user picks light
    systemChangesTo(true)
    expect(theme.value).toBe('light')
  })

  it('ignores a broken stored value', async () => {
    localStorage.setItem('theme', 'purple')
    const { initTheme, theme } = await load()

    initTheme()

    expect(theme.value).toBe('light')
  })
})
