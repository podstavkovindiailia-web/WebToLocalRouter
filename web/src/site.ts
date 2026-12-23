export interface SiteLink {
  label: string
  url: string
}

/** The scheme that the page draws itself, as opposed to an uploaded picture. */
export const ATTENTION_COVER = 'attention'

export interface SiteContent {
  title: string
  lead: string
  /** Markdown. */
  body: string
  links: SiteLink[]
  /** `ATTENTION_COVER`, the address of an uploaded picture, or null for none. */
  cover: string | null
  coverCaption: string
}

export interface PublicPage {
  content: SiteContent
  baseDomain: string
}

export interface PublicService {
  subdomain: string
  title: string
  description: string
  online: boolean
}

/** The panel and all projects share one scheme and port, the current ones. */
export function siteUrl(host: string): string {
  return `${location.protocol}//${host}${location.port && `:${location.port}`}`
}
