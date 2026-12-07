# API 공통 규칙

relay-desk MVP API의 공통 규칙입니다. 엔드포인트는 컨텍스트별 파일에 있고, 테이블은 [../erd.md](../erd.md)에 있습니다. 용어는 [contexts.md](../../.claude/skills/backend-architecture/references/contexts.md)와 같습니다.

| 파일 | 컨텍스트 | 기능 ID |
| --- | --- | --- |
| [auth.md](auth.md) | 인증·조직 | F-01, F-02, F-03 |
| [chat.md](chat.md) | 채팅 | F-05, F-06 (메시지 전송이 F-08, F-09, F-11~F-16을 함께 탐) |
| [gateway.md](gateway.md) | 게이트웨이·모델 관리 | F-08, F-09, F-21 |
| [guard.md](guard.md) | 민감정보 보호 | F-12, F-13, F-14 |
| [usage.md](usage.md) | 사용량 | F-11, F-15, F-16 |
| [template.md](template.md) | 템플릿 | F-19 (등록·수정 때 F-12 검사) |
| [audit.md](audit.md) | 감사·대시보드 | F-22, F-23 |

## 경로와 형식

- 모든 API는 `/api/v1` 아래에 둡니다. 관리 화면(S-07~S-11)용 API는 `/api/v1/admin` 아래에 둡니다.
- 요청과 응답 본문은 `application/json; charset=utf-8`입니다. 메시지 전송 응답만 `text/event-stream`입니다([chat.md](chat.md)).
- 필드 이름은 camelCase입니다. 값이 없으면 필드를 빼지 않고 `null`로 보냅니다.
- id는 JSON number입니다. MySQL `BIGINT`이지만 2^53을 넘지 않는다고 보고 문자열로 바꾸지 않습니다.
- 시각은 ISO-8601 UTC 문자열입니다(`2026-12-07T03:15:00Z`). 날짜만 있는 값은 `2026-12-07`, 월은 `2026-12`입니다. 월과 날짜의 경계는 Asia/Seoul(KST)입니다. `2026-12`는 한국 시각 12월 1일 0시부터이고, 서버 `Clock` 빈도 Asia/Seoul입니다. 시각 값은 UTC 그대로 저장하고 보냅니다.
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
| `UNAUTHORIZED` | 401 | `UNAUTHORIZED` | `INVALID_CREDENTIALS`(로그인 실패, 재발급하지 않음), `REFRESH_TOKEN_INVALID`(재발급 실패, 로그인 화면으로) |
| `FORBIDDEN` | 403 | `FORBIDDEN` | `MEMBER_NOT_APPROVED`, `MEMBER_REJECTED`, `MODEL_NOT_ALLOWED`, `TEMPLATE_VISIBILITY_FORBIDDEN`, `DEPARTMENT_ACCESS_DENIED`. 역할 부족은 Spring Security가 본문 없이 403을 줄 수 있습니다 |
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

`/actuator/**`는 `/api/v1` 밖입니다. E2는 커넥션 풀 대기(`hikaricp.connections.pending`, `hikaricp.connections.acquire`)를, E3는 대체 전환 횟수(`relay.gateway.fallback` 카운터)를 여기서 읽습니다. 외부에는 `health`만 엽니다. `prometheus`, `metrics`는 외부에 열지 않는 관리 포트(`management.server.port`)로만 내보내고, 부하 도구와 모니터링은 그 포트를 같은 호스트나 내부망에서 읽습니다.

## 기능 ID와 엔드포인트

MVP 기능 17개가 모두 엔드포인트에 연결됩니다. 메시지 전송 하나가 여러 기능을 함께 탑니다.

| 기능 | 엔드포인트 |
| --- | --- |
| F-01 가입·로그인 | `POST /auth/signup`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, `GET /members/me` |
| F-02 역할 기반 권한 | `POST /auth/login`(`role` 클레임), `GET /members/me`, `GET /admin/members`, `PATCH /admin/members/{id}/role` |
| F-03 부서와 가입 승인 | `GET /auth/departments`, `POST /auth/signup`, `GET·POST /admin/departments`, `GET /admin/members`, `POST /admin/members/{id}/approve`, `POST /admin/members/{id}/reject`, `PATCH /admin/members/{id}/department` |
| F-05 대화 생성·목록·삭제 | `POST·GET /conversations`, `DELETE /conversations/{id}`, `GET /conversations/{id}/messages` |
| F-06 메시지 전송·스트리밍 | `POST /conversations/{id}/messages`, `GET /conversations/{id}/messages` |
| F-08 제공사 어댑터 | `POST /conversations/{id}/messages`, `GET·POST /admin/models` |
| F-09 대체 모델 전환 | `POST /conversations/{id}/messages`, `GET·POST /admin/models`, `PATCH /admin/models/{id}` |
| F-11 분당 요청 제한 | `POST /conversations/{id}/messages`(`429 RATE_LIMITED`) |
| F-12 민감정보 탐지·마스킹 | `POST /conversations/{id}/messages`, `POST /templates`, `PATCH /templates/{id}`, `GET /admin/pii-policies`, `PUT /admin/pii-policies/{piiType}`, `POST /admin/pii-policies/test` |
| F-13 정책별 처리 방식 | F-12와 같음(`action`: `MASK`·`BLOCK`) |
| F-14 탐지 결과 알림 | `POST /conversations/{id}/messages`(SSE `accepted.detected`), `POST /admin/pii-policies/test` |
| F-15 사용량 원장 | `POST /conversations/{id}/messages`(`CompletionRecorded` → `usage_record`), `GET /usage/me` |
| F-16 회원 월 한도·차단 | `POST /conversations/{id}/messages`(`429 QUOTA_EXCEEDED`), `GET /usage/me`, `GET /admin/quotas`, `PUT /admin/members/{id}/quota`, `GET /admin/dashboard`(부서 사용량 합계) |
| F-19 템플릿 | `GET·POST /templates`, `GET·PATCH /templates/{id}` |
| F-21 모델 등록·부서별 허용 | `GET /models`, `GET·POST /admin/models`, `PATCH /admin/models/{id}`, `GET·PUT /admin/departments/{id}/models` |
| F-22 감사 로그(거절 포함) | `GET /admin/audit-logs`, `GET /admin/audit-logs/{id}`, `POST /conversations/{id}/messages`(거절 시 `RequestRejected`) |
| F-23 대시보드 | `GET /admin/dashboard` |

