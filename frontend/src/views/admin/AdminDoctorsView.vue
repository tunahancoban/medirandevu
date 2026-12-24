<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import PagerNav from '@/components/PagerNav.vue'
import { useAdminStore } from '@/stores/admin'
import { useCatalogStore } from '@/stores/catalog'
import { doctorName } from '@/utils/format'

const MIN_PASSWORD = 8
// doctor-service creates the profile from a Kafka message about a second after the account
const PROFILE_RELOAD_MS = 2500
// Same threshold as auth-service's PendingDoctorMonitor: after this, something is wrong
const STUCK_AFTER_SECONDS = 5 * 60

const admin = useAdminStore()
const catalog = useCatalogStore()
const error = ref('')
const notice = ref('')

// ---------- list ----------
const query = ref('')
const listLoading = ref(true)

async function loadPage(page = 0) {
  error.value = ''
  listLoading.value = true
  editingId.value = null
  try {
    await admin.searchDoctors({ q: query.value.trim() || null, page })
  } catch (e) {
    error.value = e.message
  } finally {
    listLoading.value = false
  }
}

// ---------- accounts waiting for their profile ----------
const retryingId = ref(null)
let reloadTimer = null

// Secondary to the doctor list: if it fails, the section just keeps its last state
async function loadPending() {
  try {
    await admin.loadPendingDoctors()
  } catch {
    /* the error, if it matters, shows up on the next action */
  }
}

// The profile may exist by now: refresh both lists after doctor-service has had time to answer
function reloadAfterProfileChange() {
  clearTimeout(reloadTimer)
  reloadTimer = setTimeout(() => Promise.all([loadPage(0), loadPending()]), PROFILE_RELOAD_MS)
}

const isStuck = (p) => p.waitingSeconds >= STUCK_AFTER_SECONDS

function waitingLabel(seconds) {
  if (seconds < 60) return '1 dakikadan az'
  if (seconds < 3600) return `${Math.floor(seconds / 60)} dakika`
  if (seconds < 86400) return `${Math.floor(seconds / 3600)} saat`
  return `${Math.floor(seconds / 86400)} gün`
}

async function retryProfile(p) {
  error.value = ''
  notice.value = ''
  retryingId.value = p.id
  try {
    await admin.retryDoctorProfile(p.id)
    notice.value = `${p.email} için profil bilgisi yeniden gönderildi. Sonuç birkaç saniye içinde listeye yansır.`
    reloadAfterProfileChange()
  } catch (e) {
    error.value = e.message
    // 404/409: the account was activated or deleted meanwhile; show the current state
    if (e.status === 404 || e.status === 409) loadPending()
  } finally {
    retryingId.value = null
  }
}

// ---------- edit ----------
const editingId = ref(null)
const edit = reactive({ title: '', firstName: '', lastName: '', departmentId: '', active: true })
const editErrors = ref({})
const saving = ref(false)

// Login email of the doctor being edited: fetched on demand, not for the whole list
const editEmail = ref(null)
const editEmailLoading = ref(false)

async function startEdit(d) {
  editingId.value = d.id
  Object.assign(edit, { title: d.title, firstName: d.firstName, lastName: d.lastName, departmentId: d.departmentId, active: d.active })
  editErrors.value = {}
  notice.value = ''
  editEmail.value = null
  editEmailLoading.value = true
  const email = await admin.doctorEmail(d.userId)
  // The admin may have closed this row or opened another one meanwhile
  if (editingId.value !== d.id) return
  editEmail.value = email
  editEmailLoading.value = false
}

async function saveEdit(d) {
  if (!edit.active && d.active &&
      !window.confirm(`${doctorName(d)} pasif yapılırsa listede görünmez ve yeni randevu alınamaz. Devam edilsin mi?`)) {
    return
  }
  error.value = ''
  editErrors.value = {}
  saving.value = true
  try {
    await admin.updateDoctor(d.id, { ...edit, departmentId: Number(edit.departmentId) })
    editingId.value = null
    notice.value = 'Doktor bilgileri güncellendi.'
  } catch (e) {
    error.value = e.message
    editErrors.value = e.fieldErrors ?? {}
  } finally {
    saving.value = false
  }
}

// ---------- create ----------
const showCreate = ref(false)
const emptyCreate = () => ({ email: '', password: '', title: '', firstName: '', lastName: '', departmentId: '' })
const create = reactive(emptyCreate())
const createErrors = ref({})
const creating = ref(false)

