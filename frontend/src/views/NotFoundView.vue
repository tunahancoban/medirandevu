<script setup>
import { RouterLink } from 'vue-router'
</script>

<template>
  <section class="card narrow stack">
    <h1>Sayfa bulunamadı</h1>
    <p class="muted">Aradığınız sayfa yok ya da taşınmış olabilir.</p>
    <RouterLink to="/" class="btn">Ana sayfaya dön</RouterLink>
  </section>
</template>
