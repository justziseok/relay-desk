# API 공통 규칙

relay-desk MVP API의 공통 규칙입니다. 엔드포인트는 컨텍스트별 파일에 있고, 테이블은 [../erd.md](../erd.md)에 있습니다. 용어는 [contexts.md](../../.claude/skills/backend-architecture/references/contexts.md)와 같습니다.

| 파일 | 컨텍스트 | 기능 ID |
| --- | --- | --- |
| [auth.md](auth.md) | 인증·조직 | F-01, F-02, F-03 |
| [chat.md](chat.md) | 채팅 | F-05, F-06 (메시지 전송이 F-08, F-09, F-11~F-16을 함께 탐) |
| [gateway.md](gateway.md) | 게이트웨이·모델 관리 | F-08, F-09, F-21 |
| [guard.md](guard.md) | 민감정보 보호 | F-12, F-13, F-14 |
| [usage.md](usage.md) | 사용량 | F-11, F-15, F-16 |
| [template.md](template.md) | 템플릿 | F-19 |
| [audit.md](audit.md) | 감사·대시보드 | F-22, F-23 |

## 경로와 형식

- 모든 API는 `/api/v1` 아래에 둡니다. 관리 화면(S-07~S-11)용 API는 `/api/v1/admin` 아래에 둡니다.
- 요청과 응답 본문은 `application/json; charset=utf-8`입니다. 메시지 전송 응답만 `text/event-stream`입니다([chat.md](chat.md)).
- 필드 이름은 camelCase입니다. 값이 없으면 필드를 빼지 않고 `null`로 보냅니다.
- id는 JSON number입니다. MySQL `BIGINT`이지만 2^53을 넘지 않는다고 보고 문자열로 바꾸지 않습니다.
- 시각은 ISO-8601 UTC 문자열입니다(`2026-12-07T03:15:00Z`). 날짜만 있는 값은 `2026-12-07`, 월은 `2026-12`입니다. 월과 날짜를 어느 시간대로 자르는지는 열린 질문 Q1입니다.
- 비용은 `costMicros`(백만분의 1달러, 정수)로만 보냅니다. 달러 표시는 웹이 합니다.
- enum 값은 대문자 문자열입니다(`MEMBER`, `GEMINI`, `MASK`).

## 인증

| 항목 | 규칙 |
| --- | --- |
| 액세스 토큰 | 30분 JWT. `Authorization: Bearer <accessToken>` 헤더로 보냅니다. `subject`는 memberId, `role`과 `dept` 클레임을 가집니다 |
| 리프레시 토큰 | 불투명 값. `Set-Cookie: refreshToken=...; HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth; Max-Age=1209600`(14일). 응답 본문에 넣지 않습니다. Redis에 저장하고 한 번 쓰면 교체합니다([ADR 0003](../adr/0003-refresh-token-httponly-cookie.md)) |
| 공개 경로 | `/api/v1/auth/**`만 토큰 없이 부릅니다 |
| 회원과 부서 | 서버는 JWT에서 꺼냅니다. 요청 본문이나 쿼리로 자기 memberId·부서를 받지 않습니다 |

권한 표기는 각 엔드포인트의 "권한" 줄에 씁니다. 위 역할은 아래 역할의 권한을 모두 가집니다(ADMIN ⊃ DEPT_ADMIN ⊃ MEMBER).

- `MEMBER`: 승인된 회원 누구나.
- `DEPT_ADMIN(자기 부서)`: 부서 관리자는 자기 부서(`dept` 클레임) 데이터만 다룹니다. ADMIN은 모든 부서를 다룹니다.
- `ADMIN`: 플랫폼 관리자만.

부서 범위 규칙은 한 가지로 정합니다. 부서 관리자가 **다른 부서의 리소스 id**(회원, 대화 등)를 부르면 `404`로 답해 존재를 알리지 않습니다. **다른 부서 id를 필터로 직접 넘기면** `403 DEPARTMENT_ACCESS_DENIED`로 답합니다.

## 에러

에러 본문은 `{ "code": "QUOTA_EXCEEDED", "message": "이번 달 토큰 한도를 모두 썼습니다." }` 한 가지입니다. `code`는 컨텍스트별 `XxxError` enum 이름이고, `message`는 사람이 읽는 설명이라 웹이 분기에 쓰지 않습니다. HTTP 상태는 `ErrorKind`로만 정합니다.

