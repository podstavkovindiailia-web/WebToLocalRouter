<script setup lang="ts">
import { computed, ref } from 'vue'
import { api, type Agent, type AgentToken, type Route } from './api'
import AppDialog from './AppDialog.vue'
import ConfirmDialog from './ConfirmDialog.vue'

const props = defineProps<{ agents: Agent[]; routes: Route[] }>()
const emit = defineEmits<{ changed: [] }>()

const adding = ref(false)
const name = ref('')
const error = ref('')
const issued = ref<AgentToken>()
const copied = ref(false)
const renewed = ref<Agent>()
const removed = ref<Agent>()

const settings = computed(() => {
  const scheme = location.protocol === 'https:' ? 'wss' : 'ws'
  return `W2L_SERVER_URL=${scheme}://${location.host}/tunnel\nW2L_AGENT_TOKEN=${issued.value?.token}`
})

function show(token: AgentToken) {
  copied.value = false
  issued.value = token
  emit('changed')
}

async function create() {
  error.value = ''
  try {
    show(await api.createAgent(name.value))
    adding.value = false
    name.value = ''
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function copy() {
  // Not available on plain http; the text can still be selected by hand.
  await navigator.clipboard?.writeText(settings.value).then(() => (copied.value = true), () => undefined)
}

async function renew(agent: Agent) {
  show(await api.replaceToken(agent.id))
}

async function remove(agent: Agent) {
  await api.deleteAgent(agent.id)
  emit('changed')
}

function servicesOf(agent: Agent) {
  return props.routes.filter((route) => route.agentId === agent.id).map((route) => route.subdomain)
}

function removalText(agent: Agent) {
  const services = servicesOf(agent)
  return services.length
    ? `Вместе с агентом «${agent.name}» удалятся его сервисы: ${services.join(', ')}.`
    : `Агент «${agent.name}» больше не сможет подключиться к серверу.`
}

function status(agent: Agent) {
  if (agent.online) return 'В сети'
  return agent.lastSeenAt ? `Не в сети с ${new Date(agent.lastSeenAt).toLocaleString('ru', { dateStyle: 'medium', timeStyle: 'short' })}` : 'Ещё не подключался'
}
</script>

<template>
  <div class="page-head">
    <div>
      <h1>Агенты</h1>
      <p>Агент работает на локальной машине рядом с контейнерами и сам подключается к этому серверу.</p>
    </div>
    <button class="button" @click="adding = true">Добавить агента</button>
  </div>

  <div v-if="!agents.length" class="empty">
    <h2>Агентов пока нет</h2>
    <p>Нужен один агент на каждую машину с контейнерами. Панель выдаст ему токен для подключения.</p>
  </div>
  <ul v-else class="rows">
    <li v-for="agent in agents" :key="agent.id">
      <div>
        <h2>{{ agent.name }}</h2>
        <p class="muted">{{ servicesOf(agent).join(', ') || 'Сервисов нет' }}</p>
      </div>
      <p class="status" :class="agent.online ? 'on' : 'bad'">{{ status(agent) }}</p>
      <div class="buttons">
        <button class="button quiet small" @click="renewed = agent">Новый токен</button>
        <button class="button quiet danger small" @click="removed = agent">Удалить</button>
      </div>
    </li>
  </ul>

  <AppDialog v-if="adding" title="Новый агент" @close="adding = false">
    <form class="fields" @submit.prevent="create">
      <label>Имя
        <input v-model.trim="name" required maxlength="100" placeholder="Домашний сервер" autofocus />
        <small>Видно только в панели.</small>
      </label>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <div class="buttons">
        <button class="button">Добавить агента</button>
        <button type="button" class="button quiet" @click="adding = false">Отмена</button>
      </div>
    </form>
  </AppDialog>

  <AppDialog v-if="issued" title="Подключите агента" @close="issued = undefined">
    <div class="fields">
      <p>Впишите эти строки в <code>deploy/agent/.env</code> на локальной машине и запустите агента. Токен больше не будет показан.</p>
      <pre>{{ settings }}</pre>
      <div class="buttons">
        <button class="button" @click="copy">{{ copied ? 'Скопировано' : 'Скопировать' }}</button>
        <button class="button quiet" @click="issued = undefined">Закрыть</button>
      </div>
    </div>
  </AppDialog>

  <ConfirmDialog v-if="renewed" title="Выпустить новый токен?" action="Выпустить токен"
    :text="`Старый токен агента «${renewed.name}» сразу перестанет работать, и его сервисы будут недоступны, пока вы не впишете новый.`"
    :run="() => renew(renewed!)" @close="renewed = undefined" />
  <ConfirmDialog v-if="removed" title="Удалить агента?" action="Удалить агента" :text="removalText(removed)"
    :run="() => remove(removed!)" @close="removed = undefined" />
</template>

<style scoped>
.rows > li { grid-template-columns: minmax(0, 5fr) minmax(0, 4fr) auto; }
.rows > li > * { overflow-wrap: anywhere; }
@media (max-width: 960px) { .rows > li { grid-template-columns: minmax(0, 1fr); } }
</style>
