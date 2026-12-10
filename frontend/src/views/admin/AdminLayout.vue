<script setup>
import { RouterLink, RouterView } from 'vue-router'
</script>

<template>
  <section>
    <h1>Yönetim</h1>
    <nav class="tabs" aria-label="Yönetim menüsü">
      <RouterLink :to="{ name: 'admin-appointments' }">Randevular</RouterLink>
      <RouterLink :to="{ name: 'admin-doctors' }">Doktorlar</RouterLink>
      <RouterLink :to="{ name: 'admin-departments' }">Bölümler</RouterLink>
      <RouterLink :to="{ name: 'admin-patients' }">Hastalar</RouterLink>
    </nav>
    <RouterView />
  </section>
</template>
