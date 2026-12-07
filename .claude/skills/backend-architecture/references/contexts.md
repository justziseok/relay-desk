# 컨텍스트와 용어

## 컨텍스트

서비스 개요의 기능 모듈 7개가 컨텍스트 7개입니다. 애그리거트는 후보이고, 실제 경계는 ERD를 만들 때 확정합니다.

| 컨텍스트 | 맡는 일 | 기능 ID | 애그리거트 후보 | 바깥 시스템 |
|---|---|---|---|---|
| `auth` | 가입, 로그인, 역할, 부서, 가입 승인, 사내 API 키 | F-01~F-04 | Member, Department | Redis(리프레시 토큰) |
| `chat` | 대화, 메시지, 메시지 전송 흐름 조율 | F-05~F-07 | Conversation | |
| `gateway` | 모델 목록, 부서별 허용 모델, 제공사 호출, 대체 모델 전환, 응답 캐시 | F-08~F-10, F-21 | LlmModel | Gemini(`adapter/gemini`), Groq(`adapter/groq`), 가짜 모델(`adapter/fake`), Redis(캐시) |
| `guard` | 민감정보 탐지, 마스킹, 차단 정책 | F-12~F-14 | PiiPolicy | |
| `usage` | 월 한도, 예약과 정산, 사용량 원장, 분당 요청 제한, 일별 집계 | F-11, F-15~F-18 | MonthlyQuota, UsageRecord | Redis(분당 제한) |
| `template` | 프롬프트 템플릿, 공개 범위, 변수 | F-19, F-20 | PromptTemplate | |
| `audit` | 감사 로그, 관리 대시보드 조회 | F-22, F-23, F-25 | AuditLog | |

문의 대응(F-24)은 확장 단계에서 `support` 컨텍스트로 만듭니다. 만들 때 이 표와 `ArchitectureTest`의 `CONTEXTS`에 추가합니다.

## 메시지 전송 흐름

채팅 메시지 하나가 지나는 순서입니다. `chat`의 `SendMessageUseCase`가 조율합니다.

0. **트랜잭션 밖:** 그달 한도 행 준비(`usage.QuotaService.openMonth`). 없으면 별도 짧은 트랜잭션에서 만들고 그 달을 돌려줍니다. 예약 트랜잭션에서 만들면 데드락이 납니다(ADR 0006).
1. **트랜잭션 1:** 대화 주인 확인(chat) → 허용 모델 확인(`gateway.ModelAccessService`) → 마스킹(`guard.MaskingService`, 차단이면 여기서 거절) → 한도 예약(`usage.QuotaService.reserve`, 0단계의 달로 행 잠금 하나) → 마스킹된 사용자 메시지 저장
2. **트랜잭션 밖:** 모델 호출(`gateway.CompletionService.complete`). 기본 모델이 사용 불가면 대체 모델로 넘어갑니다.
3. **트랜잭션 2:** 응답 메시지 저장 → 실제 토큰으로 정산(`usage.QuotaService.settle`) → `CompletionRecorded` 이벤트 기록. 모든 모델이 실패하면 예약을 풀고(`release`) 실패 이벤트를 남깁니다.

## 컨텍스트 사이 관계

| 호출하는 쪽 → 불리는 쪽 | 방식 | 내용 |
|---|---|---|
| chat → gateway | 동기, `ModelAccessService` | 부서에 허용된 모델인지 확인하고 토큰 단가를 받습니다 |
| chat → guard | 동기, `MaskingService` | 보낼 본문을 마스킹하거나 차단합니다. 결과는 마스킹된 본문과 탐지 건수입니다 |
| chat → usage | 동기, `QuotaService` | 트랜잭션 1에서 예약하고 트랜잭션 2에서 정산합니다. 예약과 메시지 저장은 **일부러 한 트랜잭션**으로 묶어서, 예약만 남고 메시지가 없는 상태를 만들지 않습니다 |
| chat → gateway | 동기, `CompletionService`, 트랜잭션 밖 | 모델을 호출합니다. 대체 모델 전환은 gateway 안에서 합니다 |
| chat → audit, usage | 비동기, `CompletionRecorded` 이벤트 | 감사 로그를 남기고 일별 사용량을 집계합니다 |
| chat → audit | 비동기, `RequestRejected` 이벤트 | 분당 제한, 차단 정책, 월 한도로 거절한 요청을 감사 로그에 남깁니다. 트랜잭션 1이 롤백된 뒤 별도의 짧은 트랜잭션에서 기록하고, 본문 없이 탐지 종류별 건수만 넣습니다(ADR 0005) |
| usage → 외부 알림 | 비동기, `QuotaThresholdReached` 이벤트 | 한도 80% 도달 알림. 받는 쪽은 멱등해야 합니다 |
| Gemini·Groq → gateway | ACL 어댑터 | 제공사 응답과 오류를 `CompletionResult`로 번역합니다 |
| 모든 컨텍스트 → auth | 호출하지 않음, JWT | 회원 id는 `jwt.getSubject()`, 부서는 `dept` 클레임, 역할은 `role` 클레임에서 꺼냅니다. 회원 정보가 더 필요하면 auth `application/service`에 공개 서비스를 만듭니다 |

