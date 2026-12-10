import { fileURLToPath, URL } from 'node:url'
import process from 'node:process'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const GATEWAY = process.env.GATEWAY_URL ?? 'http://localhost:8080'

// Content-Security-Policy for `vite preview` (the production build). Everything, API included,
// is served from this origin, so nothing else is allowed. The dev server cannot use it,
// because Vite injects inline styles for hot reload.
const CSP = [
  "default-src 'self'",
  "script-src 'self'",
  "style-src 'self'",
  "img-src 'self' data:",
  "connect-src 'self'",
  "object-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join('; ')

const SECURITY_HEADERS = {
  'X-Content-Type-Options': 'nosniff',
  'Referrer-Policy': 'same-origin',
  'X-Frame-Options': 'DENY',
}

// /api goes to the gateway through the same origin as the page. That keeps the
// SameSite=Strict, HttpOnly access_token cookie working and needs no CORS on the backend.
const proxy = {
  '/api': { target: GATEWAY, changeOrigin: false },
}

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    strictPort: true,
    proxy,
    headers: SECURITY_HEADERS,
  },
  preview: {
    port: 4173,
    strictPort: true,
    proxy,
    headers: { ...SECURITY_HEADERS, 'Content-Security-Policy': CSP },
  },
  build: {
    sourcemap: false,
  },
})
