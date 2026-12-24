<script setup lang="ts">
import { ref } from 'vue'
import { titleParts, type PublicPage } from '../site'
import ArticlePage from './ArticlePage.vue'

const page = ref<PublicPage>()
const failed = ref(false)

async function load() {
  failed.value = false
  try {
    const response = await fetch('/api/public/page')
    if (!response.ok) throw new Error(response.statusText)
    page.value = await response.json()
    document.title = titleParts(page.value!.content.title).join('') || page.value!.baseDomain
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
    <button class="button" @click="load">Загрузить снова</button>
  </main>
</template>

<style scoped>
.failed { display: grid; gap: 12px; justify-items: start; max-width: 32rem; margin: 20vh auto; padding: 0 24px; }
</style>
