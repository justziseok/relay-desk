# auth API

인증·조직 컨텍스트입니다. 가입, 로그인, 토큰 재발급, 부서, 가입 승인, 역할을 다룹니다. 공통 규칙은 [README.md](README.md)에 있습니다.

| 메서드 | 경로 | 기능 | 화면 | 권한 |
| --- | --- | --- | --- | --- |
| GET | `/api/v1/auth/departments` | F-03 | S-01 | 공개 |
| POST | `/api/v1/auth/signup` | F-01, F-03 | S-01 | 공개 |
| POST | `/api/v1/auth/login` | F-01, F-02 | S-01 | 공개 |
| POST | `/api/v1/auth/refresh` | F-01 | 모든 화면(앱 시작, 401 처리) | 공개(쿠키) |
| POST | `/api/v1/auth/logout` | F-01 | 모든 화면 | 공개(쿠키) |
| GET | `/api/v1/members/me` | F-01, F-02 | S-02 | MEMBER |
| GET | `/api/v1/admin/departments` | F-03 | S-08 | ADMIN |
| POST | `/api/v1/admin/departments` | F-03 | S-08 | ADMIN |
| GET | `/api/v1/admin/members` | F-02, F-03 | S-08 | DEPT_ADMIN(자기 부서) |
| POST | `/api/v1/admin/members/{memberId}/approve` | F-03 | S-08 | DEPT_ADMIN(자기 부서) |
| POST | `/api/v1/admin/members/{memberId}/reject` | F-03 | S-08 | DEPT_ADMIN(자기 부서) |
| PATCH | `/api/v1/admin/members/{memberId}/role` | F-02 | S-08 | ADMIN |
| PATCH | `/api/v1/admin/members/{memberId}/department` | F-03 | S-08 | ADMIN |

테이블: `member`, `department`. 리프레시 토큰은 Redis(`refresh:{SHA-256(token) hex}` → memberId, TTL 14일)에 두고 원문은 저장하지 않으며 테이블을 만들지 않습니다.

---

## GET /api/v1/auth/departments

가입 화면의 부서 선택 목록입니다. 부서는 수십 개를 넘지 않는다고 보고 페이지를 나누지 않습니다.

```json
{
  "items": [
    { "id": 1, "name": "백엔드 스터디" },
    { "id": 2, "name": "프론트엔드 스터디" }
  ]
}
```

## POST /api/v1/auth/signup

가입하면 `PENDING` 상태로 만들어지고, 부서 관리자나 ADMIN이 승인해야 로그인할 수 있습니다. 역할은 항상 `MEMBER`로 시작합니다. 거절된 회원의 행은 남으므로 같은 이메일로 다시 가입하면 `EMAIL_TAKEN`입니다. 거절 취소와 회원 삭제는 확장 단계(비활성화와 함께)입니다.

요청:

```json
{ "email": "kim@example.com", "password": "correct-horse-battery", "name": "김직원", "departmentId": 1 }
```

| 필드 | 검증 |
| --- | --- |
| `email` | 이메일 형식, 최대 255자. 대소문자를 구분하지 않고 소문자로 저장 |
| `password` | 8~72자(BCrypt 입력 상한 72바이트) |
| `name` | 1~50자 |
| `departmentId` | 양수 |

응답 `201 Created`:

```json
{ "memberId": 42, "status": "PENDING" }
```

| code | HTTP | 언제 |
| --- | --- | --- |
| `EMAIL_TAKEN` | 409 | 같은 이메일이 이미 있음 |
| `DEPARTMENT_NOT_FOUND` | 404 | 없는 부서 |

## POST /api/v1/auth/login

요청:

```json
{ "email": "kim@example.com", "password": "correct-horse-battery" }
```

응답 `200 OK`, 헤더 `Set-Cookie: refreshToken=...; HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth; Max-Age=1209600`:

```json
{ "accessToken": "eyJhbGciOi...", "expiresIn": 1800 }
```

`expiresIn`은 초 단위입니다. 역할과 부서는 액세스 토큰의 `role`, `dept` 클레임에 있습니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `INVALID_CREDENTIALS` | 401 | 이메일이 없거나 비밀번호가 틀림. 둘을 구분하지 않음 |
| `MEMBER_NOT_APPROVED` | 403 | 아직 `PENDING` |
| `MEMBER_REJECTED` | 403 | 가입이 거절됨 |

## POST /api/v1/auth/refresh

본문 없이 `refreshToken` 쿠키로 부릅니다(`credentials: 'include'`). 쓴 토큰은 Redis에서 GETDEL로 지우고 새 토큰을 쿠키로 보냅니다. 동시에 두 번 부르면 두 번째는 실패합니다.

응답 `200 OK`, 새 `Set-Cookie`:

```json
{ "accessToken": "eyJhbGciOi...", "expiresIn": 1800 }
```

