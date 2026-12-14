import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { authApi } from '@/api'
import { usePatientStore } from './patient'
import { useAppointmentStore } from './appointments'
import { useDoctorDeskStore } from './doctorDesk'
import { useAdminStore } from './admin'
import { usePatientDirectoryStore } from './patientDirectory'

/**
 * Who is logged in. Only the public user info (id, email, role) is kept, in memory only:
 * the token stays in the HttpOnly cookie, and nothing goes to localStorage/sessionStorage.
 * After a page reload the session is asked again from the server with /api/auth/me.
 */
export const useAuthStore = defineStore('auth', () => {
  const user = ref(null)
  const ready = ref(false)
  let pending = null

  const isAuthenticated = computed(() => user.value !== null)
  const role = computed(() => user.value?.role ?? null)
  const hasRole = (...roles) => roles.includes(role.value)

  /** Resolves once the session state is known; safe to call many times (router guard). */
  function init() {
    if (ready.value) return Promise.resolve()
    pending ??= authApi
      .me()
      .then((me) => { user.value = me })
      .catch(() => { user.value = null })
      .finally(() => {
        ready.value = true
        pending = null
      })
    return pending
  }

  async function login(email, password) {
    const me = await authApi.login(email, password)
    // Data of a previous user must never show up for the new one
    resetUserData()
    user.value = me
    ready.value = true
    return me
  }

  async function register(email, password) {
    await authApi.register(email, password)
    return login(email, password)
  }

  async function logout() {
    try {
      await authApi.logout()
    } finally {
      clearSession()
    }
  }

  /**
   * Changes the logged-in user's email and/or password. Only the fields that change are sent;
   * the server answers with the updated user and a fresh session cookie.
   */
  async function updateAccount({ email, newPassword, currentPassword }) {
    user.value = await authApi.updateAccount({
      email: email || null,
      newPassword: newPassword || null,
      currentPassword,
    })
    return user.value
  }

  /** Forget the user locally, e.g. after a 401 (the cookie has expired). */
  function clearSession() {
    user.value = null
    ready.value = true
    resetUserData()
  }

  function resetUserData() {
    usePatientStore().reset()
    useAppointmentStore().reset()
    useDoctorDeskStore().reset()
    useAdminStore().reset()
    usePatientDirectoryStore().reset()
  }

  return { user, ready, isAuthenticated, role, hasRole, init, login, register, logout, updateAccount, clearSession }
})
