import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '@/api/http'

vi.mock('@/api', () => ({
  catalogApi: { departments: vi.fn(), doctors: vi.fn(), doctor: vi.fn() },
}))

const { catalogApi } = await import('@/api')
const { useCatalogStore } = await import('@/stores/catalog')

const doc = (id, last = 'Yılmaz') => ({ id, firstName: 'Ayşe', lastName: last, title: 'Dr.', departmentId: 2, departmentName: 'Göz' })

describe('catalog store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('asks the server for one page and remembers the doctors on it', async () => {
    catalogApi.doctors.mockResolvedValue({ content: [doc(1), doc(2)], page: 1, size: 12, totalElements: 14, totalPages: 2 })
    const catalog = useCatalogStore()

    const page = await catalog.searchDoctors({ departmentId: 2, q: 'ayşe', page: 1, size: 12, sortBy: 'lastName' })

    expect(catalogApi.doctors).toHaveBeenCalledWith({ departmentId: 2, q: 'ayşe', page: 1, size: 12, sortBy: 'lastName' })
    expect(page.totalElements).toBe(14)
    expect(catalog.doctorsById.get(2).id).toBe(2)
  })

  it('fetches only the doctors whose names it does not know yet', async () => {
    catalogApi.doctors.mockResolvedValue({ content: [doc(1)], page: 0, size: 12, totalElements: 1, totalPages: 1 })
    catalogApi.doctor.mockImplementation(async (id) => {
      if (id === 3) throw new ApiError(404)
      return doc(id, 'Acar')
    })
    const catalog = useCatalogStore()
    await catalog.searchDoctors({})

    await catalog.ensureDoctors([1, 2, 2, 3, null])

    expect(catalogApi.doctor.mock.calls.map((c) => c[0])).toEqual([2, 3]) // 1 known, 2 asked once
    expect(catalog.doctorsById.get(2).lastName).toBe('Acar')
    expect(catalog.doctorsById.has(3)).toBe(false) // a missing doctor does not break the others
  })

  it('loads departments once', async () => {
    catalogApi.departments.mockResolvedValue([{ id: 2, name: 'Göz' }])
    const catalog = useCatalogStore()

    await Promise.all([catalog.load(), catalog.load()])
    await catalog.load()

    expect(catalogApi.departments).toHaveBeenCalledTimes(1)
    expect(catalog.departments).toHaveLength(1)
  })
})
