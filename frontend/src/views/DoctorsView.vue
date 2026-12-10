<script setup>
import { onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import PagerNav from '@/components/PagerNav.vue'
import { useCatalogStore } from '@/stores/catalog'
import { doctorName } from '@/utils/format'
import { emptyPage } from '@/utils/paging'

const PAGE_SIZE = 12

const catalog = useCatalogStore()
const route = useRoute()
const router = useRouter()

const fromQuery = Number(route.query.department)
const departmentId = ref(Number.isInteger(fromQuery) && fromQuery > 0 ? fromQuery : '')
const search = ref(typeof route.query.q === 'string' ? route.query.q : '')
const result = ref(emptyPage(PAGE_SIZE))
const loading = ref(true)
const error = ref('')

async function load(page = 0) {
  error.value = ''
  loading.value = true
  try {
    result.value = await catalog.searchDoctors({
      departmentId: departmentId.value || null,
      q: search.value.trim() || null,
      page,
      size: PAGE_SIZE,
      sortBy: 'lastName',
    })
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

// Filters live in the address, so a department link or the back button lands on the same list
function syncQuery() {
  const query = {}
  if (departmentId.value) query.department = departmentId.value
  if (search.value.trim()) query.q = search.value.trim()
  router.replace({ query })
}

watch(departmentId, () => {
  syncQuery()
  load(0)
})

// Search while typing, but only after a short pause
let timer = null
watch(search, () => {
  clearTimeout(timer)
  timer = setTimeout(() => {
    syncQuery()
    load(0)
  }, 300)
})

onMounted(() => {
  catalog.load().catch((e) => { error.value = e.message })
  load(0)
})
</script>

<template>
  <section class="stack">
    <div>
      <h1>Doktorlar</h1>
      <p class="muted">Bir doktor seçin, uygun saatleri görün ve randevunuzu alın.</p>
    </div>

    <div class="fields-2">
      <div class="field">
        <label for="department">Bölüm</label>
        <select id="department" v-model="departmentId">
          <option value="">Tüm bölümler</option>
          <option v-for="d in catalog.departments" :key="d.id" :value="d.id">{{ d.name }}</option>
        </select>
      </div>
      <div class="field">
        <label for="search">Doktor ara</label>
        <input id="search" v-model="search" type="search" placeholder="Ad veya soyad" maxlength="100" />
      </div>
    </div>

    <p v-if="error" class="alert alert-error" role="alert">{{ error }}</p>
    <p v-else-if="loading && result.content.length === 0" class="muted">Yükleniyor…</p>
    <p v-else-if="result.content.length === 0" class="muted">Bu kriterlere uyan doktor bulunamadı.</p>

    <template v-else>
      <div class="grid" :class="{ loading }">
        <RouterLink
          v-for="d in result.content"
          :key="d.id"
          :to="{ name: 'doctor', params: { id: d.id } }"
          class="card doctor-card"
        >
          <h2>{{ doctorName(d) }}</h2>
          <p class="muted small">{{ d.departmentName }}</p>
        </RouterLink>
      </div>
      <PagerNav :page="result" noun="doktor" :disabled="loading" @go="load" />
    </template>
  </section>
</template>
