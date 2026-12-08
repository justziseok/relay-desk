# ERD

relay-desk MVP의 MySQL 8.4 테이블입니다. API는 [api/README.md](api/README.md)에 있고, 용어는 [contexts.md](../.claude/skills/backend-architecture/references/contexts.md)와 같습니다.

## 공통 규칙

- 테이블과 컬럼은 snake_case, 엔진은 InnoDB, 문자셋은 `utf8mb4`입니다.
- 모든 테이블의 PK는 `id BIGINT AUTO_INCREMENT`입니다.
- 시각은 `DATETIME(6)`에 UTC로 저장합니다(`hibernate.jdbc.time_zone=UTC`). `TIMESTAMP`는 2038년 제한과 세션 시간대 변환이 있어 쓰지 않습니다.
- enum은 `VARCHAR(20)`에 이름 그대로 저장합니다(`@Enumerated(STRING)`). MySQL `ENUM` 타입은 값을 추가할 때 ALTER가 필요해 쓰지 않습니다.
- 애그리거트 사이는 id 컬럼으로만 참조합니다. DB FK는 같은 컨텍스트 안에서만 겁니다([ADR 0004](adr/0004-foreign-keys.md)). 아래 다이어그램에서 실선은 FK, 점선은 FK 없는 id 참조입니다.
- 사용량 기록(`usage_record`)과 감사 로그(`audit_log`)는 INSERT만 합니다. UPDATE와 DELETE를 하지 않습니다.
- 원문 프롬프트를 저장하는 컬럼은 없습니다. `message.content`(사용자 발화)와 `audit_log.masked_prompt`는 마스킹을 거친 본문입니다.

## 다이어그램

```mermaid
erDiagram
    department ||--o{ member : "소속"
    member ||..o{ conversation : "member_id"
    conversation ||--o{ message : "conversation_id"
    llm_model |o--o{ llm_model : "fallback_model_id"
    llm_model ||--o{ department_allowed_model : "model_id"
    department ||..o{ department_allowed_model : "department_id"
    llm_model ||..o{ message : "model_id"
    member ||..o{ monthly_quota : "member_id"
    member ||..o{ usage_record : "member_id"
    outbox_message ||..o| usage_record : "source_outbox_id"
    member ||..o{ prompt_template : "owner_id"
    member ||..o{ audit_log : "member_id"
    outbox_message ||..o| audit_log : "source_outbox_id"
    member ||..o{ pii_policy : "updated_by"

    department {
        bigint id PK
        varchar name UK
        datetime created_at
    }
    member {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar name
        bigint department_id FK
        varchar role "MEMBER, DEPT_ADMIN, ADMIN"
        varchar status "PENDING, ACTIVE, REJECTED"
        datetime created_at
        datetime approved_at "nullable"
        datetime rejected_at "nullable"
    }
    conversation {
        bigint id PK
        bigint member_id
        varchar title "nullable"
        datetime created_at
        datetime deleted_at "nullable"
    }
    message {
        bigint id PK
        bigint conversation_id FK
        varchar role "USER, ASSISTANT"
        text content "masked"
        bigint model_id "nullable"
        int input_tokens
        int output_tokens
        datetime created_at
    }
    llm_model {
        bigint id PK
        varchar provider UK "GEMINI, GROQ, FAKE"
        varchar provider_model UK
        bigint fallback_model_id FK "nullable"
        boolean enabled
        bigint input_price_per_million
        bigint output_price_per_million
        datetime created_at
        datetime updated_at
    }
    department_allowed_model {
        bigint id PK
        bigint department_id UK
        bigint model_id FK
        datetime created_at
    }
    pii_policy {
        bigint id PK
        varchar pii_type UK "RRN, CARD, PHONE, ACCOUNT, EMAIL"
        boolean enabled
        varchar action "MASK, BLOCK"
        datetime updated_at
        bigint updated_by "nullable"
    }
    monthly_quota {
        bigint id PK
        bigint member_id UK
        char quota_month UK "YYYY-MM"
        bigint limit_tokens
        bigint used_tokens
        bigint reserved_tokens
        datetime created_at
        datetime updated_at
    }
    usage_record {
        bigint id PK
        bigint member_id
        bigint department_id
        bigint conversation_id
        bigint message_id
        bigint model_id
        int input_tokens
        int output_tokens
        bigint cost_micros
        boolean fallback_used
        datetime occurred_at
        bigint source_outbox_id UK
        datetime created_at
    }
    prompt_template {
        bigint id PK
        bigint owner_id
        bigint department_id
        varchar title
        text body
        varchar visibility "PRIVATE, DEPARTMENT, COMPANY"
        datetime created_at
        datetime updated_at
    }
    audit_log {
        bigint id PK
        bigint member_id
        bigint department_id
        bigint conversation_id
        bigint requested_model_id
        bigint model_id "nullable"
        varchar outcome "COMPLETED, FAILED, BLOCKED, QUOTA_EXCEEDED, RATE_LIMITED"
        varchar failure_code "nullable"
        int masked_count
        json detected
        boolean fallback_used
        int input_tokens
        int output_tokens
        text masked_prompt "nullable"
        datetime occurred_at
        datetime recorded_at
        bigint source_outbox_id UK
    }
    outbox_message {
        bigint id PK
        varchar event_type
        json payload
        datetime created_at
        datetime processed_at "nullable"
    }
```

