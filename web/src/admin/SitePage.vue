<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import BusinessCard from '../public/BusinessCard.vue'
import { siteUrl, type PublicPage, type Site, type SiteContent } from '../site'
import { api, type Agent, type Route } from './api'
import { shrinkImage } from './image'

const props = defineProps<{ routes: Route[]; agents: Agent[]; baseDomain: string }>()

const form = ref<SiteContent>()
const saved = ref('')
const imageVersion = ref<number | null>(null)
const error = ref('')
const busy = ref(false)

const changed = computed(() => JSON.stringify(form.value) !== saved.value)

const preview = computed<PublicPage>(() => ({
  site: { content: form.value!, imageVersion: imageVersion.value },
  baseDomain: props.baseDomain,
  services: props.routes
    .filter((route) => route.enabled && route.published)
    .map((route) => ({
      subdomain: route.subdomain,
      title: route.title,
      description: route.description,
      online: props.agents.some((agent) => agent.id === route.agentId && agent.online),
    })),
}))

function accept(site: Site) {
  form.value = site.content
  saved.value = JSON.stringify(site.content)
  imageVersion.value = site.imageVersion
}

async function run(action: () => Promise<unknown>) {
  busy.value = true
  error.value = ''
  try {
    await action()
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    busy.value = false
  }
}

const save = () => run(async () => accept(await api.saveSite(form.value!)))

function upload(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  // Unsaved text stays in the form: only the image is taken from the answer.
  if (file) run(async () => (imageVersion.value = (await api.saveImage(await shrinkImage(file))).imageVersion))
}

const removeImage = () =>
  run(async () => {
    await api.deleteImage()
    imageVersion.value = null
  })

onMounted(() => run(async () => accept(await api.site())))
</script>

<template>
  <div class="page-head">
    <div>
      <h1>Открытая страница</h1>
      <p>Её видят все, кто заходит на <a :href="siteUrl(baseDomain)" target="_blank" rel="noopener">{{ baseDomain }}</a>.</p>
    </div>
  </div>
  <p v-if="error && !form" class="error" role="alert">{{ error }}</p>

  <div v-if="form" class="editor">
    <form class="fields" @submit.prevent="save">
      <label>Заголовок
        <input v-model="form.title" maxlength="100" :placeholder="baseDomain" />
        <small>Имя, команда или проект. Пустой заголовок заменит домен.</small>
      </label>
      <label>Подзаголовок <textarea v-model="form.tagline" rows="2" maxlength="200" placeholder="Чем вы занимаетесь, одной фразой" /></label>
      <label>О себе
        <textarea v-model="form.about" rows="7" maxlength="5000" />
        <small>Пустая строка начинает новый абзац.</small>
      </label>

      <fieldset>
        <legend>Фото или логотип</legend>
        <div class="buttons">
          <label class="file" :class="{ busy }">
            {{ imageVersion === null ? 'Загрузить' : 'Заменить' }}
            <input type="file" accept="image/png,image/jpeg,image/webp" :disabled="busy" @change="upload" />
          </label>
          <button v-if="imageVersion !== null" type="button" class="quiet danger small" :disabled="busy" @click="removeImage">Убрать</button>
        </div>
        <p class="hint">Картинка появляется на странице сразу после загрузки.</p>
      </fieldset>

      <fieldset>
        <legend>Контакты и ссылки</legend>
        <div v-for="(link, index) in form.links" :key="index" class="link">
          <input v-model.trim="link.label" required maxlength="60" placeholder="Почта" aria-label="Название ссылки" />
          <input v-model.trim="link.url" required maxlength="500" placeholder="mailto:me@example.com" aria-label="Адрес ссылки"
            pattern="(https?:\/\/|mailto:|tel:)\S+" title="Начинается с https://, mailto: или tel:" autocapitalize="none" />
          <button type="button" class="quiet danger small" :aria-label="`Убрать ссылку ${link.label}`" @click="form.links.splice(index, 1)">Убрать</button>
        </div>
        <button v-if="form.links.length < 12" type="button" class="quiet small add" @click="form.links.push({ label: '', url: '' })">Добавить ссылку</button>
      </fieldset>

      <p class="hint">Какие сервисы показать на странице, задаётся в <a href="#services">настройках каждого сервиса</a>.</p>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <div class="buttons">
        <button :disabled="busy || !changed">Сохранить</button>
        <span class="muted" role="status">{{ changed ? 'Есть несохранённые изменения' : 'Всё сохранено' }}</span>
      </div>
    </form>

    <section class="preview" aria-label="Предпросмотр">
      <BusinessCard :page="preview" />
    </section>
  </div>
</template>

<style scoped>
.editor { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 3fr); gap: 32px; align-items: start; }
.preview { position: sticky; top: 24px; max-height: calc(100dvh - 48px); overflow-y: auto; border: 1px solid var(--line); border-radius: 12px; }
fieldset { display: grid; gap: 10px; min-width: 0; margin: 0; padding: 0; border: 0; }
legend { margin-bottom: 6px; padding: 0; font-weight: 500; }
.link { display: grid; grid-template-columns: 2fr 3fr auto; gap: 8px; align-items: center; }
.add { justify-self: start; }
.file { position: relative; padding: 6px 14px; color: var(--link); border: 1px solid var(--line); border-radius: 6px; cursor: pointer; }
.file:focus-within { outline: 2px solid var(--link); outline-offset: 2px; }
.file.busy { opacity: 0.5; }
.file input { position: absolute; inset: 0; min-height: 0; padding: 0; opacity: 0; cursor: pointer; }

@media (max-width: 1100px) {
  .editor { grid-template-columns: minmax(0, 1fr); }
  .preview { position: static; max-height: none; }
}
@media (max-width: 480px) {
  .link { grid-template-columns: 1fr auto; }
  .link input:nth-child(2) { grid-column: 1 / -1; grid-row: 2; }
}
</style>
