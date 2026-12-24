<script setup lang="ts">
import { computed, nextTick, onMounted, ref, useTemplateRef } from 'vue'
import ArticlePage from '../public/ArticlePage.vue'
import { STOCK_COVER, siteUrl, type SiteContent } from '../site'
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
  return form.value.cover === STOCK_COVER ? 'stock' : 'image'
})

const hasScheme = computed(() => form.value?.body.includes('](/figures/attention'))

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
      <label>Метка над заголовком <input v-model="form.tag" maxlength="60" placeholder="Наука" /></label>
      <label>Заголовок
        <input v-model="form.title" maxlength="100" :placeholder="baseDomain" />
        <small>Слова между *звёздочками* станут зелёными.</small>
      </label>
      <label>Вступление <textarea v-model="form.lead" rows="3" maxlength="400" /></label>

      <fieldset>
        <legend>Картинка рядом с заголовком</legend>
        <div class="buttons">
          <button type="button" class="button quiet small" :aria-pressed="coverKind === 'stock'" @click="form.cover = STOCK_COVER">Готовая</button>
          <label class="file button quiet small" :aria-pressed="coverKind === 'image'">
            {{ coverKind === 'image' ? 'Заменить свою' : 'Загрузить свою' }}
            <input type="file" accept="image/png,image/jpeg,image/webp" :disabled="busy" @change="upload($event, (url) => (form!.cover = url))" />
          </label>
          <button type="button" class="button quiet small" :aria-pressed="coverKind === 'none'" @click="form.cover = null">Без картинки</button>
        </div>
        <input v-if="form.cover" v-model="form.coverCaption" maxlength="300" placeholder="Подпись" aria-label="Подпись к картинке" />
      </fieldset>

      <fieldset>
        <legend>Главные цифры</legend>
        <div v-for="(stat, index) in form.stats" :key="index" class="stat">
          <input v-model.trim="stat.value" required maxlength="12" placeholder="175" aria-label="Значение" />
          <input v-model.trim="stat.unit" maxlength="12" placeholder="млрд" aria-label="Единица" />
          <input v-model.trim="stat.label" maxlength="80" placeholder="Что это за цифра" aria-label="Пояснение" />
          <button type="button" class="button quiet danger small" :aria-label="`Убрать цифру ${stat.value}`" @click="form.stats.splice(index, 1)">Убрать</button>
        </div>
        <button v-if="form.stats.length < 4" type="button" class="button quiet small add" @click="form.stats.push({ value: '', unit: '', label: '' })">Добавить цифру</button>
      </fieldset>

      <fieldset>
        <legend id="body-label">Текст</legend>
        <div class="buttons tools">
          <button type="button" class="button quiet small" @click="insert('\n\n## ', 'Заголовок раздела', '\n\n')">Раздел</button>
          <button type="button" class="button quiet small" @click="insert('**', 'важное', '**')">Жирный</button>
          <button type="button" class="button quiet small" @click="insert('[', 'текст ссылки', '](https://)')">Ссылка</button>
          <button type="button" class="button quiet small" @click="insert('\n\n> ', 'Главная мысль', '\n\n')">Цитата</button>
          <button type="button" class="button quiet small" @click="insert('\n\n![', 'Схема связей между словами', '](/figures/attention &quot;Подпись&quot;)\n\n')">Схема</button>
          <label class="file button quiet small">Картинка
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
          <button type="button" class="button quiet danger small" :aria-label="`Убрать источник ${link.label}`" @click="form.links.splice(index, 1)">Убрать</button>
        </div>
        <button v-if="form.links.length < 30" type="button" class="button quiet small add" @click="form.links.push({ label: '', url: '' })">Добавить источник</button>
      </fieldset>

      <section class="secret">
        <h2>Скрытый список сервисов</h2>
        <p v-if="hasScheme">На схеме в статье нажмите по порядку слова «Кошка», «она», «устала».</p>
        <p>{{ hasScheme ? 'Другой способ: три' : 'Три' }} раза быстро нажмите на зелёный квадрат в конце текста. С телефона всё работает так же.</p>
        <p class="hint">Секрет прячет ссылки, но не защищает сервисы: по прямому адресу они открываются у всех.</p>
      </section>

      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <div class="buttons save">
        <button class="button" :disabled="busy || !changed">Сохранить</button>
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
.editor { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.1fr); gap: 36px; align-items: start; }
.preview { position: sticky; top: 24px; max-height: calc(100dvh - 48px); overflow-y: auto; border: 1px solid var(--edge); border-radius: 14px; }
fieldset { display: grid; gap: 10px; min-width: 0; margin: 0; padding: 0; border: 0; }
legend { padding: 0 0 8px; font-size: 0.95rem; font-weight: 700; }
.body { min-height: 320px; }
.link, .stat { display: grid; gap: 8px; align-items: center; }
.link { grid-template-columns: 1fr 1fr auto; }
.stat { grid-template-columns: 5.5em 6em 1fr auto; }
.add { justify-self: start; }
.file { position: relative; }
.file:focus-within { outline: 2px solid var(--green); outline-offset: 2px; }
.file input { position: absolute; inset: 0; min-height: 0; padding: 0; opacity: 0; cursor: pointer; }
[aria-pressed='true'] { color: var(--green); border-color: var(--green); }
.secret { display: grid; gap: 10px; padding: 24px; color: var(--text); background: var(--card); border: 1px solid var(--green-line); border-radius: 14px; }
.secret h2 { font-size: 1.2rem; color: var(--ink); }
.save { position: sticky; bottom: 0; padding: 14px 0; background: var(--ground); }

@media (max-width: 1100px) {
  .editor { grid-template-columns: minmax(0, 1fr); }
  .preview { position: static; max-height: none; }
}
@media (max-width: 480px) {
  .link { grid-template-columns: 1fr auto; }
  .link input:nth-child(2) { grid-column: 1 / -1; grid-row: 2; }
  .stat { grid-template-columns: 1fr 1fr auto; }
  .stat input:nth-child(3) { grid-column: 1 / -1; grid-row: 2; }
}
</style>
