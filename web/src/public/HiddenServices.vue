<script setup lang="ts">
import { onMounted, ref, useTemplateRef } from 'vue'
import { siteUrl, type PublicService } from '../site'

defineProps<{ baseDomain: string }>()
const emit = defineEmits<{ close: [] }>()

const dialog = useTemplateRef('dialog')
const services = ref<PublicService[]>()
const failed = ref(false)

onMounted(async () => {
  dialog.value?.showModal()
  // Asked for only now, so that nothing in an ordinary visit mentions the services.
  try {
    const response = await fetch('/api/public/services')
    if (!response.ok) throw new Error(response.statusText)
    services.value = await response.json()
  } catch {
    failed.value = true
  }
})
</script>

<template>
  <dialog ref="dialog" aria-labelledby="hidden-title" @close="emit('close')" @click.self="dialog?.close()">
    <div class="sheet">
      <h2 id="hidden-title">Приложение</h2>
      <p v-if="failed">Список не загрузился. Закройте его и откройте ещё раз.</p>
      <p v-else-if="services && !services.length">Пока пусто.</p>
      <ul v-else-if="services">
        <li v-for="service in services" :key="service.subdomain">
          <a :href="siteUrl(`${service.subdomain}.${baseDomain}`)">{{ service.title || service.subdomain }}</a>
          <span v-if="service.description">{{ service.description }}</span>
          <span v-if="!service.online" class="offline">Сейчас недоступен</span>
        </li>
      </ul>
      <button @click="dialog?.close()">Закрыть</button>
    </div>
  </dialog>
</template>

<style scoped>
dialog { width: min(560px, calc(100vw - 32px)); max-height: calc(100dvh - 32px); padding: 0; color: var(--ink); background: var(--paper); border: 1px solid var(--ink); }
dialog::backdrop { background: rgb(16 19 26 / 45%); }
.sheet { padding: 32px; }
h2 { padding-bottom: 18px; font-size: 2rem; border-bottom: 1px solid var(--ink); }
p { padding: 20px 0; }
li { display: grid; gap: 2px; padding: 16px 0; border-bottom: 1px solid var(--line); }
li a { font: 600 1.3rem/1.3 var(--serif); }
li span { color: var(--soft); }
.offline { font-size: 0.9rem; }
button { min-height: 44px; margin-top: 20px; padding: 0; font: inherit; color: var(--prussian); background: none; border: 0; cursor: pointer; }
</style>
