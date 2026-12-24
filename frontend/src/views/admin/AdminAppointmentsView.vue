<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import DoctorPicker from '@/components/DoctorPicker.vue'
import { useAdminStore } from '@/stores/admin'
import { useCatalogStore } from '@/stores/catalog'
import { usePatientDirectoryStore } from '@/stores/patientDirectory'
import { addDays, doctorName, formatDate, formatTime, idFromQuery, isoDate, statusLabel } from '@/utils/format'

const admin = useAdminStore()
const catalog = useCatalogStore()
const directory = usePatientDirectoryStore()
const route = useRoute()
const router = useRouter()

const today = isoDate()
// Coming from the Doctors or Patients tab: ?doctorId=7 / ?patientId=12 preselects the filter
const queryDoctor = idFromQuery(route.query.doctorId)
const filters = reactive({
  from: today,
  to: addDays(today, 30),
  doctor: null, // chosen in DoctorPicker; set from ?doctorId on mount
  status: '',
  patientId: idFromQuery(route.query.patientId),
})

const loading = ref(false)
const searched = ref(false)
const error = ref('')
const cancellingId = ref(null)

const doctorOf = (a) => catalog.doctorsById.get(a.doctorId)
const canCancel = (a) => a.status === 'BOOKED' && new Date(a.start) > new Date()
const rangeError = computed(() => (filters.from && filters.to && filters.to < filters.from ? 'Bitiş, başlangıçtan önce olamaz.' : ''))

async function search() {
  if (rangeError.value) return
  error.value = ''
  loading.value = true
  try {
    await admin.searchAppointments({
      from: filters.from || null,
      to: filters.to || null,
      doctorId: filters.doctor?.id ?? null,
      status: filters.status || null,
      patientId: filters.patientId,
    })
    searched.value = true
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

// Removes one filter from the URL and leaves the others
function dropQuery(key) {
  const query = { ...route.query }
  delete query[key]
  router.replace({ query })
}

function clearPatient() {
  filters.patientId = null
  dropQuery('patientId') // keeps ?doctorId if there is one
  search()
}

async function cancel(a) {
  const who = directory.nameOf(a.patientId)
  if (!window.confirm(`${who} – ${formatDate(a.start)} ${formatTime(a.start)} randevusu iptal edilsin mi?`)) return
  error.value = ''
  cancellingId.value = a.id
  try {
    await admin.cancelAppointment(a.id)
  } catch (e) {
    error.value = e.message
  } finally {
    cancellingId.value = null
  }
}

// Clearing the doctor in the picker also drops ?doctorId, so a reload does not bring it back
watch(
  () => filters.doctor,
  (doctor) => {
    if (!doctor && route.query.doctorId) dropQuery('doctorId')
  },
)

onMounted(async () => {
  try {
    if (filters.patientId) await directory.load([filters.patientId])
    // The picker shows the doctor's name, so fetch the doctor (from the cache when known)
    if (queryDoctor) filters.doctor = await catalog.doctor(queryDoctor)
  } catch (e) {
    error.value = e.message
  }
  search()
})
</script>

<template>
  <div class="stack">
    <form class="card filters" novalidate @submit.prevent="search">
      <div class="field">
        <label for="from">Başlangıç</label>
        <input id="from" v-model="filters.from" type="date" />
      </div>
      <div class="field">
        <label for="to">Bitiş</label>
        <input id="to" v-model="filters.to" type="date" :min="filters.from" />
      </div>
      <div class="field">
        <DoctorPicker v-model="filters.doctor" :search="admin.findDoctors" />
      </div>
      <div class="field">
        <label for="status">Durum</label>
        <select id="status" v-model="filters.status">
          <option value="">Tümü</option>
          <option value="BOOKED">Aktif</option>
          <option value="CANCELLED">İptal edilmiş</option>
        </select>
      </div>
      <div class="field">
        <button class="btn btn-block" type="submit" :disabled="loading || !!rangeError">Listele</button>
      </div>
    </form>

    <p v-if="filters.patientId">
      <span class="chip">
        Hasta: {{ directory.nameOf(filters.patientId) }}
        <button type="button" aria-label="Hasta filtresini kaldır" @click="clearPatient">×</button>
      </span>
    </p>
    <p v-if="rangeError" class="alert alert-error" role="alert">{{ rangeError }}</p>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>

    <div class="card">
      <p v-if="loading" class="muted">Yükleniyor…</p>
      <p v-else-if="searched && admin.appointments.length === 0" class="muted">Bu filtrelere uyan randevu yok.</p>
      <div v-else-if="searched" class="table-wrap">
        <p class="muted small">{{ admin.appointments.length }} randevu</p>
        <table>
          <thead>
            <tr><th>Tarih</th><th>Saat</th><th>Doktor</th><th>Hasta</th><th>Durum</th><th></th></tr>
          </thead>
          <tbody>
            <tr v-for="a in admin.appointments" :key="a.id">
              <td>{{ formatDate(a.start) }}</td>
              <td>{{ formatTime(a.start) }}–{{ formatTime(a.end) }}</td>
              <td>{{ doctorName(doctorOf(a)) || `Doktor #${a.doctorId}` }}</td>
              <td>{{ directory.nameOf(a.patientId) }}</td>
              <td>
                <span class="badge" :class="a.status === 'CANCELLED' ? 'badge-cancelled' : 'badge-booked'">
                  {{ statusLabel(a, 'ADMIN') }}
                </span>
              </td>
              <td class="actions">
                <button
                  v-if="canCancel(a)"
                  type="button"
                  class="btn btn-danger btn-sm"
                  :disabled="cancellingId === a.id"
                  @click="cancel(a)"
                >
                  İptal et
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>
