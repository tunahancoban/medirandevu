<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import TimeSelect from '@/components/TimeSelect.vue'
import TimeOffPanel from '@/components/TimeOffPanel.vue'
import { useDoctorDeskStore } from '@/stores/doctorDesk'
import { doctorName } from '@/utils/format'
import {
  MAX_SLOT, MIN_SLOT, SLOT_OPTIONS,
  localizeDays, rowError, rowsFromSchedule, scheduleRequest, slotCount,
} from '@/utils/schedule'

const desk = useDoctorDeskStore()

const rows = ref([])
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const notice = ref('')
const savedSnapshot = ref('')

const errors = computed(() => rows.value.map(rowError))
const hasErrors = computed(() => errors.value.some(Boolean))
const workingDays = computed(() => rows.value.filter((r) => r.working).length)
const weeklySlots = computed(() => rows.value.reduce((sum, r) => sum + slotCount(r), 0))
const dirty = computed(() => JSON.stringify(scheduleRequest(rows.value)) !== savedSnapshot.value)

function reset(schedule) {
  rows.value = rowsFromSchedule(schedule)
  savedSnapshot.value = JSON.stringify(scheduleRequest(rows.value))
}

/** Copies Monday's hours to the other weekdays (Tue–Fri), a common setup. */
function copyMondayToWeekdays() {
  const monday = rows.value[0]
  rows.value = rows.value.map((r, i) =>
    i >= 1 && i <= 4 ? { ...monday, dayOfWeek: r.dayOfWeek, label: r.label } : r,
  )
}

async function save() {
  if (hasErrors.value) return
  if (workingDays.value === 0 &&
      !window.confirm('Hiç çalışma günü seçmediniz. Kaydederseniz size yeni randevu alınamaz. Devam edilsin mi?')) {
    return
  }
  error.value = ''
  notice.value = ''
  saving.value = true
  try {
    reset(await desk.saveSchedule(scheduleRequest(rows.value).days))
    notice.value = 'Çalışma saatleriniz kaydedildi.'
  } catch (e) {
    error.value = localizeDays(e.message)
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  try {
    reset(await desk.loadSchedule())
  } catch (e) {
    error.value = e.status === 404 ? 'Hesabınıza bağlı aktif bir doktor profili yok. Yöneticiyle iletişime geçin.' : e.message
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <section class="stack">
    <div>
      <h1>Çalışma saatlerim</h1>
      <p v-if="desk.doctor" class="muted">{{ doctorName(desk.doctor) }} · {{ desk.doctor.departmentName }}</p>
    </div>

    <p v-if="notice" class="alert alert-success" role="status">{{ notice }}</p>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>
    <p v-if="loading" class="muted">Yükleniyor…</p>

    <form v-else-if="rows.length" class="card stack" novalidate @submit.prevent="save">
      <div>
        <h2>Haftalık saatler</h2>
        <p class="muted small">
          Hastalar yalnızca açtığınız saatlere randevu alabilir. Değişiklik alınmış randevuları etkilemez;
          gerekirse <RouterLink :to="{ name: 'doctor-desk' }">randevularınızdan</RouterLink> iptal edebilirsiniz.
        </p>
      </div>

      <ul class="week">
        <li v-for="(r, i) in rows" :key="r.dayOfWeek" class="day" :class="{ 'day-off': !r.working, 'day-invalid': errors[i] }">
          <div class="day-head">
            <label class="switch">
              <input v-model="r.working" type="checkbox" />
              <span class="switch-track" aria-hidden="true"></span>
              <span class="day-name">{{ r.label }}</span>
            </label>
            <span class="muted small">{{ r.working ? `${slotCount(r)} randevu` : 'Kapalı' }}</span>
          </div>

          <div v-if="r.working" class="day-body">
            <div class="day-field">
              <span class="day-label">Çalışma saatleri</span>
              <div class="time-range">
                <TimeSelect v-model="r.startTime" :label="`${r.label} başlangıç`" />
                <span class="muted">–</span>
                <TimeSelect v-model="r.endTime" :label="`${r.label} bitiş`" />
              </div>
            </div>

            <div class="day-field">
              <label class="day-label" :for="`slot-${r.dayOfWeek}`">Randevu süresi</label>
              <select :id="`slot-${r.dayOfWeek}`" v-model.number="r.slotMinutes" class="slot-select">
                <option v-for="m in SLOT_OPTIONS" :key="m" :value="m">{{ m }} dakika</option>
                <option v-if="!SLOT_OPTIONS.includes(r.slotMinutes)" :value="r.slotMinutes">{{ r.slotMinutes }} dakika</option>
              </select>
            </div>

            <div class="day-field">
              <span class="day-label">Öğle arası</span>
              <div v-if="r.hasBreak" class="time-range">
                <TimeSelect v-model="r.breakStart" :label="`${r.label} öğle arası başlangıç`" />
                <span class="muted">–</span>
                <TimeSelect v-model="r.breakEnd" :label="`${r.label} öğle arası bitiş`" />
                <button type="button" class="link-btn danger" @click="r.hasBreak = false">Kaldır</button>
              </div>
              <button v-else type="button" class="link-btn" @click="r.hasBreak = true">+ Öğle arası ekle</button>
            </div>
          </div>

          <p v-if="errors[i]" class="field-error day-error">{{ errors[i] }}</p>
        </li>
      </ul>

      <p class="muted small">
        Haftada {{ workingDays }} gün, toplam {{ weeklySlots }} randevu. Randevu süresi {{ MIN_SLOT }}–{{ MAX_SLOT }} dakika olabilir.
      </p>

      <div class="row">
        <button class="btn" type="submit" :disabled="saving || hasErrors || !dirty">
          {{ saving ? 'Kaydediliyor…' : 'Kaydet' }}
        </button>
        <button type="button" class="btn btn-ghost" :disabled="saving || !rows[0].working" @click="copyMondayToWeekdays">
          Pazartesiyi hafta içine kopyala
        </button>
        <button type="button" class="btn btn-ghost" :disabled="saving || !dirty" @click="reset(desk.schedule)">
          Değişiklikleri geri al
        </button>
      </div>
    </form>

    <TimeOffPanel v-if="!loading && desk.doctor" />
  </section>
</template>
