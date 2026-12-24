<script setup lang="ts">
import { computed, onUnmounted, ref, useTemplateRef, watch } from 'vue'
import { titleParts, type PublicPage } from '../site'
import AttentionScheme from './AttentionScheme.vue'
import HiddenServices from './HiddenServices.vue'
import { renderArticle } from './markdown'

const props = defineProps<{ page: PublicPage }>()

const content = computed(() => props.page.content)
const title = computed(() => titleParts(content.value.title || props.page.baseDomain))
const article = computed(() => renderArticle(content.value.body))
const text = useTemplateRef('text')
const current = ref('')
const revealed = ref(false)

// The contents mark the section that is being read: the last one whose heading has passed the upper third of the
// window. The zone reaches far above the window, so a jump over several headings is noticed too.
const observer = new IntersectionObserver(
  () => {
    const passed = [...text.value!.querySelectorAll('h2')].filter(
      (heading) => heading.getBoundingClientRect().top < window.innerHeight * 0.35,
    )
    current.value = passed.at(-1)?.id ?? ''
  },
  { rootMargin: '100000px 0px -65% 0px' },
)
watch(
  [article, text],
  () => {
    observer.disconnect()
    text.value?.querySelectorAll('h2').forEach((heading) => observer.observe(heading))
  },
  { flush: 'post' },
)
onUnmounted(() => observer.disconnect())

/** Three quick clicks on the closing mark: the way in when the text has no scheme. */
function onEndMark(event: MouseEvent) {
  if (event.detail === 3) revealed.value = true
}
</script>

<template>
  <!-- Sizes follow the container, so the preview in the panel looks like the page at that width. -->
  <div class="page">
    <div class="bar">
      <div class="wrap">
        <span class="brand"><img src="/icon.svg" alt="" />{{ page.baseDomain }}</span>
        <nav aria-label="Страница">
          <a v-if="content.links.length" href="#sources">Источники</a>
          <a class="button" href="#article">Читать</a>
        </nav>
      </div>
    </div>

    <header>
      <div class="wrap hero" :class="{ pictured: content.cover }">
        <div>
          <p v-if="content.tag" class="tag">{{ content.tag }}</p>
          <h1><template v-for="(part, index) in title" :key="index"><em v-if="index % 2">{{ part }}</em><template v-else>{{ part }}</template></template></h1>
          <p v-if="content.lead" class="lead">{{ content.lead }}</p>
          <div class="actions">
            <a class="button" href="#article">Читать статью</a>
            <a v-if="content.links.length" class="button quiet" href="#sources">Источники</a>
          </div>
        </div>
        <figure v-if="content.cover">
          <img :src="content.cover" :alt="content.coverCaption" />
          <figcaption v-if="content.coverCaption">{{ content.coverCaption }}</figcaption>
        </figure>
      </div>
    </header>

    <section v-if="content.stats.length" class="stats" aria-label="Главные цифры">
      <ul class="wrap">
        <li v-for="(stat, index) in content.stats" :key="index">
          <p class="value">{{ stat.value }} <span>{{ stat.unit }}</span></p>
          <p>{{ stat.label }}</p>
        </li>
      </ul>
    </section>

    <div id="article" class="wrap columns" :class="{ indexed: article.headings.length > 1 }">
      <nav v-if="article.headings.length > 1" aria-label="Содержание">
        <a v-for="heading in article.headings" :key="heading.id" :href="`#${heading.id}`" :class="{ current: heading.id === current }">
          {{ heading.text }}
        </a>
      </nav>
      <main v-if="content.body.trim()" ref="text">
        <template v-for="(block, index) in article.blocks" :key="index">
          <div v-if="'html' in block" class="text" v-html="block.html" />
          <figure v-else class="diagram">
            <AttentionScheme @secret="revealed = true" />
            <figcaption v-if="block.caption">{{ block.caption }}</figcaption>
          </figure>
        </template>
        <span class="end" aria-hidden="true" @click="onEndMark" />
      </main>
    </div>

    <footer v-if="content.links.length" id="sources">
      <div class="wrap">
        <h2>Источники</h2>
        <ul>
          <li v-for="link in content.links" :key="link.url + link.label"><a :href="link.url" rel="noopener">{{ link.label }}</a></li>
        </ul>
      </div>
    </footer>
    <HiddenServices v-if="revealed" :base-domain="page.baseDomain" @close="revealed = false" />
  </div>
