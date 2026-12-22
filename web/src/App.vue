<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { api, ApiError, type Agent, type Route, type Session } from './api'
import AgentList from './components/AgentList.vue'
import LoginForm from './components/LoginForm.vue'
import RouteList from './components/RouteList.vue'

const session = ref<Session>()
const agents = ref<Agent[]>([])
const routes = ref<Route[]>([])
const error = ref('')

async function start() {
  try {
    session.value = await api.session()
    if (session.value.username) await refresh()
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function refresh() {
  try {
    ;[agents.value, routes.value] = await Promise.all([api.agents(), api.routes()])
    error.value = ''
  } catch (e) {
    // The login has expired or the server has restarted.
    if (e instanceof ApiError && e.status === 401) session.value = await api.session()
    else error.value = (e as Error).message
  }
}

async function logout() {
  await api.logout().catch(() => undefined)
  await start()
}

// Agents come and go on their own, so their status is polled.
let timer: number
onMounted(() => {
  start()
  timer = window.setInterval(() => {
    if (session.value?.username && !document.hidden) refresh().catch(() => undefined)
  }, 5000)
})
onUnmounted(() => window.clearInterval(timer))
</script>

<template>
  <LoginForm v-if="session && !session.username" @done="start" />
  <main v-else-if="session">
    <header>
      <h1>WebToLocalRouter</h1>
      <span class="muted">*.{{ session.baseDomain }}</span>
      <button class="quiet" @click="logout">Выйти</button>
    </header>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <RouteList :routes="routes" :agents="agents" :base-domain="session.baseDomain ?? ''" @changed="refresh" />
    <AgentList :agents="agents" :routes="routes" @changed="refresh" />
  </main>
  <p v-else-if="error" class="error" role="alert">{{ error }}</p>
</template>
