<script setup lang="ts">
import { ref } from 'vue'
import { siteUrl } from '../site'
import type { Agent, Route } from './api'
import { api } from './api'
import ConfirmDialog from './ConfirmDialog.vue'
import ServiceDialog from './ServiceDialog.vue'

const props = defineProps<{ routes: Route[]; agents: Agent[]; baseDomain: string }>()
const emit = defineEmits<{ changed: [] }>()

const edited = ref<Route | 'new'>()
const removed = ref<Route>()

function agentOf(route: Route) {
  return props.agents.find((agent) => agent.id === route.agentId)
}

function status(route: Route) {
  if (!route.enabled) return { text: 'Выключен', kind: '' }
  return agentOf(route)?.online ? { text: 'Агент в сети', kind: 'on' } : { text: 'Агент не в сети', kind: 'bad' }
}

async function remove(route: Route) {
  await api.deleteRoute(route.id)
  emit('changed')
}
</script>

<template>
  <div class="page-head">
    <div>
      <h1>Сервисы</h1>
      <p>Каждый субдомен ведёт в свой контейнер на локальной машине. В статье сервисы не видны: как открыть их список, написано в разделе <a href="#site">«Статья»</a>.</p>
    </div>
    <button class="button" v-if="agents.length" @click="edited = 'new'">Добавить сервис</button>
  </div>

  <div v-if="!agents.length" class="empty">
    <h2>Сначала подключите агента</h2>
    <p>Агент запускается рядом с контейнерами и соединяет их с этим сервером. После этого здесь можно будет добавить сервис.</p>
    <a href="#agents">Перейти к агентам</a>
  </div>
  <div v-else-if="!routes.length" class="empty">
    <h2>Сервисов пока нет</h2>
    <p>Выберите субдомен и укажите контейнер, в который он должен вести.</p>
    <button class="button" @click="edited = 'new'">Добавить сервис</button>
  </div>

  <ul v-else class="rows">
    <li v-for="route in routes" :key="route.id">
      <div>
        <h2>{{ route.title || route.subdomain }}</h2>
        <a :href="siteUrl(`${route.subdomain}.${baseDomain}`)" target="_blank" rel="noopener">{{ route.subdomain }}.{{ baseDomain }}</a>
      </div>
      <div>
        <p>{{ route.targetHost }}:{{ route.targetPort }}</p>
        <p class="muted">{{ agentOf(route)?.name }}</p>
      </div>
      <div>
        <p class="status" :class="status(route).kind">{{ status(route).text }}</p>
        <p class="muted">{{ route.published ? 'В скрытом списке статьи' : 'Только по прямой ссылке' }}</p>
      </div>
      <div class="buttons">
        <button class="button quiet small" @click="edited = route">Изменить</button>
        <button class="button quiet danger small" @click="removed = route">Удалить</button>
      </div>
    </li>
  </ul>

  <ServiceDialog v-if="edited" :route="edited === 'new' ? undefined : edited" :agents="agents" :base-domain="baseDomain"
    @saved="emit('changed')" @close="edited = undefined" />
  <ConfirmDialog v-if="removed" title="Удалить сервис?" action="Удалить сервис"
    :text="`Адрес ${removed.subdomain}.${baseDomain} перестанет открываться. Сам контейнер продолжит работать.`"
    :run="() => remove(removed!)" @close="removed = undefined" />
</template>

<style scoped>
.rows > li { grid-template-columns: minmax(0, 4fr) minmax(0, 3fr) minmax(0, 3.6fr) auto; }
.rows > li > * { overflow-wrap: anywhere; }
@media (max-width: 960px) { .rows > li { grid-template-columns: minmax(0, 1fr); } }
</style>
