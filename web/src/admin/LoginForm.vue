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
    <img class="logo" src="/logo.svg" alt="Vetka" />
    <h1>Вход в панель</h1>
    <form class="fields" @submit.prevent="submit">
      <label>Имя <input v-model="username" autocomplete="username" required /></label>
      <label>Пароль <input v-model="password" type="password" autocomplete="current-password" required autofocus /></label>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <button class="button" :disabled="busy">Войти</button>
    </form>
  </div>
</template>

<style scoped>
.login { display: grid; align-content: start; justify-content: center; min-height: 100dvh; padding: 15vh 16px 40px; background: radial-gradient(640px 420px at 50% 30%, rgb(118 185 0 / 15%), transparent 72%); }
.login > :not(.logo) { width: min(420px, calc(100vw - 32px)); }
.logo { margin-bottom: 30px; }
h1 { margin-bottom: 26px; font-size: 2.3rem; }
form { padding: 28px; background: var(--card); border: 1px solid var(--line); border-radius: 14px; }
</style>
