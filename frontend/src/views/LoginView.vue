<script setup>
import { reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { homeFor } from '@/router'
import { safeRedirect } from '@/utils/redirect'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const form = reactive({ email: '', password: '' })
const error = ref('')
const submitting = ref(false)

async function submit() {
  error.value = ''
  submitting.value = true
  try {
    const user = await auth.login(form.email.trim(), form.password)
    const fallback = router.resolve(homeFor(user.role)).fullPath
    router.replace(safeRedirect(route.query.redirect, fallback))
  } catch (e) {
    error.value = e.status === 401 ? 'E-posta veya şifre hatalı.' : e.message
    form.password = ''
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <section class="card narrow stack">
    <h1>Giriş yap</h1>
    <p v-if="route.query.expired" class="alert alert-info">Oturumunuzun süresi doldu, lütfen tekrar giriş yapın.</p>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>

    <form novalidate @submit.prevent="submit">
      <div class="field">
        <label for="email">E-posta</label>
        <input id="email" v-model="form.email" type="email" autocomplete="username" required />
      </div>
      <div class="field">
        <label for="password">Şifre</label>
        <input id="password" v-model="form.password" type="password" autocomplete="current-password" required />
      </div>
      <div class="field">
        <button class="btn btn-block" type="submit" :disabled="submitting || !form.email || !form.password">
          {{ submitting ? 'Giriş yapılıyor…' : 'Giriş yap' }}
        </button>
      </div>
    </form>

    <p class="muted small">
      Hesabınız yok mu?
      <RouterLink :to="{ name: 'register', query: route.query.redirect ? { redirect: route.query.redirect } : {} }">
        Kayıt olun
      </RouterLink>
    </p>
  </section>
</template>