새 관계를 추가할 때는 이렇게 정합니다.

- 같은 트랜잭션에서 함께 성공하거나 함께 실패해야 하면 동기 호출(`MANDATORY`)을 쓰고, 이 표에 이유를 적습니다.
- 늦게 반영돼도 되면 Outbox 이벤트를 씁니다.
- 순환 호출(A→B→A)은 만들지 않습니다. 생기면 컨텍스트 경계를 다시 봅니다.

## 용어

코드, DB, API, Issue에서 같은 단어를 씁니다.

| 한국어 | 코드 | 뜻 |
|---|---|---|
| 회원 | Member | 가입한 직원. 다른 컨텍스트는 `memberId`로만 참조합니다 |
| 부서 | Department | 회원이 속한 조직 단위. 한도와 허용 모델의 단위입니다 |
| 역할 | Role | `MEMBER`, `DEPT_ADMIN`, `ADMIN` |
| 액세스 토큰 | `accessToken` | 30분짜리 JWT. `subject`가 memberId이고 `role`, `dept` 클레임을 가집니다 |
| 리프레시 토큰 | `refreshToken` | 액세스 토큰을 다시 받는 불투명 값. HttpOnly 쿠키로만 오가고, Redis에 저장하며 한 번 쓰면 교체합니다 |
| 대화 | Conversation | 회원 한 명의 채팅 묶음 |
| 메시지 | Message | 대화 안의 사용자 발화나 모델 응답. 사용자 발화는 마스킹된 본문만 저장합니다 |
| 모델 | LlmModel | 우리가 등록한 모델 하나. 제공사, 제공사 모델 이름, 토큰 단가, 대체 순서를 가집니다 |
| 제공사 | Provider | `GEMINI`, `GROQ`, `FAKE` |
| 대체 모델 | fallback | 기본 모델이 사용 불가(429, 5xx, 타임아웃)일 때 대신 부르는 모델 |
| 사용 불가 | `Unavailable` | 제공사가 지금 응답할 수 없는 상태. 대체 모델로 넘어갈 수 있습니다 |
| 거절 | `Rejected` | 제공사가 요청 자체를 거절한 상태(400, 401, 403). 대체 모델로 넘어가지 않습니다 |
| 요청 거절 | `RequestRejected` | 우리 정책(분당 제한, 차단, 월 한도)이 모델에 보내기 전에 막은 요청. 제공사의 `Rejected`와 다릅니다 |
| 민감정보 | Pii | 주민등록번호, 계좌번호, 카드번호, 전화번호, 이메일 |
| 마스킹 | masking | 민감정보를 `[주민번호]`처럼 종류 표시로 바꾸는 것 |
| 차단 | block | 민감정보가 있으면 요청을 보내지 않는 정책 |
| 월 한도 | MonthlyQuota | 회원별 한 달 토큰 한도와 사용·예약량. 달은 Asia/Seoul 기준이고, 그달 첫 예약 때 기본 한도로 만들어집니다. 부서 한도는 없습니다 |
| 예약 | reserve | 모델 호출 전에 예상 토큰만큼 한도를 잡아 두는 것 |
| 정산 | settle | 응답을 받은 뒤 예약을 실제 토큰으로 바꾸는 것 |
| 해제 | release | 호출이 실패해 예약을 돌려놓는 것 |
| 사용량 기록 | UsageRecord | 요청 하나의 입력·출력 토큰과 환산 비용. 지우거나 고치지 않습니다 |
| 환산 비용 | `costMicros` | 공식 단가로 계산한 비용. 무료 등급이어도 계산하며, 단위는 백만분의 1달러입니다 |
| 템플릿 | PromptTemplate | 재사용하는 프롬프트. 공개 범위는 `PRIVATE`, `DEPARTMENT`, `COMPANY` |
| 감사 로그 | AuditLog | 누가, 언제, 어떤 모델에, 마스킹 몇 건으로 요청했는지. 원문은 남기지 않습니다 |
