// The backend sends LocalDateTime without a zone ("2026-12-07T09:00:00"): hospital local time.
// JavaScript parses such strings as local time, which is what we want to show.

const dateFmt = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', weekday: 'long' })
// hourCycle h23: always 24-hour (00:00–23:59), never AM/PM
const timeFmt = new Intl.DateTimeFormat('tr-TR', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })

export const formatDate = (value) => dateFmt.format(new Date(value))
export const formatTime = (value) => timeFmt.format(new Date(value))
export const formatDateTime = (value) => `${formatDate(value)}, ${formatTime(value)}`

/** "YYYY-MM-DD" of a Date in local time (what <input type="date"> and the API use). */
export function isoDate(date = new Date()) {
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

export function addDays(isoDay, days) {
  const [y, m, d] = isoDay.split('-').map(Number)
  return isoDate(new Date(y, m - 1, d + days))
}

export const doctorName = (doctor) => (doctor ? `${doctor.title} ${doctor.firstName} ${doctor.lastName}` : '')

export const GENDERS = { FEMALE: 'Kadın', MALE: 'Erkek' }

export const BLOOD_TYPES = {
  A_POSITIVE: 'A Rh+', A_NEGATIVE: 'A Rh-',
  B_POSITIVE: 'B Rh+', B_NEGATIVE: 'B Rh-',
  AB_POSITIVE: 'AB Rh+', AB_NEGATIVE: 'AB Rh-',
  O_POSITIVE: '0 Rh+', O_NEGATIVE: '0 Rh-',
}

export const ROLES = { PATIENT: 'Hasta', DOCTOR: 'Doktor', ADMIN: 'Yönetici' }

/** Status text of an appointment, from the point of view of `viewer` (PATIENT, DOCTOR or ADMIN). */
export function statusLabel(a, viewer) {
  if (a.status !== 'CANCELLED') return new Date(a.start) > new Date() ? 'Aktif' : 'Tamamlandı'
  const own = { PATIENT: 'PATIENT', DOCTOR: 'DOCTOR', ADMIN: 'ADMIN' }[viewer]
  if (a.cancelledBy && a.cancelledBy === own) return 'İptal ettiniz'
  return {
    PATIENT: 'Hasta iptal etti',
    DOCTOR: 'Doktor iptal etti',
    ADMIN: 'Hastane iptal etti',
  }[a.cancelledBy] ?? 'İptal edildi'
}

/** A positive whole-number id from a route query value (?doctorId=7), otherwise null. */
export function idFromQuery(value) {
  const id = Number(value)
  return Number.isInteger(id) && id > 0 ? id : null
}
