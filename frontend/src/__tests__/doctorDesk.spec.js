import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

vi.mock('@/api', () => ({
  doctorApi: { me: vi.fn(), schedule: vi.fn(), updateMySchedule: vi.fn(), timeOff: vi.fn(), addTimeOff: vi.fn(), removeTimeOff: vi.fn() },
  appointmentApi: { doctorMine: vi.fn(), cancel: vi.fn() },
  directoryApi: { patientByUser: vi.fn().mockResolvedValue(null) },
}))

const { doctorApi, appointmentApi } = await import('@/api')
const { useDoctorDeskStore } = await import('@/stores/doctorDesk')

const appt = (id, start, status = 'BOOKED') => ({ id, doctorId: 1, patientId: 10, start, end: start, status })

describe('doctor desk store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('finds the active appointments inside the days to close (both ends included)', async () => {
    appointmentApi.doctorMine.mockResolvedValue([
      appt(1, '2099-01-04T09:00:00'),
      appt(2, '2099-01-05T09:00:00'),
      appt(3, '2099-01-07T16:30:00'),
      appt(4, '2099-01-08T09:00:00'),
    ])

    const found = await useDoctorDeskStore().activeAppointmentsBetween('2099-01-05', '2099-01-07')

    expect(appointmentApi.doctorMine).toHaveBeenCalledWith(null) // upcoming active ones
    expect(found.map((a) => a.id)).toEqual([2, 3])
  })

  it('a single day is used when there is no end date', async () => {
    appointmentApi.doctorMine.mockResolvedValue([appt(1, '2099-01-05T09:00:00'), appt(2, '2099-01-06T09:00:00')])

    const found = await useDoctorDeskStore().activeAppointmentsBetween('2099-01-05', '')

    expect(found.map((a) => a.id)).toEqual([1])
  })

  it('keeps closed days sorted and removes a reopened one', async () => {
    doctorApi.timeOff.mockResolvedValue([{ date: '2099-01-10', reason: null }])
    doctorApi.addTimeOff.mockResolvedValue([{ date: '2099-01-05', reason: 'İzin' }])
    doctorApi.removeTimeOff.mockResolvedValue(null)
    const desk = useDoctorDeskStore()

    await desk.loadTimeOff()
    await desk.addTimeOff({ from: '2099-01-05', to: '', reason: 'İzin' })
    expect(desk.timeOff.map((t) => t.date)).toEqual(['2099-01-05', '2099-01-10'])

    await desk.removeTimeOff('2099-01-10')
    expect(doctorApi.removeTimeOff).toHaveBeenCalledWith('2099-01-10')
    expect(desk.timeOff.map((t) => t.date)).toEqual(['2099-01-05'])
  })

  it('replaces a cancelled appointment in the list', async () => {
    appointmentApi.doctorMine.mockResolvedValue([appt(1, '2099-01-05T09:00:00'), appt(2, '2099-01-05T10:00:00')])
    appointmentApi.cancel.mockResolvedValue({ ...appt(1, '2099-01-05T09:00:00', 'CANCELLED'), cancelledBy: 'DOCTOR' })
    const desk = useDoctorDeskStore()
    await desk.loadAppointments('2099-01-05')

    await desk.cancelAppointment(1)

    expect(desk.appointments.map((a) => a.status)).toEqual(['CANCELLED', 'BOOKED'])
    expect(desk.appointments[0].cancelledBy).toBe('DOCTOR')
  })
})
