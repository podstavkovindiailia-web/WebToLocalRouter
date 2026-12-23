<script setup lang="ts">
import { reactive, ref } from 'vue'
import { api, type Agent, type Route, type RouteInput } from './api'
import AppDialog from './AppDialog.vue'

const props = defineProps<{ route?: Route; agents: Agent[]; baseDomain: string }>()
const emit = defineEmits<{ saved: []; close: [] }>()

const form = reactive<RouteInput>(
  props.route
    ? { ...props.route }
    : {
        subdomain: '', agentId: props.agents[0]!.id, targetHost: '', targetPort: 80,
        enabled: true, published: false, title: '', description: '',
      },
)
const error = ref('')
const busy = ref(false)

async function save() {
  busy.value = true
  error.value = ''
  try {
    await (props.route ? api.updateRoute(props.route.id, form) : api.createRoute(form))
    emit('saved')
    emit('close')
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <AppDialog :title="route ? 'Изменить сервис' : 'Новый сервис'" @close="emit('close')">
    <form class="fields" @submit.prevent="save">
      <label>Субдомен
        <input v-model.trim="form.subdomain" required maxlength="63" pattern="[a-z0-9]([a-z0-9\-]*[a-z0-9])?"
          title="Латинские буквы в нижнем регистре, цифры и дефисы" placeholder="shop" autocapitalize="none" autofocus />
        <small>Откроется на {{ form.subdomain || 'shop' }}.{{ baseDomain }}</small>
      </label>
      <label>Агент
        <select v-model="form.agentId">
          <option v-for="agent in agents" :key="agent.id" :value="agent.id">{{ agent.name }}</option>
        </select>
      </label>
      <div class="pair">
        <label>Контейнер <input v-model.trim="form.targetHost" required placeholder="shop-web" autocapitalize="none" /></label>
        <label>Порт <input v-model.number="form.targetPort" type="number" min="1" max="65535" required /></label>
      </div>
      <p class="hint">Этот адрес должен быть в W2L_ALLOWED_TARGETS агента.</p>
      <label class="check">
        <input v-model="form.enabled" type="checkbox" /> Сервис включён
      </label>
      <label class="check">
        <input v-model="form.published" type="checkbox" /> Добавить в скрытый список статьи
        <small>Список открывает тот, кто знает секрет. По прямому адресу сервис доступен всем в любом случае.</small>
      </label>
      <template v-if="form.published">
        <label>Название <input v-model="form.title" maxlength="100" :placeholder="form.subdomain || 'Магазин'" /></label>
        <label>Описание <textarea v-model="form.description" rows="2" maxlength="300" /></label>
      </template>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <div class="buttons">
        <button class="button" :disabled="busy">Сохранить</button>
        <button type="button" class="button quiet" @click="emit('close')">Отмена</button>
      </div>
    </form>
  </AppDialog>
</template>
