import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '@/api/http'

vi.mock('@/api', () => ({
  authApi: { me: vi.fn(), login: vi.fn(), register: vi.fn(), logout: vi.fn() },
  patientApi: { me: vi.fn() },
  appointmentApi: { mine: vi.fn() },
  doctorApi: { me: vi.fn() },
}))

const { authApi, patientApi, appointmentApi } = await import('@/api')
const { useAuthStore } = await import('@/stores/auth')
const { usePatientStore } = await import('@/stores/patient')
const { useAppointmentStore } = await import('@/stores/appointments')

const PATIENT = { id: 10, email: 'ayse@example.com', role: 'PATIENT' }

describe('auth store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('restores the session from the cookie with a single /me call', async () => {
    authApi.me.mockResolvedValue(PATIENT)
    const auth = useAuthStore()

    await Promise.all([auth.init(), auth.init()])
    await auth.init()

    expect(authApi.me).toHaveBeenCalledTimes(1)
    expect(auth.user).toEqual(PATIENT)
    expect(auth.hasRole('PATIENT')).toBe(true)
    expect(auth.hasRole('DOCTOR', 'ADMIN')).toBe(false)
  })

  it('is anonymous when /me fails', async () => {
    authApi.me.mockRejectedValue(new ApiError(401))
    const auth = useAuthStore()

    await auth.init()

    expect(auth.ready).toBe(true)
    expect(auth.isAuthenticated).toBe(false)
  })

  it('never writes anything to web storage', async () => {
    const setItem = vi.spyOn(Storage.prototype, 'setItem')
    authApi.login.mockResolvedValue(PATIENT)

    await useAuthStore().login('ayse@example.com', 'secret123')

    expect(setItem).not.toHaveBeenCalled()
    setItem.mockRestore()
  })

  it('clears the previous user data when someone else logs in', async () => {
    patientApi.me.mockResolvedValue({ id: 1, userId: 10, firstName: 'Ayşe' })
    appointmentApi.mine.mockResolvedValue([{ id: 5, status: 'BOOKED', start: '2099-01-01T09:00:00' }])
    const patient = usePatientStore()
    const appointments = useAppointmentStore()
    await patient.load()
    await appointments.load()

    authApi.login.mockResolvedValue({ id: 11, email: 'other@example.com', role: 'PATIENT' })
    await useAuthStore().login('other@example.com', 'secret123')

    expect(patient.profile).toBeNull()
    expect(patient.loaded).toBe(false)
    expect(appointments.items).toEqual([])
  })

  it('forgets the user even if the logout request fails', async () => {
    authApi.login.mockResolvedValue(PATIENT)
    authApi.logout.mockRejectedValue(new ApiError(0))
    const auth = useAuthStore()
    await auth.login('ayse@example.com', 'secret123')

    await expect(auth.logout()).rejects.toBeInstanceOf(ApiError)

    expect(auth.user).toBeNull()
  })

  it('logs in right after registering', async () => {
    authApi.register.mockResolvedValue(PATIENT)
    authApi.login.mockResolvedValue(PATIENT)

    await useAuthStore().register('ayse@example.com', 'secret123')

    expect(authApi.login).toHaveBeenCalledWith('ayse@example.com', 'secret123')
    expect(useAuthStore().isAuthenticated).toBe(true)
  })
})

describe('patient store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('treats 404 as "no profile yet"', async () => {
    patientApi.me.mockRejectedValue(new ApiError(404))
    const patient = usePatientStore()

    await patient.load()

    expect(patient.loaded).toBe(true)
    expect(patient.hasProfile).toBe(false)
  })

  it('passes other errors on', async () => {
    patientApi.me.mockRejectedValue(new ApiError(503))
    await expect(usePatientStore().load()).rejects.toMatchObject({ status: 503 })
  })
})
