<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { appointmentApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { useCatalogStore } from '@/stores/catalog'
import { usePatientStore } from '@/stores/patient'
import { useAppointmentStore } from '@/stores/appointments'
import { addDays, doctorName, formatDateTime, formatTime, isoDate } from '@/utils/format'

const BOOKING_WINDOW_DAYS = 60

const props = defineProps({ id: { type: Number, required: true } })

const auth = useAuthStore()
const catalog = useCatalogStore()
const patient = usePatientStore()
const appointments = useAppointmentStore()
const route = useRoute()

const doctor = ref(null)
const loadError = ref('')

const today = isoDate()
const lastDay = addDays(today, BOOKING_WINDOW_DAYS)
const date = ref(today)
const slots = ref([])
const slotsLoading = ref(false)
const slotsError = ref('')
const selected = ref(null)

const booking = ref(false)
const bookError = ref('')
const booked = ref(null)

const isPatient = computed(() => auth.hasRole('PATIENT'))
const canBook = computed(() => isPatient.value && patient.hasProfile)

async function loadSlots() {
  selected.value = null
  slots.value = []
  slotsError.value = ''
  if (!date.value || date.value < today || date.value > lastDay) {
    slotsError.value = `Bugünden itibaren ${BOOKING_WINDOW_DAYS} gün içinde bir tarih seçin.`
    return
  }
  slotsLoading.value = true
  try {
    slots.value = await appointmentApi.availability(props.id, date.value)
  } catch (e) {
    slotsError.value = e.message
  } finally {
    slotsLoading.value = false
  }
}

async function book() {
  if (!selected.value) return
  bookError.value = ''
  booking.value = true
  try {
    booked.value = await appointments.book(props.id, selected.value.start)
    await loadSlots()
  } catch (e) {
    bookError.value = e.message
    // The slot may have been taken in the meantime: show the current state
    if (e.status === 409 || e.status === 422) await loadSlots()
  } finally {
    booking.value = false
  }
}

watch(date, () => {
  booked.value = null
  bookError.value = ''
  loadSlots()
})

onMounted(async () => {
  try {
    doctor.value = await catalog.doctor(props.id)
  } catch (e) {
    loadError.value = e.status === 404 ? 'Doktor bulunamadı.' : e.message
    return
  }
  if (isPatient.value) patient.load().catch(() => {})
  loadSlots()
})
</script>

<template>
  <p v-if="loadError" class="alert alert-error" role="alert">{{ loadError }}</p>
  <p v-else-if="!doctor" class="muted">Yükleniyor…</p>

  <section v-else class="stack">
    <div>
      <RouterLink :to="{ name: 'doctors', query: { department: doctor.departmentId } }" class="small">← {{ doctor.departmentName }} doktorları</RouterLink>
      <h1>{{ doctorName(doctor) }}</h1>
      <p class="muted">{{ doctor.departmentName }}</p>
    </div>

    <div class="card stack">
      <h2>Uygun saatler</h2>
      <div class="field w-date">
        <label for="date">Tarih</label>
        <input id="date" v-model="date" type="date" :min="today" :max="lastDay" required />
      </div>

      <p v-if="slotsError" class="alert alert-error" role="alert">{{ slotsError }}</p>
      <p v-else-if="slotsLoading" class="muted">Saatler yükleniyor…</p>
      <p v-else-if="slots.length === 0" class="muted">Bu tarihte boş saat yok. Başka bir gün deneyin.</p>
      <div v-else class="slots" role="group" aria-label="Boş saatler">
        <button
          v-for="s in slots"
          :key="s.start"
          type="button"
          class="slot"
          :aria-pressed="selected?.start === s.start"
          @click="selected = s"
        >
          {{ formatTime(s.start) }}
        </button>
      </div>

      <p v-if="booked" class="alert alert-success" role="status">
        Randevunuz alındı: {{ formatDateTime(booked.start) }}.
        <RouterLink :to="{ name: 'my-appointments' }">Randevularım</RouterLink>
      </p>
      <p v-if="bookError" class="alert alert-error" role="alert">{{ bookError }}</p>

      <template v-if="selected">
        <div v-if="canBook" class="row">
          <span>Seçilen saat: <strong>{{ formatDateTime(selected.start) }}</strong></span>
          <button type="button" class="btn" :disabled="booking" @click="book">
            {{ booking ? 'Kaydediliyor…' : 'Randevu al' }}
          </button>
        </div>
        <p v-else-if="!auth.isAuthenticated" class="alert alert-info">
          Randevu almak için
          <RouterLink :to="{ name: 'login', query: { redirect: route.fullPath } }">giriş yapın</RouterLink>
          veya <RouterLink :to="{ name: 'register', query: { redirect: route.fullPath } }">kayıt olun</RouterLink>.
        </p>
        <p v-else-if="isPatient && patient.loaded" class="alert alert-info">
          Randevu almadan önce <RouterLink :to="{ name: 'profile' }">hasta profilinizi</RouterLink> oluşturun.
        </p>
        <p v-else-if="!isPatient" class="alert alert-info">Randevuyu yalnızca hasta hesapları alabilir.</p>
      </template>
    </div>
  </section>
</template>
