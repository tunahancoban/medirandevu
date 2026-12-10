<script setup>
// Previous / next for a PageResponse ({ page, totalPages, totalElements }); emits the page to load.
defineProps({
  page: { type: Object, required: true },
  noun: { type: String, default: 'kayıt' }, // "12 doktor", "40 hasta"
  disabled: { type: Boolean, default: false },
})
defineEmits(['go'])
</script>

<template>
  <nav v-if="page.totalPages > 1" class="pager" aria-label="Sayfalar">
    <span class="muted small">
      {{ page.totalElements }} {{ noun }} · sayfa {{ page.page + 1 }}/{{ page.totalPages }}
    </span>
    <button type="button" class="btn btn-ghost btn-sm" :disabled="disabled || page.page === 0" @click="$emit('go', page.page - 1)">
      Önceki
    </button>
    <button
      type="button"
      class="btn btn-ghost btn-sm"
      :disabled="disabled || page.page + 1 >= page.totalPages"
      @click="$emit('go', page.page + 1)"
    >
      Sonraki
    </button>
  </nav>
</template>
