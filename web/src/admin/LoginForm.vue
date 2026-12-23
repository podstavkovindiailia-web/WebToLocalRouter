<script setup lang="ts">
import { ref } from 'vue'
import { api, ApiError } from './api'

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
    if (e instanceof ApiError && e.status === 401) error.value = 'Неверное имя или пароль'
    else if (e instanceof ApiError && e.status === 429) error.value = 'Слишком много попыток. Подождите минуту.'
    else error.value = (e as Error).message
    // The server may have dropped the session that the CSRF token belongs to.
    await api.session().catch(() => undefined)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="login">
    <h1>Вход в панель</h1>
    <form class="fields" @submit.prevent="submit">
      <label>Имя <input v-model="username" autocomplete="username" required /></label>
      <label>Пароль <input v-model="password" type="password" autocomplete="current-password" required autofocus /></label>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <button :disabled="busy">Войти</button>
    </form>
  </div>
</template>

<style scoped>
.login { width: min(400px, calc(100vw - 32px)); margin: 16vh auto 0; overflow: hidden; background: var(--surface); border: 1px solid var(--line); border-radius: 12px; }
h1 { padding: 28px; font-size: 1.6rem; color: var(--on-plate); background: var(--plate); }
form { padding: 28px; }
</style>
