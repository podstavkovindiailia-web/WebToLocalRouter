export interface Session {
  username: string | null
  csrfToken: string
  baseDomain: string | null
}

export interface Agent {
  id: number
  name: string
  createdAt: string
  lastSeenAt: string | null
  online: boolean
}

export interface AgentToken {
  id: number
  token: string
}

export interface RouteInput {
  subdomain: string
  agentId: number
  targetHost: string
  targetPort: number
  enabled: boolean
}

export interface Route extends RouteInput {
  id: number
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message)
  }
}

let csrfToken = ''

async function request<T>(method: string, path: string, body?: object | URLSearchParams): Promise<T> {
  const headers: Record<string, string> = {}
  if (method !== 'GET') headers['X-CSRF-TOKEN'] = csrfToken
  if (body && !(body instanceof URLSearchParams)) headers['Content-Type'] = 'application/json'

  let response: Response
  try {
    response = await fetch(`/api${path}`, {
      method,
      headers,
      body: body instanceof URLSearchParams ? body : body && JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, 'Нет связи с сервером')
  }
  if (!response.ok) {
    const problem = await response.json().catch(() => null)
    throw new ApiError(response.status, problem?.detail ?? `Ошибка сервера (${response.status})`)
  }
  return response.status === 204 ? (undefined as T) : response.json()
}

export const api = {
  async session(): Promise<Session> {
    const session = await request<Session>('GET', '/session')
    csrfToken = session.csrfToken
    return session
  },
  login: (username: string, password: string) =>
    request<void>('POST', '/login', new URLSearchParams({ username, password })),
  logout: () => request<void>('POST', '/logout'),

  agents: () => request<Agent[]>('GET', '/agents'),
  createAgent: (name: string) => request<AgentToken>('POST', '/agents', { name }),
  replaceToken: (id: number) => request<AgentToken>('POST', `/agents/${id}/token`),
  deleteAgent: (id: number) => request<void>('DELETE', `/agents/${id}`),

  routes: () => request<Route[]>('GET', '/routes'),
  createRoute: (route: RouteInput) => request<Route>('POST', '/routes', route),
  updateRoute: (id: number, route: RouteInput) => request<Route>('PUT', `/routes/${id}`, route),
  deleteRoute: (id: number) => request<void>('DELETE', `/routes/${id}`),
}
