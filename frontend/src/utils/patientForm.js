export const emptyPatientForm = () => ({ firstName: '', lastName: '', birthDate: '', gender: '', phone: '', bloodType: '' })

/** Copies the editable fields of a PatientResponse into a form object. */
export function patientToForm(profile) {
  const form = emptyPatientForm()
  for (const key of Object.keys(form)) form[key] = profile?.[key] ?? ''
  return form
}

/** Request body for create/update: spaces are removed from the phone number. */
export const formToPatient = (form) => ({ ...form, phone: form.phone.replace(/\s+/g, '') })
