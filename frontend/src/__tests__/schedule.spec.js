import { describe, expect, it } from 'vitest'
import { localizeDays, rowError, rowsFromSchedule, scheduleRequest, slotCount } from '@/utils/schedule'

const day = (overrides = {}) => ({
  dayOfWeek: 'MONDAY', label: 'Pazartesi', working: true,
  startTime: '09:00', endTime: '17:00', slotMinutes: 30,
  hasBreak: false, breakStart: '12:00', breakEnd: '13:00',
  ...overrides,
})

describe('schedule rows', () => {
  it('turns the server schedule into seven rows, Monday first', () => {
    const rows = rowsFromSchedule([
      { dayOfWeek: 'TUESDAY', startTime: '08:30:00', endTime: '12:00:00', slotMinutes: 20, breakStart: null, breakEnd: null },
    ])

    expect(rows.map((r) => r.dayOfWeek)).toEqual(['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'])
    expect(rows[0].working).toBe(false)
    expect(rows[1]).toMatchObject({ working: true, startTime: '08:30', endTime: '12:00', slotMinutes: 20, hasBreak: false })
  })

  it('sends only working days, with the break only when it is on', () => {
    const rows = rowsFromSchedule([])
    rows[0] = day({ hasBreak: true })
    rows[2] = day({ dayOfWeek: 'WEDNESDAY', hasBreak: false })

    expect(scheduleRequest(rows).days).toEqual([
      { dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '17:00', slotMinutes: 30, breakStart: '12:00', breakEnd: '13:00' },
      { dayOfWeek: 'WEDNESDAY', startTime: '09:00', endTime: '17:00', slotMinutes: 30, breakStart: null, breakEnd: null },
    ])
  })

  it('round-trips: a loaded schedule produces the same request', () => {
    const server = [
      { dayOfWeek: 'FRIDAY', startTime: '10:00:00', endTime: '16:00:00', slotMinutes: 15, breakStart: '12:30:00', breakEnd: '13:15:00' },
    ]
    expect(scheduleRequest(rowsFromSchedule(server)).days).toEqual([
      { dayOfWeek: 'FRIDAY', startTime: '10:00', endTime: '16:00', slotMinutes: 15, breakStart: '12:30', breakEnd: '13:15' },
    ])
  })
})

describe('rowError (same rules as doctor-service)', () => {
  it.each([
    ['a normal day', day(), ''],
    ['a day off, whatever its times', day({ working: false, endTime: '08:00' }), ''],
    ['a valid break', day({ hasBreak: true }), ''],
    ['end before start', day({ endTime: '08:00' }), 'Bitiş saati'],
    ['end equal to start', day({ endTime: '09:00' }), 'Bitiş saati'],
    ['slot too short', day({ slotMinutes: 4 }), 'Randevu süresi'],
    ['slot too long', day({ slotMinutes: 121 }), 'Randevu süresi'],
    ['no slot fits', day({ endTime: '09:20' }), 'en az bir randevu'],
    ['break starting at opening', day({ hasBreak: true, breakStart: '09:00' }), 'içinde'],
    ['break ending at closing', day({ hasBreak: true, breakEnd: '17:00' }), 'içinde'],
    ['break reversed', day({ hasBreak: true, breakStart: '13:00', breakEnd: '12:00' }), 'Mola bitişi'],
    ['no slot around the break', day({ endTime: '10:00', hasBreak: true, breakStart: '09:10', breakEnd: '09:50' }), 'Moladan önce'],
    ['missing time', day({ startTime: '' }), 'Başlangıç ve bitiş'],
  ])('%s', (_, row, expected) => {
    // '' expects no error; otherwise the message must contain the given text
    expect(rowError(row) === '').toBe(expected === '')
    expect(rowError(row)).toContain(expected)
  })
})

describe('slotCount (same rule as the server slot generation)', () => {
  it('drops a leftover shorter than one slot', () => {
    expect(slotCount(day({ endTime: '10:45', slotMinutes: 30 }))).toBe(3)
  })

  it('starts the afternoon right after the break', () => {
    // 09:00–12:10 → 6 slots (10 min left over), 13:00–17:00 → 8 slots
    expect(slotCount(day({ hasBreak: true, breakStart: '12:10' }))).toBe(14)
  })

  it('is 0 for a day off or an invalid day', () => {
    expect(slotCount(day({ working: false }))).toBe(0)
    expect(slotCount(day({ endTime: '08:00' }))).toBe(0)
  })
})

describe('localizeDays', () => {
  it('shows Turkish day names in server messages', () => {
    expect(localizeDays('WEDNESDAY: mola çalışma saatlerinin içinde olmalı')).toBe('Çarşamba: mola çalışma saatlerinin içinde olmalı')
  })
})
