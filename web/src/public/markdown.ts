import MarkdownIt from 'markdown-it'

/** An image with this address stands for the interactive scheme. */
const SCHEME = '/figures/attention'

export type Block = { html: string } | { scheme: true; caption: string }

export interface Heading {
  id: string
  text: string
}

// Raw HTML stays off, and markdown-it refuses javascript: links, so the result is safe for v-html.
const markdown = new MarkdownIt({ html: false, linkify: true, typographer: true, quotes: '«»„“' })

markdown.renderer.rules.image = (tokens, index, options, _env, renderer) => {
  const token = tokens[index]!
  const escape = markdown.utils.escapeHtml
  const alt = escape(renderer.renderInlineAsText(token.children ?? [], options, _env))
  const caption = token.attrGet('title')
  const image = `<img src="${escape(String(token.attrGet('src') ?? ''))}" alt="${alt}" loading="lazy">`
  return caption ? `${image}<small>${escape(String(caption))}</small>` : image
}

/** Second-level headings get an id and are returned for the table of contents. */
export function renderArticle(source: string): { blocks: Block[]; headings: Heading[] } {
  const env = {}
  const tokens = markdown.parse(source, env)
  const headings: Heading[] = []
  tokens.forEach((token, index) => {
    if (token.type !== 'heading_open' || token.tag !== 'h2') return
    const id = `section-${headings.length + 1}`
    token.attrSet('id', id)
    headings.push({ id, text: markdown.renderer.renderInlineAsText(tokens[index + 1]!.children ?? [], markdown.options, env) })
  })

  // The scheme is a component, so the text is cut where it stands.
  const blocks: Block[] = []
  let start = 0
  const flush = (end: number) => {
    if (end > start) blocks.push({ html: markdown.renderer.render(tokens.slice(start, end), markdown.options, env) })
  }
  tokens.forEach((token, index) => {
    const only = token.children?.length === 1 ? token.children[0]! : undefined
    if (token.level !== 1 || only?.type !== 'image' || only.attrGet('src') !== SCHEME) return
    flush(index - 1)
    blocks.push({ scheme: true, caption: String(only.attrGet('title') ?? '') })
    start = index + 2
  })
  flush(tokens.length)
  return { blocks, headings }
}
