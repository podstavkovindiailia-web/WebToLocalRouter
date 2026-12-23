<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { siteUrl } from '../site'
import AgentsPage from './AgentsPage.vue'
import { api, ApiError, type Agent, type Route, type Session } from './api'
import LoginForm from './LoginForm.vue'
import ServicesPage from './ServicesPage.vue'
import SitePage from './SitePage.vue'

const sections = [
  { id: 'services', name: 'Сервисы' },
  { id: 'agents', name: 'Агенты' },
  { id: 'site', name: 'Статья' },
]

const session = ref<Session>()
const agents = ref<Agent[]>([])
const routes = ref<Route[]>([])
const loaded = ref(false)
const error = ref('')
const section = ref('')

function readHash() {
  const id = location.hash.slice(1)
  section.value = sections.some((known) => known.id === id) ? id : 'services'
  window.scrollTo(0, 0)
}

async function start() {
  try {
    session.value = await api.session()
    if (session.value.username) await refresh()
    else error.value = ''
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function refresh() {
  try {
    ;[agents.value, routes.value] = await Promise.all([api.agents(), api.routes()])
    loaded.value = true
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
  readHash()
  window.addEventListener('hashchange', readHash)
  start()
  timer = window.setInterval(() => {
    if (session.value?.username && !document.hidden) refresh().catch(() => undefined)
  }, 5000)
})
onUnmounted(() => {
  window.removeEventListener('hashchange', readHash)
  window.clearInterval(timer)
})
</script>

<template>
  <LoginForm v-if="session && !session.username" @done="start" />
  <div v-else-if="session" class="shell">
    <header>
      <a class="domain" :href="siteUrl(session.baseDomain!)" target="_blank" rel="noopener" title="Открыть страницу для посетителей">
        {{ session.baseDomain }}
      </a>
      <nav aria-label="Разделы">
        <a v-for="item in sections" :key="item.id" :href="`#${item.id}`" :aria-current="section === item.id ? 'page' : undefined">
          {{ item.name }}
        </a>
      </nav>
      <button class="logout" @click="logout">Выйти</button>
    </header>
    <main>
      <p v-if="error" class="error notice" role="alert">{{ error }}</p>
      <template v-if="loaded">
        <ServicesPage v-if="section === 'services'" :routes="routes" :agents="agents" :base-domain="session.baseDomain!" @changed="refresh" />
        <AgentsPage v-else-if="section === 'agents'" :agents="agents" :routes="routes" @changed="refresh" />
        <!-- Kept alive so that unsaved text survives a look at another section. -->
        <KeepAlive>
          <SitePage v-if="section === 'site'" :base-domain="session.baseDomain!" />
        </KeepAlive>
      </template>
    </main>
  </div>
  <p v-else-if="error" class="error notice" role="alert">{{ error }}</p>
</template>

<style scoped>
.shell { max-width: 1440px; margin: 0 auto; padding: 0 clamp(16px, 5.55vw, 80px) 72px; }
header { display: flex; flex-wrap: wrap; align-items: center; gap: 4px 32px; padding: 18px 0; border-bottom: 1px solid var(--ink); }
.domain { margin-right: auto; font: 600 1.3rem/1.25 var(--serif); letter-spacing: -0.02em; overflow-wrap: anywhere; color: inherit; text-decoration: none; }
.domain:hover { text-decoration: underline; }
nav { display: flex; gap: 28px; }
nav a { padding: 10px 0; color: var(--soft); text-decoration: none; }
nav a:hover, nav a[aria-current] { color: var(--ink); }
nav a[aria-current] { font-weight: 600; }
.logout { padding: 10px 0; font-weight: 400; color: var(--soft); background: none; }
.logout:hover { color: var(--ink); background: none; }
main { padding-top: 40px; }
.notice { margin-bottom: 20px; }

@media (max-width: 640px) {
  nav { order: 1; width: 100%; }
  main { padding-top: 28px; }
}
</style>
