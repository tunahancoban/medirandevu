<script setup>
import { computed, onBeforeUnmount, ref, useId, watch } from 'vue'
import { doctorName } from '@/utils/format'

/**
 * Pick one doctor by typing part of the name (server-side search), instead of a select box
 * with every doctor. Usage: <DoctorPicker v-model="doctor" :search="fn" />, where
 * fn({ q, size }) returns a page ({ content }) and the model is the chosen doctor or null.
 */
const model = defineModel({ type: Object, default: null })
const props = defineProps({
  search: { type: Function, required: true },
  label: { type: String, default: 'Doktor' },
  placeholder: { type: String, default: 'Doktor adı yazın…' },
  minChars: { type: Number, default: 2 },
  limit: { type: Number, default: 8 },
})

const uid = useId()
const inputId = `${uid}-input`
const listId = `${uid}-list`

const text = ref('')
const results = ref([])
const open = ref(false)
const active = ref(-1)
const loading = ref(false)
const error = ref('')

let timer = null
let requestNo = 0 // answers of older searches that arrive late are ignored

const tooShort = computed(() => text.value.trim().length < props.minChars)
const optionId = (i) => `${uid}-opt-${i}`

watch(text, () => {
  clearTimeout(timer)
  active.value = -1
  error.value = ''
  if (tooShort.value) {
    results.value = []
    loading.value = false
    return
  }
  loading.value = true
  open.value = true
  timer = setTimeout(runSearch, 250)
})

async function runSearch() {
  const mine = ++requestNo
  try {
    const page = await props.search({ q: text.value.trim(), size: props.limit })
    if (mine !== requestNo) return
    results.value = page.content
  } catch (e) {
    if (mine !== requestNo) return
    results.value = []
    error.value = e.message
  } finally {
    if (mine === requestNo) loading.value = false
  }
}

function choose(doctor) {
  model.value = doctor
  text.value = ''
  results.value = []
  open.value = false
}

function clear() {
  model.value = null
}

function onKeydown(event) {
  if (!open.value || results.value.length === 0) {
    if (event.key === 'Escape') open.value = false
    return
  }
  if (event.key === 'ArrowDown') {
    event.preventDefault()
    active.value = (active.value + 1) % results.value.length
  } else if (event.key === 'ArrowUp') {
    event.preventDefault()
    active.value = active.value <= 0 ? results.value.length - 1 : active.value - 1
  } else if (event.key === 'Enter') {
    if (active.value >= 0) {
      event.preventDefault() // choose, do not submit the surrounding form
      choose(results.value[active.value])
    }
  } else if (event.key === 'Escape') {
    open.value = false
  }
}

// Closing on blur is delayed so a click on a result still counts
function onBlur() {
  setTimeout(() => { open.value = false }, 150)
}

onBeforeUnmount(() => clearTimeout(timer))
</script>

<template>
  <div class="picker">
    <label :for="inputId">{{ label }}</label>

    <div v-if="model" class="picker-chosen">
      <span class="chip">
        {{ doctorName(model) }}
        <button type="button" :aria-label="`${doctorName(model)} seçimini kaldır`" @click="clear">×</button>
      </span>
    </div>

    <template v-else>
      <input
        :id="inputId"
        v-model="text"
        type="search"
        role="combobox"
        autocomplete="off"
        maxlength="100"
        :placeholder="placeholder"
        :aria-expanded="open && !tooShort"
        :aria-controls="listId"
        aria-autocomplete="list"
        :aria-activedescendant="active >= 0 ? optionId(active) : undefined"
        @keydown="onKeydown"
        @focus="open = !tooShort"
        @blur="onBlur"
      />
      <ul v-show="open && !tooShort" :id="listId" class="picker-list" role="listbox" :aria-label="`${label} sonuçları`">
        <li v-if="loading" class="picker-note">Aranıyor…</li>
        <li v-else-if="error" class="picker-note field-error">{{ error }}</li>
        <li v-else-if="results.length === 0" class="picker-note">Eşleşen doktor yok.</li>
        <template v-else>
          <li
            v-for="(d, i) in results"
            :id="optionId(i)"
            :key="d.id"
            role="option"
            :aria-selected="i === active"
            class="picker-option"
            :class="{ active: i === active }"
            @mousedown.prevent="choose(d)"
          >
            <span>{{ doctorName(d) }}</span>
            <span class="muted small">
              {{ d.departmentName }}<template v-if="d.active === false"> · pasif</template>
            </span>
          </li>
        </template>
      </ul>
    </template>
  </div>
</template>
