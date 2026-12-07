# chat API

채팅 컨텍스트입니다. 대화와 메시지를 다루고, 메시지 전송은 gateway, guard, usage를 조율합니다([contexts.md "메시지 전송 흐름"](../../.claude/skills/backend-architecture/references/contexts.md)). 공통 규칙은 [README.md](README.md)에 있습니다.

| 메서드 | 경로 | 기능 | 화면 | 권한 |
| --- | --- | --- | --- | --- |
| POST | `/api/v1/conversations` | F-05 | S-02 | MEMBER |
| GET | `/api/v1/conversations` | F-05 | S-02 | MEMBER |
| DELETE | `/api/v1/conversations/{conversationId}` | F-05 | S-02 | MEMBER(자기 대화) |
| GET | `/api/v1/conversations/{conversationId}/messages` | F-05, F-06 | S-02 | MEMBER(자기 대화) |
| POST | `/api/v1/conversations/{conversationId}/messages` | F-06, F-08, F-09, F-11~F-16 | S-02 | MEMBER(자기 대화) |

테이블: `conversation`, `message`, `outbox_message`. 메시지 전송은 `llm_model`, `department_allowed_model`, `pii_policy`, `monthly_quota`도 읽고 씁니다(각 컨텍스트의 공개 서비스를 거침).

남의 대화는 모두 `404 CONVERSATION_NOT_FOUND`로 답합니다. 있는지조차 알리지 않습니다.

---

## POST /api/v1/conversations

요청(본문 생략 가능):

```json
{ "title": "고객 응대 문구 다듬기" }
```

`title`은 0~100자이고 없으면 `null`로 저장합니다. 자동 제목(F-07)은 확장 단계입니다.

응답 `201 Created`:

```json
{ "id": 310, "title": "고객 응대 문구 다듬기", "createdAt": "2026-12-07T03:20:00Z" }
```

## GET /api/v1/conversations

S-02 왼쪽 목록입니다. 키셋, `id` 내림차순(최근에 만든 대화 먼저). 지운 대화는 빠집니다. E2에서 모델 지연 중 응답 시간을 재는 API입니다.

```json
{
  "items": [
    { "id": 310, "title": "고객 응대 문구 다듬기", "createdAt": "2026-12-07T03:20:00Z" }
  ],
  "nextCursor": "eyJpZCI6MzEwfQ"
}
```

## DELETE /api/v1/conversations/{conversationId}

`deleted_at`을 채우는 소프트 삭제입니다. 메시지는 남고, 목록과 조회에서 빠집니다. 사용량 기록과 감사 로그가 `conversation_id`로 이 대화를 가리키기 때문입니다. 이미 지운 대화를 다시 지우면 `404`입니다. 응답 `204 No Content`.

| code | HTTP | 언제 |
| --- | --- | --- |
| `CONVERSATION_NOT_FOUND` | 404 | 없음, 남의 대화, 이미 지움 |

## GET /api/v1/conversations/{conversationId}/messages

대화를 열 때 지난 메시지를 불러옵니다. 키셋, `id` 내림차순(최근 것 먼저). 화면은 받은 순서를 뒤집어 그립니다. 사용자 메시지의 `content`는 마스킹된 본문입니다.

```json
{
  "items": [
    {
      "id": 9002,
      "role": "ASSISTANT",
      "content": "다음처럼 바꿔 보세요...",
      "modelId": 2,
      "inputTokens": 512,
      "outputTokens": 230,
      "createdAt": "2026-12-07T03:21:04Z"
    },
    {
      "id": 9001,
      "role": "USER",
      "content": "[전화번호]로 연락 달라는 고객 문의에 답장 써 줘",
      "modelId": null,
      "inputTokens": 0,
      "outputTokens": 0,
      "createdAt": "2026-12-07T03:21:00Z"
    }
  ],
  "nextCursor": null
}
```

| code | HTTP | 언제 |
| --- | --- | --- |
| `CONVERSATION_NOT_FOUND` | 404 | 없음, 남의 대화, 지운 대화 |

## POST /api/v1/conversations/{conversationId}/messages

메시지를 보내고 모델 응답을 SSE로 받습니다. 브라우저 `EventSource`는 POST를 못 하므로 웹은 `fetch`의 스트림으로 읽습니다.

요청 헤더 `Accept: text/event-stream`, 본문:

```json
{ "modelId": 1, "content": "010-1234-5678로 연락 달라는 고객 문의에 답장 써 줘" }
```

| 필드 | 검증 |
| --- | --- |
| `modelId` | 양수. 내 부서에 허용된 모델이어야 함 |
| `content` | 1~8,000자 |

### 처리 순서와 에러가 나는 곳

