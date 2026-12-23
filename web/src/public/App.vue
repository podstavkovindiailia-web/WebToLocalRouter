<script setup lang="ts">
import { ref } from 'vue'
import type { PublicPage } from '../site'
import ArticlePage from './ArticlePage.vue'

const page = ref<PublicPage>()
const failed = ref(false)

async function load() {
  failed.value = false
  try {
    const response = await fetch('/api/public/page')
    if (!response.ok) throw new Error(response.statusText)
    page.value = await response.json()
    document.title = page.value!.content.title || page.value!.baseDomain
  } catch {
    failed.value = true
    document.title = 'Страница недоступна'
  }
}

load()
</script>

<template>
  <ArticlePage v-if="page" :page="page" />
  <main v-else-if="failed" class="failed">
    <h1>Страница не загрузилась</h1>
    <p>Сервер сейчас не отвечает. Попробуйте через минуту.</p>
    <button @click="load">Загрузить снова</button>
  </main>
</template>

<style scoped>
.failed { display: grid; gap: 12px; justify-items: start; max-width: 32rem; margin: 20vh auto; padding: 0 24px; }
button { padding: 11px 20px; font: inherit; font-weight: 600; color: #fff; background: #c1121f; border: 0; border-radius: 4px; cursor: pointer; }
</style>
