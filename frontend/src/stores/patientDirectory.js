import { ref } from 'vue'
import { defineStore } from 'pinia'
import { directoryApi } from '@/api'

/**
 * Patient names for screens that only know the patient's user id (appointments).
 * Used by doctors and admins; the backend allows the lookup only for those roles.
 */
export const usePatientDirectoryStore = defineStore('patientDirectory', () => {
  const byUserId = ref({}) // user id -> profile, or null when the user has no profile

  async function load(userIds) {
    const missing = [...new Set(userIds)].filter((uid) => uid != null && !(uid in byUserId.value))
    if (missing.length === 0) return
    const results = await Promise.allSettled(missing.map((uid) => directoryApi.patientByUser(uid)))
    const next = { ...byUserId.value }
    missing.forEach((uid, i) => {
      const r = results[i]
      // Only keep a profile that really belongs to the asked user id
      next[uid] = r.status === 'fulfilled' && r.value?.userId === uid ? r.value : null
    })
    byUserId.value = next
  }

  function nameOf(userId) {
    const p = byUserId.value[userId]
    return p ? `${p.firstName} ${p.lastName}` : `Hasta #${userId}`
  }

  /** Keep the directory in step after an admin edits a patient. */
  function put(profile) {
    byUserId.value = { ...byUserId.value, [profile.userId]: profile }
  }

  function reset() {
    byUserId.value = {}
  }

  return { byUserId, load, nameOf, put, reset }
})
