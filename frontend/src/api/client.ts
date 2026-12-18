// Small wrapper around fetch so every API call handles errors the same way.
// Paths are relative ("/api/..."); in development Vite proxies them to the backend.
export async function getJson<T>(path: string): Promise<T> {
  const response = await fetch(path)
  if (!response.ok) {
    throw new Error(`GET ${path} failed with status ${response.status}`)
  }
  return (await response.json()) as T
}
