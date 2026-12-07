# usage API

사용량 컨텍스트입니다. 월 한도, 예약과 정산, 사용량 기록, 분당 요청 제한을 다룹니다. 예약·정산·해제와 분당 제한은 따로 엔드포인트가 없고 [chat.md](chat.md)의 메시지 전송 안에서 일어납니다. 공통 규칙은 [README.md](README.md)에 있습니다.

| 메서드 | 경로 | 기능 | 화면 | 권한 |
| --- | --- | --- | --- | --- |
| GET | `/api/v1/usage/me` | F-15, F-16 | S-05, S-02 | MEMBER |
| GET | `/api/v1/admin/quotas` | F-16 | S-08 | DEPT_ADMIN(자기 부서) |
| PUT | `/api/v1/admin/members/{memberId}/quota` | F-16 | S-08 | DEPT_ADMIN(자기 부서) |
| (메시지 전송 안) | `POST /api/v1/conversations/{id}/messages` | F-11, F-15, F-16 | S-02 | MEMBER |

테이블: `monthly_quota`, `usage_record`, `outbox_message`(소비). 분당 제한 카운터는 Redis(`rate:member:{id}:{분}`, `rate:dept:{id}:{분}`, TTL 2분)에 둡니다.

## 한도가 바뀌는 순서

| 동작 | 언제 | `monthly_quota` 변화 |
| --- | --- | --- |
| 예약(reserve) | 메시지 전송 트랜잭션 1 | `reserved_tokens += 예상 토큰`. `limit - used - reserved`보다 크면 `QUOTA_EXCEEDED` |
| 정산(settle) | 트랜잭션 2 | `reserved_tokens -= 예약`, `used_tokens += 실제`. 실제가 예약보다 커도 기록함 |
| 해제(release) | 모든 모델 실패 | `reserved_tokens -= 예약` |
| 한도 조정 | `PUT .../quota` | `limit_tokens = 새 값` |

네 동작 모두 `SELECT ... FOR UPDATE`로 행을 잠근 뒤 바꿉니다([ADR 0002](../adr/0002-quota-pessimistic-lock.md), E1).

`usage_record`는 트랜잭션 2가 기록한 `CompletionRecorded` Outbox 메시지를 usage 핸들러가 읽어 만듭니다. `source_outbox_id` 유니크 키가 같은 메시지를 두 번 처리해도 한 행만 남게 합니다(E5).

---

## GET /api/v1/usage/me

S-05 내 사용량과 S-02 남은 한도입니다.

| 쿼리 | 타입 | 설명 |
| --- | --- | --- |
| `month` | `YYYY-MM` | 없으면 이번 달 |

```json
{
  "month": "2026-12",
  "limitTokens": 500000,
  "usedTokens": 12450,
  "reservedTokens": 2076,
  "remainingTokens": 485474,
  "costMicros": 3120,
  "daily": [
    { "date": "2026-12-06", "requestCount": 8, "inputTokens": 4100, "outputTokens": 2200, "costMicros": 1630 },
    { "date": "2026-12-07", "requestCount": 6, "inputTokens": 3900, "outputTokens": 2250, "costMicros": 1490 }
  ]
}
```

- `remainingTokens = limitTokens - usedTokens - reservedTokens`이고 0보다 작으면 0으로 보냅니다. 웹은 계산하지 않고 이 값을 그대로 씁니다.
- `costMicros`와 `daily`는 `usage_record`를 `(member_id, occurred_at)` 인덱스로 읽어 날짜별로 묶습니다. 일별 집계 테이블(F-17)은 확장 단계입니다.
- 사용량이 없는 날은 `daily`에 넣지 않습니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `QUOTA_NOT_FOUND` | 404 | 그 달의 한도 행이 없음(Q3) |

## GET /api/v1/admin/quotas

S-08 사용자별 한도 열입니다. 키셋, `member_id` 오름차순.

| 쿼리 | 타입 | 설명 |
| --- | --- | --- |
| `month` | `YYYY-MM` | 없으면 이번 달 |
| `departmentId` | number | ADMIN은 필수. 부서 관리자는 생략하면 자기 부서, 다른 부서면 `403 DEPARTMENT_ACCESS_DENIED` |
| `cursor`, `size` | | 공통 규칙 |

```json
{
  "items": [
    { "memberId": 42, "month": "2026-12", "limitTokens": 500000, "usedTokens": 12450, "reservedTokens": 0, "remainingTokens": 487550 }
  ],
  "nextCursor": null
}
```

`monthly_quota`에는 부서가 없습니다. 부서의 회원 id 목록은 auth의 공개 조회 서비스(`MemberQueryService`)에서 받아 `member_id IN (...)`으로 읽습니다.

## PUT /api/v1/admin/members/{memberId}/quota

이번 달 한도를 바꿉니다. 지난달은 바꿀 수 없습니다.

요청 `{ "limitTokens": 800000 }`(0 이상). 응답 `200 OK`는 위 목록 항목과 같은 모양입니다.

이미 쓴 양보다 낮게 내릴 수 있습니다. 그러면 남은 한도가 0이 되어 다음 예약부터 `QUOTA_EXCEEDED`가 납니다. 진행 중인 예약은 그대로 정산됩니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `MEMBER_NOT_FOUND` | 404 | 없는 회원, 또는 부서 관리자가 다른 부서 회원을 고름 |
| `QUOTA_NOT_FOUND` | 404 | 이번 달 한도 행이 없음(Q3) |

## 분당 요청 제한(F-11)

엔드포인트가 아니라 메시지 전송 앞단의 규칙입니다. 회원별, 부서별 분당 요청 수를 Redis `INCR` + `EXPIRE`로 셉니다. 둘 중 하나라도 넘으면 `429 RATE_LIMITED`와 `Retry-After: <다음 분까지 남은 초>`로 답하고, 트랜잭션 1에 들어가지 않습니다. 제한 값과, Redis가 응답하지 않을 때 요청을 통과시킬지 막을지는 열린 질문 Q6입니다.