</template>

<style scoped>
.page { container-type: inline-size; min-height: 100%; background: var(--ground); overflow-wrap: break-word; }
.wrap { width: 100%; max-width: 1240px; margin: 0 auto; padding-inline: clamp(18px, 4cqi, 54px); }
[id] { scroll-margin-top: 90px; }

.bar { position: sticky; top: 0; z-index: 1; background: rgb(10 10 10 / 88%); backdrop-filter: blur(12px); border-bottom: 1px solid var(--line); }
.bar .wrap { display: flex; align-items: center; justify-content: space-between; gap: 16px; min-height: 70px; }
.bar nav { display: flex; align-items: center; gap: 28px; }
.bar nav a:not(.button) { font-size: 0.95rem; color: var(--soft); text-decoration: none; }
.bar nav a:not(.button):hover { color: var(--green); }
.bar .button { min-height: 42px; padding: 8px 20px; font-size: 0.93rem; border-radius: 6px; }

header {
  background:
    radial-gradient(46cqi 34cqi at 88% 22%, rgb(118 185 0 / 17%), transparent 72%),
    radial-gradient(38cqi 26cqi at 6% 100%, rgb(118 185 0 / 11%), transparent 72%);
}
.hero { display: grid; gap: 40px; align-items: center; padding-block: clamp(40px, 6.5cqi, 84px); }
.tag { display: inline-block; margin-bottom: 26px; padding: 7px 16px; font-size: 0.78rem; font-weight: 700; letter-spacing: 0.09em; text-transform: uppercase; color: var(--green); border: 1px solid var(--green-line); border-radius: 99px; }
h1 { font-size: clamp(2.5rem, 5.2cqi, 4.4rem); line-height: 1.08; hyphens: auto; }
h1 em { font-style: normal; color: var(--green); }
.lead { max-width: 34em; margin-top: 24px; font-size: clamp(1.08rem, 1.45cqi, 1.2rem); line-height: 1.65; color: var(--text); }
.actions { display: flex; flex-wrap: wrap; gap: 14px; margin-top: 34px; }
.actions .button { min-height: 56px; padding-inline: 28px; }
.hero figure { position: relative; }
.hero img { display: block; width: 100%; max-height: 680px; aspect-ratio: 4 / 5; object-fit: cover; border: 1px solid var(--edge); border-radius: 14px; box-shadow: 0 0 110px rgb(118 185 0 / 14%); }
.hero figcaption { position: absolute; left: 18px; right: 18px; bottom: 18px; width: fit-content; padding: 10px 16px; font-size: 0.88rem; line-height: 1.4; background: rgb(14 15 14 / 90%); border-left: 3px solid var(--green); border-radius: 6px; }

.stats { background: var(--band); border-block: 1px solid var(--line); }
.stats ul { display: grid; grid-template-columns: repeat(auto-fit, minmax(230px, 1fr)); overflow: hidden; }
/* The line of the first column in each row falls outside the clipped list. */
.stats li { margin-left: -1px; padding: 32px 24px 30px; border-left: 1px solid var(--line); }
.stats p { font-size: 0.92rem; line-height: 1.45; color: var(--soft); }
.stats .value { margin-bottom: 10px; font: 700 2.1rem/1.1 var(--mono); letter-spacing: -0.04em; word-spacing: -0.3em; color: var(--ink); }
.value span { margin-left: 4px; font-size: 1.15rem; color: var(--green); }

.columns { display: grid; gap: 64px; padding-block: clamp(48px, 7cqi, 96px); }
.columns nav { display: none; }
main { min-width: 0; }

