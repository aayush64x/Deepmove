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

export async function getJson<T>(path: string): Promise<T> {
  const response = await fetch(path)
  return readResponse<T>(response)
}

export async function sendJson<T>(method: 'POST' | 'PUT' | 'DELETE', path: string, body: unknown): Promise<T> {
  const response = await fetch(path, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  return readResponse<T>(response)
}

async function readResponse<T>(response: Response): Promise<T> {
  if (!response.ok) {
    throw await toApiError(response)
  }
  return (await response.json()) as T
}

async function toApiError(response: Response): Promise<ApiError> {
  const fallbackMessage = `Request failed with status ${response.status}.`
  try {
    const body = await response.json()
    return new ApiError(response.status, body.error ?? 'unknown_error', body.message ?? fallbackMessage)
  } catch {
    // The body was not JSON (for example the dev proxy's page when the backend is down).
    return new ApiError(response.status, 'unknown_error', fallbackMessage)
  }
}
