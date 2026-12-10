<script setup>
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useAppointmentStore } from '@/stores/appointments'
import { useCatalogStore } from '@/stores/catalog'
import { doctorName, formatDateTime, statusLabel } from '@/utils/format'

const appointments = useAppointmentStore()
const catalog = useCatalogStore()
const error = ref('')
const cancellingId = ref(null)

const doctorOf = (a) => catalog.doctorsById.get(a.doctorId)

async function cancel(a) {
  if (!window.confirm(`${formatDateTime(a.start)} randevusunu iptal etmek istiyor musunuz?`)) return
  error.value = ''
  cancellingId.value = a.id
  try {
    await appointments.cancel(a.id)
  } catch (e) {
    error.value = e.message
  } finally {
    cancellingId.value = null
  }
}

onMounted(async () => {
  try {
    await appointments.load({ force: true })
    await catalog.ensureDoctors(appointments.items.map((a) => a.doctorId))
  } catch (e) {
    error.value = e.message
  }
})
</script>

<template>
  <section class="stack">
    <div class="row spread">
      <h1>Randevularım</h1>
      <RouterLink :to="{ name: 'doctors' }" class="btn">Yeni randevu</RouterLink>
    </div>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>
    <p v-if="!appointments.loaded && !error" class="muted">Yükleniyor…</p>

    <template v-if="appointments.loaded">
      <div class="card">
        <h2>Yaklaşan</h2>
        <p v-if="appointments.upcoming.length === 0" class="muted">Yaklaşan randevunuz yok.</p>
        <ul v-else class="list">
          <li v-for="a in appointments.upcoming" :key="a.id" class="row spread">
            <div>
              <strong>{{ formatDateTime(a.start) }}</strong>
              <div class="muted small">
                {{ doctorName(doctorOf(a)) || `Doktor #${a.doctorId}` }}
                <template v-if="doctorOf(a)"> · {{ doctorOf(a).departmentName }}</template>
              </div>
            </div>
            <button type="button" class="btn btn-danger" :disabled="cancellingId === a.id" @click="cancel(a)">
              {{ cancellingId === a.id ? 'İptal ediliyor…' : 'İptal et' }}
            </button>
          </li>
        </ul>
      </div>

      <div v-if="appointments.past.length" class="card">
        <h2>Geçmiş ve iptal edilenler</h2>
        <ul class="list">
          <li v-for="a in appointments.past" :key="a.id" class="row spread">
            <div>
              {{ formatDateTime(a.start) }}
              <div class="muted small">{{ doctorName(doctorOf(a)) || `Doktor #${a.doctorId}` }}</div>
            </div>
            <span class="badge" :class="a.status === 'CANCELLED' ? 'badge-cancelled' : 'badge-booked'">
              {{ statusLabel(a, 'PATIENT') }}
            </span>
          </li>
        </ul>
      </div>
    </template>
  </section>
</template>
