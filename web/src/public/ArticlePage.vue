<script setup lang="ts">
import { computed, onUnmounted, ref, useTemplateRef, watch } from 'vue'
import { ATTENTION_COVER, type PublicPage } from '../site'
import AttentionScheme from './AttentionScheme.vue'
import HiddenServices from './HiddenServices.vue'
import { renderArticle } from './markdown'

const props = defineProps<{ page: PublicPage }>()

const content = computed(() => props.page.content)
const article = computed(() => renderArticle(content.value.body))
const text = useTemplateRef('text')
const current = ref('')
const revealed = ref(false)

// The contents mark the section that is being read.
const observer = new IntersectionObserver(
  (entries) => {
    const entered = entries.filter((entry) => entry.isIntersecting)
    if (entered.length) current.value = entered.at(-1)!.target.id
  },
  { rootMargin: '0px 0px -65% 0px' },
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

/** Three quick clicks on the closing mark: the way in when the page has another cover. */
function onEndMark(event: MouseEvent) {
  if (event.detail === 3) revealed.value = true
}
</script>

<template>
  <!-- Sizes follow the container, so the preview in the panel looks like the page at that width. -->
  <div class="page">
    <div class="sheet">
      <header>
        <p class="domain">{{ page.baseDomain }}</p>
        <h1>{{ content.title || page.baseDomain }}</h1>
        <p v-if="content.lead" class="lead">{{ content.lead }}</p>
        <figure v-if="content.cover">
          <AttentionScheme v-if="content.cover === ATTENTION_COVER" @secret="revealed = true" />
          <img v-else :src="content.cover" :alt="content.coverCaption" />
          <figcaption v-if="content.coverCaption">{{ content.coverCaption }}</figcaption>
        </figure>
      </header>

      <div class="columns">
        <nav v-if="article.headings.length > 1" aria-label="Содержание">
          <a v-for="heading in article.headings" :key="heading.id" :href="`#${heading.id}`" :class="{ current: heading.id === current }">
            {{ heading.text }}
          </a>
        </nav>
        <main v-if="content.body.trim()">
          <div ref="text" class="text" v-html="article.html" />
          <span class="end" aria-hidden="true" @click="onEndMark" />
        </main>
        <aside v-if="content.links.length">
          <h2>Источники</h2>
          <ol>
            <li v-for="link in content.links" :key="link.url + link.label"><a :href="link.url" rel="noopener">{{ link.label }}</a></li>
          </ol>
        </aside>
      </div>
    </div>
    <HiddenServices v-if="revealed" :base-domain="page.baseDomain" @close="revealed = false" />
  </div>
</template>

<style scoped>
.page { container-type: inline-size; background: var(--paper); color: var(--ink); }
.sheet { max-width: 1440px; margin: 0 auto; padding: 0 clamp(20px, 5.55cqi, 80px); overflow-wrap: break-word; }

.domain { padding: clamp(16px, 2.2cqi, 32px) 0 clamp(12px, 1.4cqi, 20px); font-size: 1rem; font-weight: 500; border-bottom: 1px solid var(--ink); }
h1 { margin-top: clamp(28px, 2.8cqi, 40px); font-size: clamp(2.5rem, 7.1cqi, 6.4rem); line-height: 0.98; letter-spacing: -0.045em; hyphens: auto; }
.lead { max-width: 800px; margin-top: clamp(16px, 1.7cqi, 24px); font-size: clamp(1.15rem, 1.55cqi, 1.4rem); line-height: 1.45; text-wrap: balance; }
figure { margin-top: clamp(28px, 3cqi, 44px); }
figure img { display: block; width: 100%; max-height: 80vh; object-fit: cover; }
figcaption { max-width: 90ch; margin-top: 16px; font-size: 1rem; line-height: 1.45; color: var(--soft); }
header { padding-bottom: 20px; border-bottom: 1px solid var(--ink); }

.columns { display: grid; gap: clamp(40px, 5cqi, 72px); padding: clamp(36px, 5cqi, 72px) 0 clamp(48px, 6cqi, 96px); }
nav { display: none; }
main { min-width: 0; max-width: 680px; }

.text { font: 1.12rem/1.6 var(--serif); }
.text :deep(> * + *) { margin-top: 1.05em; }
.text :deep(> p:first-child) { font-size: 1.28rem; line-height: 1.5; }
.text :deep(h2) { margin-top: 1.7em; font-size: 1.95rem; scroll-margin-top: 24px; }
.text :deep(h3) { margin-top: 1.5em; font-size: 1.4rem; }
.text :deep(h2 + *), .text :deep(h3 + *) { margin-top: 0.6em; }
.text :deep(ul), .text :deep(ol) { padding-left: 1.3em; }
.text :deep(ul) { list-style: disc; }
.text :deep(ol) { list-style: decimal; }
.text :deep(li + li) { margin-top: 0.4em; }
.text :deep(blockquote) { margin-inline: 0; font-size: 1.7rem; font-weight: 600; line-height: 1.25; letter-spacing: -0.015em; color: var(--carmine); text-wrap: balance; }
.text :deep(p:has(> img)) { margin-block: 2.2em; }
.text :deep(img) { display: block; max-width: 100%; height: auto; }
.text :deep(img:not([src$='.svg'])) { margin: 0 auto; }
.text :deep(img[src$='.svg']) { width: 100%; }
.text :deep(small) { display: block; margin-top: 14px; font: 1rem/1.45 var(--sans); color: var(--soft); }
.text :deep(pre), .text :deep(table) { display: block; max-width: 100%; overflow-x: auto; font-size: 0.95rem; }
.text :deep(pre) { padding: 16px; border: 1px solid var(--line); }
.text :deep(td), .text :deep(th) { padding: 8px 16px 8px 0; text-align: left; border-bottom: 1px solid var(--line); }
.text :deep(hr) { border: 0; border-top: 1px solid var(--line); }

/* The square that ends an article in a journal. The padding makes it easy to hit with a finger. */
.end { display: block; width: 43px; height: 43px; margin: 6px 0 0 -16px; padding: 16px; background: var(--ink) content-box; touch-action: manipulation; user-select: none; -webkit-tap-highlight-color: transparent; }

aside h2 { padding-bottom: 14px; font-size: 1.5rem; border-bottom: 1px solid var(--ink); }
aside li { padding: 14px 0; font-size: 1rem; line-height: 1.4; border-bottom: 1px solid var(--line); }

@container (min-width: 1000px) {
  nav { position: sticky; top: 32px; display: grid; gap: 13px; align-self: start; font-size: 0.95rem; line-height: 1.35; }
  nav a { color: var(--soft); text-decoration: none; }
  nav a:hover, nav a.current { color: var(--ink); }
  nav a.current { font-weight: 600; }
  .columns { grid-template-columns: minmax(170px, 230px) minmax(0, 640px) minmax(200px, 1fr); }
  main { grid-column: 2; }
  aside { grid-column: 3; }
}
</style>