| ErrorKind | HTTP | 웹 `AppErrorCode` | 예시 code |
| --- | --- | --- | --- |
| `INVALID` | 400 | `INVALID` | `INVALID`(Bean Validation, `IllegalArgumentException`), `BLOCKED_BY_POLICY` |
| (Spring Security) | 401 | `UNAUTHORIZED` | 토큰 없음·만료. **본문이 없을 수 있습니다** |
| `UNAUTHORIZED` | 401 | `UNAUTHORIZED` | `INVALID_CREDENTIALS`, `REFRESH_TOKEN_INVALID`. 이 종류는 아직 `ErrorKind`에 없습니다(Q2) |
| `FORBIDDEN` | 403 | `FORBIDDEN` | `MEMBER_NOT_APPROVED`, `MODEL_NOT_ALLOWED`, `DEPARTMENT_ACCESS_DENIED`. 역할 부족은 Spring Security가 본문 없이 403을 줄 수 있습니다 |
| `NOT_FOUND` | 404 | `NOT_FOUND` | `CONVERSATION_NOT_FOUND`, `MODEL_NOT_FOUND`, `MEMBER_NOT_FOUND` |
| `CONFLICT` | 409 | `CONFLICT` | `EMAIL_TAKEN`, `MEMBER_NOT_PENDING`, `RESERVATION_MISMATCH` |
| `TOO_MANY_REQUESTS` | 429 | `RATE_LIMITED` | `QUOTA_EXCEEDED`(이번 달 한도), `RATE_LIMITED`(분당 제한, `Retry-After` 헤더 포함) |
| `EXTERNAL` | 502 | `EXTERNAL` | `ALL_PROVIDERS_UNAVAILABLE`, `PROVIDER_REJECTED` |
| (처리 못 한 예외) | 500 | `UNKNOWN` | `INTERNAL`. 스택과 요청 본문은 응답과 로그에 넣지 않습니다 |

각 엔드포인트의 "에러" 표에는 그 엔드포인트가 따로 내는 code만 적습니다. 모든 보호된 엔드포인트는 위의 401, 403(역할 부족), `INVALID`(400)를 낼 수 있습니다.

## 키셋 페이지네이션

목록 API는 offset을 쓰지 않습니다. 페이지가 깊어져도 스캔 행 수가 같아야 하기 때문입니다(E4).

요청 쿼리:

| 이름 | 타입 | 기본 | 설명 |
| --- | --- | --- | --- |
| `size` | number | 20 | 1~100. 넘으면 `400 INVALID` |
| `cursor` | string | 없음 | 앞 응답의 `nextCursor`. 없으면 첫 페이지 |

응답:

```json
{
  "items": [ { "id": 120 }, { "id": 119 } ],
  "nextCursor": "eyJpZCI6MTE5fQ"
}
```

- `nextCursor`가 `null`이면 마지막 페이지입니다.
- 커서는 불투명 문자열입니다(정렬 키를 base64url로 감싼 JSON). 웹은 해석하지 않고 그대로 돌려보냅니다. 서버는 해석할 수 없는 커서에 `400 INVALID_CURSOR`로 답합니다.
- 정렬은 엔드포인트마다 하나로 고정합니다. 기본은 `id` 내림차순(최신 먼저)이고, 감사 로그는 `(occurredAt, id)` 내림차순입니다. 정렬 키 마지막에는 항상 `id`가 있어 순서가 겹치지 않습니다.
- 필터를 바꾸면 커서를 버리고 첫 페이지부터 다시 부릅니다. 서버는 커서에 필터를 넣지 않습니다.

## 운영 엔드포인트

`/actuator/**`는 `/api/v1` 밖입니다. E2는 커넥션 풀 대기(`hikaricp.connections.pending`, `hikaricp.connections.acquire`)를, E3는 대체 전환 횟수(`relay.gateway.fallback` 카운터)를 여기서 읽습니다. `health` 말고 무엇을 열고 누가 볼 수 있는지는 Q8입니다.

## 기능 ID와 엔드포인트

MVP 기능 17개가 모두 엔드포인트에 연결됩니다. 메시지 전송 하나가 여러 기능을 함께 탑니다.

| 기능 | 엔드포인트 |
| --- | --- |
| F-01 가입·로그인 | `POST /auth/signup`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, `GET /members/me` |
| F-02 역할 기반 권한 | `POST /auth/login`(`role` 클레임), `GET /members/me`, `GET /admin/members`, `PATCH /admin/members/{id}/role` |
| F-03 부서와 가입 승인 | `GET /auth/departments`, `POST /auth/signup`, `GET·POST /admin/departments`, `GET /admin/members`, `POST /admin/members/{id}/approve`, `PATCH /admin/members/{id}/department` |
| F-05 대화 생성·목록·삭제 | `POST·GET /conversations`, `DELETE /conversations/{id}`, `GET /conversations/{id}/messages` |
| F-06 메시지 전송·스트리밍 | `POST /conversations/{id}/messages`, `GET /conversations/{id}/messages` |
| F-08 제공사 어댑터 | `POST /conversations/{id}/messages`, `GET·POST /admin/models` |
| F-09 대체 모델 전환 | `POST /conversations/{id}/messages`, `GET·POST /admin/models`, `PATCH /admin/models/{id}` |
| F-11 분당 요청 제한 | `POST /conversations/{id}/messages`(`429 RATE_LIMITED`) |
| F-12 민감정보 탐지·마스킹 | `POST /conversations/{id}/messages`, `GET /admin/pii-policies`, `PUT /admin/pii-policies/{piiType}`, `POST /admin/pii-policies/test` |
| F-13 정책별 처리 방식 | F-12와 같음(`action`: `MASK`·`BLOCK`) |
| F-14 탐지 결과 알림 | `POST /conversations/{id}/messages`(SSE `accepted.detected`), `POST /admin/pii-policies/test` |
| F-15 사용량 원장 | `POST /conversations/{id}/messages`(`CompletionRecorded` → `usage_record`), `GET /usage/me` |
| F-16 월 한도·차단 | `POST /conversations/{id}/messages`(`429 QUOTA_EXCEEDED`), `GET /usage/me`, `GET /admin/quotas`, `PUT /admin/members/{id}/quota` |
| F-19 템플릿 | `GET·POST /templates`, `GET·PATCH /templates/{id}` |
| F-21 모델 등록·부서별 허용 | `GET /models`, `GET·POST /admin/models`, `PATCH /admin/models/{id}`, `GET·PUT /admin/departments/{id}/models` |
| F-22 감사 로그 | `GET /admin/audit-logs`, `GET /admin/audit-logs/{id}` |
| F-23 대시보드 | `GET /admin/dashboard` |

