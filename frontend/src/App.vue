<script setup>
import { ref } from 'vue'
import { RouterLink, RouterView, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { ROLES } from '@/utils/format'
import { theme, toggleTheme } from '@/utils/theme'

const auth = useAuthStore()
const router = useRouter()
const loggingOut = ref(false)

async function logout() {
  loggingOut.value = true
  try {
    await auth.logout()
  } finally {
    loggingOut.value = false
    router.push({ name: 'home' })
  }
}
</script>

<template>
  <header class="topbar">
    <div class="container topbar-inner">
      <RouterLink to="/" class="brand">MediRandevu</RouterLink>

      <nav class="nav" aria-label="Ana menü">
        <RouterLink :to="{ name: 'doctors' }">Doktorlar</RouterLink>
        <template v-if="auth.hasRole('PATIENT')">
          <RouterLink :to="{ name: 'my-appointments' }">Randevularım</RouterLink>
          <RouterLink :to="{ name: 'profile' }">Profilim</RouterLink>
        </template>
        <template v-if="auth.hasRole('DOCTOR')">
          <RouterLink :to="{ name: 'doctor-desk' }">Randevularım</RouterLink>
          <RouterLink :to="{ name: 'doctor-schedule' }">Çalışma Saatlerim</RouterLink>
        </template>
        <RouterLink v-if="auth.hasRole('ADMIN')" to="/admin" :class="{ 'router-link-exact-active': $route.path.startsWith('/admin') }">
          Yönetim
        </RouterLink>
      </nav>

      <div class="session">
        <!-- Order: who is logged in, then the theme button, then the account buttons -->
        <span v-if="auth.isAuthenticated" class="muted small">{{ auth.user.email }} · {{ ROLES[auth.role] ?? auth.role }}</span>
        <button
          type="button"
          class="btn btn-ghost theme-toggle"
          :aria-label="theme === 'dark' ? 'Açık temaya geç' : 'Koyu temaya geç'"
          :title="theme === 'dark' ? 'Açık tema' : 'Koyu tema'"
          @click="toggleTheme"
        >
          <span aria-hidden="true">{{ theme === 'dark' ? '☀' : '☾' }}</span>
        </button>
        <template v-if="auth.isAuthenticated">
          <RouterLink :to="{ name: 'account' }" class="btn btn-ghost">Hesap</RouterLink>
          <button type="button" class="btn btn-ghost" :disabled="loggingOut" @click="logout">Çıkış</button>
        </template>
        <template v-else-if="auth.ready">
          <RouterLink :to="{ name: 'login' }" class="btn btn-ghost">Giriş</RouterLink>
          <RouterLink :to="{ name: 'register' }" class="btn">Kayıt ol</RouterLink>
        </template>
      </div>
    </div>
  </header>

  <main class="container page">
    <RouterView />
  </main>
</template>
