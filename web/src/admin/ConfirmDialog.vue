<script setup lang="ts">
import { ref } from 'vue'
import AppDialog from './AppDialog.vue'

const props = defineProps<{ title: string; text: string; action: string; run: () => Promise<unknown> }>()
const emit = defineEmits<{ close: [] }>()
const error = ref('')
const busy = ref(false)

async function confirm() {
  busy.value = true
  try {
    await props.run()
    emit('close')
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <AppDialog :title="title" @close="emit('close')">
    <div class="fields">
      <p>{{ text }}</p>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <div class="buttons">
        <button class="button quiet danger" :disabled="busy" @click="confirm">{{ action }}</button>
        <button class="button quiet" @click="emit('close')">Отмена</button>
      </div>
    </div>
  </AppDialog>
</template>
