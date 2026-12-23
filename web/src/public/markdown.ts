import MarkdownIt from 'markdown-it'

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
export function renderArticle(source: string): { html: string; headings: Heading[] } {
  const env = {}
  const tokens = markdown.parse(source, env)
  const headings: Heading[] = []
  tokens.forEach((token, index) => {
    if (token.type !== 'heading_open' || token.tag !== 'h2') return
    const id = `section-${headings.length + 1}`
    token.attrSet('id', id)
    headings.push({ id, text: markdown.renderer.renderInlineAsText(tokens[index + 1]!.children ?? [], markdown.options, env) })
  })
  return { html: markdown.renderer.render(tokens, markdown.options, env), headings }
}
