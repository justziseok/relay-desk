# guard API

민감정보 보호 컨텍스트입니다. 탐지 항목별 정책(켜기·끄기, 마스킹·차단)을 관리합니다. 실제 탐지와 마스킹(F-12)과 알림(F-14)은 [chat.md](chat.md)의 메시지 전송 안에서 일어납니다. 공통 규칙은 [README.md](README.md)에 있습니다.

| 메서드 | 경로 | 기능 | 화면 | 권한 |
| --- | --- | --- | --- | --- |
| GET | `/api/v1/admin/pii-policies` | F-12, F-13 | S-10 | ADMIN |
| PUT | `/api/v1/admin/pii-policies/{piiType}` | F-12, F-13 | S-10 | ADMIN |
| POST | `/api/v1/admin/pii-policies/test` | F-12, F-13, F-14 | S-10 | ADMIN |

테이블: `pii_policy`. 지금 백엔드 스킬 예시는 차단 항목을 설정 파일(`guard.blocked-types`)에서 읽습니다. S-10에서 바꾸려면 테이블로 옮겨야 하므로, 설정 파일 값은 첫 실행 때 넣는 초기값으로만 씁니다.

정책은 메시지 전송과 템플릿 등록·수정에 똑같이 적용됩니다.

`piiType`은 `RRN`(주민번호), `CARD`(카드번호), `PHONE`(전화번호), `ACCOUNT`(계좌번호), `EMAIL`(이메일) 다섯 개로 고정이라 추가·삭제 API가 없습니다.

---

## GET /api/v1/admin/pii-policies

```json
{
  "items": [
    { "piiType": "RRN", "label": "주민번호", "enabled": true, "action": "BLOCK", "updatedAt": "2026-12-07T03:00:00Z", "updatedBy": 1 },
    { "piiType": "PHONE", "label": "전화번호", "enabled": true, "action": "MASK", "updatedAt": "2026-12-07T03:00:00Z", "updatedBy": 1 }
  ]
}
```

| 필드 | 뜻 |
| --- | --- |
| `enabled` | `false`면 탐지하지 않고 그대로 보냄 |
| `action` | `MASK`면 `[전화번호]`처럼 바꿔 보내고, `BLOCK`이면 요청을 막음(`400 BLOCKED_BY_POLICY`) |
| `updatedBy` | 마지막으로 바꾼 관리자 memberId |

## PUT /api/v1/admin/pii-policies/{piiType}

요청 `{ "enabled": true, "action": "BLOCK" }`. 응답 `200 OK`는 목록 항목입니다. 같은 요청을 다시 보내도 결과가 같습니다. 바뀐 정책은 다음 메시지부터 적용됩니다.

| code | HTTP | 언제 |
| --- | --- | --- |
| `INVALID` | 400 | 없는 `piiType`이나 `action` |

## POST /api/v1/admin/pii-policies/test

S-10의 테스트 입력창입니다. 지금 정책으로 검사만 하고 아무것도 저장하거나 로그에 남기지 않습니다.

요청 `{ "content": "주민번호 900101-1234567, 연락처 010-1234-5678" }`(1~8,000자).

응답 `200 OK`:

```json
{
  "blocked": true,
  "blockedTypes": ["RRN"],
  "maskedContent": "주민번호 [주민번호], 연락처 [전화번호]",
  "maskedCount": 2,
  "detected": { "RRN": 1, "PHONE": 1 }
}
```

`blocked`가 `true`면 실제 전송은 `BLOCKED_BY_POLICY`로 막힙니다. 그래도 어떻게 가려지는지 보여 주려고 `maskedContent`를 함께 돌려줍니다.
