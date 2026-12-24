import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '@/api/http'

vi.mock('@/api', () => ({
  adminApi: {
    doctors: vi.fn(),
    updateDoctor: vi.fn(),
    createDoctorAccount: vi.fn(),
    pendingDoctors: vi.fn(),
    retryDoctorProfile: vi.fn(),
    createDepartment: vi.fn(),
    appointments: vi.fn(),
    cancelAppointment: vi.fn(),
    patients: vi.fn(),
    updatePatient: vi.fn(),
    users: vi.fn().mockResolvedValue([]),
  },
  directoryApi: { patientByUser: vi.fn() },
  catalogApi: { departments: vi.fn().mockResolvedValue([]), doctors: vi.fn(), doctor: vi.fn().mockResolvedValue({ id: 1, firstName: 'Ayşe', lastName: 'Yılmaz', title: 'Uzm. Dr.' }) },
}))

const { adminApi, directoryApi, catalogApi } = await import('@/api')
const { useAdminStore } = await import('@/stores/admin')
const { usePatientDirectoryStore } = await import('@/stores/patientDirectory')
const { useCatalogStore } = await import('@/stores/catalog')

const DOCTOR = { id: 1, userId: 4, firstName: 'Ayşe', lastName: 'Yılmaz', title: 'Uzm. Dr.', departmentId: 2, departmentName: 'Göz', active: true }
const NEW_DOCTOR = { email: 'dr@example.com', password: 'Secret123', departmentId: 2, firstName: 'Ali', lastName: 'Kaya', title: 'Dr.' }

