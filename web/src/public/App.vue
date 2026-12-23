<script setup lang="ts">
import { ref } from 'vue'
import type { PublicPage } from '../site'
import BusinessCard from './BusinessCard.vue'

const page = ref<PublicPage>()
const failed = ref(false)

async function load() {
  failed.value = false
  try {
    const response = await fetch('/api/public/page')
    if (!response.ok) throw new Error(response.statusText)
    page.value = await response.json()
    document.title = page.value!.site.content.title || page.value!.baseDomain
  } catch {
    failed.value = true
    document.title = 'Страница недоступна'
  }
}

load()
</script>

<template>
  <BusinessCard v-if="page" class="full" :page="page" />
  <main v-else-if="failed" class="failed">
    <h1>Страница не загрузилась</h1>
    <p>Сервер сейчас не отвечает. Попробуйте через минуту.</p>
    <button @click="load">Загрузить снова</button>
  </main>
</template>

<style scoped>
.full { min-height: 100dvh; }
.failed { display: grid; gap: 12px; justify-items: start; max-width: 32rem; margin: 20vh auto; padding: 0 24px; }
button { padding: 10px 16px; font: inherit; color: var(--on-plate); background: var(--plate); border: 0; border-radius: 6px; cursor: pointer; }
</style>
