<script setup>
import { BLOOD_TYPES, GENDERS, isoDate } from '@/utils/format'

// Used as <PatientFields v-model:form="form" />; errors come from the backend.
const form = defineModel('form', { type: Object, required: true })
defineProps({
  errors: { type: Object, default: () => ({}) },
  idPrefix: { type: String, default: 'patient' },
})

const today = isoDate()
</script>

<template>
  <div class="fields-2">
    <div class="field">
      <label :for="`${idPrefix}-firstName`">Ad</label>
      <input :id="`${idPrefix}-firstName`" v-model="form.firstName" autocomplete="given-name" maxlength="50" required />
      <p v-if="errors.firstName" class="field-error">{{ errors.firstName }}</p>
    </div>
    <div class="field">
      <label :for="`${idPrefix}-lastName`">Soyad</label>
      <input :id="`${idPrefix}-lastName`" v-model="form.lastName" autocomplete="family-name" maxlength="50" required />
      <p v-if="errors.lastName" class="field-error">{{ errors.lastName }}</p>
    </div>
    <div class="field">
      <label :for="`${idPrefix}-birthDate`">Doğum tarihi</label>
      <input :id="`${idPrefix}-birthDate`" v-model="form.birthDate" type="date" :max="today" autocomplete="bday" required />
      <p v-if="errors.birthDate" class="field-error">{{ errors.birthDate }}</p>
    </div>
    <div class="field">
      <label :for="`${idPrefix}-phone`">Telefon</label>
      <input :id="`${idPrefix}-phone`" v-model="form.phone" type="tel" autocomplete="tel" maxlength="20" required />
      <p v-if="errors.phone" class="field-error">{{ errors.phone }}</p>
    </div>
    <div class="field">
      <label :for="`${idPrefix}-gender`">Cinsiyet</label>
      <select :id="`${idPrefix}-gender`" v-model="form.gender" required>
        <option value="" disabled>Seçin</option>
        <option v-for="(label, value) in GENDERS" :key="value" :value="value">{{ label }}</option>
      </select>
      <p v-if="errors.gender" class="field-error">{{ errors.gender }}</p>
    </div>
    <div class="field">
      <label :for="`${idPrefix}-bloodType`">Kan grubu</label>
      <select :id="`${idPrefix}-bloodType`" v-model="form.bloodType" required>
        <option value="" disabled>Seçin</option>
        <option v-for="(label, value) in BLOOD_TYPES" :key="value" :value="value">{{ label }}</option>
      </select>
      <p v-if="errors.bloodType" class="field-error">{{ errors.bloodType }}</p>
    </div>
  </div>
</template>
