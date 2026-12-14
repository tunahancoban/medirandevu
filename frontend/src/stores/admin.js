import { ref } from 'vue'
import { defineStore } from 'pinia'
import { adminApi } from '@/api'
import { useCatalogStore } from './catalog'
import { usePatientDirectoryStore } from './patientDirectory'
import { emptyPage } from '@/utils/paging'

/** Data of the admin panel. Every call is checked again by the backend (ADMIN role). */
export const useAdminStore = defineStore('admin', () => {
  // ---------- doctors (inactive included) ----------
  // The page shown on the Doctors tab. There is no "all doctors" list: names elsewhere come
  // from the catalog cache, and the appointment filter searches by name (DoctorPicker).
  const doctorPage = ref(emptyPage())
  // auth user id -> email, for the doctors on the current page (doctor-service keeps no email)
  const doctorEmails = ref({})

  async function searchDoctors({ q, page = 0 } = {}) {
    doctorPage.value = await adminApi.doctors({ q, page, size: doctorPage.value.size })
    await loadDoctorEmails()
  }

  // A missing email must not hide the list: on failure the table just shows no emails.
  async function loadDoctorEmails() {
    const ids = [...new Set(doctorPage.value.content.map((d) => d.userId))]
    if (ids.length === 0) {
      doctorEmails.value = {}
      return
    }
    try {
      const users = await adminApi.users(ids)
      doctorEmails.value = Object.fromEntries(users.map((u) => [u.id, u.email]))
    } catch {
      doctorEmails.value = {}
    }
  }

  /** Doctor search for pickers: a few matches by name, inactive doctors included. */
  function findDoctors({ q, size = 8 }) {
    return adminApi.doctors({ q, page: 0, size })
  }

  function replaceDoctor(updated) {
    doctorPage.value = {
      ...doctorPage.value,
      content: doctorPage.value.content.map((d) => (d.id === updated.id ? updated : d)),
    }
    useCatalogStore().remember([updated]) // names elsewhere follow the edit
  }

  async function updateDoctor(doctorId, data) {
    const updated = await adminApi.updateDoctor(doctorId, data)
    replaceDoctor(updated)
    return updated
  }

  /**
   * A doctor needs an account (auth-service) and a profile (doctor-service). If the profile
   * step fails, the account already exists: pass its id back as `userId` to only retry the profile.
   */
  async function createDoctor({ email, password, userId, departmentId, firstName, lastName, title }) {
    const accountId = userId ?? (await adminApi.createDoctorAccount(email, password)).id
    try {
      const created = await adminApi.createDoctorProfile({ userId: accountId, departmentId, firstName, lastName, title })
      useCatalogStore().remember([created])
      return created
    } catch (e) {
      e.accountId = accountId
      throw e
    }
  }

  // ---------- departments ----------
  async function createDepartment(data) {
    const created = await adminApi.createDepartment(data)
    await useCatalogStore().load({ force: true })
    return created
  }

  // ---------- appointments ----------
  const appointments = ref([])

  async function searchAppointments(filters) {
    const list = await adminApi.appointments(filters)
    appointments.value = list
    // Names for the table: only the doctors and patients that appear in it
    await Promise.all([
      usePatientDirectoryStore().load(list.map((a) => a.patientId)),
      useCatalogStore().ensureDoctors(list.map((a) => a.doctorId)),
    ])
  }

  async function cancelAppointment(appointmentId) {
    const updated = await adminApi.cancelAppointment(appointmentId)
    appointments.value = appointments.value.map((a) => (a.id === updated.id ? updated : a))
    return updated
  }

  // ---------- patients ----------
  const patientPage = ref(emptyPage())

  async function searchPatients({ q, page = 0 } = {}) {
    patientPage.value = await adminApi.patients({ q, page, size: patientPage.value.size })
  }

  async function updatePatient(patientId, data) {
    const updated = await adminApi.updatePatient(patientId, data)
    patientPage.value = {
      ...patientPage.value,
      content: patientPage.value.content.map((p) => (p.id === updated.id ? updated : p)),
    }
    usePatientDirectoryStore().put(updated)
    return updated
  }

  function reset() {
    doctorEmails.value = {}
    doctorPage.value = emptyPage()
    appointments.value = []
    patientPage.value = emptyPage()
  }

  return {
    doctorPage, doctorEmails, searchDoctors, findDoctors, updateDoctor, createDoctor,
    createDepartment,
    appointments, searchAppointments, cancelAppointment,
    patientPage, searchPatients, updatePatient,
    reset,
  }
})
