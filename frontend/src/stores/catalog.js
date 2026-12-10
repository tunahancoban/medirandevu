import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { catalogApi } from '@/api'

/**
 * Public data: departments and doctors. Doctors come in pages, so there is no "all doctors" list:
 * every doctor seen (in a page or fetched by id) is kept in a cache for names on other screens.
 * Not tied to the user, so not reset on logout.
 */
export const useCatalogStore = defineStore('catalog', () => {
  const departments = ref([])
  const loaded = ref(false) // departments loaded
  const cache = ref({}) // doctor id -> doctor
  let pending = null

  const doctorsById = computed(() => new Map(Object.values(cache.value).map((d) => [d.id, d])))

  function remember(doctors) {
    const valid = doctors.filter((d) => d?.id != null)
    if (!valid.length) return
    const next = { ...cache.value }
    for (const d of valid) next[d.id] = d
    cache.value = next
  }

  /** Departments (active ones). */
  function load({ force = false } = {}) {
    if (loaded.value && !force) return Promise.resolve()
    pending ??= catalogApi
      .departments()
      .then((deps) => {
        departments.value = deps
        loaded.value = true
      })
      .finally(() => { pending = null })
    return pending
  }

  /** One page of active doctors; see catalogApi.doctors for the parameters. */
  async function searchDoctors(params) {
    const page = await catalogApi.doctors(params)
    remember(page.content)
    return page
  }

  /** A doctor from the cache, or fetched on its own (e.g. a direct link to /doctors/7). */
  async function doctor(doctorId) {
    const known = cache.value[doctorId]
    if (known) return known
    const fetched = await catalogApi.doctor(doctorId)
    remember([fetched])
    return fetched
  }

  /** Makes sure names are known for these doctor ids (e.g. of a patient's appointments). */
  async function ensureDoctors(ids) {
    const missing = [...new Set(ids)].filter((id) => id != null && !cache.value[id])
    const results = await Promise.allSettled(missing.map((id) => catalogApi.doctor(id)))
    remember(results.filter((r) => r.status === 'fulfilled' && r.value).map((r) => r.value))
  }

  return { departments, loaded, doctorsById, load, searchDoctors, doctor, ensureDoctors, remember }
})
