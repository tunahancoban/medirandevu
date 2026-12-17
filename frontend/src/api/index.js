import { request } from './http'

const id = (value) => encodeURIComponent(String(value))

export const authApi = {
  me: () => request('/api/auth/me', { expect401: true }),
  login: (email, password) =>
    request('/api/auth/login', { method: 'POST', body: { email, password }, expect401: true }),
  register: (email, password) => request('/api/auth/register', { method: 'POST', body: { email, password } }),
  logout: () => request('/api/auth/logout', { method: 'POST', expect401: true }),
  // Own email and/or password; currentPassword is always required. Renews the session cookie.
  updateAccount: ({ email, newPassword, currentPassword }) =>
    request('/api/auth/me', { method: 'PUT', body: { email, newPassword, currentPassword } }),
}

export const catalogApi = {
  departments: () => request('/api/departments'),
  // One page of active doctors: { content, page, size, totalElements, totalPages }
  doctors: ({ departmentId, q, page = 0, size = 12, sortBy = 'lastName', ascending = true } = {}) =>
    request('/api/doctors', { query: { departmentId, q, page, size, sortBy, ascending } }),
  doctor: (doctorId) => request(`/api/doctors/${id(doctorId)}`),
}

export const appointmentApi = {
  availability: (doctorId, date) => request('/api/appointments/availability', { query: { doctorId, date } }),
  book: (doctorId, start) => request('/api/appointments', { method: 'POST', body: { doctorId, start } }),
  mine: () => request('/api/appointments/me'),
  cancel: (appointmentId) => request(`/api/appointments/${id(appointmentId)}/cancel`, { method: 'PATCH' }),
  doctorMine: (date) => request('/api/appointments/doctor/me', { query: { date } }),
}

export const patientApi = {
  me: () => request('/api/patients/me'),
  create: (profile) => request('/api/patients/me', { method: 'POST', body: profile }),
  update: (profile) => request('/api/patients/me', { method: 'PUT', body: profile }),
}

export const doctorApi = {
  me: () => request('/api/doctors/me'),
  schedule: (doctorId) => request(`/api/doctors/${id(doctorId)}/schedule`),
  // Replaces the whole week of the logged-in doctor
  updateMySchedule: (days) => request('/api/doctors/me/schedule', { method: 'PUT', body: { days } }),
  // Closed days: no appointment can be booked on them
  timeOff: () => request('/api/doctors/me/time-off'),
  addTimeOff: ({ from, to, reason }) =>
    request('/api/doctors/me/time-off', { method: 'POST', body: { from, to: to || null, reason: reason || null } }),
  removeTimeOff: (date) => request(`/api/doctors/me/time-off/${id(date)}`, { method: 'DELETE' }),
}

export const directoryApi = {
  // Appointments carry the patient's auth user id; this returns the matching profile
  patientByUser: (userId) => request(`/api/patients/by-user/${id(userId)}`),
}

export const adminApi = {
  appointments: ({ from, to, doctorId, patientId, status } = {}) =>
    request('/api/appointments', { query: { from, to, doctorId, patientId, status } }),
  cancelAppointment: (appointmentId) => request(`/api/appointments/${id(appointmentId)}/cancel`, { method: 'PATCH' }),

  // One page of every doctor, inactive ones included
  doctors: ({ q, page = 0, size = 20, sortBy = 'lastName', ascending = true } = {}) =>
    request('/api/doctors/all', { query: { q, page, size, sortBy, ascending } }),
  updateDoctor: (doctorId, doctor) => request(`/api/doctors/${id(doctorId)}`, { method: 'PUT', body: doctor }),
  // Also carries the profile fields: doctor-service creates the profile from them (Kafka)
  createDoctorAccount: (account) => request('/api/auth/doctors', { method: 'POST', body: account }),
  // Doctor accounts whose profile has not been confirmed by doctor-service yet
  pendingDoctors: () => request('/api/auth/doctors/pending'),
  // Sends the account's profile data again; the result arrives later (202, no body)
  retryDoctorProfile: (userId) => request(`/api/auth/doctors/${id(userId)}/profile-retry`, { method: 'POST' }),
  // Accounts (id, email, role) by auth user id; at most 100 ids per call
  users: (userIds) => request('/api/auth/users', { query: { ids: userIds.join(',') } }),

  createDepartment: (department) => request('/api/departments', { method: 'POST', body: department }),

  // One page of patients, by surname: { content, page, size, totalElements, totalPages }
  patients: ({ q, page = 0, size = 20, sortBy = 'lastName' } = {}) =>
    request('/api/patients', { query: { q, page, size, sortBy } }),
  updatePatient: (patientId, profile) => request(`/api/patients/${id(patientId)}`, { method: 'PUT', body: profile }),
}
