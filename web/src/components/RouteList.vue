<script setup lang="ts">
import { ref } from 'vue'
import { api, type Agent, type Route, type RouteInput } from '../api'

const props = defineProps<{ routes: Route[]; agents: Agent[]; baseDomain: string }>()
const emit = defineEmits<{ changed: [] }>()

const form = ref<RouteInput>()
const editedId = ref<number>()
const error = ref('')

function agentOf(route: Route) {
  return props.agents.find((agent) => agent.id === route.agentId)
}

function status(route: Route) {
  if (!route.enabled) return { text: 'Выключен', kind: 'off' }
  return agentOf(route)?.online ? { text: 'Агент в сети', kind: 'on' } : { text: 'Агент не в сети', kind: 'bad' }
}

function url(route: Route) {
  const port = location.port ? `:${location.port}` : ''
  return `${location.protocol}//${route.subdomain}.${props.baseDomain}${port}`
}

function edit(route?: Route) {
  error.value = ''
  editedId.value = route?.id
  form.value = route
    ? { ...route }
    : { subdomain: '', agentId: props.agents[0]!.id, targetHost: '', targetPort: 80, enabled: true }
}

function cancel() {
  form.value = undefined
  error.value = ''
}

async function run(action: () => Promise<unknown>) {
  error.value = ''
  try {
    await action()
    form.value = undefined
    emit('changed')
  } catch (e) {
    error.value = (e as Error).message
  }
}

function save(input: RouteInput) {
  const id = editedId.value
  return run(() => (id === undefined ? api.createRoute(input) : api.updateRoute(id, input)))
}

function remove(route: Route) {
  if (confirm(`Удалить маршрут ${route.subdomain}.${props.baseDomain}?`)) run(() => api.deleteRoute(route.id))
}
</script>

<template>
  <section class="card">
    <div class="title">
      <h2>Маршруты</h2>
      <button v-if="!form" :disabled="!agents.length" @click="edit()">Добавить маршрут</button>
    </div>
    <p v-if="!agents.length" class="muted">Сначала добавьте агента: он соединит этот сервер с вашими контейнерами.</p>
    <p v-else-if="!routes.length && !form" class="muted">Маршрутов пока нет.</p>

    <form v-if="form" class="fields" @submit.prevent="save(form)">
      <label>Субдомен
        <input v-model.trim="form.subdomain" required maxlength="63" pattern="[a-z0-9]([a-z0-9\-]*[a-z0-9])?"
          title="Латинские буквы в нижнем регистре, цифры и дефисы" placeholder="shop" />
      </label>
      <label>Агент
        <select v-model="form.agentId">
          <option v-for="agent in agents" :key="agent.id" :value="agent.id">{{ agent.name }}</option>
        </select>
      </label>
      <label>Контейнер <input v-model.trim="form.targetHost" required placeholder="shop-web" /></label>
      <label>Порт <input v-model.number="form.targetPort" type="number" min="1" max="65535" required /></label>
      <label class="check"><input v-model="form.enabled" type="checkbox" /> Включён</label>
      <div class="actions">
        <button>Сохранить</button>
        <button type="button" class="quiet" @click="cancel">Отмена</button>
      </div>
    </form>
    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <div v-if="routes.length" class="scroll">
      <table>
        <thead>
          <tr><th>Адрес</th><th>Контейнер</th><th>Агент</th><th>Состояние</th><th></th></tr>
        </thead>
        <tbody>
          <tr v-for="route in routes" :key="route.id">
            <td><a :href="url(route)" target="_blank" rel="noopener">{{ route.subdomain }}.{{ baseDomain }}</a></td>
            <td><code>{{ route.targetHost }}:{{ route.targetPort }}</code></td>
            <td>{{ agentOf(route)?.name }}</td>
            <td><span class="status" :class="status(route).kind">{{ status(route).text }}</span></td>
            <td class="actions">
              <button class="quiet" @click="edit(route)">Изменить</button>
              <button class="quiet danger" @click="remove(route)">Удалить</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>
