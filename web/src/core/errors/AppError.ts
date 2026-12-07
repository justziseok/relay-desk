export type AppErrorCode =
  | 'INVALID'
  | 'UNAUTHORIZED'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'CONFLICT'
  | 'RATE_LIMITED'
  | 'EXTERNAL'
  | 'NETWORK'
  | 'UNKNOWN'

interface AppErrorOptions {
  serverCode?: string
  cause?: unknown
}

export class AppError extends Error {
  readonly code: AppErrorCode
  readonly serverCode: string | undefined

  constructor(code: AppErrorCode, message: string, options: AppErrorOptions = {}) {
    super(message, { cause: options.cause })
    this.name = 'AppError'
    this.code = code
    this.serverCode = options.serverCode
  }
}
