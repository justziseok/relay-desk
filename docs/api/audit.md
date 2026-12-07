# audit API

감사 컨텍스트입니다. 감사 로그 조회(F-22)와 관리 대시보드(F-23)를 다룹니다. 쓰기 API는 없습니다. 감사 로그는 메시지 전송이 남긴 `CompletionRecorded`, `CompletionFailed` Outbox 메시지를 audit 핸들러가 읽어 만듭니다. 공통 규칙은 [README.md](README.md)에 있습니다.

| 메서드 | 경로 | 기능 | 화면 | 권한 |
| --- | --- | --- | --- | --- |
| GET | `/api/v1/admin/audit-logs` | F-22 | S-11 | ADMIN |
| GET | `/api/v1/admin/audit-logs/{auditLogId}` | F-22 | S-11 | ADMIN |
| GET | `/api/v1/admin/dashboard` | F-23 | S-07 | DEPT_ADMIN(자기 부서) |

테이블: `audit_log`(조회), `usage_record`(대시보드 비용), `outbox_message`(소비).

감사 로그에는 원문을 남기지 않습니다. `masked_prompt`는 마스킹을 거친 뒤 모델에 보낸 본문입니다.

---

## GET /api/v1/admin/audit-logs

키셋, `(occurredAt, id)` 내림차순. 커서에 마지막 항목의 `occurredAt`과 `id`가 들어갑니다(E4).

| 쿼리 | 타입 | 설명 |
| --- | --- | --- |
| `memberId` | number | 사용자 필터 |
| `departmentId` | number | 부서 필터 |
| `modelId` | number | 요청한 모델 필터 |
| `masked` | boolean | `true`면 `maskedCount > 0`, `false`면 0 |
| `from`, `to` | ISO-8601 UTC | `from` 이상, `to` 미만. 없으면 최근 30일 |
| `cursor`, `size` | | 공통 규칙 |

`memberId`, `departmentId`, `modelId`는 동시에 하나만 받습니다. 둘 이상이면 `400 INVALID`입니다. 각 필터가 `(필터 컬럼, occurred_at, id)` 복합 인덱스 하나를 타게 하려는 제한입니다(E4, [erd.md](../erd.md#audit_log)). 필요해지면 조합 인덱스를 추가하고 제한을 풉니다.

```json
{
  "items": [
    {
      "id": 55012,
      "memberId": 42,
      "departmentId": 1,
      "conversationId": 310,
      "requestedModelId": 1,
      "modelId": 2,
      "outcome": "COMPLETED",
      "maskedCount": 1,
      "fallbackUsed": true,
      "inputTokens": 512,
      "outputTokens": 230,
      "occurredAt": "2026-12-07T03:21:04Z"
    }
  ],
  "nextCursor": "eyJvY2N1cnJlZEF0IjoiMjAyNi0xMi0wN1QwMzoyMTowNFoiLCJpZCI6NTUwMTJ9"
}
```

| 필드 | 뜻 |
| --- | --- |
| `requestedModelId` | 사용자가 고른 모델 |
| `modelId` | 실제로 답한 모델. `FAILED`면 `null` |
| `outcome` | `COMPLETED`(응답 받음), `FAILED`(모든 모델 실패나 제공사 거절). 거절된 요청은 Q5 |
| `failureCode` | 목록에는 없고 상세에만 있음 |

회원 이름은 넣지 않습니다. S-11은 회원 목록 API로 이름을 붙입니다.

## GET /api/v1/admin/audit-logs/{auditLogId}

목록 항목에 아래 필드가 더해집니다.

```json
{
  "id": 55012,
  "memberId": 42,
  "departmentId": 1,
  "conversationId": 310,
  "requestedModelId": 1,
  "modelId": 2,
  "outcome": "COMPLETED",
  "failureCode": null,
  "maskedCount": 1,
  "fallbackUsed": true,
  "inputTokens": 512,
  "outputTokens": 230,
  "maskedPrompt": "[전화번호]로 연락 달라는 고객 문의에 답장 써 줘",
  "occurredAt": "2026-12-07T03:21:04Z",
  "recordedAt": "2026-12-07T03:21:05Z"
}
```

`recordedAt - occurredAt`이 Outbox 반영 지연입니다(E5 지표).

| code | HTTP | 언제 |
| --- | --- | --- |
| `AUDIT_LOG_NOT_FOUND` | 404 | 없음 |

## GET /api/v1/admin/dashboard

S-07 관리 대시보드입니다. 부서 관리자는 자기 부서 값만 받고 `byDepartment`에는 자기 부서 한 줄만 들어갑니다.

| 쿼리 | 타입 | 설명 |
| --- | --- | --- |
| `from`, `to` | ISO-8601 UTC | 없으면 이번 달 1일부터 지금까지. 최대 92일 |
| `departmentId` | number | ADMIN만. 부서 관리자가 다른 부서를 주면 `403 DEPARTMENT_ACCESS_DENIED` |

```json
{
  "from": "2026-12-01T00:00:00Z",
  "to": "2026-12-07T04:00:00Z",
  "requestCount": 1240,
  "failedCount": 12,
  "errorRate": 0.0097,
  "maskedRequestCount": 85,
  "fallbackCount": 40,
  "costMicros": 1520000,
  "byDepartment": [
    { "departmentId": 1, "requestCount": 700, "costMicros": 910000 }
  ],
  "byModel": [
    { "modelId": 2, "requestCount": 520, "failedCount": 3, "fallbackCount": 40, "costMicros": 410000 }
  ]
}
```

| 값 | 어디서 |
| --- | --- |
| `requestCount`, `failedCount`, `maskedRequestCount`, `fallbackCount`, `byModel`의 건수 | `audit_log`를 `(occurred_at, id)` 또는 `(department_id, occurred_at, id)` 인덱스 범위로 집계 |
| `errorRate` | `failedCount / requestCount`, 요청이 0건이면 0 |
| `costMicros`, `byDepartment`·`byModel`의 비용 | `usage_record`를 `(occurred_at)` 또는 `(department_id, occurred_at)` 범위로 합계 |
| `byModel`의 기준 | 실패 건은 `requested_model_id`, 성공 건은 실제로 답한 `model_id` |

순위는 `requestCount` 내림차순입니다. 감사 로그가 100만 건을 넘으면 매번 집계하는 비용이 커지므로 일별 집계(F-17)로 옮깁니다. 제공사 상태(F-25)는 확장 단계입니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `INVALID` | 400 | `from >= to`, 또는 92일 초과 |