| 단계 | 하는 일 | 실패하면 |
| --- | --- | --- |
| 0. 분당 제한(F-11) | Redis 카운터로 회원 20회/분, 부서 200회/분 확인. Redis 장애면 통과시키고 경고 로그 | `429 RATE_LIMITED`, `Retry-After` 헤더. 스트림 열기 전 |
| 0-1. 한도 행 준비 | 그달 `monthly_quota` 행이 있는지 잠그지 않고 보고, 없으면 별도의 짧은 트랜잭션에서 기본 한도로 만듦(ADR 0006) | 실패할 일이 없음. 행이 이미 있으면 아무것도 하지 않음 |
| 1. 트랜잭션 1 | 대화 주인 확인 → 허용 모델 확인(F-21) → 마스킹·차단(F-12, F-13) → 한도 예약(F-16, `monthly_quota` 행 잠금 하나) → 마스킹된 사용자 메시지 저장 | 아래 표의 JSON 에러. 스트림 열기 전 |
| 2. 트랜잭션 밖 | 모델 호출(F-08). 기본 모델이 사용 불가면 대체 모델로(F-09) | `event: error`. 예약을 해제하고 `CompletionFailed`를 Outbox에 기록 |
| 3. 트랜잭션 2 | 응답 메시지 저장 → 실제 토큰으로 정산 → `CompletionRecorded`를 Outbox에 기록(F-15는 이 이벤트로 `usage_record`를 만듦) | `event: error` |

단계 0과 1의 실패는 일반 JSON 에러(`{code, message}`)와 HTTP 상태로 답합니다. 단계 1이 끝나면 `200 OK`로 스트림을 열고, 그 뒤 실패는 `error` 이벤트로 보냅니다.

`RATE_LIMITED`, `BLOCKED_BY_POLICY`, `QUOTA_EXCEEDED`로 거절하면 트랜잭션 1이 롤백된 뒤 별도의 짧은 트랜잭션에서 `RequestRejected` 이벤트를 Outbox에 기록합니다. 감사 로그에 `outcome`이 `RATE_LIMITED`, `BLOCKED`, `QUOTA_EXCEEDED`인 행이 남습니다. 이벤트에는 원문과 마스킹된 본문을 넣지 않고 탐지 종류별 건수만 넣습니다([ADR 0005](../adr/0005-audit-rejected-requests.md)). 다른 거절(`CONVERSATION_NOT_FOUND`, `MODEL_NOT_ALLOWED` 등)은 감사 로그에 남기지 않습니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `RATE_LIMITED` | 429 | 분당 요청 수 초과 |
| `CONVERSATION_NOT_FOUND` | 404 | 없음, 남의 대화, 지운 대화 |
| `MODEL_NOT_FOUND` | 404 | 없는 모델이거나 꺼진 모델 |
| `MODEL_NOT_ALLOWED` | 403 | 내 부서에 허용되지 않은 모델 |
| `BLOCKED_BY_POLICY` | 400 | 차단 정책인 민감정보가 있음. 모델에 보내지 않고 저장하지 않음 |
| `QUOTA_EXCEEDED` | 429 | 예상 토큰(마스킹된 본문 글자 수 + 2,048)이 남은 한도보다 큼 |

### SSE 이벤트

```text
event: accepted
data: {"userMessageId":9001,"content":"[전화번호]로 연락 달라는 고객 문의에 답장 써 줘","maskedCount":1,"detected":{"PHONE":1},"reservedTokens":2076}

event: delta
data: {"text":"다음처럼 바꿔 보세요..."}

event: done
data: {"messageId":9002,"modelId":2,"fallbackUsed":true,"maskedCount":1,"inputTokens":512,"outputTokens":230,"costMicros":95,"remainingTokens":487258}
```

| 이벤트 | 언제 | 필드 |
| --- | --- | --- |
| `accepted` | 트랜잭션 1 직후 한 번 | `userMessageId`, `content`(마스킹된 본문), `maskedCount`, `detected`(PiiType별 건수, F-14), `reservedTokens` |
| `delta` | MVP는 제공사 응답을 다 받은 뒤 한 번. 토큰 단위 스트리밍은 확장 단계이고, 그때 대체 전환은 첫 토큰을 보내기 전까지만 함 | `text` |
| `done` | 트랜잭션 2 직후 한 번, 그 뒤 스트림 닫음 | `messageId`, `modelId`(실제로 답한 모델), `fallbackUsed`, `maskedCount`, `inputTokens`, `outputTokens`, `costMicros`, `remainingTokens`(S-02 남은 한도) |
| `error` | 단계 2, 3 실패 시 한 번, 그 뒤 스트림 닫음 | `code`, `message`. 공통 에러와 같은 모양 |

`error` 이벤트의 code:

| code | 언제 |
| --- | --- |
| `ALL_PROVIDERS_UNAVAILABLE` | 기본과 대체 모델이 모두 429, 5xx, 타임아웃. 예약은 해제됨 |
| `PROVIDER_REJECTED` | 제공사가 요청을 거절함(400, 401, 403). 대체 모델로 넘어가지 않음. 예약은 해제됨 |

사용자 메시지는 단계 1에서 저장되므로 모델이 실패해도 대화에 남습니다. 다시 보내면 새 사용자 메시지가 생깁니다.
