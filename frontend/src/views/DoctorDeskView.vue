<script setup>
import { onMounted, ref, watch } from 'vue'
import { useDoctorDeskStore } from '@/stores/doctorDesk'
import { usePatientDirectoryStore } from '@/stores/patientDirectory'
import { doctorName, formatDate, formatTime, isoDate, statusLabel } from '@/utils/format'

const desk = useDoctorDeskStore()
const directory = usePatientDirectoryStore()
const date = ref(isoDate())
const loading = ref(false)
const error = ref('')

const cancellingId = ref(null)
const notice = ref('')
const canCancel = (a) => a.status === 'BOOKED' && new Date(a.start) > new Date()

async function cancel(a) {
  const who = directory.nameOf(a.patientId)
  if (!window.confirm(`${who} – ${formatDate(a.start)} ${formatTime(a.start)} randevusu iptal edilsin mi? Hasta bunu Randevularım sayfasında görür.`)) return
  error.value = ''
  notice.value = ''
  cancellingId.value = a.id
  try {
    await desk.cancelAppointment(a.id)
    notice.value = `${who} adlı hastanın ${formatTime(a.start)} randevusu iptal edildi.`
  } catch (e) {
    error.value = e.message
  } finally {
    cancellingId.value = null
  }
}

async function load() {
  error.value = ''
  loading.value = true
  try {
    await desk.loadAppointments(date.value)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

watch(date, load)

onMounted(async () => {
  try {
    await desk.loadDoctor()
  } catch (e) {
    error.value = e.status === 404 ? 'Hesabınıza bağlı bir doktor profili yok. Yöneticiyle iletişime geçin.' : e.message
    return
  }
  load()
})
</script>

<template>
  <section class="stack">
    <div>
      <h1>Randevu takvimim</h1>
      <p v-if="desk.doctor" class="muted">{{ doctorName(desk.doctor) }} · {{ desk.doctor.departmentName }}</p>
    </div>

    <div class="row">
      <div class="field w-date">
        <label for="date">Gün</label>
        <input id="date" v-model="date" type="date" />
      </div>
      <button type="button" class="btn btn-ghost self-end" @click="date = ''">
        Tüm yaklaşanlar
      </button>
    </div>

    <p v-if="notice" class="alert alert-success" role="status">{{ notice }}</p>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>
    <p v-if="loading" class="muted">Yükleniyor…</p>

    <div v-else-if="desk.doctor" class="card">
      <h2>{{ date ? formatDate(`${date}T00:00:00`) : 'Yaklaşan randevular' }}</h2>
      <p v-if="desk.appointments.length === 0" class="muted">Randevu yok.</p>
      <ul v-else class="list">
        <li v-for="a in desk.appointments" :key="a.id" class="row spread">
          <div>
            <strong>{{ formatTime(a.start) }} – {{ formatTime(a.end) }}</strong>
            <span v-if="!date" class="muted small"> · {{ formatDate(a.start) }}</span>
            <div class="muted small">{{ directory.nameOf(a.patientId) }}</div>
          </div>
          <div class="row">
            <span class="badge" :class="a.status === 'CANCELLED' ? 'badge-cancelled' : 'badge-booked'">
              {{ statusLabel(a, 'DOCTOR') }}
            </span>
            <button
              v-if="canCancel(a)"
              type="button"
              class="btn btn-danger btn-sm"
              :disabled="cancellingId === a.id"
              @click="cancel(a)"
            >
              {{ cancellingId === a.id ? 'İptal ediliyor…' : 'İptal et' }}
            </button>
          </div>
        </li>
      </ul>
    </div>
  </section>
</template>