| code | HTTP | 언제 |
| --- | --- | --- |
| `REFRESH_TOKEN_INVALID` | 401 | 쿠키가 없거나, 만료됐거나, 이미 쓴 토큰. 응답에 `Max-Age=0` 쿠키를 함께 보냄 |

## POST /api/v1/auth/logout

쿠키의 리프레시 토큰을 Redis에서 지우고 `Max-Age=0` 쿠키를 보냅니다. 쿠키가 없어도 성공합니다(멱등). 응답 `204 No Content`.

액세스 토큰은 만료(최대 30분)까지 유효합니다. 웹은 메모리의 토큰을 지웁니다.

## GET /api/v1/members/me

```json
{
  "id": 42,
  "email": "kim@example.com",
  "name": "김직원",
  "role": "MEMBER",
  "department": { "id": 1, "name": "백엔드 스터디" }
}
```

---

## GET /api/v1/admin/departments

```json
{
  "items": [
    { "id": 1, "name": "백엔드 스터디", "memberCount": 4, "createdAt": "2026-12-07T03:00:00Z" }
  ]
}
```

## POST /api/v1/admin/departments

요청 `{ "name": "백엔드 스터디" }`(1~50자). 응답 `201 Created`:

```json
{ "id": 1, "name": "백엔드 스터디", "memberCount": 0, "createdAt": "2026-12-07T03:00:00Z" }
```

| code | HTTP | 언제 |
| --- | --- | --- |
| `DEPARTMENT_NAME_TAKEN` | 409 | 같은 이름이 있음 |

## GET /api/v1/admin/members

S-08의 회원 목록과 가입 승인 대기 목록입니다. 키셋, `id` 내림차순.

| 쿼리 | 타입 | 설명 |
| --- | --- | --- |
| `status` | `PENDING` \| `ACTIVE` \| `REJECTED` | 없으면 전체 |
| `departmentId` | number | ADMIN만 다른 부서를 고를 수 있음. 부서 관리자는 생략하면 자기 부서로, 다른 부서면 `403 DEPARTMENT_ACCESS_DENIED` |
| `cursor`, `size` | | 공통 규칙 |

```json
{
  "items": [
    {
      "id": 42,
      "email": "kim@example.com",
      "name": "김직원",
      "role": "MEMBER",
      "status": "PENDING",
      "departmentId": 1,
      "createdAt": "2026-12-07T03:10:00Z",
      "approvedAt": null,
      "rejectedAt": null
    }
  ],
  "nextCursor": null
}
```

사용자별 한도는 이 응답에 없습니다. S-08은 [usage.md](usage.md)의 `GET /api/v1/admin/quotas`를 함께 불러 회원 id로 합칩니다.

## POST /api/v1/admin/members/{memberId}/approve

`PENDING`을 `ACTIVE`로 바꿉니다. 본문 없음. 응답 `200 OK`는 위 목록의 항목 하나와 같은 모양입니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `MEMBER_NOT_FOUND` | 404 | 없는 회원, 또는 부서 관리자가 다른 부서 회원을 고름 |
| `MEMBER_NOT_PENDING` | 409 | 이미 승인됐거나 거절됨 |

승인 때 한도 행은 만들지 않습니다. 그달 첫 메시지 전송의 예약 때 기본 한도로 만들어집니다([ADR 0006](../adr/0006-quota-row-auto-create.md)).

## POST /api/v1/admin/members/{memberId}/reject

`PENDING`을 `REJECTED`로 바꾸고 `rejected_at`을 채웁니다. 본문 없음. 응답 `200 OK`는 회원 목록의 항목 하나와 같은 모양입니다. 거절된 회원은 로그인하면 `403 MEMBER_REJECTED`를 받습니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `MEMBER_NOT_FOUND` | 404 | 없는 회원, 또는 부서 관리자가 다른 부서 회원을 고름 |
| `MEMBER_NOT_PENDING` | 409 | 이미 승인됐거나 거절됨 |

## PATCH /api/v1/admin/members/{memberId}/role

역할 변경은 ADMIN만 합니다(결정 Q9). 요청 `{ "role": "DEPT_ADMIN" }`. 응답 `200 OK`는 회원 항목입니다. 바뀐 역할은 그 회원이 다음에 토큰을 재발급받을 때(최대 30분 뒤) 반영됩니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `MEMBER_NOT_FOUND` | 404 | 없는 회원 |
| `CANNOT_CHANGE_OWN_ROLE` | 409 | 자기 역할을 바꿈. 마지막 ADMIN이 사라지는 것을 막음 |

## PATCH /api/v1/admin/members/{memberId}/department

요청 `{ "departmentId": 2 }`. 응답 `200 OK`는 회원 항목입니다. 역할과 마찬가지로 `dept` 클레임은 재발급 때 바뀝니다. 이미 쌓인 사용량 기록과 감사 로그의 `department_id`는 요청 당시 부서로 남습니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `MEMBER_NOT_FOUND` | 404 | 없는 회원 |
| `DEPARTMENT_NOT_FOUND` | 404 | 없는 부서 |