## 컨텍스트와 테이블

| 컨텍스트 | 테이블 | 애그리거트 |
| --- | --- | --- |
| auth | `department`, `member` | Department, Member |
| chat | `conversation`, `message` | Conversation(메시지는 `conversation_id`로 묶이는 별도 엔티티) |
| gateway | `llm_model`, `department_allowed_model` | LlmModel |
| guard | `pii_policy` | PiiPolicy |
| usage | `monthly_quota`, `usage_record` | MonthlyQuota, UsageRecord |
| template | `prompt_template` | PromptTemplate |
| audit | `audit_log` | AuditLog |
| common | `outbox_message` | (공통 인프라) |

리프레시 토큰(Redis `refresh:{SHA-256(token) hex}`, 원문은 저장하지 않음)과 분당 요청 카운터(Redis `rate:*`)는 테이블이 없습니다.

## 테이블

### department

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK, AUTO_INCREMENT |
| `name` | VARCHAR(50) | NOT NULL |
| `created_at` | DATETIME(6) | NOT NULL |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `uk_department_name` | UNIQUE (`name`) | 같은 이름의 부서를 막음(`DEPARTMENT_NAME_TAKEN`) |

### member

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK |
| `email` | VARCHAR(255) | NOT NULL, 소문자로 저장 |
| `password_hash` | VARCHAR(100) | NOT NULL, BCrypt |
| `name` | VARCHAR(50) | NOT NULL |
| `department_id` | BIGINT | NOT NULL, FK → `department.id` |
| `role` | VARCHAR(20) | NOT NULL, `MEMBER`·`DEPT_ADMIN`·`ADMIN` |
| `status` | VARCHAR(20) | NOT NULL, `PENDING`·`ACTIVE`·`REJECTED`. 비활성화는 확장 단계 |
| `created_at` | DATETIME(6) | NOT NULL |
| `approved_at` | DATETIME(6) | NULL |
| `rejected_at` | DATETIME(6) | NULL. 가입 거절 시각 |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `uk_member_email` | UNIQUE (`email`) | 로그인 조회, 중복 가입 방지(`EMAIL_TAKEN`) |
| `idx_member_department_status` | (`department_id`, `status`, `id`) | S-08 부서별 목록과 승인 대기 목록을 `id` 키셋으로. FK 인덱스를 겸함 |
| `idx_member_status` | (`status`, `id`) | ADMIN이 부서 없이 전체 승인 대기를 볼 때 |

### conversation

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK |
| `member_id` | BIGINT | NOT NULL, FK 없음(auth) |
| `title` | VARCHAR(100) | NULL |
| `created_at` | DATETIME(6) | NOT NULL |
| `deleted_at` | DATETIME(6) | NULL. 채워지면 지운 대화 |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `idx_conversation_member` | (`member_id`, `deleted_at`, `id`) | 대화 목록 `WHERE member_id=? AND deleted_at IS NULL AND id<? ORDER BY id DESC`. E2에서 재는 쿼리 |

### message

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK |
| `conversation_id` | BIGINT | NOT NULL, FK → `conversation.id` |
| `role` | VARCHAR(20) | NOT NULL, `USER`·`ASSISTANT` |
| `content` | TEXT | NOT NULL. 사용자 발화는 마스킹된 본문 |
| `model_id` | BIGINT | NULL(사용자 발화), FK 없음(gateway) |
| `input_tokens` | INT | NOT NULL, 기본 0 |
| `output_tokens` | INT | NOT NULL, 기본 0 |
| `created_at` | DATETIME(6) | NOT NULL |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `idx_message_conversation` | (`conversation_id`, `id`) | 대화의 메시지를 `id` 키셋으로. 모델에 보낼 최근 대화 맥락 조회. FK 인덱스를 겸함 |

