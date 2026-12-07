import { z } from 'zod'
import { AppError } from '@/core/errors/AppError'
import type { AppErrorCode } from '@/core/errors/AppError'

const errorBodySchema = z.object({ code: z.string(), message: z.string() })

const CODE_BY_STATUS: Partial<Record<number, AppErrorCode>> = {
  400: 'INVALID',
  401: 'UNAUTHORIZED',
  403: 'FORBIDDEN',
  404: 'NOT_FOUND',
  409: 'CONFLICT',
  429: 'RATE_LIMITED',
  502: 'EXTERNAL',
}

export async function toAppError(response: Response): Promise<AppError> {
  const code = CODE_BY_STATUS[response.status] ?? 'UNKNOWN'
  const body = errorBodySchema.safeParse(await readJson(response))
  if (!body.success) {
    return new AppError(code, `HTTP ${response.status}`)
  }
  return new AppError(code, body.data.message, { serverCode: body.data.code })
}

export function toNetworkError(cause: unknown): AppError {
  return new AppError('NETWORK', '서버에 연결하지 못했습니다', { cause })
}

async function readJson(response: Response): Promise<unknown> {
  const text = await response.text()
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}
