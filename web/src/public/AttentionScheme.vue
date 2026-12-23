<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, useTemplateRef } from 'vue'

/**
 * Words joined by bundles of lines: the thicker the bundle, the stronger the link.
 * Choosing certain words in order opens the hidden list of services. To everyone else they are just words.
 */
const emit = defineEmits<{ secret: [] }>()

const WORDS = ['Кошка', 'не', 'перешла', 'улицу,', 'потому', 'что', 'она', 'устала']
const SECRET = [0, 6, 7]
const LINKS: [from: number, to: number, weight: number][] = [
  [0, 6, 0.95], [0, 1, 0.8], [0, 2, 0.7], [1, 2, 0.6], [1, 3, 0.2], [2, 3, 0.8], [2, 4, 0.35],
  [2, 5, 0.25], [2, 6, 0.22], [3, 6, 0.3], [4, 5, 0.8], [4, 6, 0.15], [5, 7, 0.2], [6, 7, 0.75],
]
const ROW = 46

const root = useTemplateRef('root')
const width = ref(0)
const chosen = ref(6)
const recent: number[] = []

const upright = computed(() => width.value < 640)
const fontSize = computed(() => (upright.value ? 21 : Math.min(34, width.value * 0.0266)))

/** Where each word stands along the axis: its middle, and its size for the tap area. */
const places = computed(() => {
  if (upright.value) return WORDS.map((_, index) => ({ at: index * ROW + ROW / 2, size: ROW }))
  const context = document.createElement('canvas').getContext('2d')!
  context.font = `600 ${fontSize.value}px "Source Serif 4 Variable", Georgia, serif`
  const sizes = WORDS.map((word) => context.measureText(word).width)
  const gap = (width.value - sizes.reduce((sum, size) => sum + size, 0)) / (WORDS.length - 1)
  let start = 0
  return sizes.map((size) => {
    const place = { at: start + size / 2, size }
    start += size + gap
    return place
  })
})

const wordEdge = computed(() => width.value - 104)
const baseline = computed(() => width.value * 0.36)
const height = computed(() => (upright.value ? WORDS.length * ROW : baseline.value + fontSize.value * 1.6))

const bundles = computed(() =>
  LINKS.map(([from, to, weight]) => {
    const a = places.value[from]!.at
    const b = places.value[to]!.at
    const room = upright.value ? wordEdge.value - 14 : baseline.value - 6
    const longest = places.value[6]!.at - places.value[0]!.at
    const reach = room * Math.pow((b - a) / longest, 0.85)
    const lines = Math.max(1, Math.round(weight * (upright.value ? 9 : 18)))
    const step = (upright.value ? 2 : 3) * ((b - a) / longest + 0.3)
    let path = ''
    for (let line = 0; line < lines; line++) {
      const shift = (line - (lines - 1) / 2) * (upright.value ? 1 : 1.5)
      // A cubic curve only gets three quarters of the way to its control points.
      const depth = (reach - line * step) / 0.75
      path += upright.value
        ? `M${wordEdge.value - 8} ${a + shift}C${wordEdge.value - depth} ${a + shift} ${wordEdge.value - depth} ${b - shift} ${wordEdge.value - 8} ${b - shift}`
        : `M${a + shift} ${baseline.value}C${a + shift} ${baseline.value - depth} ${b - shift} ${baseline.value - depth} ${b - shift} ${baseline.value}`
    }
    return { key: `${from}-${to}`, from, to, weight, path }
  }),
)

const strongest = computed(() => {
  const own = bundles.value.filter(({ from, to }) => from === chosen.value || to === chosen.value)
  const best = own.reduce((a, b) => (b.weight > a.weight ? b : a))
  return best.from === chosen.value ? best.to : best.from
})

function choose(index: number) {
  chosen.value = index
  recent.push(index)
  if (recent.length > SECRET.length) recent.shift()
  if (SECRET.every((word, position) => recent[position] === word)) {
    recent.length = 0
    emit('secret')
  }
}

const observer = new ResizeObserver(([entry]) => (width.value = entry!.contentRect.width))
onMounted(async () => {
  // The words are measured, so their font has to be there first.
  await document.fonts.load('600 34px "Source Serif 4 Variable"', WORDS.join(''))
  if (root.value) observer.observe(root.value)
})
onUnmounted(() => observer.disconnect())
</script>

<template>
  <div ref="root" class="scheme">
    <svg v-if="width" :width="width" :height="height" role="group" aria-label="Схема связей между словами предложения">
      <path v-for="bundle in bundles" :key="bundle.key" :d="bundle.path" :opacity="0.3 + bundle.weight * 0.5"
        :class="{ active: bundle.from === chosen || bundle.to === chosen }" />
      <g v-for="(word, index) in WORDS" :key="index" role="button" tabindex="0" :aria-pressed="index === chosen"
        :class="{ active: index === chosen || index === strongest }"
        @click="choose(index)" @keydown.enter="choose(index)" @keydown.space.prevent="choose(index)">
        <template v-if="upright">
          <rect :x="wordEdge" :y="index * ROW" :width="width - wordEdge" :height="ROW" />
          <text :x="wordEdge" :y="places[index]!.at + 7" :font-size="fontSize">{{ word }}</text>
        </template>
        <template v-else>
          <rect :x="places[index]!.at - places[index]!.size / 2" :y="baseline + 2" :width="places[index]!.size" :height="fontSize * 1.6" />
          <text :x="places[index]!.at" :y="baseline + fontSize * 1.1" :font-size="fontSize" text-anchor="middle">{{ word }}</text>
        </template>
      </g>
    </svg>
  </div>
</template>

<style scoped>
.scheme { min-height: 200px; }
svg { display: block; overflow: visible; }
path { fill: none; stroke: var(--prussian); stroke-width: 1.1; transition: stroke 0.25s; }
path.active { stroke: var(--carmine); }
g { cursor: pointer; touch-action: manipulation; user-select: none; -webkit-tap-highlight-color: transparent; }
g:focus { outline: none; }
g:focus-visible text { text-decoration: underline; }
rect { fill: transparent; }
text { font-family: var(--serif); font-weight: 600; fill: var(--ink); transition: fill 0.25s; }
g.active text, g:hover text { fill: var(--carmine); }
@media (prefers-reduced-motion: reduce) { path, text { transition: none; } }
</style>
