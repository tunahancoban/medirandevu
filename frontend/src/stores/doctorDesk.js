import { ref } from 'vue'
import { defineStore } from 'pinia'
import { appointmentApi, doctorApi } from '@/api'
import { usePatientDirectoryStore } from './patientDirectory'

/** The logged-in doctor's screen: own profile and appointments (patient names via the directory). */
export const useDoctorDeskStore = defineStore('doctorDesk', () => {
  const doctor = ref(null)
  const appointments = ref([])
  const schedule = ref(null) // null until loaded; [] means no working days
  const timeOff = ref([]) // closed days from today on: [{ date, reason }]

  async function loadDoctor() {
    doctor.value ??= await doctorApi.me()
    return doctor.value
  }

  /** One day ("YYYY-MM-DD"), or all upcoming active appointments when date is empty. */
  async function loadAppointments(date) {
    const list = await appointmentApi.doctorMine(date || null)
    appointments.value = [...list].sort((a, b) => a.start.localeCompare(b.start))
    await usePatientDirectoryStore().load(appointments.value.map((a) => a.patientId))
  }

  async function loadSchedule() {
    const me = await loadDoctor()
    schedule.value = await doctorApi.schedule(me.id)
    return schedule.value
  }

  async function saveSchedule(days) {
    schedule.value = await doctorApi.updateMySchedule(days)
    return schedule.value
  }

  /** Cancels one of the doctor's own appointments (the backend checks it is theirs). */
  async function cancelAppointment(appointmentId) {
    const updated = await appointmentApi.cancel(appointmentId)
    appointments.value = appointments.value.map((a) => (a.id === updated.id ? updated : a))
    return updated
  }

  /** Active appointments in [from, to] (inclusive days), e.g. before closing those days. */
  async function activeAppointmentsBetween(from, to) {
    const upcoming = await appointmentApi.doctorMine(null) // all upcoming BOOKED ones
    await usePatientDirectoryStore().load(upcoming.map((a) => a.patientId))
    return upcoming.filter((a) => a.start.slice(0, 10) >= from && a.start.slice(0, 10) <= (to || from))
  }

  async function loadTimeOff() {
    timeOff.value = await doctorApi.timeOff()
    return timeOff.value
  }

  async function addTimeOff(range) {
    const added = await doctorApi.addTimeOff(range)
    timeOff.value = [...timeOff.value, ...added].sort((a, b) => a.date.localeCompare(b.date))
    return added
  }

  async function removeTimeOff(date) {
    await doctorApi.removeTimeOff(date)
    timeOff.value = timeOff.value.filter((t) => t.date !== date)
  }

  function reset() {
    doctor.value = null
    appointments.value = []
    schedule.value = null
    timeOff.value = []
  }

  return {
    doctor, appointments, schedule, timeOff,
    loadDoctor, loadAppointments, cancelAppointment, activeAppointmentsBetween,
    loadSchedule, saveSchedule, loadTimeOff, addTimeOff, removeTimeOff,
    reset,
  }
})
