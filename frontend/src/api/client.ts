// Small wrapper around fetch so every API call handles errors the same way.
// Paths are relative ("/api/..."); in development Vite proxies them to the backend.

// Thrown when the backend answers with an error status.
// `code` and `message` come from the backend's `{ error, message }` body.
export class ApiError extends Error {
  status: number
  code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

const offlineMessage = 'Could not reach the Deepmove backend. Is it running?'

export async function getJson<T>(path: string): Promise<T> {
  const response = await request(path)
  return readResponse<T>(response)
}

export async function sendJson<T>(method: 'POST' | 'PUT' | 'DELETE', path: string, body: unknown): Promise<T> {
  const response = await request(path, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  return readResponse<T>(response)
}

// fetch only fails outright when nothing answers at all; turn that into a readable message.
async function request(path: string, init?: RequestInit): Promise<Response> {
  try {
    return await fetch(path, init)
  } catch {
    throw new ApiError(0, 'network_error', offlineMessage)
  }
}

async function readResponse<T>(response: Response): Promise<T> {
  if (!response.ok) {
    throw await toApiError(response)
  }
  return (await response.json()) as T
}

async function toApiError(response: Response): Promise<ApiError> {
  const fallbackMessage = `Something went wrong (status ${response.status}).`
  try {
    const body = await response.json()
    return new ApiError(response.status, body.error ?? 'unknown_error', body.message ?? fallbackMessage)
  } catch {
    // The body was not JSON: usually the dev proxy's own error page because the backend is down.
    return new ApiError(response.status, 'unknown_error', offlineMessage)
  }
}
