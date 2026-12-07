# 테스트

| 대상 | 도구 | 방법 |
|---|---|---|
| domain, 헬퍼 | Vitest | 순수 함수 단위 테스트, 모든 분기 |
| use case | Vitest | 페이크 어댑터 주입, 성공·실패·취소 |
| `core/http`(에러 변환, 재발급) | Vitest + MSW | 401 → 재발급 → 재요청, 동시 401에 재발급 한 번, 빈 본문 401 |
| 훅 | React Testing Library `renderHook` | 페이크 포트를 Provider로 주입 |
| 컴포넌트·페이지 | React Testing Library + MSW | 로딩·에러·빈 상태, 주요 상호작용 |
| 사용자 주요 흐름 | Playwright | 로그인 → 메시지 전송 → 사용량 확인. 백엔드는 가짜 모델(`llm.fake.enabled=true`)로 띄운다 |

## 언제 테스트를 작성하나

- `domain/` 함수나 use case를 새로 만들거나 바꾸면, **같은 작업 안에서 단위 테스트를 함께 작성한다.** 요청에 테스트가 없어도 작성한다.
- `core/http`의 토큰·재발급·에러 변환을 바꾸면 MSW 테스트를 함께 고친다. 여기가 틀리면 모든 화면이 로그아웃된다.
- 페이지·컴포넌트 테스트는 요청이 있을 때와, 한도 초과·민감정보 차단·모델 실패처럼 실패 상태 화면을 만들 때 작성한다.
- 테스트 실행 환경이 설정돼 있지 않으면 **직접 설치하지 않는다.** 테스트 파일 작성도 미루고, 작업 결과 보고에 "테스트 환경이 없어 단위 테스트를 작성하지 못했다"와 작성해야 할 대상을 적는다.

## 작성 방법

- 테스트 파일은 대상 옆에 `<파일명>.test.ts(x)`.
- 원격 API는 두 가지로 바꾼다. use case와 훅 테스트는 **포트의 페이크**를, 컴포넌트와 `core/http` 테스트는 **MSW**로 실제 `fetch`를 가로챈다. `fetch`를 `vi.fn()`으로 직접 모킹하지 않는다.

```ts
class FakeUsageRepository implements UsageRepository {
  constructor(private readonly usage: MyUsage) {}

  async fetchMine(): Promise<MyUsage> {
    return this.usage;
  }
}
```

```ts
// 한도 초과 화면 테스트용 MSW 핸들러
http.post('/api/v1/conversations/:conversationId/messages', () =>
  HttpResponse.json({ code: 'QUOTA_EXCEEDED', message: 'QUOTA_EXCEEDED' }, { status: 429 }),
);
```

- React Testing Library와 Playwright 모두 구현 세부(state, 내부 함수)가 아니라 **사용자에게 보이는 것**으로 찾는다. 우선순위는 `getByRole` → `getByLabelText` → `getByText` → `getByTestId`다. 역할로 찾을 수 없다면 먼저 접근성 문제인지 본다.
- `data-testid`를 바꾸면 Playwright 시나리오도 같은 변경에서 고친다.
- 시간에 따라 표시가 바뀌는 로직(이번 달, 남은 일수)은 `ClockPort` 페이크나 `vi.useFakeTimers()`로 고정한다.
