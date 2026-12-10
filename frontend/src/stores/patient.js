import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { patientApi } from '@/api'

/** The logged-in patient's own profile (/api/patients/me). */
export const usePatientStore = defineStore('patient', () => {
  const profile = ref(null)
  const loaded = ref(false)

  const hasProfile = computed(() => profile.value !== null)

  async function load({ force = false } = {}) {
    if (loaded.value && !force) return profile.value
    try {
      profile.value = await patientApi.me()
    } catch (e) {
      if (e.status !== 404) throw e
      profile.value = null // logged in, but no profile created yet
    }
    loaded.value = true
    return profile.value
  }

  async function save(data) {
    profile.value = hasProfile.value ? await patientApi.update(data) : await patientApi.create(data)
    loaded.value = true
    return profile.value
  }

  function reset() {
    profile.value = null
    loaded.value = false
  }

  return { profile, loaded, hasProfile, load, save, reset }
})
