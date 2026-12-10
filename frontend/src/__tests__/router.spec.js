import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

vi.mock('@/api', () => ({
  authApi: { me: vi.fn() },
  patientApi: {},
  appointmentApi: {},
  doctorApi: {},
  catalogApi: { departments: vi.fn().mockResolvedValue([]), doctors: vi.fn().mockResolvedValue([]) },
}))

const { authApi } = await import('@/api')
const { ApiError } = await import('@/api/http')

async function freshRouter() {
  vi.resetModules()
  setActivePinia(createPinia())
  const { default: router } = await import('@/router')
  return router
}

describe('router guard', () => {
  beforeEach(() => vi.clearAllMocks())

  it('sends anonymous users to login, remembering where they wanted to go', async () => {
    authApi.me.mockRejectedValue(new ApiError(401))
    const router = await freshRouter()

    await router.push('/appointments')

    expect(router.currentRoute.value.name).toBe('login')
    expect(router.currentRoute.value.query.redirect).toBe('/appointments')
  })

  it('keeps a doctor out of patient pages', async () => {
    authApi.me.mockResolvedValue({ id: 4, email: 'dr@example.com', role: 'DOCTOR' })
    const router = await freshRouter()

    await router.push('/profile')

    expect(router.currentRoute.value.name).toBe('doctor-desk')
  })

  it('keeps a patient out of the doctor page', async () => {
    authApi.me.mockResolvedValue({ id: 10, email: 'p@example.com', role: 'PATIENT' })
    const router = await freshRouter()

    await router.push('/doctor')

    expect(router.currentRoute.value.name).toBe('home')
  })

  it('sends logged-in users away from the login page', async () => {
    authApi.me.mockResolvedValue({ id: 10, email: 'p@example.com', role: 'PATIENT' })
    const router = await freshRouter()

    await router.push('/login')

    expect(router.currentRoute.value.name).toBe('home')
  })

  it('opens the admin panel for an admin, on the appointments tab', async () => {
    authApi.me.mockResolvedValue({ id: 1, email: 'admin@example.com', role: 'ADMIN' })
    const router = await freshRouter()

    await router.push('/admin')

    expect(router.currentRoute.value.name).toBe('admin-appointments')
  })

  it.each([
    ['PATIENT', 'home'],
    ['DOCTOR', 'doctor-desk'],
  ])('keeps a %s out of every admin page', async (role, expected) => {
    authApi.me.mockResolvedValue({ id: 5, email: 'x@example.com', role })
    const router = await freshRouter()

    for (const path of ['/admin', '/admin/doctors', '/admin/patients', '/admin/departments']) {
      await router.push(path)
      expect(router.currentRoute.value.name).toBe(expected)
    }
  })

  it('sends an anonymous user from an admin page to login', async () => {
    authApi.me.mockRejectedValue(new ApiError(401))
    const router = await freshRouter()

    await router.push('/admin/patients')

    expect(router.currentRoute.value.name).toBe('login')
    expect(router.currentRoute.value.query.redirect).toBe('/admin/patients')
  })

  it('opens on the home page; the doctor list is a page of its own', async () => {
    authApi.me.mockRejectedValue(new ApiError(401))
    const router = await freshRouter()

    await router.push('/')
    expect(router.currentRoute.value.name).toBe('home')

    await router.push('/doctors?department=2')
    expect(router.currentRoute.value.name).toBe('doctors')
  })

  it('keeps a patient out of the doctor schedule page', async () => {
    authApi.me.mockResolvedValue({ id: 10, email: 'p@example.com', role: 'PATIENT' })
    const router = await freshRouter()

    await router.push('/doctor/schedule')

    expect(router.currentRoute.value.name).toBe('home')
  })
})
