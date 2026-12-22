<script setup lang="ts">
import { computed, ref } from 'vue'
import { api, type Agent, type AgentToken, type Route } from '../api'

const props = defineProps<{ agents: Agent[]; routes: Route[] }>()
const emit = defineEmits<{ changed: [] }>()

const name = ref('')
const issued = ref<AgentToken>()
const error = ref('')

const settings = computed(() => {
  const scheme = location.protocol === 'https:' ? 'wss' : 'ws'
  return `W2L_SERVER_URL=${scheme}://${location.host}/tunnel\nW2L_AGENT_TOKEN=${issued.value?.token}`
})

async function run(action: () => Promise<unknown>) {
  error.value = ''
  try {
    await action()
    emit('changed')
  } catch (e) {
    error.value = (e as Error).message
  }
}

function create() {
  return run(async () => {
    issued.value = await api.createAgent(name.value)
    name.value = ''
  })
}

function replaceToken(agent: Agent) {
  if (!confirm(`Выпустить новый токен для «${agent.name}»? Старый сразу перестанет работать.`)) return
  run(async () => (issued.value = await api.replaceToken(agent.id)))
}

function remove(agent: Agent) {
  const count = props.routes.filter((route) => route.agentId === agent.id).length
  const routes = count ? ` Вместе с ним удалятся его маршруты: ${count}.` : ''
  if (!confirm(`Удалить агента «${agent.name}»?${routes}`)) return
  run(async () => {
    await api.deleteAgent(agent.id)
    if (issued.value?.id === agent.id) issued.value = undefined
  })
}

function lastSeen(agent: Agent) {
  return agent.lastSeenAt ? `был ${new Date(agent.lastSeenAt).toLocaleString('ru')}` : 'ещё не подключался'
}
</script>

<template>
  <section class="card">
    <div class="title"><h2>Агенты</h2></div>
    <p class="muted">Агент работает рядом с контейнерами и сам подключается к этому серверу.</p>

    <form class="fields" @submit.prevent="create">
      <label>Имя нового агента <input v-model.trim="name" required maxlength="100" placeholder="Домашний сервер" /></label>
      <div class="actions"><button>Добавить агента</button></div>
    </form>
    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <div v-if="issued" class="token">
      <p>Впишите эти строки в <code>.env</code> агента. Токен показан один раз.</p>
      <pre>{{ settings }}</pre>
      <button class="quiet" @click="issued = undefined">Готово</button>
    </div>

    <div v-if="agents.length" class="scroll">
      <table>
        <thead>
          <tr><th>Имя</th><th>Состояние</th><th></th></tr>
        </thead>
        <tbody>
          <tr v-for="agent in agents" :key="agent.id">
            <td>{{ agent.name }}</td>
            <td>
              <span v-if="agent.online" class="status on">В сети</span>
              <span v-else class="status bad">Не в сети, {{ lastSeen(agent) }}</span>
            </td>
            <td class="actions">
              <button class="quiet" @click="replaceToken(agent)">Новый токен</button>
              <button class="quiet danger" @click="remove(agent)">Удалить</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>