### llm_model

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK |
| `provider` | VARCHAR(20) | NOT NULL, `GEMINI`·`GROQ`·`FAKE` |
| `provider_model` | VARCHAR(100) | NOT NULL. 제공사에 보내는 이름 |
| `fallback_model_id` | BIGINT | NULL, FK → `llm_model.id`. 사용 불가일 때 넘어갈 모델(E3) |
| `enabled` | BOOLEAN | NOT NULL |
| `input_price_per_million` | BIGINT | NOT NULL, CHECK ≥ 0. 100만 토큰당 마이크로달러 |
| `output_price_per_million` | BIGINT | NOT NULL, CHECK ≥ 0 |
| `created_at`, `updated_at` | DATETIME(6) | NOT NULL |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `uk_llm_model_provider_model` | UNIQUE (`provider`, `provider_model`) | 같은 모델을 두 번 등록하지 않음(`MODEL_ALREADY_EXISTS`) |
| `idx_llm_model_fallback` | (`fallback_model_id`) | FK에 필요한 인덱스. MySQL이 만들어 줌 |

### department_allowed_model

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK |
| `department_id` | BIGINT | NOT NULL, FK 없음(auth) |
| `model_id` | BIGINT | NOT NULL, FK → `llm_model.id` |
| `created_at` | DATETIME(6) | NOT NULL |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `uk_department_model` | UNIQUE (`department_id`, `model_id`) | 메시지 전송마다 하는 허용 검사가 한 번의 유니크 조회. 같은 허용을 두 번 넣지 않음 |
| `idx_department_model_model` | (`model_id`) | FK 인덱스 |

### pii_policy

행은 `PiiType` 다섯 개로 고정이고, 첫 실행 때 설정 파일 값으로 넣습니다.

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK |
| `pii_type` | VARCHAR(20) | NOT NULL |
| `enabled` | BOOLEAN | NOT NULL |
| `action` | VARCHAR(20) | NOT NULL, `MASK`·`BLOCK` |
| `updated_at` | DATETIME(6) | NOT NULL |
| `updated_by` | BIGINT | NULL(초기값), FK 없음(auth) |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `uk_pii_policy_type` | UNIQUE (`pii_type`) | 종류마다 정책 하나. `PUT /pii-policies/{piiType}`가 이 키로 찾음 |

### monthly_quota

회원 한 명의 한 달 토큰 한도입니다. 행은 그달 첫 메시지 전송 때 예약 트랜잭션보다 먼저 별도 트랜잭션에서 `insert ... on duplicate key update id = id`로 기본 한도(`usage.default-monthly-limit-tokens=200000`)를 넣어 만들고([ADR 0006](adr/0006-quota-row-auto-create.md)), 예약·정산·해제·한도 조정은 모두 이 행을 `SELECT ... FOR UPDATE`로 잠근 뒤 바꿉니다([ADR 0002](adr/0002-quota-pessimistic-lock.md)). 한도는 회원별로만 있고 부서 한도 테이블은 없습니다. 부서 상한은 확장 단계입니다.

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK |
| `member_id` | BIGINT | NOT NULL, FK 없음(auth) |
| `quota_month` | CHAR(7) | NOT NULL, `2026-12`. Asia/Seoul(KST) 기준 달. `YEAR_MONTH`는 MySQL 예약어라 쓰지 않음 |
| `limit_tokens` | BIGINT | NOT NULL, CHECK ≥ 0 |
| `used_tokens` | BIGINT | NOT NULL, 기본 0, CHECK ≥ 0 |
| `reserved_tokens` | BIGINT | NOT NULL, 기본 0, CHECK ≥ 0 |
| `created_at`, `updated_at` | DATETIME(6) | NOT NULL |

