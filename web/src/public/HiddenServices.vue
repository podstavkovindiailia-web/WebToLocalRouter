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
      <button class="button quiet" @click="dialog?.close()">Закрыть</button>
    </div>
  </dialog>
</template>

<style scoped>
dialog { width: min(560px, calc(100vw - 32px)); max-height: calc(100dvh - 32px); padding: 0; color: var(--ink); background: var(--band); border: 1px solid var(--green-line); border-radius: 16px; box-shadow: 0 0 90px rgb(118 185 0 / 18%); }
dialog::backdrop { background: rgb(0 0 0 / 70%); }
.sheet { padding: clamp(20px, 5vw, 32px); }
h2 { font-size: 1.8rem; }
p { padding: 16px 0; color: var(--text); }
ul { display: grid; gap: 12px; margin: 22px 0; }
li { position: relative; display: grid; gap: 4px; padding: 18px 20px; background: var(--card); border: 1px solid var(--line); border-radius: 12px; transition: border-color 0.15s; }
li:hover { border-color: var(--green-line); }
li a { font-size: 1.15rem; font-weight: 700; color: var(--ink); text-decoration: none; }
/* The whole card is the link. */
li a::after { content: ''; position: absolute; inset: 0; border-radius: 12px; }
li span { color: var(--soft); }
.offline { font-size: 0.9rem; }
</style>
