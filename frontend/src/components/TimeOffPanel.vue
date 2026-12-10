<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useDoctorDeskStore } from '@/stores/doctorDesk'
import { usePatientDirectoryStore } from '@/stores/patientDirectory'
import { addDays, formatDate, formatTime, isoDate } from '@/utils/format'

const MAX_DAYS = 90 // same limit as doctor-service

const desk = useDoctorDeskStore()
const directory = usePatientDirectoryStore()

const today = isoDate()
const form = reactive({ from: '', to: '', reason: '' })
const busy = ref(false)
const error = ref('')
const notice = ref('')
const removing = ref(null)

// Set when the chosen days already have appointments: the doctor decides what to do with them
const conflicts = ref(null)
const cancelConflicts = ref(true)

const lastAllowed = computed(() => (form.from ? addDays(form.from, MAX_DAYS - 1) : ''))
const rangeError = computed(() => {
  if (!form.from) return ''
  if (form.from < today) return 'Geçmiş bir tarih kapatılamaz.'
  if (form.to && form.to < form.from) return 'Bitiş tarihi başlangıçtan önce olamaz.'
  if (form.to && form.to > lastAllowed.value) return `Tek seferde en fazla ${MAX_DAYS} gün kapatılabilir.`
  return ''
})
const dayDate = (iso) => formatDate(`${iso}T00:00:00`)

async function submit() {
  if (!form.from || rangeError.value) return
  error.value = ''
  notice.value = ''
  busy.value = true
  try {
    const found = await desk.activeAppointmentsBetween(form.from, form.to)
    if (found.length) {
      conflicts.value = found // ask first
      cancelConflicts.value = true
      return
    }
    await close()
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}

async function close() {
  busy.value = true
  error.value = ''
  try {
    const added = await desk.addTimeOff({ ...form, reason: form.reason.trim() })
    let message = added.length
      ? `${added.length} gün randevuya kapatıldı.`
      : 'Seçtiğiniz günler zaten kapalıydı.'

    if (conflicts.value && cancelConflicts.value) {
      const results = await Promise.allSettled(conflicts.value.map((a) => desk.cancelAppointment(a.id)))
      const failed = results.filter((r) => r.status === 'rejected').length
      message += ` ${conflicts.value.length - failed} randevu iptal edildi.`
      if (failed) error.value = `${failed} randevu iptal edilemedi; Randevularım sayfasından tekrar deneyin.`
    } else if (conflicts.value) {
      message += ` Bu günlerdeki ${conflicts.value.length} randevu yerinde duruyor.`
    }

    notice.value = message
    Object.assign(form, { from: '', to: '', reason: '' })
    conflicts.value = null
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}

async function reopen(date) {
  error.value = ''
  notice.value = ''
  removing.value = date
  try {
    await desk.removeTimeOff(date)
    notice.value = `${dayDate(date)} tekrar randevuya açıldı.`
  } catch (e) {
    error.value = e.message
  } finally {
    removing.value = null
  }
}

onMounted(() => desk.loadTimeOff().catch((e) => { error.value = e.message }))
</script>

<template>
  <section class="card stack">
    <div>
      <h2>Kapalı günler</h2>
      <p class="muted small">İzin, kongre gibi günleri kapatın; o günlere randevu alınamaz. Haftalık saatleriniz değişmez.</p>
    </div>

    <p v-if="notice" class="alert alert-success" role="status">{{ notice }}</p>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>

    <div v-if="conflicts" class="alert alert-info stack" role="alert">
      <p><strong>Bu günlerde {{ conflicts.length }} aktif randevunuz var:</strong></p>
      <ul class="plain-list">
        <li v-for="a in conflicts" :key="a.id">
          {{ formatDate(a.start) }}, {{ formatTime(a.start) }} – {{ directory.nameOf(a.patientId) }}
        </li>
      </ul>
      <label class="checkbox"><input v-model="cancelConflicts" type="checkbox" /> Bu randevuları iptal et</label>
      <div class="row">
        <button type="button" class="btn" :disabled="busy" @click="close">
          {{ busy ? 'Kaydediliyor…' : 'Günleri kapat' }}
        </button>
        <button type="button" class="btn btn-ghost" :disabled="busy" @click="conflicts = null">Vazgeç</button>
      </div>
    </div>

    <form v-else class="timeoff-form" novalidate @submit.prevent="submit">
      <div class="field">
        <label for="off-from">Başlangıç</label>
        <input id="off-from" v-model="form.from" type="date" :min="today" required />
      </div>
      <div class="field">
        <label for="off-to">Bitiş (isteğe bağlı)</label>
        <input id="off-to" v-model="form.to" type="date" :min="form.from || today" :max="lastAllowed" :disabled="!form.from" />
      </div>
      <div class="field grow">
        <label for="off-reason">Not (yalnızca siz görürsünüz)</label>
        <input id="off-reason" v-model="form.reason" maxlength="200" placeholder="Örn. yıllık izin" />
      </div>
      <button class="btn" type="submit" :disabled="busy || !form.from || !!rangeError">Kapat</button>
      <p v-if="rangeError" class="field-error full">{{ rangeError }}</p>
    </form>

    <p v-if="desk.timeOff.length === 0" class="muted small">Kapalı gününüz yok.</p>
    <ul v-else class="list">
      <li v-for="t in desk.timeOff" :key="t.date" class="row spread">
        <div>
          <strong>{{ dayDate(t.date) }}</strong>
          <div v-if="t.reason" class="muted small">{{ t.reason }}</div>
        </div>
        <button type="button" class="btn btn-ghost btn-sm" :disabled="removing === t.date" @click="reopen(t.date)">
          Tekrar aç
        </button>
      </li>
    </ul>
  </section>
</template>
