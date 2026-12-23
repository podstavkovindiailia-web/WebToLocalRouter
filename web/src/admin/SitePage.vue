<script setup lang="ts">
import { computed, nextTick, onMounted, ref, useTemplateRef } from 'vue'
import ArticlePage from '../public/ArticlePage.vue'
import { ATTENTION_COVER, siteUrl, type SiteContent } from '../site'
import { api } from './api'
import { shrinkImage } from './image'

const props = defineProps<{ baseDomain: string }>()

const form = ref<SiteContent>()
const saved = ref('')
const error = ref('')
const busy = ref(false)
const body = useTemplateRef('body')

const changed = computed(() => JSON.stringify(form.value) !== saved.value)
const coverKind = computed(() => {
  if (!form.value?.cover) return 'none'
  return form.value.cover === ATTENTION_COVER ? 'attention' : 'image'
})

function accept(content: SiteContent) {
  form.value = content
  saved.value = JSON.stringify(content)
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

/** Uploads the chosen file and passes on its address. Readers see it once the article is saved. */
function upload(event: Event, use: (url: string) => void) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (file) run(async () => use(`/api/public/images/${(await api.addImage(await shrinkImage(file))).id}`))
}

/** Puts marks around the selected text and selects what is between them. */
async function insert(before: string, sample: string, after = '') {
  const area = body.value!
  const { selectionStart: start, selectionEnd: end } = area
  const text = form.value!.body
  const inner = text.slice(start, end) || sample
  form.value!.body = text.slice(0, start) + before + inner + after + text.slice(end)
  await nextTick()
  area.focus()
  area.setSelectionRange(start + before.length, start + before.length + inner.length)
}

const insertImage = (url: string) => insert('\n\n![', 'Что на картинке', `](${url} "Подпись")\n\n`)

onMounted(() => run(async () => accept(await api.site())))
</script>

