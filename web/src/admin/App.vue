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
  { id: 'site', name: 'Открытая страница' },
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
    <aside>
      <a class="domain" :href="siteUrl(session.baseDomain!)" target="_blank" rel="noopener" title="Открыть страницу для посетителей">
        {{ session.baseDomain }}
      </a>
      <nav aria-label="Разделы">
        <a v-for="item in sections" :key="item.id" :href="`#${item.id}`" :aria-current="section === item.id ? 'page' : undefined">
          {{ item.name }}
        </a>
      </nav>
      <button class="logout" @click="logout">Выйти</button>
    </aside>
    <main>
      <p v-if="error" class="error notice" role="alert">{{ error }}</p>
      <template v-if="loaded">
        <ServicesPage v-if="section === 'services'" :routes="routes" :agents="agents" :base-domain="session.baseDomain!" @changed="refresh" />
        <AgentsPage v-else-if="section === 'agents'" :agents="agents" :routes="routes" @changed="refresh" />
        <!-- Kept alive so that unsaved text survives a look at another section. -->
        <KeepAlive>
          <SitePage v-if="section === 'site'" :routes="routes" :agents="agents" :base-domain="session.baseDomain!" />
        </KeepAlive>
      </template>
    </main>
  </div>
  <p v-else-if="error" class="error notice" role="alert">{{ error }}</p>
</template>

<style scoped>
.shell { display: grid; grid-template-columns: 236px minmax(0, 1fr); min-height: 100dvh; }
aside { position: sticky; top: 0; display: flex; flex-direction: column; gap: 28px; height: 100dvh; padding: 24px 16px; color: var(--on-plate); background: var(--plate); }
.domain { padding: 0 12px; font: 600 1.2rem/1.25 var(--display); overflow-wrap: anywhere; color: inherit; text-decoration: none; }
.domain:hover { text-decoration: underline; }
nav { display: grid; gap: 4px; }
nav a { padding: 10px 12px; color: var(--on-plate-soft); text-decoration: none; border-radius: 6px; }
nav a:hover { color: var(--on-plate); }
nav a[aria-current] { font-weight: 500; color: #1f3fae; background: #fff; }
.logout { margin-top: auto; text-align: left; padding: 8px 12px; color: var(--on-plate-soft); background: none; }
.logout:hover { color: var(--on-plate); background: none; }
aside :focus-visible { outline-color: var(--on-plate); }
main { width: 100%; max-width: 1240px; padding: 36px clamp(16px, 3vw, 44px) 64px; }
.notice { margin-bottom: 20px; padding: 12px 16px; border: 1px solid currentColor; border-radius: 6px; }

@media (max-width: 760px) {
  .shell { grid-template-columns: minmax(0, 1fr); grid-template-rows: auto 1fr; }
  aside { position: static; flex-flow: row wrap; align-items: center; justify-content: space-between; gap: 8px; height: auto; padding: 12px; }
  .domain { padding: 0 8px; }
  nav { order: 1; display: flex; width: 100%; overflow-x: auto; }
  nav a { white-space: nowrap; }
  .logout { margin: 0; }
  main { padding-top: 24px; }
}
</style>