`used_tokens ≤ limit_tokens`는 CHECK로 걸지 않습니다. 정산은 응답을 이미 받은 뒤라 실제가 예약보다 많아도 기록하고, 관리자가 한도를 쓴 양보다 낮출 수도 있기 때문입니다. 한도 비교는 도메인 메서드 `reserve`가 합니다.

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `uk_monthly_quota_member_month` | UNIQUE (`member_id`, `quota_month`) | E1. 잠금 쿼리가 유니크 등치 조회라 InnoDB가 그 레코드 하나만 잠금(갭 락 없음). 같은 달 행이 둘 생기지 않게 함. 첫 요청 여러 건이 동시에 행을 만들어도 하나만 들어가고 나머지는 기존 행을 그대로 둠(`on duplicate key update id = id`). S-08의 `member_id IN (...) AND quota_month=?`도 이 인덱스를 씀 |

### usage_record

요청 하나의 사용량 원장입니다(F-15). `CompletionRecorded` Outbox 메시지를 usage 핸들러가 소비해 만듭니다.

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK |
| `member_id` | BIGINT | NOT NULL, FK 없음 |
| `department_id` | BIGINT | NOT NULL. 요청 당시 부서. 부서를 옮겨도 바꾸지 않음 |
| `conversation_id` | BIGINT | NOT NULL, FK 없음 |
| `message_id` | BIGINT | NOT NULL. 응답 메시지 id, FK 없음 |
| `model_id` | BIGINT | NOT NULL. 실제로 답한 모델 |
| `input_tokens`, `output_tokens` | INT | NOT NULL |
| `cost_micros` | BIGINT | NOT NULL. 호출 시점 단가로 계산 |
| `fallback_used` | BOOLEAN | NOT NULL |
| `occurred_at` | DATETIME(6) | NOT NULL. 응답을 받은 시각(이벤트 시각) |
| `source_outbox_id` | BIGINT | NOT NULL |
| `created_at` | DATETIME(6) | NOT NULL. 원장에 반영된 시각 |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `uk_usage_record_source` | UNIQUE (`source_outbox_id`) | E5 멱등 소비. 워커가 같은 메시지를 두 번 처리해도 두 번째 INSERT가 유니크 위반으로 끝나 중복 반영 0건 |
| `idx_usage_record_member_time` | (`member_id`, `occurred_at`) | S-05 내 사용량의 월 합계와 일별 추이 |
| `idx_usage_record_department_time` | (`department_id`, `occurred_at`) | S-07 부서 비용 |
| `idx_usage_record_time` | (`occurred_at`) | S-07 ADMIN 전체 비용, 모델별 비용 |

### prompt_template

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK |
| `owner_id` | BIGINT | NOT NULL. 작성자 memberId, FK 없음 |
| `department_id` | BIGINT | NOT NULL. 작성자의 부서(`DEPARTMENT` 범위 판단용) |
| `title` | VARCHAR(100) | NOT NULL |
| `body` | TEXT | NOT NULL. 등록·수정 때 guard 정책으로 마스킹한 본문 |
| `visibility` | VARCHAR(20) | NOT NULL, `PRIVATE`·`DEPARTMENT`·`COMPANY` |
| `created_at`, `updated_at` | DATETIME(6) | NOT NULL |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `idx_template_owner` | (`owner_id`, `id`) | `scope=MINE`, 그리고 "볼 수 있는 전체"의 PRIVATE 갈래 |
| `idx_template_department` | (`department_id`, `visibility`, `id`) | `scope=DEPARTMENT` |
| `idx_template_visibility` | (`visibility`, `id`) | `scope=COMPANY` |

"볼 수 있는 전체"는 세 갈래(내 것, 내 부서 `DEPARTMENT`, `COMPANY`)를 각 인덱스로 `id < cursor ORDER BY id DESC LIMIT n` 읽은 뒤 `UNION`하고 다시 `LIMIT n`합니다. `OR` 한 줄로 쓰면 인덱스를 하나만 타기 어렵습니다.

### audit_log