<template>
  <div class="page-head">
    <div>
      <h1>Статья</h1>
      <p>Её видят все, кто заходит на <a :href="siteUrl(props.baseDomain)" target="_blank" rel="noopener">{{ baseDomain }}</a>.</p>
    </div>
  </div>
  <p v-if="error && !form" class="error" role="alert">{{ error }}</p>

  <div v-if="form" class="editor">
    <form class="fields" @submit.prevent="save">
      <label>Заголовок <input v-model="form.title" maxlength="100" :placeholder="baseDomain" /></label>
      <label>Вступление <textarea v-model="form.lead" rows="3" maxlength="400" /></label>

      <fieldset>
        <legend>Картинка под вступлением</legend>
        <div class="buttons">
          <button type="button" class="quiet" :aria-pressed="coverKind === 'attention'" @click="form.cover = ATTENTION_COVER">Схема связей</button>
          <label class="file" :aria-pressed="coverKind === 'image'">
            {{ coverKind === 'image' ? 'Заменить свою' : 'Загрузить свою' }}
            <input type="file" accept="image/png,image/jpeg,image/webp" :disabled="busy" @change="upload($event, (url) => (form!.cover = url))" />
          </label>
          <button type="button" class="quiet" :aria-pressed="coverKind === 'none'" @click="form.cover = null">Без картинки</button>
        </div>
        <input v-if="form.cover" v-model="form.coverCaption" maxlength="300" placeholder="Подпись" aria-label="Подпись к картинке" />
      </fieldset>

      <fieldset>
        <legend id="body-label">Текст</legend>
        <div class="buttons tools">
          <button type="button" class="quiet" @click="insert('\n\n## ', 'Заголовок раздела', '\n\n')">Раздел</button>
          <button type="button" class="quiet" @click="insert('**', 'важное', '**')">Жирный</button>
          <button type="button" class="quiet" @click="insert('[', 'текст ссылки', '](https://)')">Ссылка</button>
          <button type="button" class="quiet" @click="insert('\n\n> ', 'Главная мысль', '\n\n')">Цитата</button>
          <label class="file">Картинка
            <input type="file" accept="image/png,image/jpeg,image/webp" :disabled="busy" @change="upload($event, insertImage)" />
          </label>
        </div>
        <textarea ref="body" v-model="form.body" class="body" rows="18" maxlength="100000" aria-labelledby="body-label" />
        <p class="hint">Разметка Markdown. Из разделов само собирается оглавление.</p>
      </fieldset>

      <fieldset>
        <legend>Источники</legend>
        <div v-for="(link, index) in form.links" :key="index" class="link">
          <input v-model.trim="link.label" required maxlength="200" placeholder="Автор, название, год" aria-label="Название источника" />
          <input v-model.trim="link.url" required maxlength="500" placeholder="https://" aria-label="Адрес источника"
            pattern="(https?:\/\/|mailto:|tel:)\S+" title="Начинается с https://, mailto: или tel:" autocapitalize="none" />
          <button type="button" class="quiet danger" :aria-label="`Убрать источник ${link.label}`" @click="form.links.splice(index, 1)">Убрать</button>
        </div>
        <button v-if="form.links.length < 30" type="button" class="quiet add" @click="form.links.push({ label: '', url: '' })">Добавить источник</button>
      </fieldset>

      <section class="secret">
        <h2>Скрытый список сервисов</h2>
        <p v-if="coverKind === 'attention'">На схеме в статье нажмите по порядку слова «Кошка», «она», «устала».</p>
        <p>{{ coverKind === 'attention' ? 'Другой способ: три' : 'Три' }} раза быстро нажмите на чёрный квадрат в конце текста. С телефона всё работает так же.</p>
        <p class="hint">Секрет прячет ссылки, но не защищает сервисы: по прямому адресу они открываются у всех.</p>
      </section>

      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <div class="buttons save">
        <button :disabled="busy || !changed">Сохранить</button>
        <span class="muted" role="status">{{ changed ? 'Есть несохранённые изменения' : 'Всё сохранено' }}</span>
      </div>
    </form>

    <section class="preview" aria-label="Предпросмотр">
      <!-- Inert: its section links would otherwise switch the panel to another page. -->
      <ArticlePage inert :page="{ content: form, baseDomain }" />
    </section>
  </div>
</template>

<style scoped>
.editor { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.15fr); gap: 40px; align-items: start; }
.preview { position: sticky; top: 24px; max-height: calc(100dvh - 48px); overflow-y: auto; border: 1px solid var(--line); }
fieldset { display: grid; gap: 8px; min-width: 0; margin: 0; padding: 0; border: 0; }
legend { padding: 0; font-size: 1rem; font-weight: 600; }
.body { min-height: 320px; }
.link { display: grid; grid-template-columns: 1fr 1fr auto; gap: 8px 12px; align-items: center; }
.add { justify-self: start; }
.file { position: relative; display: flex; align-items: center; min-height: 44px; font-weight: 500; color: var(--prussian); cursor: pointer; }
.file:hover { text-decoration: underline; text-underline-offset: 0.2em; }
.file:focus-within { outline: 2px solid var(--prussian); outline-offset: 2px; }
.file input { position: absolute; inset: 0; min-height: 0; padding: 0; opacity: 0; cursor: pointer; }
[aria-pressed='true'] { font-weight: 600; color: var(--ink); text-decoration: underline; text-decoration-color: var(--carmine); text-decoration-thickness: 2px; text-underline-offset: 0.35em; }
.secret { display: grid; gap: 8px; padding: 20px 0; border-block: 1px solid var(--line); }
.secret h2 { font-size: 1.4rem; }
.save { position: sticky; bottom: 0; padding: 12px 0; background: var(--desk); }

@media (max-width: 1100px) {
  .editor { grid-template-columns: minmax(0, 1fr); }
  .preview { position: static; max-height: none; }
}
@media (max-width: 480px) {
  .link { grid-template-columns: 1fr auto; }
  .link input:nth-child(2) { grid-column: 1 / -1; grid-row: 2; }
}
</style>
