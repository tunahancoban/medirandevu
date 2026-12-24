import { ref } from 'vue'

/**
 * Light / dark theme. Without a choice of their own, users get their operating system's setting
 * (and follow it when it changes); the header button stores an explicit choice in localStorage.
 * public/theme-init.js applies the same rule before the first paint, so the page never flashes
 * light while loading; keep the two in step (same storage key, same attribute).
 */
export const THEME_KEY = 'theme'
const DARK_QUERY = '(prefers-color-scheme: dark)'

function stored() {
  try {
    const value = localStorage.getItem(THEME_KEY)
    return value === 'dark' || value === 'light' ? value : null
  } catch {
    return null // storage blocked (private mode, browser settings)
  }
}

function systemTheme() {
  return window.matchMedia?.(DARK_QUERY).matches ? 'dark' : 'light'
}

function apply(value) {
  document.documentElement.dataset.theme = value
}

/** The theme in use; reactive, for the header button. */
export const theme = ref('light')

/** Called once at start-up: applies the theme and follows the system setting while there is no choice. */
export function initTheme() {
  theme.value = stored() ?? systemTheme()
  apply(theme.value)
  window.matchMedia?.(DARK_QUERY).addEventListener?.('change', (e) => {
    if (stored()) return // the user's own choice wins
    theme.value = e.matches ? 'dark' : 'light'
    apply(theme.value)
  })
}

export function toggleTheme() {
  theme.value = theme.value === 'dark' ? 'light' : 'dark'
  apply(theme.value)
  try {
    localStorage.setItem(THEME_KEY, theme.value)
  } catch {
    /* the theme still changes, it is just not remembered */
  }
}
