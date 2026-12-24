export interface SiteLink {
  label: string
  url: string
}

export interface SiteStat {
  value: string
  unit: string
  label: string
}

/** The picture that comes with the page, as opposed to an uploaded one. */
export const STOCK_COVER = '/figures/cover.webp'

export interface SiteContent {
  tag: string
  /** Words between *asterisks* are shown in green. */
  title: string
  lead: string
  /** Markdown. */
  body: string
  stats: SiteStat[]
  links: SiteLink[]
  /** `STOCK_COVER`, the address of an uploaded picture, or null for none. */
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

/** Splits a title into plain and *highlighted* parts, which alternate, starting with a plain one. */
export function titleParts(title: string): string[] {
  return title.split(/\*([^*]+)\*/)
}

/** The panel and all projects share one scheme and port, the current ones. */
export function siteUrl(host: string): string {
  return `${location.protocol}//${host}${location.port && `:${location.port}`}`
}