.text { font-size: 1.09rem; line-height: 1.75; color: var(--text); }
.text :deep(> *) { max-width: 700px; }
.text :deep(> * + *) { margin-top: 1.15em; }
.text:first-child :deep(> p:first-child) { font-size: 1.32rem; line-height: 1.6; color: var(--ink); }
.text :deep(h2) { margin-top: 2em; font-size: clamp(1.7rem, 3cqi, 2.2rem); color: var(--ink); scroll-margin-top: 100px; }
.text :deep(h3) { margin-top: 1.7em; font-size: 1.4rem; color: var(--ink); }
.text :deep(h2 + *), .text :deep(h3 + *) { margin-top: 0.75em; }
.text :deep(strong) { font-weight: 700; color: var(--green); }
.text :deep(ul), .text :deep(ol) { padding-left: 1.3em; }
.text :deep(ul) { list-style: disc; }
.text :deep(ol) { list-style: decimal; }
.text :deep(li::marker) { color: var(--green); }
.text :deep(li + li) { margin-top: 0.45em; }
.text :deep(blockquote) { max-width: none; margin-inline: 0; padding: clamp(24px, 4cqi, 36px); font-size: clamp(1.3rem, 2.3cqi, 1.65rem); font-weight: 700; line-height: 1.35; letter-spacing: -0.02em; color: var(--ink); text-wrap: balance; background: var(--card); border: 1px solid var(--green-line); border-radius: 14px; }
.text :deep(p:has(> img)) { max-width: none; margin-block: 2.2em; overflow: hidden; background: var(--card); border: 1px solid var(--line); border-radius: 14px; }
.text :deep(img) { display: block; width: 100%; height: auto; }
.text :deep(img[src$='.svg']) { max-width: 692px; padding: clamp(20px, 4cqi, 36px); padding-bottom: 8px; }
.text :deep(small) { display: block; }
.text :deep(small), figcaption { padding: 16px clamp(20px, 3cqi, 28px); font-size: 0.92rem; line-height: 1.5; color: var(--soft); }
.text :deep(code) { font: 0.9em var(--mono); }
.text :deep(pre), .text :deep(table) { display: block; max-width: 100%; overflow-x: auto; font-size: 0.95rem; }
.text :deep(pre) { padding: 20px; background: var(--card); border: 1px solid var(--line); border-radius: 14px; }
.text :deep(td), .text :deep(th) { padding: 10px 20px 10px 0; text-align: left; border-bottom: 1px solid var(--line); }
.text :deep(hr) { border: 0; border-top: 1px solid var(--line); }

.diagram { margin-block: 36px; background: var(--card); border: 1px solid var(--line); border-radius: 14px; }
.diagram > :first-child { width: auto; margin: clamp(20px, 3cqi, 32px) clamp(20px, 3cqi, 28px) 0; }

/* The square that ends the article. The padding makes it easy to hit with a finger. */
.end { display: block; width: 44px; height: 44px; margin: 8px 0 0 -16px; padding: 16px; background: var(--green) content-box; touch-action: manipulation; user-select: none; -webkit-tap-highlight-color: transparent; }

footer { padding-block: clamp(48px, 6cqi, 84px); background: var(--band); border-top: 1px solid var(--line); }
footer h2 { font-size: clamp(1.8rem, 3cqi, 2.3rem); }
footer ul { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 290px), 1fr)); gap: 18px; margin-top: 30px; }
footer li { display: grid; }
footer a { padding: 24px; font-weight: 700; line-height: 1.45; color: var(--ink); text-decoration: none; background: var(--card); border: 1px solid var(--line); border-radius: 14px; transition: border-color 0.15s; }
footer a:hover { border-color: var(--green); }

@container (min-width: 800px) {
  .hero.pictured { grid-template-columns: minmax(0, 1.12fr) minmax(0, 1fr); gap: clamp(32px, 6cqi, 88px); }
}
@container (min-width: 1000px) {
  .columns.indexed { grid-template-columns: 220px minmax(0, 1fr); }
  .columns nav { position: sticky; top: 104px; display: grid; align-self: start; font-size: 0.93rem; line-height: 1.4; }
  .columns nav a { padding: 9px 0 9px 18px; color: var(--soft); text-decoration: none; border-left: 2px solid var(--line); }
  .columns nav a:hover { color: var(--ink); }
  .columns nav a.current { font-weight: 700; color: var(--green); border-color: var(--green); }
}
@container (max-width: 520px) {
  .bar nav a:not(.button) { display: none; }
  .stats li { margin-left: 0; padding-inline: 0; border-left: 0; }
  .stats li + li { padding-top: 0; }
}
</style>
