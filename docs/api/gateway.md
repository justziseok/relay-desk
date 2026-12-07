# gateway API

게이트웨이 컨텍스트입니다. 모델 등록, 토큰 단가, 대체 모델, 부서별 허용 모델을 다룹니다. 제공사 호출(F-08)과 대체 전환(F-09)은 따로 엔드포인트가 없고 [chat.md](chat.md)의 메시지 전송 안에서 일어납니다. 공통 규칙은 [README.md](README.md)에 있습니다.

| 메서드 | 경로 | 기능 | 화면 | 권한 |
| --- | --- | --- | --- | --- |
| GET | `/api/v1/models` | F-21 | S-02 | MEMBER |
| GET | `/api/v1/admin/models` | F-08, F-09, F-21 | S-09 | ADMIN |
| POST | `/api/v1/admin/models` | F-08, F-09, F-21 | S-09 | ADMIN |
| PATCH | `/api/v1/admin/models/{modelId}` | F-09, F-21 | S-09 | ADMIN |
| GET | `/api/v1/admin/departments/{departmentId}/models` | F-21 | S-08, S-09 | DEPT_ADMIN(자기 부서) |
| PUT | `/api/v1/admin/departments/{departmentId}/models` | F-21 | S-09 | ADMIN |

테이블: `llm_model`, `department_allowed_model`.

모델은 지우지 않고 끕니다(`enabled=false`). 지난 메시지, 사용량 기록, 감사 로그가 `model_id`로 가리키기 때문입니다.

---

## GET /api/v1/models

S-02 모델 선택 목록입니다. 내 부서(`dept` 클레임)에 허용되고 켜진 모델만 돌려줍니다. 단가와 대체 모델은 보여 주지 않습니다.

```json
{
  "items": [
    { "id": 1, "provider": "GEMINI", "providerModel": "gemini-2.5-flash" },
    { "id": 3, "provider": "FAKE", "providerModel": "fake-echo" }
  ]
}
```

## GET /api/v1/admin/models

꺼진 모델을 포함한 전체 목록입니다. 모델 수가 적어 페이지를 나누지 않습니다.

```json
{
  "items": [
    {
      "id": 1,
      "provider": "GEMINI",
      "providerModel": "gemini-2.5-flash",
      "inputPricePerMillion": 300000,
      "outputPricePerMillion": 2500000,
      "fallbackModelId": 2,
      "enabled": true,
      "createdAt": "2026-12-07T03:00:00Z"
    }
  ]
}
```

단가는 100만 토큰당 마이크로달러입니다(위 예시는 입력 0.3달러, 출력 2.5달러). 값은 예시이고 실제 단가는 등록할 때 제공사 공식 가격표에서 옮깁니다. 비용은 `(input × inputPrice + output × outputPrice) / 1,000,000` 마이크로달러이고, 호출 시점 단가로 계산해 `usage_record.cost_micros`에 남기므로 단가를 바꿔도 지난 비용은 바뀌지 않습니다.

## POST /api/v1/admin/models

```json
{
  "provider": "GROQ",
  "providerModel": "llama-3.3-70b-versatile",
  "inputPricePerMillion": 590000,
  "outputPricePerMillion": 790000,
  "fallbackModelId": null
}
```

| 필드 | 검증 |
| --- | --- |
| `provider` | `GEMINI`, `GROQ`, `FAKE` |
| `providerModel` | 1~100자 |
| 단가 두 개 | 0 이상 |
| `fallbackModelId` | 없거나 있는 모델 id |

응답 `201 Created`는 목록 항목과 같은 모양이고 `enabled`는 `true`입니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `MODEL_ALREADY_EXISTS` | 409 | 같은 `(provider, providerModel)`이 있음 |
| `MODEL_NOT_FOUND` | 404 | `fallbackModelId`가 없는 모델 |

## PATCH /api/v1/admin/models/{modelId}

보낸 필드만 바꿉니다. `fallbackModelId`에 `null`을 보내면 대체 모델을 뺍니다. S-09의 "대체 순서"는 모델마다 다음 모델 하나를 가리키는 사슬입니다(A → B → C). 사슬은 최대 3단계까지만 따라가므로(`CompletionService.MAX_ATTEMPTS`) 서버가 순환을 따로 막지는 않습니다.

```json
{ "fallbackModelId": 2, "enabled": true, "inputPricePerMillion": 300000 }
```

응답 `200 OK`는 목록 항목입니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `MODEL_NOT_FOUND` | 404 | `modelId`나 `fallbackModelId`가 없음 |
| `INVALID` | 400 | 자기 자신을 대체 모델로 고름 |

## GET /api/v1/admin/departments/{departmentId}/models

부서에 허용된 모델입니다. 부서 관리자는 자기 부서만 볼 수 있습니다(F-21 "부서에 허용된 모델 확인").

```json
{ "departmentId": 1, "modelIds": [1, 3] }
```

| code | HTTP | 언제 |
| --- | --- | --- |
| `DEPARTMENT_ACCESS_DENIED` | 403 | 부서 관리자가 다른 부서를 고름 |
| `DEPARTMENT_NOT_FOUND` | 404 | 없는 부서 |

## PUT /api/v1/admin/departments/{departmentId}/models

허용 모델 집합을 통째로 바꿉니다. 같은 요청을 다시 보내도 결과가 같습니다.

요청 `{ "modelIds": [1, 2, 3] }`, 응답 `200 OK`는 GET과 같은 모양입니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `MODEL_NOT_FOUND` | 404 | 목록에 없는 모델 id가 있음 |
| `DEPARTMENT_NOT_FOUND` | 404 | 없는 부서 |

대체 모델은 부서 허용 여부와 상관없이 부릅니다. 허용 검사는 사용자가 고른 기본 모델에만 합니다.
