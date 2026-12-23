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
dialog { width: min(520px, calc(100vw - 24px)); max-height: calc(100dvh - 24px); padding: 28px; color: var(--ink); background: var(--surface); border: 1px solid var(--line); border-radius: 12px; }
dialog::backdrop { background: rgb(10 14 26 / 55%); }
h2 { margin-bottom: 20px; font-size: 1.35rem; }
</style>