경로는 `/api/v1`을 뺀 것입니다.

## 열린 질문

설계 중에 정하지 못한 것입니다. 각 질문은 type:decision Issue로 열었고, 정해지면 이 표와 해당 문서를 고칩니다.

| # | 질문 | 지금 문서의 가정 | 영향 | Issue |
| --- | --- | --- | --- | --- |
| Q1 | 월 한도와 일별 사용량을 어느 시간대로 자르는가(KST 또는 UTC) | `quota_month`, 일별 추이의 `date`는 서버 `Clock` 시간대 기준이고, 시각 필드만 UTC | `monthly_quota.quota_month`, `GET /usage/me`의 `daily`, 대시보드 기간 | #7 |
| Q2 | 로그인 실패와 리프레시 실패를 401로 내기 위해 `ErrorKind.UNAUTHORIZED`를 추가하는가 | 추가한다고 보고 401로 적음 | `common/error`, backend-architecture 스킬의 에러 템플릿 | #8 |
| Q3 | 이번 달 `monthly_quota` 행은 언제, 얼마로 만드는가(가입 승인 때, 매월 첫 요청 때, 배치). 기본 한도 값은 | 행이 없으면 메시지 전송이 `404 QUOTA_NOT_FOUND` | `QuotaService`, 가입 승인, 월 전환 | #9 |
| Q4 | 부서 월 한도(F-16의 "부서별")는 회원 한도의 합인가, 따로 잡는 상한인가 | 회원 한도만 설계. 부서 한도 테이블 없음 | `monthly_quota`와 별도 테이블, 예약 시 잠글 행 수 | #10 |
| Q5 | 차단(`BLOCKED_BY_POLICY`)·한도 초과·분당 제한으로 거절된 요청도 감사 로그에 남기는가 | 남기지 않음. 트랜잭션 1이 롤백돼 Outbox 기록도 사라짐. `audit_log.outcome`은 `COMPLETED`, `FAILED`만 | F-22 "모든 요청", `audit_log.outcome`, 거절 이벤트 설계 | #11 |
| Q6 | 분당 요청 제한(F-11) 값은 얼마이고, 설정 파일에 두는가 관리 화면에서 바꾸는가. Redis 장애 때 통과시키는가 막는가 | 설정 파일(`usage.rate-limit.*`)에 회원·부서 값을 둠. 테이블 없음 | `usage` 설정, S-09/S-10에 화면 추가 여부 | #12 |
| Q7 | 제공사 응답을 토큰 단위로 흘려보내는가, 다 받은 뒤 한 번에 보내는가. 흘려보내다 기본 모델이 끊기면 어떻게 하는가 | SSE 이벤트 형식은 둘 다 받게 정함. MVP는 응답을 다 받은 뒤 `delta` 한 번으로 보냄 | `LlmClient` 포트, 대체 전환 시점, E3 | #13 |
| Q8 | `/actuator`에서 `health` 말고 무엇을 열고, 누가 보는가 | E2·E3용 지표 경로만 적음. 노출 범위는 미정 | `SecurityConfig`, 배포 설정 | #14 |
| Q9 | 가입 거절과 회원 비활성화가 필요한가. 부서 관리자가 역할을 바꿀 수 있는가 | 거절·비활성화 API 없음. 역할 변경은 ADMIN만 | `member.status`, S-08 | #15 |
| Q10 | 템플릿을 등록할 때도 민감정보를 검사하는가. 직원이 `COMPANY` 범위로 등록할 수 있는가 | 등록 때는 검사하지 않고 전송 때만 검사. 직원도 `COMPANY` 등록 가능 | `prompt_template`, F-19, S-04 | #16 |
| Q11 | `CompletionRecorded` 하나를 audit과 usage 두 핸들러가 받아야 하는데, 지금 Outbox 패턴은 `event_type`마다 핸들러 하나만 둔다. 디스패처가 모두 부르는가, 소비자별로 행을 나누는가 | 정하지 않음. 어느 쪽이든 소비자 테이블의 `source_outbox_id` 유니크 키로 중복을 막음 | `common/outbox`, backend-architecture 스킬, E5 | #17 |
