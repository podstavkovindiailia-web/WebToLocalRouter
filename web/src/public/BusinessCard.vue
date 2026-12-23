<script setup lang="ts">
import { computed } from 'vue'
import { imageUrl, siteUrl, type PublicPage } from '../site'

const props = defineProps<{ page: PublicPage }>()

const content = computed(() => props.page.site.content)
const image = computed(() => imageUrl(props.page.site))
const paragraphs = computed(() => content.value.about.split(/\n\s*\n/).filter((text) => text.trim()))
</script>

<template>
  <!-- Sizes follow the container, so the preview in the panel looks like the page at that width. -->
  <div class="card">
    <main>
      <header class="plate" :class="{ pictured: image }">
        <div class="name">
          <h1>{{ content.title || page.baseDomain }}</h1>
          <p v-if="content.tagline" class="tagline">{{ content.tagline }}</p>
          <ul v-if="content.links.length" class="links">
            <li v-for="link in content.links" :key="link.url + link.label">
              <a :href="link.url" rel="noopener">{{ link.label }}</a>
            </li>
          </ul>
        </div>
        <img v-if="image" :src="image" alt="" />
      </header>

      <div class="body" :class="{ split: paragraphs.length && page.services.length }">
        <section v-if="paragraphs.length" class="about">
          <p v-for="(text, index) in paragraphs" :key="index">{{ text }}</p>
        </section>

        <section v-if="page.services.length" aria-labelledby="services">
          <h2 id="services">Сервисы</h2>
          <ul class="services">
            <li v-for="service in page.services" :key="service.subdomain">
              <a :href="siteUrl(`${service.subdomain}.${page.baseDomain}`)">
                <span class="title">{{ service.title || service.subdomain }}</span>
                <span v-if="service.description" class="description">{{ service.description }}</span>
                <span class="address">{{ service.subdomain }}.{{ page.baseDomain }}</span>
                <span v-if="!service.online" class="offline">Сейчас недоступен</span>
              </a>
            </li>
          </ul>
        </section>
      </div>
    </main>
  </div>
</template>

<style scoped>
.card { container-type: inline-size; background: var(--ground); color: var(--ink); }
main { max-width: 1120px; margin: 0 auto; padding: clamp(12px, 3cqi, 32px); overflow-wrap: anywhere; }

.plate {
  position: relative;
  display: grid;
  gap: clamp(24px, 5cqi, 56px);
  padding: clamp(32px, 7cqi, 80px) clamp(28px, 6cqi, 72px);
  color: var(--on-plate);
  background: var(--plate);
  border-radius: 14px;
}
/* The rim of an enamel plate. */
.plate::after { content: ''; position: absolute; inset: 8px; border: 2px solid var(--on-plate); border-radius: 8px; pointer-events: none; }
.name { align-self: center; }
h1 { font-size: clamp(2.1rem, 7.5cqi, 4.75rem); line-height: 1.02; letter-spacing: -0.025em; }
.tagline { max-width: 34ch; margin-top: 18px; font-size: clamp(1.05rem, 2.2cqi, 1.4rem); line-height: 1.4; color: var(--on-plate-soft); }
.links { display: flex; flex-wrap: wrap; gap: 8px 24px; margin-top: clamp(24px, 4cqi, 40px); }
.links a { display: inline-block; padding: 4px 0; font-weight: 500; color: var(--on-plate); text-decoration-color: var(--on-plate-soft); }
.links a:hover { text-decoration-thickness: 2px; }
.links a:focus-visible { outline-color: var(--on-plate); }
img { width: clamp(120px, 26cqi, 280px); aspect-ratio: 1; object-fit: cover; border-radius: 8px; }

.body { display: grid; gap: clamp(36px, 6cqi, 64px); padding: clamp(32px, 6cqi, 64px) clamp(28px, 6cqi, 72px); }
.about { max-width: 62ch; }
.about p { white-space: pre-line; }
.about p + p { margin-top: 1em; }

h2 { margin-bottom: 14px; font-size: 1.35rem; }
.services { border-top: 1px solid var(--line); }
.services li { border-bottom: 1px solid var(--line); }
.services a { display: grid; gap: 2px 24px; padding: 18px 0; color: inherit; text-decoration: none; }
.title { font: 600 1.15rem/1.3 var(--display); }
.description { max-width: 56ch; color: var(--soft); }
.address { color: var(--link); text-decoration: underline; text-decoration-color: transparent; text-underline-offset: 0.2em; transition: text-decoration-color 0.15s; }
.services a:hover .address { text-decoration-color: currentColor; }
.offline { color: var(--soft); font-size: 0.9rem; }

@container (min-width: 620px) {
  .plate.pictured { grid-template-columns: 1fr auto; }
  .services a { grid-template-columns: 1fr auto; }
  .title, .description { grid-column: 1; }
  .address { grid-column: 2; grid-row: 1; text-align: right; }
  .offline { grid-column: 2; grid-row: 2; text-align: right; }
}
@container (min-width: 960px) {
  .split { grid-template-columns: 5fr 7fr; }
}
</style>