경로는 `/api/v1`을 뺀 것입니다.

## 결정 기록

PR #19에서 열어 둔 질문을 정한 기록입니다. 문서는 모두 이 결정대로 고쳤습니다. 결정을 바꾸려면 새 type:decision Issue를 엽니다.

| # | 질문 | 결정 | 이유 | Issue |
| --- | --- | --- | --- | --- |
| Q1 | 월·일 경계 시간대 | Asia/Seoul(KST). 시각 값은 UTC 그대로. `Clock` 빈은 Asia/Seoul | 사용자가 보는 달력과 한도가 바뀌는 날이 같아야 함 | #7 |
| Q2 | 로그인·재발급 실패의 HTTP 상태 | `ErrorKind.UNAUTHORIZED` 추가 → 401. `INVALID_CREDENTIALS`, `REFRESH_TOKEN_INVALID`가 씀 | 웹의 401 처리와 맞추고, code로 재발급 여부를 가름 | #8 |
| Q3 | 이번 달 한도 행을 만드는 시점 | 그달 첫 예약 때 자동 생성. 기본 한도는 `usage.default-monthly-limit-tokens=200000`. 관리자가 바꾼 한도는 그 행에만 적용 | 배치 없이 동작하고, 메시지 전송에서 `QUOTA_NOT_FOUND`가 사라짐([ADR 0006](../adr/0006-quota-row-auto-create.md)) | #9 |
| Q4 | 부서 월 한도의 의미 | MVP는 회원 월 한도만. 부서는 회원 사용량 합계를 보여 주기만 함. 부서 상한은 확장 | 잠글 행이 둘이 되면 E1 설계가 바뀜. 실사용 규모에서는 회원 한도로 충분 | #10 |
| Q5 | 거절된 요청의 감사 로그 | 남김. `outcome`에 `BLOCKED`, `QUOTA_EXCEEDED`, `RATE_LIMITED` 추가. 트랜잭션 1 롤백 뒤 짧은 트랜잭션으로 `RequestRejected`를 Outbox에 기록. 원문 없이 탐지 종류·건수만 | F-22는 "모든 요청"이고, 차단 건수가 민감정보 정책의 효과를 보여 줌([ADR 0005](../adr/0005-audit-rejected-requests.md)) | #11 |
| Q6 | 분당 제한 값과 Redis 장애 | 설정 파일. 회원 20회/분, 부서 200회/분. Redis 장애 때는 통과시키고 경고 로그 | 비용 상한은 DB의 월 한도가 지킴 | #12 |
| Q7 | 토큰 단위 스트리밍 | MVP는 응답을 다 받은 뒤 `delta` 한 번. 토큰 단위 스트리밍은 확장이고, 그때 대체 전환은 첫 토큰 전까지만 | 대체 전환을 단순하게 유지(E3) | #13 |
| Q8 | `/actuator` 노출 범위 | 외부에는 `health`만. `prometheus`, `metrics`는 외부에 열지 않는 관리 포트(`management.server.port`) | 지표를 토큰 없이 읽되 외부에 드러내지 않음 | #14 |
| Q9 | 가입 거절, 비활성화, 역할 변경 권한 | 가입 거절은 MVP(`REJECTED`, 거절 API). 비활성화는 확장. 역할 변경은 ADMIN만 | 승인 대기 목록을 비울 방법이 필요함 | #15 |
| Q10 | 템플릿 민감정보 검사와 공개 권한 | 등록·수정 때도 guard 정책으로 검사. `COMPANY`는 ADMIN만, `DEPARTMENT`는 DEPT_ADMIN 이상, `PRIVATE`는 누구나 | 템플릿은 공개 범위만큼 퍼지므로 넓을수록 권한을 높임 | #16 |
| Q11 | 한 이벤트를 여러 소비자가 받는 방식 | 이벤트마다 핸들러 목록, 한 트랜잭션에서 모두 처리. 소비자는 `source_outbox_id` 유니크로 멱등 | 테이블을 늘리지 않고 재시도가 안전함. PR #20 | #17 |
| ADR 0004 | DB FK 범위 | 같은 컨텍스트 안에서만 FK([ADR 0004](../adr/0004-foreign-keys.md)) | 잠금 얽힘을 피하고 컨텍스트 경계를 스키마에 드러냄 | #18 |
