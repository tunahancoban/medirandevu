<script setup>
import { computed, reactive, ref } from 'vue'
import { useAuthStore } from '@/stores/auth'

// Same rule as the registration form (the backend accepts 6+, the UI asks for more)
const MIN_PASSWORD = 8

const auth = useAuthStore()

const form = reactive({
  email: auth.user?.email ?? '',
  newPassword: '',
  confirm: '',
  currentPassword: '',
})
const error = ref('')
const fieldErrors = ref({})
const saving = ref(false)
const saved = ref(false)

const emailChanged = computed(() => form.email.trim().toLowerCase() !== (auth.user?.email ?? ''))
const passwordChanged = computed(() => form.newPassword.length > 0)

const localErrors = computed(() => ({
  newPassword:
    form.newPassword && form.newPassword.length < MIN_PASSWORD ? `Şifre en az ${MIN_PASSWORD} karakter olmalı.` : '',
  confirm: form.confirm && form.confirm !== form.newPassword ? 'Şifreler eşleşmiyor.' : '',
}))

const canSubmit = computed(
  () =>
    (emailChanged.value || passwordChanged.value) &&
    form.email.trim() !== '' &&
    form.currentPassword !== '' &&
    (!passwordChanged.value || (form.newPassword.length >= MIN_PASSWORD && form.confirm === form.newPassword)) &&
    !saving.value,
)

async function submit() {
  error.value = ''
  fieldErrors.value = {}
  saved.value = false
  saving.value = true
  try {
    const user = await auth.updateAccount({
      email: emailChanged.value ? form.email.trim() : null,
      newPassword: passwordChanged.value ? form.newPassword : null,
      currentPassword: form.currentPassword,
    })
    // Passwords never stay in the form after a successful save
    Object.assign(form, { email: user.email, newPassword: '', confirm: '', currentPassword: '' })
    saved.value = true
  } catch (e) {
    error.value = e.message
    fieldErrors.value = e.fieldErrors ?? {}
    form.currentPassword = ''
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <section class="card narrow stack">
    <h1>Hesap ayarları</h1>
    <p class="muted small">E-posta adresinizi veya şifrenizi değiştirebilirsiniz. Değişiklik için mevcut şifreniz gerekir.</p>

    <p v-if="saved" class="alert alert-success" role="status">Hesap bilgileriniz güncellendi.</p>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>

    <form novalidate @submit.prevent="submit">
      <div class="field">
        <label for="email">E-posta</label>
        <input id="email" v-model="form.email" type="email" autocomplete="email" required />
        <p v-if="fieldErrors.email" class="field-error">{{ fieldErrors.email }}</p>
      </div>

      <div class="field">
        <label for="newPassword">Yeni şifre <span class="muted small">(değiştirmeyecekseniz boş bırakın)</span></label>
        <input id="newPassword" v-model="form.newPassword" type="password" autocomplete="new-password" />
        <p v-if="localErrors.newPassword || fieldErrors.newPassword" class="field-error">
          {{ localErrors.newPassword || fieldErrors.newPassword }}
        </p>
      </div>
      <div v-if="passwordChanged" class="field">
        <label for="confirm">Yeni şifre (tekrar)</label>
        <input id="confirm" v-model="form.confirm" type="password" autocomplete="new-password" />
        <p v-if="localErrors.confirm" class="field-error">{{ localErrors.confirm }}</p>
      </div>

      <div class="field">
        <label for="currentPassword">Mevcut şifre</label>
        <input id="currentPassword" v-model="form.currentPassword" type="password" autocomplete="current-password" required />
        <p v-if="fieldErrors.currentPassword" class="field-error">{{ fieldErrors.currentPassword }}</p>
      </div>

      <div class="field">
        <button class="btn btn-block" type="submit" :disabled="!canSubmit">
          {{ saving ? 'Kaydediliyor…' : 'Kaydet' }}
        </button>
      </div>
    </form>
  </section>
</template>
