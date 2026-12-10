<script setup>
import { computed } from 'vue'

/**
 * 24-hour time picker ("HH:MM"). <input type="time"> follows the browser/OS locale and may show
 * AM/PM, so hours and minutes are two plain selects instead.
 */
const model = defineModel({ type: String, default: '' })
const props = defineProps({
  label: { type: String, required: true }, // for screen readers, e.g. "Pazartesi başlangıç"
  minuteStep: { type: Number, default: 5 },
})

const pad = (n) => String(n).padStart(2, '0')
const hours = Array.from({ length: 24 }, (_, h) => pad(h))

const hour = computed(() => (model.value ? model.value.slice(0, 2) : ''))
const minute = computed(() => (model.value ? model.value.slice(3, 5) : ''))

// Step minutes, plus the current value if it is off the step (e.g. 12:07 saved earlier)
const minutes = computed(() => {
  const list = Array.from({ length: Math.ceil(60 / props.minuteStep) }, (_, i) => pad(i * props.minuteStep))
  return minute.value && !list.includes(minute.value) ? [...list, minute.value].sort() : list
})

const setHour = (h) => { model.value = `${h}:${minute.value || '00'}` }
const setMinute = (m) => { model.value = `${hour.value || '00'}:${m}` }
</script>

<template>
  <span class="time-select" role="group" :aria-label="label">
    <select :value="hour" :aria-label="`${label} saat`" @change="setHour($event.target.value)">
      <option v-if="!hour" value="" disabled>--</option>
      <option v-for="h in hours" :key="h" :value="h">{{ h }}</option>
    </select>
    <span aria-hidden="true">:</span>
    <select :value="minute" :aria-label="`${label} dakika`" @change="setMinute($event.target.value)">
      <option v-if="!minute" value="" disabled>--</option>
      <option v-for="m in minutes" :key="m" :value="m">{{ m }}</option>
    </select>
  </span>
</template>