const passwordError = computed(() =>
  create.password && create.password.length < MIN_PASSWORD ? `Şifre en az ${MIN_PASSWORD} karakter olmalı.` : '',
)
const canCreate = computed(
  () =>
    create.email && create.password.length >= MIN_PASSWORD &&
    create.title && create.firstName && create.lastName && create.departmentId && !creating.value,
)

async function submitCreate() {
  error.value = ''
  createErrors.value = {}
  creating.value = true
  try {
    await admin.createDoctor({ ...create, departmentId: Number(create.departmentId) })
    const name = doctorName(create)
    Object.assign(create, emptyCreate())
    showCreate.value = false
    notice.value = `${name} için hesap oluşturuldu. Profil birkaç saniye içinde listede görünecek.`
    query.value = ''
    // The profile does not exist yet: reload once doctor-service has had time to create it
    reloadAfterProfileChange()
  } catch (e) {
    createErrors.value = e.fieldErrors ?? {}
    error.value = e.message
  } finally {
    creating.value = false
  }
}

onBeforeUnmount(() => clearTimeout(reloadTimer))

onMounted(async () => {
  try {
    await Promise.all([loadPage(0), loadPending(), catalog.load()])
  } catch (e) {
    error.value = e.message
  }
})
</script>

<template>
  <div class="stack">
    <div class="row spread">
      <p class="muted">Pasif doktorlar herkese açık listede görünmez ve onlara randevu alınamaz.</p>
      <button v-if="!showCreate" type="button" class="btn" @click="showCreate = true; notice = ''">Yeni doktor</button>
    </div>

    <p v-if="notice" class="alert alert-success" role="status">{{ notice }}</p>
    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>

    <section v-if="admin.pendingDoctors.length" class="card stack" aria-labelledby="pending-title">
      <h2 id="pending-title">Profili bekleyen hesaplar</h2>
      <p class="muted small">
        Doktor profili normalde birkaç saniye içinde oluşur; o zamana kadar hesap giriş yapamaz.
        5 dakikadan uzun bekleyen bir hesapta sorun vardır: profil bilgisini yeniden gönderebilirsiniz.
        Bölüm artık yoksa hesap otomatik olarak silinir.
      </p>
      <div class="table-wrap">
        <table>
          <thead>
            <tr><th>E-posta</th><th>Bekliyor</th><th>Durum</th><th></th></tr>
          </thead>
          <tbody>
            <tr v-for="p in admin.pendingDoctors" :key="p.id">
              <td>{{ p.email }}</td>
              <td class="muted small">{{ waitingLabel(p.waitingSeconds) }}</td>
              <td>
                <span v-if="isStuck(p)" class="badge badge-stuck">Takıldı</span>
                <span v-else class="badge badge-inactive">Hazırlanıyor</span>
              </td>
              <td class="actions">
                <button type="button" class="btn btn-ghost btn-sm" :disabled="retryingId !== null" @click="retryProfile(p)">
                  {{ retryingId === p.id ? 'Gönderiliyor…' : 'Tekrar dene' }}
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <form v-if="showCreate" class="card stack" novalidate @submit.prevent="submitCreate">
      <h2>Yeni doktor</h2>
      <p class="muted small">Doktor bu e-posta ve şifreyle giriş yapar. Şifreyi kendisine güvenli bir yoldan iletin.</p>
      <div class="fields-2">
        <div class="field">
          <label for="new-email">E-posta</label>
          <input id="new-email" v-model="create.email" type="email" autocomplete="off" required />
          <p v-if="createErrors.email" class="field-error">{{ createErrors.email }}</p>
        </div>
        <div class="field">
          <label for="new-password">Geçici şifre</label>
          <input id="new-password" v-model="create.password" type="password" autocomplete="new-password" required />
          <p v-if="passwordError || createErrors.password" class="field-error">{{ passwordError || createErrors.password }}</p>
        </div>
        <div class="field">
          <label for="new-title">Unvan</label>
          <input id="new-title" v-model="create.title" maxlength="50" placeholder="Uzm. Dr." required />
          <p v-if="createErrors.title" class="field-error">{{ createErrors.title }}</p>
        </div>
        <div class="field">
          <label for="new-department">Bölüm</label>
          <select id="new-department" v-model="create.departmentId" required>
            <option value="" disabled>Seçin</option>
            <option v-for="dep in catalog.departments" :key="dep.id" :value="dep.id">{{ dep.name }}</option>
          </select>
        </div>
        <div class="field">
          <label for="new-first">Ad</label>
          <input id="new-first" v-model="create.firstName" maxlength="50" required />
          <p v-if="createErrors.firstName" class="field-error">{{ createErrors.firstName }}</p>
        </div>
        <div class="field">
          <label for="new-last">Soyad</label>
          <input id="new-last" v-model="create.lastName" maxlength="50" required />
          <p v-if="createErrors.lastName" class="field-error">{{ createErrors.lastName }}</p>
        </div>
      </div>
      <div class="row">
        <button class="btn" type="submit" :disabled="!canCreate">{{ creating ? 'Kaydediliyor…' : 'Kaydet' }}</button>
        <button type="button" class="btn btn-ghost" @click="showCreate = false">Vazgeç</button>
      </div>
    </form>

    <form class="row" role="search" @submit.prevent="loadPage(0)">
      <div class="field grow">
        <label for="doctor-q" class="sr-only">Doktor ara</label>
        <input id="doctor-q" v-model="query" type="search" placeholder="Ad veya soyad" maxlength="100" />
      </div>
      <button class="btn" type="submit" :disabled="listLoading">Ara</button>
    </form>

    <div class="card table-wrap">
      <p v-if="listLoading" class="muted">Yükleniyor…</p>
      <p v-else-if="admin.doctorPage.content.length === 0" class="muted">Doktor bulunamadı.</p>
      <table v-else>
        <thead>
          <tr><th>Doktor</th><th>Bölüm</th><th>Durum</th><th></th></tr>
        </thead>
        <tbody>
          <template v-for="d in admin.doctorPage.content" :key="d.id">
            <tr v-if="editingId !== d.id">
              <td>{{ doctorName(d) }}</td>
              <td>{{ d.departmentName }}</td>
              <td>
                <span v-if="d.active" class="badge badge-booked">Aktif</span>
                <span v-else class="badge badge-inactive">Pasif</span>
              </td>
              <td class="actions">
                <!-- By id, not name: two doctors may share a name -->
                <RouterLink class="btn btn-ghost btn-sm" :to="{ name: 'admin-appointments', query: { doctorId: d.id } }">
                  Randevuları
                </RouterLink>
                <button type="button" class="btn btn-ghost btn-sm" :disabled="editingId !== null" @click="startEdit(d)">
                  Düzenle
                </button>
              </td>
            </tr>
            <tr v-else class="editing">
              <td colspan="4">
                <form class="stack" novalidate @submit.prevent="saveEdit(d)">
                  <p class="muted small" aria-live="polite">
                    Giriş e-postası:
                    <span v-if="editEmailLoading">yükleniyor…</span>
                    <strong v-else-if="editEmail">{{ editEmail }}</strong>
                    <span v-else>alınamadı</span>
                  </p>
                  <div class="fields-2">
                    <div class="field">
                      <label :for="`title-${d.id}`">Unvan</label>
                      <input :id="`title-${d.id}`" v-model="edit.title" maxlength="50" required />
                      <p v-if="editErrors.title" class="field-error">{{ editErrors.title }}</p>
                    </div>
                    <div class="field">
                      <label :for="`dep-${d.id}`">Bölüm</label>
                      <select :id="`dep-${d.id}`" v-model="edit.departmentId" required>
                        <option v-for="dep in catalog.departments" :key="dep.id" :value="dep.id">{{ dep.name }}</option>
                      </select>
                    </div>
                    <div class="field">
                      <label :for="`first-${d.id}`">Ad</label>
                      <input :id="`first-${d.id}`" v-model="edit.firstName" maxlength="50" required />
                      <p v-if="editErrors.firstName" class="field-error">{{ editErrors.firstName }}</p>
                    </div>
                    <div class="field">
                      <label :for="`last-${d.id}`">Soyad</label>
                      <input :id="`last-${d.id}`" v-model="edit.lastName" maxlength="50" required />
                      <p v-if="editErrors.lastName" class="field-error">{{ editErrors.lastName }}</p>
                    </div>
                  </div>
                  <label class="checkbox"><input v-model="edit.active" type="checkbox" /> Aktif (randevu alınabilir)</label>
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
      <PagerNav :page="admin.doctorPage" noun="doktor" :disabled="listLoading" @go="loadPage" />
    </div>
  </div>
</template>
