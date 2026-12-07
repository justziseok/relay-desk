# 0006. 월 한도 행은 예약 트랜잭션보다 먼저, 따로 만든다

- 상태: 승인(2026-12-07, Issue #9). 같은 날 PR #22 리뷰에서 데드락이 발견돼 생성 방식을 고침
- 관련: [ADR 0002](0002-quota-pessimistic-lock.md), [api/usage.md](../api/usage.md), [erd.md `monthly_quota`](../erd.md#monthly_quota)

## 배경

한도 예약은 `(member_id, quota_month)` 행을 `SELECT ... FOR UPDATE`로 잠근 뒤 바꿉니다(ADR 0002). 처음 설계에는 그 행을 언제 만드는지가 없어서, 행이 없으면 메시지 전송이 `QUOTA_NOT_FOUND`로 실패했습니다. 매달 1일(KST)에 모든 회원의 행이 새로 필요합니다.

## 선택지

1. **매월 1일 배치로 전원 생성.** 배치가 늦거나 실패하면 그동안 아무도 메시지를 못 보냅니다.
2. **예약 트랜잭션 안에서 `INSERT IGNORE` 후 `FOR UPDATE`.** PR #22의 첫 설계입니다. 데드락이 나서 버렸습니다(아래).
3. **예약 트랜잭션보다 먼저, 별도 트랜잭션에서 만들고, 예약 트랜잭션은 잠금 하나만 잡는다.**

### 2번이 데드락을 내는 이유

InnoDB는 중복 키 때문에 아무것도 넣지 않은 `INSERT`(`INSERT IGNORE` 포함)에도 그 인덱스 레코드에 공유(S) 잠금을 걸고, 트랜잭션이 끝날 때까지 들고 있습니다. 같은 회원의 요청 두 개가 같은 트랜잭션 안에서 이렇게 움직이면 데드락이 납니다.

1. A: `INSERT IGNORE` → 행이 이미 있으므로 S 잠금
2. B: `INSERT IGNORE` → S 잠금(S끼리는 함께 잡힘)
3. A: `SELECT ... FOR UPDATE` → 배타(X) 잠금이 필요한데 B의 S 때문에 대기
4. B: `SELECT ... FOR UPDATE` → A의 S 때문에 대기 → 서로 기다림, MySQL이 한쪽을 1213으로 끊음

행이 없을 때뿐 아니라 **행이 이미 있는 평소 경로에서도** 매 요청이 `INSERT IGNORE`를 거치므로, 같은 회원이 동시에 두 번 보내면 생깁니다. E1의 동시 예약 시나리오가 바로 이 경우입니다.

MySQL 8.4.13에서 재현해 보니 격리 수준에 따라 증상이 달랐습니다(아래 "재현").

- **READ COMMITTED:** 위 순서 그대로 데드락(1213)이 납니다.
- **REPEATABLE READ(MySQL 기본값):** 데드락은 나지 않습니다. 대신 `INSERT IGNORE`가 PK 인덱스의 supremum 레코드에 X 잠금을 잡고 트랜잭션 끝까지 들고 있습니다. `id`가 AUTO_INCREMENT라 새 행은 언제나 PK 맨 끝에 들어가기 때문입니다. 그래서 **다른 회원**의 `INSERT IGNORE`도 앞 트랜잭션이 커밋할 때까지 기다립니다. 모든 회원의 트랜잭션 1이 한 줄로 서는 셈이라, E1의 처리량과 E2의 커넥션 대기를 망칩니다.

## 결정

3번을 씁니다.

- `QuotaService.openMonth(memberId)`가 그달(`Clock`, Asia/Seoul)을 정하고, 잠그지 않는 조회(`exists`)로 행이 있는지 봅니다. 평소에는 여기서 끝납니다.
- 행이 없을 때만 `REQUIRES_NEW` 트랜잭션 하나에서 `insert ... on duplicate key update id = id`를 실행하고 바로 커밋합니다. 동시에 여러 요청이 넣어도 유니크 키 때문에 한 행만 남고, 나머지는 기존 행을 그대로 둡니다.
- `openMonth`에는 `Propagation.NEVER`를 붙입니다. 예약 트랜잭션 안에서 부르면 예외가 나서, 생성과 잠금이 다시 한 트랜잭션에 섞이는 실수를 막습니다.
- `openMonth`는 정한 달을 돌려주고, `reserve(memberId, month, promptChars)`는 그 달을 받아 `getForUpdate` 하나만 잡습니다. 월이 바뀌는 순간에도 만든 행과 잠그는 행이 같은 달입니다.
- 메시지 전송은 `openMonth`(트랜잭션 밖) → 트랜잭션 1(`reserve`) 순서입니다. 관리자 한도 조정도 같은 순서로 행을 준비한 뒤 잠그고 바꿉니다.
- `INSERT IGNORE`는 쓰지 않습니다. 유니크 위반 말고 다른 오류(값 잘림, NOT NULL 위반 등)도 경고로 바꿔 삼키기 때문입니다.
- 기본 한도는 설정값 `usage.default-monthly-limit-tokens=200000`이고, 관리자가 바꾼 한도는 그 달 행에만 적용됩니다.
- 조회(`GET /usage/me`, `GET /admin/quotas`)는 행을 만들지 않습니다. 행이 없으면 기본 한도와 사용량 0으로 답합니다.

이 흐름은 usage의 공개 서비스 `QuotaService`(application/service)에 둡니다. 트랜잭션 설정은 application에만 둔다는 스킬 규칙을 따르고, chat은 `openMonth`와 `reserve`의 순서만 압니다.

## 검증

- [testing.md](../../.claude/skills/backend-architecture/references/testing.md)의 `QuotaServiceConcurrencyTest`가 두 경우를 봅니다. 그달 행이 없을 때 동시 10건(행 1개, 5건만 성공)과 행이 있을 때 `QuotaService.reserve` 경로로 동시 10건(데드락 0건, 정확히 5건 성공)입니다. 한도 초과가 아닌 예외가 하나라도 나면 실패합니다.
- MySQL 8.4에서 같은 SQL 순서를 직접 재현한 결과는 아래 "재현" 절에 있습니다.

## 재현

2026-12-07, Docker `mysql:8.4`(8.4.13)에 ERD와 같은 `monthly_quota`(PK `id` AUTO_INCREMENT, 유니크 `(member_id, quota_month)`)를 만들고, `mysql` 클라이언트 세션 여러 개로 같은 SQL 순서를 돌렸습니다. 한도 10,240에 2,048씩 예약했으므로 정상이면 5건이 성공합니다. Java 테스트가 아니라 SQL 순서만 재현한 것이며, `QuotaServiceConcurrencyTest`는 `backend/` 첫 PR에서 실제로 돌립니다.

| 경우 | 격리 수준 | 결과 |
| --- | --- | --- |
| 이전 설계, 같은 회원 2세션(`INSERT IGNORE` → 대기 → `FOR UPDATE`) | READ COMMITTED | 3회 중 3회 1213 데드락 |
| 이전 설계, 같은 회원 2세션 | REPEATABLE READ | 데드락 0회. 두 번째 세션의 `INSERT IGNORE`가 첫 세션 커밋까지 대기 |
| 이전 설계, **다른 회원** 2세션(1번과 3번) | REPEATABLE READ | 3번 회원의 `INSERT IGNORE`가 4초(첫 세션의 대기 시간) 동안 막힘 |
| `INSERT IGNORE` 직후 `performance_schema.data_locks` | REPEATABLE READ | 유니크 인덱스 레코드 `S`, PK supremum `X` |
| 새 설계, 행 없음, 동시 10건(`on duplicate key update` 커밋 → `FOR UPDATE` 예약) | 두 수준 각 3회 | 오류 0, 성공 5, 행 1개 |
| 새 설계, 행 있음, 동시 10건 | 두 수준 각 3회 | 오류 0, 성공 5 |

## 결과

- 좋은 점: 예약 트랜잭션의 잠금이 행 하나의 X 잠금뿐이라 데드락 경로가 없습니다. 배치가 없고, 메시지 전송 경로에서 `QUOTA_NOT_FOUND`가 사라집니다.
- 감수하는 점: 평소 경로에 잠그지 않는 조회가 한 번 더 붙습니다. 유니크 키 등치 조회 하나라 비용이 작습니다. 행이 없을 때는 커넥션을 한 번 더 빌려 짧게 씁니다.
- 차단(`BLOCKED_BY_POLICY`)으로 끝날 요청도 `openMonth`는 먼저 지나므로, 그달 첫 요청이 차단되면 사용량 0인 행이 남습니다. 그달 언젠가 쓰일 행이라 문제로 보지 않습니다.
- 정산과 해제는 예약한 달(`Reservation.month`)의 행을 잠급니다. 그 행은 예약 전에 이미 만들어졌으므로 이 경로의 `QUOTA_NOT_FOUND`는 버그가 있을 때만 납니다.
- 부서 한도는 없습니다(결정 Q4). 부서 상한을 더하는 확장 단계에서는 잠글 행이 둘이 되므로 ADR 0002와 이 문서를 함께 다시 봅니다.
