import { HttpResponse, delay, http } from 'msw'
import { AppError } from '@/core/errors/AppError'
import type { AppErrorCode } from '@/core/errors/AppError'
import { sendRequest } from '@/core/http/send-request'
import { server } from '@/test/server'

const URL = 'http://localhost/api/v1/test'

async function captureError(promise: Promise<unknown>): Promise<unknown> {
  try {
    await promise
  } catch (error) {
    return error
  }
  throw new Error('요청이 실패하지 않았습니다')
}

async function captureAppError(promise: Promise<unknown>): Promise<AppError> {
  const error = await captureError(promise)
  expect(error).toBeInstanceOf(AppError)
  return error as AppError
}

describe('sendRequest', () => {
  it('성공 응답은 그대로 돌려준다', async () => {
    server.use(http.get(URL, () => HttpResponse.json({ ok: true })))

    const response = await sendRequest(URL)

    await expect(response.json()).resolves.toEqual({ ok: true })
  })

  it.each<[number, AppErrorCode]>([
    [400, 'INVALID'],
    [401, 'UNAUTHORIZED'],
    [403, 'FORBIDDEN'],
    [404, 'NOT_FOUND'],
    [409, 'CONFLICT'],
    [429, 'RATE_LIMITED'],
    [502, 'EXTERNAL'],
    [500, 'UNKNOWN'],
    [503, 'UNKNOWN'],
  ])('HTTP %i는 %s로 바꾸고 서버 code를 serverCode로 넘긴다', async (status, code) => {
    server.use(http.get(URL, () => HttpResponse.json({ code: 'SERVER_CODE', message: '서버 메시지' }, { status })))

    const error = await captureAppError(sendRequest(URL))

    expect(error.code).toBe(code)
    expect(error.serverCode).toBe('SERVER_CODE')
    expect(error.message).toBe('서버 메시지')
  })

  it('한도 초과는 RATE_LIMITED와 QUOTA_EXCEEDED로 구분된다', async () => {
    server.use(
      http.post(URL, () => HttpResponse.json({ code: 'QUOTA_EXCEEDED', message: 'QUOTA_EXCEEDED' }, { status: 429 })),
    )

    const error = await captureAppError(sendRequest(URL, { method: 'POST' }))

    expect(error.code).toBe('RATE_LIMITED')
    expect(error.serverCode).toBe('QUOTA_EXCEEDED')
  })

  it('본문 없는 401은 serverCode 없이 UNAUTHORIZED로 바꾼다', async () => {
    server.use(http.get(URL, () => new HttpResponse(null, { status: 401 })))

    const error = await captureAppError(sendRequest(URL))

    expect(error.code).toBe('UNAUTHORIZED')
    expect(error.serverCode).toBeUndefined()
  })

  it('JSON이 아닌 오류 본문도 상태로 분류한다', async () => {
    server.use(http.get(URL, () => HttpResponse.text('Bad Gateway', { status: 502 })))

    const error = await captureAppError(sendRequest(URL))

    expect(error.code).toBe('EXTERNAL')
    expect(error.serverCode).toBeUndefined()
  })

  it('연결이 실패하면 NETWORK로 바꾼다', async () => {
    server.use(http.get(URL, () => HttpResponse.error()))

    const error = await captureAppError(sendRequest(URL))

    expect(error.code).toBe('NETWORK')
  })

  it('타임아웃은 NETWORK로 바꾼다', async () => {
    server.use(
      http.get(URL, async () => {
        await delay('infinite')
        return HttpResponse.json({})
      }),
    )

    const error = await captureAppError(sendRequest(URL, { signal: AbortSignal.timeout(10) }))

    expect(error.code).toBe('NETWORK')
  })

  it('호출한 쪽이 취소하면 AppError로 바꾸지 않고 그대로 던진다', async () => {
    server.use(
      http.get(URL, async () => {
        await delay('infinite')
        return HttpResponse.json({})
      }),
    )
    const controller = new AbortController()
    const request = sendRequest(URL, { signal: controller.signal })

    controller.abort()
    const error = await captureError(request)

    expect(error).not.toBeInstanceOf(AppError)
    expect(error).toHaveProperty('name', 'AbortError')
  })
})
