<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useCatalogStore } from '@/stores/catalog'
import { useAppointmentStore } from '@/stores/appointments'
import { usePatientStore } from '@/stores/patient'
import { doctorName, formatDateTime } from '@/utils/format'

const auth = useAuthStore()
const catalog = useCatalogStore()
const appointments = useAppointmentStore()
const patient = usePatientStore()
const error = ref('')

const isPatient = computed(() => auth.hasRole('PATIENT'))
const next = computed(() => appointments.upcoming[0] ?? null)

onMounted(async () => {
  try {
    await Promise.all([
      catalog.load(),
      isPatient.value ? appointments.load({ force: true }) : null,
      isPatient.value ? patient.load() : null,
    ])
    if (next.value) await catalog.ensureDoctors([next.value.doctorId])
  } catch (e) {
    error.value = e.message
  }
})
</script>

<template>
  <div class="stack">
    <section class="hero">
      <h1>Hastane randevunuzu birkaç adımda alın</h1>
      <p class="muted">Bölümünüzü seçin, doktorunuzun boş saatlerini görün ve size uygun saate randevu alın.</p>
      <div class="row">
        <RouterLink :to="{ name: 'doctors' }" class="btn">Doktor bul</RouterLink>
        <RouterLink v-if="!auth.isAuthenticated && auth.ready" :to="{ name: 'register' }" class="btn btn-ghost">
          Hasta kaydı oluştur
        </RouterLink>
        <RouterLink v-if="auth.hasRole('DOCTOR')" :to="{ name: 'doctor-desk' }" class="btn btn-ghost">Randevularım</RouterLink>
        <RouterLink v-if="auth.hasRole('ADMIN')" :to="{ name: 'admin-appointments' }" class="btn btn-ghost">Yönetim paneli</RouterLink>
      </div>
    </section>

    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>

    <template v-if="isPatient">
      <p v-if="patient.loaded && !patient.hasProfile" class="alert alert-info">
        Randevu alabilmek için önce <RouterLink :to="{ name: 'profile' }">hasta profilinizi</RouterLink> oluşturun.
      </p>
      <div v-if="appointments.loaded" class="card row spread">
        <div v-if="next">
          <p class="muted small">Sıradaki randevunuz</p>
          <strong>{{ formatDateTime(next.start) }}</strong>
          <div class="muted small">
            {{ doctorName(catalog.doctorsById.get(next.doctorId)) || `Doktor #${next.doctorId}` }}
          </div>
        </div>
        <p v-else class="muted">Yaklaşan randevunuz yok.</p>
        <RouterLink :to="{ name: 'my-appointments' }" class="btn btn-ghost">Tüm randevularım</RouterLink>
      </div>
    </template>

    <section class="stack">
      <h2>Bölümler</h2>
      <p v-if="!catalog.loaded && !error" class="muted">Yükleniyor…</p>
      <p v-else-if="catalog.departments.length === 0" class="muted">Henüz bölüm eklenmemiş.</p>
      <div v-else class="grid">
        <RouterLink
          v-for="d in catalog.departments"
          :key="d.id"
          :to="{ name: 'doctors', query: { department: d.id } }"
          class="card doctor-card"
        >
          <h3>{{ d.name }}</h3>
          <p v-if="d.description" class="muted small">{{ d.description }}</p>
          <p class="small">Doktorları gör →</p>
        </RouterLink>
      </div>
    </section>

    <section class="steps">
      <div><strong>1. Doktorunuzu seçin</strong><p class="muted small">Bölüme göre filtreleyin veya isimle arayın.</p></div>
      <div><strong>2. Saat seçin</strong><p class="muted small">Yalnızca gerçekten boş olan saatler gösterilir.</p></div>
      <div><strong>3. Randevunuzu yönetin</strong><p class="muted small">Randevularınızı görün, gerekirse iptal edin.</p></div>
    </section>
  </div>
</template>
