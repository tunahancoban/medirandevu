// Weekly working hours of a doctor. Mirrors the checks of doctor-service
// (ScheduleServiceImpl.validate) so mistakes show up before saving; the server checks again.

export const DAYS = [
  { key: 'MONDAY', label: 'Pazartesi' },
  { key: 'TUESDAY', label: 'Salı' },
  { key: 'WEDNESDAY', label: 'Çarşamba' },
  { key: 'THURSDAY', label: 'Perşembe' },
  { key: 'FRIDAY', label: 'Cuma' },
  { key: 'SATURDAY', label: 'Cumartesi' },
  { key: 'SUNDAY', label: 'Pazar' },
]

export const MIN_SLOT = 5
export const MAX_SLOT = 120
export const SLOT_OPTIONS = [10, 15, 20, 30, 45, 60]

const hhmm = (t) => (t ? String(t).slice(0, 5) : '')
const toMinutes = (t) => {
  const [h, m] = hhmm(t).split(':').map(Number)
  return h * 60 + m
}

/** One editable row per weekday; days missing from the server are "not working". */
export function rowsFromSchedule(schedule = []) {
  const byDay = new Map(schedule.map((s) => [s.dayOfWeek, s]))
  return DAYS.map(({ key, label }) => {
    const s = byDay.get(key)
    return {
      dayOfWeek: key,
      label,
      working: Boolean(s),
      startTime: hhmm(s?.startTime) || '09:00',
      endTime: hhmm(s?.endTime) || '17:00',
      slotMinutes: s?.slotMinutes ?? 30,
      hasBreak: Boolean(s?.breakStart),
      breakStart: hhmm(s?.breakStart) || '12:00',
      breakEnd: hhmm(s?.breakEnd) || '13:00',
    }
  })
}

/** Body of PUT /api/doctors/me/schedule: only working days, break only when set. */
export function scheduleRequest(rows) {
  return {
    days: rows
      .filter((r) => r.working)
      .map((r) => ({
        dayOfWeek: r.dayOfWeek,
        startTime: r.startTime,
        endTime: r.endTime,
        slotMinutes: Number(r.slotMinutes),
        breakStart: r.hasBreak ? r.breakStart : null,
        breakEnd: r.hasBreak ? r.breakEnd : null,
      })),
  }
}

/** Error message for one row, or '' when it is fine (or not a working day). */
export function rowError(r) {
  if (!r.working) return ''
  if (!r.startTime || !r.endTime) return 'Başlangıç ve bitiş saatini girin.'
  const slot = Number(r.slotMinutes)
  if (!Number.isInteger(slot) || slot < MIN_SLOT || slot > MAX_SLOT) {
    return `Randevu süresi ${MIN_SLOT}–${MAX_SLOT} dakika olmalı.`
  }
  const start = toMinutes(r.startTime)
  const end = toMinutes(r.endTime)
  if (end <= start) return 'Bitiş saati başlangıçtan sonra olmalı.'

  if (!r.hasBreak) {
    return end - start < slot ? 'Çalışma süresine en az bir randevu sığmalı.' : ''
  }
  if (!r.breakStart || !r.breakEnd) return 'Mola başlangıç ve bitişini girin.'
  const bStart = toMinutes(r.breakStart)
  const bEnd = toMinutes(r.breakEnd)
  if (bStart <= start || bEnd >= end) return 'Mola, çalışma saatlerinin içinde olmalı.'
  if (bEnd <= bStart) return 'Mola bitişi başlangıcından sonra olmalı.'
  if (bStart - start < slot && end - bEnd < slot) return 'Moladan önce veya sonra en az bir randevu sığmalı.'
  return ''
}

/** How many appointments fit into the day (same rule as the server's slot generation). */
export function slotCount(r) {
  if (!r.working || rowError(r)) return 0
  const slot = Number(r.slotMinutes)
  const fit = (from, to) => Math.max(0, Math.floor((to - from) / slot))
  const start = toMinutes(r.startTime)
  const end = toMinutes(r.endTime)
  if (!r.hasBreak) return fit(start, end)
  return fit(start, toMinutes(r.breakStart)) + fit(toMinutes(r.breakEnd), end)
}

/** Server messages start with the English day name ("MONDAY: ..."): show the Turkish one. */
export function localizeDays(message) {
  return DAYS.reduce((text, { key, label }) => text.replaceAll(key, label), message ?? '')
}
