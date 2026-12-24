import './assets/main.css'

import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from './App.vue'
import router from './router'
import { onUnauthorized } from './api/http'
import { useAuthStore } from './stores/auth'
import { initTheme } from './utils/theme'

initTheme()

const app = createApp(App)
app.use(createPinia())
app.use(router)

// A 401 on a normal request means the cookie expired (the token lives 15 minutes):
// forget the user and send them to the login page, back to where they were afterwards.
onUnauthorized(() => {
  const auth = useAuthStore()
  const wasLoggedIn = auth.isAuthenticated
  auth.clearSession()
  const current = router.currentRoute.value
  if (current.name === 'login') return
  router.push({
    name: 'login',
    query: { redirect: current.fullPath, ...(wasLoggedIn ? { expired: '1' } : {}) },
  })
})

app.mount('#app')
