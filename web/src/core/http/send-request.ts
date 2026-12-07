import { toAppError, toNetworkError } from '@/core/http/to-app-error'

export async function sendRequest(input: string, init?: RequestInit): Promise<Response> {
  const response = await fetchOrNetworkError(input, init)
  if (!response.ok) {
    throw await toAppError(response)
  }
  return response
}

async function fetchOrNetworkError(input: string, init?: RequestInit): Promise<Response> {
  try {
    return await fetch(input, init)
  } catch (cause) {
    if (isAbort(cause)) {
      throw cause
    }
    throw toNetworkError(cause)
  }
}

function isAbort(error: unknown): boolean {
  return typeof error === 'object' && error !== null && 'name' in error && error.name === 'AbortError'
}