요청 하나의 감사 기록입니다(F-22). `CompletionRecorded`, `CompletionFailed`, `RequestRejected` Outbox 메시지를 audit 핸들러가 소비해 만듭니다. 분당 제한, 차단 정책, 월 한도로 거절된 요청도 남습니다([ADR 0005](adr/0005-audit-rejected-requests.md)).

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK |
| `member_id` | BIGINT | NOT NULL, FK 없음 |
| `department_id` | BIGINT | NOT NULL. 요청 당시 부서 |
| `conversation_id` | BIGINT | NOT NULL |
| `requested_model_id` | BIGINT | NOT NULL. 사용자가 고른 모델 |
| `model_id` | BIGINT | NULL. 실제로 답한 모델, 모델 응답이 없으면 NULL |
| `outcome` | VARCHAR(20) | NOT NULL, `COMPLETED`·`FAILED`·`BLOCKED`·`QUOTA_EXCEEDED`·`RATE_LIMITED` |
| `failure_code` | VARCHAR(50) | NULL. `ALL_PROVIDERS_UNAVAILABLE`, `PROVIDER_REJECTED` |
| `masked_count` | INT | NOT NULL. 분당 제한 거절은 마스킹 전이라 0 |
| `detected` | JSON | NOT NULL. 탐지 종류별 건수(`{"PHONE":1}`), 없으면 `{}` |
| `fallback_used` | BOOLEAN | NOT NULL |
| `input_tokens`, `output_tokens` | INT | NOT NULL, 모델 응답이 없으면 0 |
| `masked_prompt` | TEXT | NULL. 마스킹을 거친 사용자 발화. 거절된 요청은 NULL |
| `occurred_at` | DATETIME(6) | NOT NULL. 이벤트 시각 |
| `recorded_at` | DATETIME(6) | NOT NULL. 소비한 시각. `recorded_at - occurred_at`이 E5 반영 지연 |
| `source_outbox_id` | BIGINT | NOT NULL |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `uk_audit_log_source` | UNIQUE (`source_outbox_id`) | E5 멱등 소비 |
| `idx_audit_log_time` | (`occurred_at`, `id`) | 필터 없는 목록과 기간 조회, 대시보드 전체 집계. 키셋 `(occurred_at, id) < (?, ?)` 정렬과 같은 순서 |
| `idx_audit_log_member_time` | (`member_id`, `occurred_at`, `id`) | E4. 사용자 필터 + 키셋. 페이지 깊이와 상관없이 `size`행만 스캔 |
| `idx_audit_log_department_time` | (`department_id`, `occurred_at`, `id`) | E4 부서 필터, S-07 부서 관리자 대시보드 |
| `idx_audit_log_model_time` | (`requested_model_id`, `occurred_at`, `id`) | E4 모델 필터, 대시보드 모델별 실패 건수 |

InnoDB 보조 인덱스에는 PK가 붙으므로 끝의 `id`는 없어도 같은 순서가 되지만, 키셋 정렬 키를 읽는 사람에게 드러내려고 적습니다. `masked`와 `outcome` 필터는 값이 적어 인덱스를 따로 두지 않고 위 인덱스로 읽은 행에서 거릅니다. E4의 Before(offset)와 After(키셋) 비교는 이 인덱스로 `EXPLAIN`의 `rows`를 봅니다.

### outbox_message

트랜잭션 안에서 이벤트를 남기고 폴링 워커가 소비합니다(E5). 구조는 [patterns.md "Outbox"](../.claude/skills/backend-architecture/references/patterns.md)를 따릅니다.

| 컬럼 | 타입 | 제약 |
| --- | --- | --- |
| `id` | BIGINT | PK. 소비 순서이자 소비자의 `source_outbox_id` |
| `event_type` | VARCHAR(100) | NOT NULL. 이벤트 클래스 이름(`CompletionRecorded`) |
| `payload` | JSON | NOT NULL. 원문 없음 |
| `created_at` | DATETIME(6) | NOT NULL |
| `processed_at` | DATETIME(6) | NULL. 처리 전이면 NULL |

| 인덱스 | 컬럼 | 이유 |
| --- | --- | --- |
| `idx_outbox_unprocessed` | (`processed_at`, `id`) | 워커의 `WHERE processed_at IS NULL ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED`가 처리 안 된 첫 행을 바로 찾음. D2의 미처리 건수 조회도 이 인덱스 |

