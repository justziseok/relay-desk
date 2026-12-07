# template API

템플릿 컨텍스트입니다. 재사용하는 프롬프트를 등록하고 고치며, 공개 범위를 정합니다. 변수 채우기(F-20)는 확장 단계라 여기서는 본문을 그대로 저장합니다. 공통 규칙은 [README.md](README.md)에 있습니다.

| 메서드 | 경로 | 기능 | 화면 | 권한 |
| --- | --- | --- | --- | --- |
| GET | `/api/v1/templates` | F-19 | S-03 | MEMBER |
| GET | `/api/v1/templates/{templateId}` | F-19 | S-03, S-04 | MEMBER(볼 수 있는 템플릿) |
| POST | `/api/v1/templates` | F-19 | S-04 | MEMBER |
| PATCH | `/api/v1/templates/{templateId}` | F-19 | S-04 | MEMBER(작성자) |

테이블: `prompt_template`.

## 공개 범위

| `visibility` | 볼 수 있는 사람 |
| --- | --- |
| `PRIVATE` | 작성자 |
| `DEPARTMENT` | 작성자가 등록할 때 속한 부서의 회원(`department_id`에 저장) |
| `COMPANY` | 모든 회원 |

고치는 것은 작성자만 할 수 있습니다. 볼 수 없는 템플릿은 `404 TEMPLATE_NOT_FOUND`, 볼 수는 있지만 작성자가 아니면 `403 NOT_TEMPLATE_OWNER`입니다. 직원도 `COMPANY` 범위로 등록할 수 있다고 봅니다(서비스 개요의 "템플릿 사용·등록", Q10).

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

"이 템플릿으로 채팅"은 웹이 이 본문을 입력창에 넣고 일반 메시지 전송을 부르는 것입니다. 템플릿 본문도 전송 때 똑같이 마스킹 검사를 받습니다.

## POST /api/v1/templates

```json
{ "title": "고객 불만 답장 초안", "body": "다음 고객 불만에 정중하게 답장을 써 줘. 사과, 원인, 조치 순서로.", "visibility": "DEPARTMENT" }
```

| 필드 | 검증 |
| --- | --- |
| `title` | 1~100자 |
| `body` | 1~8,000자(메시지 전송 상한과 같음) |
| `visibility` | `PRIVATE`, `DEPARTMENT`, `COMPANY` |

응답 `201 Created`는 상세와 같은 모양입니다. `departmentId`는 JWT의 `dept`로 채웁니다.

## PATCH /api/v1/templates/{templateId}

보낸 필드만 바꿉니다. `visibility`를 `DEPARTMENT`로 바꾸면 `departmentId`를 지금 작성자 부서로 다시 채웁니다.

```json
{ "visibility": "COMPANY" }
```

응답 `200 OK`는 상세와 같은 모양입니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `TEMPLATE_NOT_FOUND` | 404 | 없거나 볼 수 없음 |
| `NOT_TEMPLATE_OWNER` | 403 | 볼 수는 있지만 작성자가 아님 |

템플릿 본문은 민감정보를 담을 수 있습니다. 등록 때도 검사할지는 열린 질문 Q10이고, 지금은 전송 때만 검사합니다.
