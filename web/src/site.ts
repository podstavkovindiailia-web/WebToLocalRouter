export interface SiteLink {
  label: string
  url: string
}

export interface SiteContent {
  title: string
  tagline: string
  about: string
  links: SiteLink[]
}

export interface Site {
  content: SiteContent
  imageVersion: number | null
}

export interface PublicService {
  subdomain: string
  title: string
  description: string
  online: boolean
}

export interface PublicPage {
  site: Site
  baseDomain: string
  services: PublicService[]
}

/** The panel and all projects share one scheme and port, the current ones. */
export function siteUrl(host: string): string {
  return `${location.protocol}//${host}${location.port && `:${location.port}`}`
}

export function imageUrl(site: Site): string | undefined {
  return site.imageVersion === null ? undefined : `/api/public/image?v=${site.imageVersion}`
}
