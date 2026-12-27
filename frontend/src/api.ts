export type CurrentUser = { username: string; admin: boolean }
export type AuthState = { setupRequired: boolean; user: CurrentUser | null }

export type Check = { checkedAt: string; online: boolean; responseMs: number | null; detail: string }
export type Service = {
  id: number
  name: string
  url: string
  checkUrl: string | null
  category: string
  description: string | null
  uptimePercent: number | null
  recentChecks: Check[]
}
export type ServiceForm = { name: string; url: string; checkUrl: string; category: string; description: string }

export type Range = 'HOUR' | 'DAY' | 'WEEK'
export type LatencyPoint = { time: string; latencyMs: number | null; failed: number; total: number }
export type Internet = {
  latest: { time: string; latencyMs: number | null } | null
  bucketSeconds: number
  latency: LatencyPoint[]
}

export type ServerStatus = {
  /** Null when the values come from inside Docker instead of from the agent. */
  computer: string | null
  cpuPercent: number
  cpuThreads: number
  memoryUsedBytes: number
  memoryTotalBytes: number
  diskUsedBytes: number
  diskTotalBytes: number
  uptimeSeconds: number | null
}
export type Port = { port: number; container: string | null; openToNetwork: boolean; clients: string[] }
export type Program = { name: string; system: boolean; internetConnections: number; ports: Port[] }
export type Network = {
  /** Null while the agent is not running. */
  computer: string | null
  internet: {
    adapter: string
    address: string | null
    gateway: string
    receiveBytesPerSecond: number | null
    sendBytesPerSecond: number | null
  } | null
  programs: Program[]
}
export type ErrorSource = 'SERVICE' | 'INTERNET' | 'COMPUTER' | 'DASHBOARD'
export type ErrorEntry = {
  id: number
  source: ErrorSource
  message: string
  detail: string | null
  startedAt: string
  ongoing: boolean
  endedAt: string | null
}
export type Person = { id: number; username: string; role: 'ADMIN' | 'MEMBER' }

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message)
  }
}

let onSignedOut = () => {}
/** Called when the server says the session has ended. */
export function setSignedOutHandler(handler: () => void) {
  onSignedOut = handler
}

function csrfToken() {
  return document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1] ?? ''
}

async function request<T>(method: string, path: string, body?: object | URLSearchParams): Promise<T> {
  const headers: Record<string, string> = {}
  if (method !== 'GET') headers['X-XSRF-TOKEN'] = decodeURIComponent(csrfToken())
  const isForm = body instanceof URLSearchParams
  if (body && !isForm) headers['Content-Type'] = 'application/json'

  let response: Response
  try {
    response = await fetch(`/api${path}`, { method, headers, body: isForm ? body : body && JSON.stringify(body) })
  } catch {
    throw new ApiError(0, 'The dashboard server is not answering. Check that its containers are running.')
  }
  if (!response.ok) {
    if (response.status === 401 && path !== '/auth/login') onSignedOut()
    const problem = await response.json().catch(() => null)
    throw new ApiError(response.status, problem?.detail ?? `The server answered with error ${response.status}.`)
  }
  const text = await response.text()
  return (text ? JSON.parse(text) : undefined) as T
}

export const api = {
  authState: () => request<AuthState>('GET', '/auth/state'),
  setup: (username: string, password: string) => request<void>('POST', '/auth/setup', { username, password }),
  login: (username: string, password: string) =>
    request<void>('POST', '/auth/login', new URLSearchParams({ username, password })),
  logout: () => request<void>('POST', '/auth/logout'),
  changePassword: (currentPassword: string, newPassword: string) =>
    request<void>('POST', '/auth/password', { currentPassword, newPassword }),

  services: () => request<Service[]>('GET', '/services'),
  createService: (form: ServiceForm) => request<void>('POST', '/services', form),
  updateService: (id: number, form: ServiceForm) => request<void>('PUT', `/services/${id}`, form),
  deleteService: (id: number) => request<void>('DELETE', `/services/${id}`),

  internet: (range: Range) => request<Internet>('GET', `/internet?range=${range}`),
  network: () => request<Network>('GET', '/network'),
  server: () => request<ServerStatus>('GET', '/server'),

  errors: () => request<ErrorEntry[]>('GET', '/errors'),
  clearErrors: () => request<void>('DELETE', '/errors'),

  people: () => request<Person[]>('GET', '/users'),
  addPerson: (username: string, password: string) => request<Person>('POST', '/users', { username, password }),
  removePerson: (id: number) => request<void>('DELETE', `/users/${id}`),
}
