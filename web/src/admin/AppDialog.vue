<script setup lang="ts">
import { onMounted, useTemplateRef } from 'vue'

/** Shown for as long as it is rendered. The parent removes it on `close`. */
defineProps<{ title: string }>()
const emit = defineEmits<{ close: [] }>()
const dialog = useTemplateRef('dialog')

onMounted(() => dialog.value?.showModal())
</script>

<template>
  <dialog ref="dialog" aria-labelledby="dialog-title" @close="emit('close')">
    <h2 id="dialog-title">{{ title }}</h2>
    <slot />
  </dialog>
</template>

<style scoped>
dialog { width: min(560px, calc(100vw - 24px)); max-height: calc(100dvh - 24px); padding: 32px; color: var(--ink); background: var(--card); border: 1px solid var(--edge); border-radius: 16px; }
dialog::backdrop { background: rgb(0 0 0 / 70%); }
h2 { margin-bottom: 24px; font-size: 1.7rem; }
@media (max-width: 480px) { dialog { padding: 22px 18px; } }
</style>
