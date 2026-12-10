import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { appointmentApi } from '@/api'

const byStart = (a, b) => a.start.localeCompare(b.start)

/** The logged-in patient's appointments. */
export const useAppointmentStore = defineStore('appointments', () => {
  const items = ref([])
  const loaded = ref(false)

  const upcoming = computed(() => {
    const now = new Date()
    return items.value.filter((a) => a.status === 'BOOKED' && new Date(a.start) > now).sort(byStart)
  })

  const past = computed(() => {
    const now = new Date()
    return items.value
      .filter((a) => a.status !== 'BOOKED' || new Date(a.start) <= now)
      .sort((a, b) => byStart(b, a))
  })

  async function load({ force = false } = {}) {
    if (loaded.value && !force) return
    items.value = await appointmentApi.mine()
    loaded.value = true
  }

  async function book(doctorId, start) {
    const created = await appointmentApi.book(doctorId, start)
    items.value = [...items.value, created]
    return created
  }

  async function cancel(appointmentId) {
    const updated = await appointmentApi.cancel(appointmentId)
    items.value = items.value.map((a) => (a.id === updated.id ? updated : a))
    return updated
  }

  function reset() {
    items.value = []
    loaded.value = false
  }

  return { items, loaded, upcoming, past, load, book, cancel, reset }
})
