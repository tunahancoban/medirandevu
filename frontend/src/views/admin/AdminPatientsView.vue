<script setup>
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import PagerNav from '@/components/PagerNav.vue'
import PatientFields from '@/components/PatientFields.vue'
import { useAdminStore } from '@/stores/admin'
import { BLOOD_TYPES, formatDate } from '@/utils/format'
import { formToPatient, patientToForm } from '@/utils/patientForm'

const admin = useAdminStore()

const query = ref('')
const loading = ref(false)
const error = ref('')
const notice = ref('')

const editingId = ref(null)
const form = ref(patientToForm(null))
const fieldErrors = ref({})
const saving = ref(false)

async function load(page = 0) {
  error.value = ''
  loading.value = true
  try {
    await admin.searchPatients({ q: query.value.trim() || null, page })
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function startEdit(p) {
  editingId.value = p.id
  form.value = patientToForm(p)
  fieldErrors.value = {}
  notice.value = ''
}

async function save(p) {
  error.value = ''
  fieldErrors.value = {}
  saving.value = true
  try {
    const updated = await admin.updatePatient(p.id, formToPatient(form.value))
    editingId.value = null
    notice.value = `${updated.firstName} ${updated.lastName} güncellendi.`
  } catch (e) {
    error.value = e.message
    fieldErrors.value = e.fieldErrors ?? {}
  } finally {
    saving.value = false
  }
}

onMounted(() => load())
</script>

<template>
  <div class="stack">
    <form class="row" role="search" @submit.prevent="load(0)">
      <div class="field grow">
        <label for="q" class="sr-only">Hasta ara</label>
        <input id="q" v-model="query" type="search" placeholder="Ad, soyad veya telefon" maxlength="100" />
      </div>
      <button class="btn" type="submit" :disabled="loading">Ara</button>
    </form>

    <p v-if="notice" class="alert alert-success" role="status">{{ notice }}</p>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>

    <div class="card table-wrap">
      <p v-if="loading" class="muted">Yükleniyor…</p>
      <p v-else-if="admin.patientPage.content.length === 0" class="muted">Hasta bulunamadı.</p>
      <template v-else>
        <table>
          <thead>
            <tr><th>Ad soyad</th><th>Telefon</th><th>Doğum tarihi</th><th>Kan grubu</th><th></th></tr>
          </thead>
          <tbody>
            <template v-for="p in admin.patientPage.content" :key="p.id">
              <tr v-if="editingId !== p.id">
                <td>{{ p.firstName }} {{ p.lastName }}</td>
                <td>{{ p.phone }}</td>
                <td>{{ formatDate(`${p.birthDate}T00:00:00`) }}</td>
                <td>{{ BLOOD_TYPES[p.bloodType] ?? '–' }}</td>
                <td class="actions">
                  <RouterLink class="btn btn-ghost btn-sm" :to="{ name: 'admin-appointments', query: { patientId: p.userId } }">
                    Randevuları
                  </RouterLink>
                  <button type="button" class="btn btn-ghost btn-sm" :disabled="editingId !== null" @click="startEdit(p)">
                    Düzenle
                  </button>
                </td>
              </tr>
              <tr v-else class="editing">
                <td colspan="5">
                  <form class="stack" novalidate @submit.prevent="save(p)">
                    <PatientFields v-model:form="form" :errors="fieldErrors" :id-prefix="`p${p.id}`" />
                    <div class="row">
                      <button class="btn btn-sm" type="submit" :disabled="saving">{{ saving ? 'Kaydediliyor…' : 'Kaydet' }}</button>
                      <button type="button" class="btn btn-ghost btn-sm" :disabled="saving" @click="editingId = null">Vazgeç</button>
                    </div>
                  </form>
                </td>
              </tr>
            </template>
          </tbody>
        </table>

        <PagerNav :page="admin.patientPage" noun="hasta" :disabled="loading" @go="load" />
      </template>
    </div>
  </div>
</template>
