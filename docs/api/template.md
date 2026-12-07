# template API

템플릿 컨텍스트입니다. 재사용하는 프롬프트를 등록하고 고치며, 공개 범위를 정합니다. 변수 채우기(F-20)는 확장 단계라 여기서는 본문을 그대로 저장합니다. 공통 규칙은 [README.md](README.md)에 있습니다.

| 메서드 | 경로 | 기능 | 화면 | 권한 |
| --- | --- | --- | --- | --- |
| GET | `/api/v1/templates` | F-19 | S-03 | MEMBER |
| GET | `/api/v1/templates/{templateId}` | F-19 | S-03, S-04 | MEMBER(볼 수 있는 템플릿) |
| POST | `/api/v1/templates` | F-19, F-12 | S-04 | MEMBER(공개 범위별 권한은 아래) |
| PATCH | `/api/v1/templates/{templateId}` | F-19, F-12 | S-04 | MEMBER(작성자) |

테이블: `prompt_template`, `pii_policy`(검사).

## 공개 범위

| `visibility` | 볼 수 있는 사람 | 이 범위로 등록·변경할 수 있는 역할 |
| --- | --- | --- |
| `PRIVATE` | 작성자 | MEMBER 이상 |
| `DEPARTMENT` | 작성자가 등록할 때 속한 부서의 회원(`department_id`에 저장) | DEPT_ADMIN 이상 |
| `COMPANY` | 모든 회원 | ADMIN |

고치는 것은 작성자만 할 수 있습니다. 볼 수 없는 템플릿은 `404 TEMPLATE_NOT_FOUND`, 볼 수는 있지만 작성자가 아니면 `403 NOT_TEMPLATE_OWNER`, 역할보다 넓은 범위로 등록하거나 바꾸면 `403 TEMPLATE_VISIBILITY_FORBIDDEN`입니다. 역할은 JWT의 `role` 클레임으로 판단합니다.

## 민감정보 검사

등록과 수정 때 제목과 본문을 메시지 전송과 같은 guard 정책(`pii_policy`)으로 검사합니다. `BLOCK` 항목이 있으면 `400 BLOCKED_BY_POLICY`로 거절하고 저장하지 않습니다. `MASK` 항목은 `[전화번호]`처럼 바꿔 저장하고, 응답의 `masking`으로 무엇을 가렸는지 알려 줍니다. 템플릿에는 원문이 남지 않습니다.

---

## GET /api/v1/templates

S-03 목록입니다. 키셋, `id` 내림차순.

| 쿼리 | 타입 | 설명 |
| --- | --- | --- |
| `scope` | `MINE` \| `DEPARTMENT` \| `COMPANY` | 없으면 내가 볼 수 있는 전체. `MINE`은 범위와 상관없이 내가 쓴 것 |
| `q` | string | 제목 부분 일치, 1~50자 |
| `cursor`, `size` | | 공통 규칙 |

```json
{
  "items": [
    {
      "id": 77,
      "title": "고객 불만 답장 초안",
      "visibility": "DEPARTMENT",
      "ownerId": 42,
      "departmentId": 1,
      "updatedAt": "2026-12-07T04:00:00Z"
    }
  ],
  "nextCursor": null
}
```

목록에는 본문을 넣지 않습니다. 제목 검색은 `LIKE '%q%'`라 인덱스를 못 탑니다. MVP 규모(템플릿 수백 개)에서는 범위 조건으로 먼저 거른 뒤 검사하므로 충분하다고 봅니다.

## GET /api/v1/templates/{templateId}

```json
{
  "id": 77,
  "title": "고객 불만 답장 초안",
  "body": "다음 고객 불만에 정중하게 답장을 써 줘. 사과, 원인, 조치 순서로.",
  "visibility": "DEPARTMENT",
  "ownerId": 42,
  "departmentId": 1,
  "createdAt": "2026-12-07T03:50:00Z",
  "updatedAt": "2026-12-07T04:00:00Z"
}
```

| code | HTTP | 언제 |
| --- | --- | --- |
| `TEMPLATE_NOT_FOUND` | 404 | 없거나 볼 수 없음 |

"이 템플릿으로 채팅"은 웹이 이 본문을 입력창에 넣고 일반 메시지 전송을 부르는 것입니다.

## POST /api/v1/templates

```json
{ "title": "고객 불만 답장 초안", "body": "다음 고객 불만에 정중하게 답장을 써 줘. 사과, 원인, 조치 순서로.", "visibility": "DEPARTMENT" }
```

| 필드 | 검증 |
| --- | --- |
| `title` | 1~100자 |
| `body` | 1~8,000자(메시지 전송 상한과 같음) |
| `visibility` | `PRIVATE`, `DEPARTMENT`, `COMPANY`. 역할별 허용 범위는 위 표 |

응답 `201 Created`는 상세에 `masking`이 더해진 모양입니다. `departmentId`는 JWT의 `dept`로 채웁니다.

```json
{
  "id": 78,
  "title": "고객 연락 안내",
  "body": "[전화번호]로 연락 드리겠다는 안내문을 써 줘.",
  "visibility": "PRIVATE",
  "ownerId": 42,
  "departmentId": 1,
  "createdAt": "2026-12-07T05:00:00Z",
  "updatedAt": "2026-12-07T05:00:00Z",
  "masking": { "maskedCount": 1, "detected": { "PHONE": 1 } }
}
```

| code | HTTP | 언제 |
| --- | --- | --- |
| `BLOCKED_BY_POLICY` | 400 | 차단 정책인 민감정보가 있음 |
| `TEMPLATE_VISIBILITY_FORBIDDEN` | 403 | 역할보다 넓은 공개 범위 |

## PATCH /api/v1/templates/{templateId}

보낸 필드만 바꿉니다. `visibility`를 `DEPARTMENT`로 바꾸면 `departmentId`를 지금 작성자 부서로 다시 채웁니다.

```json
{ "visibility": "COMPANY" }
```

제목이나 본문을 바꾸면 등록 때와 같이 다시 검사합니다. 응답 `200 OK`는 POST 응답과 같은 모양입니다(검사하지 않았으면 `masking`은 `null`).

| code | HTTP | 언제 |
| --- | --- | --- |
| `TEMPLATE_NOT_FOUND` | 404 | 없거나 볼 수 없음 |
| `NOT_TEMPLATE_OWNER` | 403 | 볼 수는 있지만 작성자가 아님 |
| `BLOCKED_BY_POLICY` | 400 | 차단 정책인 민감정보가 있음 |
| `TEMPLATE_VISIBILITY_FORBIDDEN` | 403 | 역할보다 넓은 공개 범위 |

템플릿으로 채팅할 때도 본문은 메시지 전송에서 한 번 더 검사합니다. 정책이 바뀌었을 수 있기 때문입니다.
