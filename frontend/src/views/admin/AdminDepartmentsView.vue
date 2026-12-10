<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useAdminStore } from '@/stores/admin'
import { useCatalogStore } from '@/stores/catalog'

const admin = useAdminStore()
const catalog = useCatalogStore()

const form = reactive({ name: '', description: '' })
const fieldErrors = ref({})
const error = ref('')
const notice = ref('')
const saving = ref(false)

async function submit() {
  error.value = ''
  notice.value = ''
  fieldErrors.value = {}
  saving.value = true
  try {
    const created = await admin.createDepartment({
      name: form.name.trim(),
      description: form.description.trim() || null,
    })
    form.name = ''
    form.description = ''
    notice.value = `"${created.name}" bölümü eklendi.`
  } catch (e) {
    error.value = e.message
    fieldErrors.value = e.fieldErrors ?? {}
  } finally {
    saving.value = false
  }
}

onMounted(() => catalog.load({ force: true }).catch((e) => { error.value = e.message }))
</script>

<template>
  <div class="stack">
    <p v-if="notice" class="alert alert-success" role="status">{{ notice }}</p>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>

    <form class="card stack" novalidate @submit.prevent="submit">
      <h2>Yeni bölüm</h2>
      <div class="fields-2">
        <div class="field">
          <label for="dep-name">Ad</label>
          <input id="dep-name" v-model="form.name" maxlength="100" required />
          <p v-if="fieldErrors.name" class="field-error">{{ fieldErrors.name }}</p>
        </div>
        <div class="field">
          <label for="dep-desc">Açıklama (isteğe bağlı)</label>
          <input id="dep-desc" v-model="form.description" maxlength="500" />
          <p v-if="fieldErrors.description" class="field-error">{{ fieldErrors.description }}</p>
        </div>
      </div>
      <div>
        <button class="btn" type="submit" :disabled="saving || !form.name.trim()">
          {{ saving ? 'Kaydediliyor…' : 'Bölüm ekle' }}
        </button>
      </div>
    </form>

    <div class="card">
      <h2>Bölümler</h2>
      <p v-if="!catalog.loaded" class="muted">Yükleniyor…</p>
      <p v-else-if="catalog.departments.length === 0" class="muted">Henüz bölüm yok.</p>
      <ul v-else class="list">
        <li v-for="d in catalog.departments" :key="d.id">
          <strong>{{ d.name }}</strong>
          <div v-if="d.description" class="muted small">{{ d.description }}</div>
        </li>
      </ul>
    </div>
  </div>
</template>