describe('admin store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('creates a doctor with one request that carries the account and the profile fields', async () => {
    adminApi.createDoctorAccount.mockResolvedValue({ id: 42, email: 'dr@example.com', role: 'DOCTOR' })

    const account = await useAdminStore().createDoctor(NEW_DOCTOR)

    // doctor-service creates the profile itself from the Kafka message
    expect(adminApi.createDoctorAccount).toHaveBeenCalledTimes(1)
    expect(adminApi.createDoctorAccount).toHaveBeenCalledWith({
      email: 'dr@example.com', password: 'Secret123', departmentId: 2, firstName: 'Ali', lastName: 'Kaya', title: 'Dr.',
    })
    expect(account.id).toBe(42)
  })

  it('passes an account error on unchanged', async () => {
    adminApi.createDoctorAccount.mockRejectedValue(new ApiError(409, { detail: 'E-posta kayıtlı' }))

    const error = await useAdminStore().createDoctor(NEW_DOCTOR).catch((e) => e)

    expect(error.status).toBe(409)
  })

  it('loads the doctor accounts waiting for their profile', async () => {
    adminApi.pendingDoctors.mockResolvedValue([{ id: 102, email: 'p@example.com', waitingSeconds: 420 }])
    const admin = useAdminStore()

    await admin.loadPendingDoctors()

    expect(admin.pendingDoctors).toEqual([{ id: 102, email: 'p@example.com', waitingSeconds: 420 }])
  })

  it('asks auth-service to send a pending account\'s profile data again', async () => {
    adminApi.retryDoctorProfile.mockResolvedValue(null)

    await useAdminStore().retryDoctorProfile(102)

    expect(adminApi.retryDoctorProfile).toHaveBeenCalledWith(102)
  })

  it('passes a retry error on unchanged', async () => {
    adminApi.retryDoctorProfile.mockRejectedValue(new ApiError(409, { detail: 'Bu hesap profil beklemiyor.' }))

    const error = await useAdminStore().retryDoctorProfile(102).catch((e) => e)

    expect(error.status).toBe(409)
    expect(error.message).toBe('Bu hesap profil beklemiyor.')
  })

  it('replaces an updated doctor on the page and in the public cache', async () => {
    adminApi.doctors.mockResolvedValue({ content: [DOCTOR], page: 0, size: 20, totalElements: 1, totalPages: 1 })
    adminApi.updateDoctor.mockResolvedValue({ ...DOCTOR, active: false })
    const admin = useAdminStore()
    await admin.searchDoctors({ page: 0 })

    await admin.updateDoctor(1, { ...DOCTOR, active: false })

    expect(admin.doctorPage.content[0].active).toBe(false)
    expect(useCatalogStore().doctorsById.get(1).active).toBe(false)
  })

  it('searches the doctors tab one page at a time', async () => {
    adminApi.doctors.mockResolvedValue({ content: [DOCTOR], page: 2, size: 20, totalElements: 41, totalPages: 3 })
    const admin = useAdminStore()

    await admin.searchDoctors({ q: 'ayşe', page: 2 })

    expect(adminApi.doctors).toHaveBeenCalledWith({ q: 'ayşe', page: 2, size: 20 })
    expect(admin.doctorPage.totalElements).toBe(41)
  })

  it('loads a doctor page with one request, without emails', async () => {
    adminApi.doctors.mockResolvedValue({ content: [DOCTOR], page: 0, size: 20, totalElements: 1, totalPages: 1 })

    await useAdminStore().searchDoctors()

    // The email is fetched only for the row being edited
    expect(adminApi.users).not.toHaveBeenCalled()
  })

  it('remembers the doctors of the page, so other tabs know their names', async () => {
    adminApi.doctors.mockResolvedValue({ content: [DOCTOR], page: 0, size: 20, totalElements: 1, totalPages: 1 })

    await useAdminStore().searchDoctors()

    // The Appointments tab, opened from this row, finds the doctor without another request
    expect(useCatalogStore().doctorsById.get(DOCTOR.id)).toEqual(DOCTOR)
  })

  it('fetches the login email of one doctor', async () => {
    adminApi.users.mockResolvedValue([{ id: 4, email: 'ayse@example.com', role: 'DOCTOR' }])

    const email = await useAdminStore().doctorEmail(4)

    expect(adminApi.users).toHaveBeenCalledWith([4])
    expect(email).toBe('ayse@example.com')
  })

  it('gives no email, not an error, when it cannot be loaded', async () => {
    adminApi.users.mockRejectedValueOnce(new ApiError(503))

    expect(await useAdminStore().doctorEmail(4)).toBeNull()
  })

  it('gives no email for an unknown user', async () => {
    adminApi.users.mockResolvedValue([])

    expect(await useAdminStore().doctorEmail(4)).toBeNull()
  })

  it('finds a few doctors by name for the picker, inactive ones included', async () => {
    adminApi.doctors.mockResolvedValue({ content: [DOCTOR], page: 0, size: 8, totalElements: 1, totalPages: 1 })

    const page = await useAdminStore().findDoctors({ q: 'yıl', size: 8 })

    expect(adminApi.doctors).toHaveBeenCalledWith({ q: 'yıl', page: 0, size: 8 })
    expect(page.content).toEqual([DOCTOR])
  })

  it('loads patient names for the appointments it lists, and updates a cancelled one', async () => {
    adminApi.appointments.mockResolvedValue([
      { id: 5, doctorId: 1, patientId: 10, start: '2099-01-01T09:00:00', status: 'BOOKED' },
      { id: 6, doctorId: 1, patientId: 10, start: '2099-01-01T10:00:00', status: 'BOOKED' },
    ])
    directoryApi.patientByUser.mockResolvedValue({ id: 3, userId: 10, firstName: 'Ayşe', lastName: 'Yılmaz' })
    adminApi.cancelAppointment.mockResolvedValue({ id: 5, doctorId: 1, patientId: 10, start: '2099-01-01T09:00:00', status: 'CANCELLED' })
    const admin = useAdminStore()

    await admin.searchAppointments({ from: '2099-01-01' })
    await admin.cancelAppointment(5)

    expect(directoryApi.patientByUser).toHaveBeenCalledTimes(1) // same patient twice → one lookup
    expect(catalogApi.doctor).toHaveBeenCalledTimes(1) // doctor name for the table, once
    expect(catalogApi.doctor).toHaveBeenCalledWith(1)
    expect(usePatientDirectoryStore().nameOf(10)).toBe('Ayşe Yılmaz')
    expect(admin.appointments.map((a) => a.status)).toEqual(['CANCELLED', 'BOOKED'])
  })

  it('keeps the patient page and the directory in step after an edit', async () => {
    adminApi.patients.mockResolvedValue({ content: [{ id: 3, userId: 10, firstName: 'Ayşe', lastName: 'Yılmaz' }], page: 0, size: 20, totalElements: 1, totalPages: 1 })
    adminApi.updatePatient.mockResolvedValue({ id: 3, userId: 10, firstName: 'Fatma', lastName: 'Yılmaz' })
    const admin = useAdminStore()
    await admin.searchPatients({ q: 'ayşe' })

    await admin.updatePatient(3, {})

    expect(adminApi.patients).toHaveBeenCalledWith({ q: 'ayşe', page: 0, size: 20 })
    expect(admin.patientPage.content[0].firstName).toBe('Fatma')
    expect(usePatientDirectoryStore().nameOf(10)).toBe('Fatma Yılmaz')
  })
})

describe('patient directory', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('looks each user up once and falls back to the number when there is no profile', async () => {
    directoryApi.patientByUser.mockImplementation(async (uid) => {
      if (uid === 10) return { id: 3, userId: 10, firstName: 'Ayşe', lastName: 'Yılmaz' }
      throw new ApiError(404)
    })
    const directory = usePatientDirectoryStore()

    await directory.load([10, 11, 10])
    await directory.load([10, 11])

    expect(directoryApi.patientByUser).toHaveBeenCalledTimes(2)
    expect(directory.nameOf(10)).toBe('Ayşe Yılmaz')
    expect(directory.nameOf(11)).toBe('Hasta #11')
  })

  it('ignores a profile that belongs to another user', async () => {
    directoryApi.patientByUser.mockResolvedValue({ id: 3, userId: 99, firstName: 'Başka', lastName: 'Biri' })
    const directory = usePatientDirectoryStore()

    await directory.load([10])

    expect(directory.nameOf(10)).toBe('Hasta #10')
  })
})
