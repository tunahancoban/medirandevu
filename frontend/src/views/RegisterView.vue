<script setup>
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const MIN_PASSWORD = 8

const auth = useAuthStore()
const router = useRouter()

const form = reactive({ email: '', password: '', confirm: '' })
const error = ref('')
const fieldErrors = ref({})
const submitting = ref(false)

const localErrors = computed(() => ({
  password: form.password && form.password.length < MIN_PASSWORD ? `Şifre en az ${MIN_PASSWORD} karakter olmalı.` : '',
  confirm: form.confirm && form.confirm !== form.password ? 'Şifreler eşleşmiyor.' : '',
}))

const canSubmit = computed(
  () => form.email && form.password.length >= MIN_PASSWORD && form.confirm === form.password && !submitting.value,
)

async function submit() {
  error.value = ''
  fieldErrors.value = {}
  submitting.value = true
  try {
    await auth.register(form.email.trim(), form.password)
    // New patients need a profile before they can book
    router.replace({ name: 'profile', query: { welcome: '1' } })
  } catch (e) {
    error.value = e.message
    fieldErrors.value = e.fieldErrors ?? {}
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <section class="card narrow stack">
    <h1>Hasta kaydı</h1>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>

    <form novalidate @submit.prevent="submit">
      <div class="field">
        <label for="email">E-posta</label>
        <input id="email" v-model="form.email" type="email" autocomplete="email" required />
        <p v-if="fieldErrors.email" class="field-error">{{ fieldErrors.email }}</p>
      </div>
      <div class="field">
        <label for="password">Şifre</label>
        <input id="password" v-model="form.password" type="password" autocomplete="new-password" required />
        <p v-if="localErrors.password || fieldErrors.password" class="field-error">
          {{ localErrors.password || fieldErrors.password }}
        </p>
      </div>
      <div class="field">
        <label for="confirm">Şifre (tekrar)</label>
        <input id="confirm" v-model="form.confirm" type="password" autocomplete="new-password" required />
        <p v-if="localErrors.confirm" class="field-error">{{ localErrors.confirm }}</p>
      </div>
      <div class="field">
        <button class="btn btn-block" type="submit" :disabled="!canSubmit">
          {{ submitting ? 'Kaydediliyor…' : 'Kayıt ol' }}
        </button>
      </div>
    </form>

    <p class="muted small">Zaten hesabınız var mı? <RouterLink :to="{ name: 'login' }">Giriş yapın</RouterLink></p>
  </section>
</template>
