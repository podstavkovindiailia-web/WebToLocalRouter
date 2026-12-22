<script setup lang="ts">
import { ref } from 'vue'
import { api, ApiError } from '../api'

const emit = defineEmits<{ done: [] }>()
const username = ref('admin')
const password = ref('')
const error = ref('')
const busy = ref(false)

async function submit() {
  busy.value = true
  error.value = ''
  try {
    await api.login(username.value, password.value)
    emit('done')
  } catch (e) {
    error.value = e instanceof ApiError && e.status === 401 ? 'Неверное имя или пароль' : (e as Error).message
    // The server may have dropped the session that the CSRF token belongs to.
    await api.session().catch(() => undefined)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <form class="card login" @submit.prevent="submit">
    <h1>WebToLocalRouter</h1>
    <label>Имя <input v-model="username" autocomplete="username" required /></label>
    <label>Пароль <input v-model="password" type="password" autocomplete="current-password" required autofocus /></label>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <button :disabled="busy">Войти</button>
  </form>
</template>
