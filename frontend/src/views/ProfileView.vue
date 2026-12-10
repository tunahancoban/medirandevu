<script setup>
import { onMounted, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import PatientFields from '@/components/PatientFields.vue'
import { usePatientStore } from '@/stores/patient'
import { formToPatient, patientToForm } from '@/utils/patientForm'

const patient = usePatientStore()
const route = useRoute()

const form = ref(patientToForm(null))
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const fieldErrors = ref({})
const saved = ref(false)

async function submit() {
  error.value = ''
  fieldErrors.value = {}
  saved.value = false
  saving.value = true
  try {
    form.value = patientToForm(await patient.save(formToPatient(form.value)))
    saved.value = true
  } catch (e) {
    error.value = e.message
    fieldErrors.value = e.fieldErrors ?? {}
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  try {
    form.value = patientToForm(await patient.load())
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <section class="card stack medium">
    <h1>Hasta profilim</h1>
    <p v-if="loading" class="muted">Yükleniyor…</p>

    <template v-else>
      <p v-if="!patient.hasProfile" class="alert alert-info">
        {{ route.query.welcome ? 'Kaydınız tamamlandı. ' : '' }}Randevu alabilmek için profil bilgilerinizi girin.
      </p>
      <p v-if="saved" class="alert alert-success" role="status">
        Profiliniz kaydedildi. <RouterLink :to="{ name: 'doctors' }">Randevu almak için doktor seçin.</RouterLink>
      </p>
      <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>

      <form novalidate @submit.prevent="submit">
        <PatientFields v-model:form="form" :errors="fieldErrors" />
        <div class="field">
          <button class="btn" type="submit" :disabled="saving">
            {{ saving ? 'Kaydediliyor…' : patient.hasProfile ? 'Güncelle' : 'Profili oluştur' }}
          </button>
        </div>
      </form>
    </template>
  </section>
</template>
