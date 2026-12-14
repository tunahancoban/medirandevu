import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '@/api/http'

vi.mock('@/api', () => ({
  authApi: { me: vi.fn(), login: vi.fn(), register: vi.fn(), logout: vi.fn(), updateAccount: vi.fn() },
  patientApi: { me: vi.fn() },
  appointmentApi: { mine: vi.fn() },
  doctorApi: { me: vi.fn() },
}))

const { authApi } = await import('@/api')
const { useAuthStore } = await import('@/stores/auth')
const { default: AccountView } = await import('@/views/AccountView.vue')

const DOCTOR = { id: 7, email: 'doktor@example.com', role: 'DOCTOR' }

function loggedIn(user = DOCTOR) {
  const auth = useAuthStore()
  auth.user = { ...user }
  auth.ready = true
  return auth
}

describe('auth store updateAccount', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('sends only what changes and keeps the updated user', async () => {
    const auth = loggedIn()
    authApi.updateAccount.mockResolvedValue({ ...DOCTOR, email: 'yeni@example.com' })

    await auth.updateAccount({ email: 'yeni@example.com', newPassword: '', currentPassword: 'eski1234' })

    expect(authApi.updateAccount).toHaveBeenCalledWith({
      email: 'yeni@example.com',
      newPassword: null,
      currentPassword: 'eski1234',
    })
    expect(auth.user.email).toBe('yeni@example.com')
    expect(auth.isAuthenticated).toBe(true)
  })

  it('keeps the user logged in when the current password is wrong', async () => {
    const auth = loggedIn()
    authApi.updateAccount.mockRejectedValue(new ApiError(400, { title: 'Incorrect password', detail: 'Mevcut şifre yanlış' }))

    await expect(auth.updateAccount({ newPassword: 'yenisifre1', currentPassword: 'yanlis' })).rejects.toThrow(
      'Mevcut şifre yanlış',
    )
    expect(auth.user).toEqual(DOCTOR)
  })
})

describe('AccountView', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  const mountView = () => mount(AccountView, { global: { plugins: [] } })

  it('starts with the current email and cannot be saved until something changes', () => {
    loggedIn()
    const wrapper = mountView()

    expect(wrapper.find('#email').element.value).toBe('doktor@example.com')
    expect(wrapper.find('button[type="submit"]').attributes('disabled')).toBeDefined()
  })

  it('requires the current password and a matching confirmation for a new password', async () => {
    loggedIn()
    const wrapper = mountView()
    const button = () => wrapper.find('button[type="submit"]')

    await wrapper.find('#newPassword').setValue('yenisifre1')
    await wrapper.find('#confirm').setValue('farkli123')
    await wrapper.find('#currentPassword').setValue('eski1234')
    expect(wrapper.text()).toContain('Şifreler eşleşmiyor.')
    expect(button().attributes('disabled')).toBeDefined()

    await wrapper.find('#confirm').setValue('yenisifre1')
    expect(button().attributes('disabled')).toBeUndefined()

    await wrapper.find('#currentPassword').setValue('')
    expect(button().attributes('disabled')).toBeDefined()
  })

  it('saves a new password without sending the unchanged email, then clears the password fields', async () => {
    loggedIn()
    authApi.updateAccount.mockResolvedValue(DOCTOR)
    const wrapper = mountView()

    await wrapper.find('#newPassword').setValue('yenisifre1')
    await wrapper.find('#confirm').setValue('yenisifre1')
    await wrapper.find('#currentPassword').setValue('eski1234')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(authApi.updateAccount).toHaveBeenCalledWith({
      email: null,
      newPassword: 'yenisifre1',
      currentPassword: 'eski1234',
    })
    expect(wrapper.find('[role="status"]').text()).toContain('güncellendi')
    expect(wrapper.find('#newPassword').element.value).toBe('')
    expect(wrapper.find('#currentPassword').element.value).toBe('')
  })

  it('shows the server error and clears the current password on failure', async () => {
    loggedIn()
    authApi.updateAccount.mockRejectedValue(new ApiError(409, { detail: 'Bu e-posta kullanımda' }))
    const wrapper = mountView()

    await wrapper.find('#email').setValue('baskasi@example.com')
    await wrapper.find('#currentPassword').setValue('eski1234')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[role="alert"]').text()).toBe('Bu e-posta kullanımda')
    expect(wrapper.find('#currentPassword').element.value).toBe('')
  })
})

describe('account route', () => {
  it('is open to every logged-in role', async () => {
    vi.resetModules()
    setActivePinia(createPinia())
    const { default: router } = await import('@/router')
    const route = router.getRoutes().find((r) => r.name === 'account')
    expect(route.meta.roles).toEqual(['PATIENT', 'DOCTOR', 'ADMIN'])
  })
})