`CompletionRecorded` 하나를 audit과 usage 두 핸들러가 받습니다. `OutboxRelay`는 이벤트마다 핸들러 목록을 두고, 모든 핸들러와 완료 표시를 한 트랜잭션에서 처리합니다(PR #20). 하나가 실패하면 전부 롤백되고 다시 받으므로, 소비자 테이블의 `source_outbox_id` 유니크 키가 중복 반영을 막습니다. 실패 재시도용 `attempts` 컬럼은 패턴의 TODO대로 E5에서 추가합니다.

## 이벤트 payload

ERD가 요구하는 필드를 이벤트에 담아야 합니다. 지금 패턴의 이벤트에서 더할 필드는 굵게 적었습니다.

| 이벤트 | 필드 | 소비자 |
| --- | --- | --- |
| `CompletionRecorded` | memberId, departmentId, conversationId, **messageId**, **requestedModelId**, modelId, inputTokens, outputTokens, costMicros, piiCount, **detected**, fallbackUsed, **maskedPrompt**, occurredAt | audit(`audit_log`), usage(`usage_record`) |
| `CompletionFailed` | memberId, departmentId, conversationId, modelId(= 요청 모델), reason(= `failure_code`), **piiCount**, **detected**, **maskedPrompt**, occurredAt | audit(`audit_log`) |
| **`RequestRejected`**(새 이벤트) | memberId, departmentId, conversationId, requestedModelId, outcome(`BLOCKED`·`QUOTA_EXCEEDED`·`RATE_LIMITED`), piiCount, detected, occurredAt. 본문은 넣지 않음 | audit(`audit_log`) |

## 엔드포인트가 쓰는 테이블

| API 파일 | 읽고 쓰는 테이블 | ERD에 있음 |
| --- | --- | --- |
| [auth.md](api/auth.md) | `department`, `member` | ✓ |
| [chat.md](api/chat.md) | `conversation`, `message`, `llm_model`, `department_allowed_model`, `pii_policy`, `monthly_quota`, `outbox_message` | ✓ |
| [gateway.md](api/gateway.md) | `llm_model`, `department_allowed_model` | ✓ |
| [guard.md](api/guard.md) | `pii_policy` | ✓ |
| [usage.md](api/usage.md) | `monthly_quota`, `usage_record`, `outbox_message` | ✓ |
| [template.md](api/template.md) | `prompt_template`, `pii_policy` | ✓ |
| [audit.md](api/audit.md) | `audit_log`, `usage_record`, `outbox_message` | ✓ |

## 검증 계획과 연결

[verification-plan.md](verification-plan.md)의 실험마다 "설계에 필요한 것"이 어디에 들어갔는지입니다.

| 실험 | 설계에 필요한 것 | ERD | API·ADR | 상태 |
| --- | --- | --- | --- | --- |
| E1 한도 동시 예약 | `monthly_quota`(회원·월 유니크), 락 쿼리 | `uk_monthly_quota_member_month` | [usage.md "한도가 바뀌는 순서"](api/usage.md), [ADR 0002](adr/0002-quota-pessimistic-lock.md) | 반영 |
| E2 LLM 지연 격리 | 트랜잭션 분리 구조, 커넥션 풀 지표 노출 | `idx_conversation_member`(지연 중 재는 대화 목록 쿼리) | [chat.md "처리 순서"](api/chat.md)의 트랜잭션 1 → 밖 → 2, [README "운영 엔드포인트"](api/README.md)의 `hikaricp.*` | 반영. 지표는 관리 포트로만(결정 Q8) |
| E3 대체 모델 전환 | `llm_model.fallback_model_id`, 전환 지표 | `llm_model.fallback_model_id`, `audit_log.fallback_used`, `usage_record.fallback_used` | [gateway.md](api/gateway.md) 대체 사슬, SSE `done.fallbackUsed`, 대시보드 `fallbackCount`, `relay.gateway.fallback` 카운터 | 반영. MVP는 응답 전체 뒤 `delta` 한 번(결정 Q7) |
| E4 감사 로그 깊은 페이지 | `audit_log`의 (조건 컬럼, id) 복합 인덱스, 키셋 API 형식 | `idx_audit_log_{time,member_time,department_time,model_time}` | [README "키셋 페이지네이션"](api/README.md), [audit.md](api/audit.md) 필터 하나 제한 | 반영 |
| E5 감사·사용량 기록 방식 | `outbox_message` 테이블, 멱등 소비 | `outbox_message`, `idx_outbox_unprocessed`, `uk_usage_record_source`, `uk_audit_log_source`, `audit_log.recorded_at` | [audit.md](api/audit.md)의 `recordedAt - occurredAt` | 반영. 한 이벤트 여러 소비자는 PR #20(결정 Q11). 거절 요청도 `RequestRejected`로 같은 경로(결정 Q5) |
| E6 스킬 효과 | 작업 세트 정의, PR별 기록 | 해당 없음 | 해당 없음. `docs/experiments/E6.md`와 PR 템플릿 "AI 검증"에 기록 | 이 문서 범위 밖 |
