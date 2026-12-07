# 0006. 월 한도 행은 그달 첫 예약 때 자동으로 만든다

- 상태: 승인(2026-12-07, Issue #9)
- 관련: [ADR 0002](0002-quota-pessimistic-lock.md), [api/usage.md](../api/usage.md), [erd.md `monthly_quota`](../erd.md#monthly_quota)

## 배경

한도 예약은 `(member_id, quota_month)` 행을 `SELECT ... FOR UPDATE`로 잠근 뒤 바꿉니다(ADR 0002). 처음 설계에는 그 행을 언제 만드는지가 없어서, 행이 없으면 메시지 전송이 `QUOTA_NOT_FOUND`로 실패했습니다. 매달 1일(KST)에 모든 회원의 행이 새로 필요합니다.

## 선택지

1. **매월 1일 배치로 전원 생성.** 배치가 늦거나 실패하면 그 시간 동안 아무도 메시지를 못 보냅니다. 배치 중에 가입한 회원도 따로 챙겨야 합니다.
2. **가입 승인 때 생성 + 매월 배치.** 1번의 문제가 그대로 남습니다.
3. **그달 첫 예약 때 자동 생성.** 배치가 없고 쓰지 않는 회원의 행은 생기지 않습니다. 대신 같은 회원의 첫 요청 두 건이 동시에 오면 둘 다 "행 없음"을 볼 수 있습니다.

## 결정

3번을 씁니다. 예약은 같은 트랜잭션에서 두 단계로 합니다.

1. `INSERT IGNORE INTO monthly_quota (member_id, quota_month, limit_tokens, ...) VALUES (?, ?, :default, ...)`. 행이 이미 있으면 유니크 키 `uk_monthly_quota_member_month` 때문에 아무것도 하지 않습니다. 동시에 두 요청이 넣어도 한 행만 남습니다.
2. `SELECT ... FOR UPDATE`로 그 행을 잠그고 도메인 메서드 `reserve`로 한도를 비교합니다.

- 기본 한도는 설정값 `usage.default-monthly-limit-tokens=200000`입니다.
- 관리자가 바꾼 한도는 그 달 행에만 적용됩니다. 다음 달은 다시 기본 한도로 시작합니다. 관리자 조정(`PUT .../quota`)도 같은 방식으로 행이 없으면 새 한도로 만듭니다.
- 조회(`GET /usage/me`, `GET /admin/quotas`)는 행을 만들지 않습니다. 행이 없으면 기본 한도와 사용량 0으로 답합니다.
- 월 경계는 Asia/Seoul(KST)이고, `Clock` 빈도 Asia/Seoul입니다(결정 Q1).

## 결과

- 좋은 점: 배치가 없고, 메시지 전송 경로에서 `QUOTA_NOT_FOUND`가 사라집니다. 동시 생성은 DB 유니크 키가 막으므로 애플리케이션 락이 필요 없습니다.
- 감수하는 점: `INSERT IGNORE`는 유니크 위반 말고 다른 오류(값 잘림 등)도 경고로 바꿔 삼킵니다. 넣는 값이 모두 서버가 만든 정수와 `YYYY-MM` 문자열이라 위험이 작다고 보고, 통합 테스트로 확인합니다. 대안 `INSERT ... ON DUPLICATE KEY UPDATE id = id`는 첫 PR에서 비교해 보고 정합니다.
- 행이 없는 상태에서 `INSERT IGNORE`는 InnoDB에서 갭 락을 잡을 수 있습니다. 같은 회원의 첫 요청끼리만 겹치므로 영향이 작고, E1 동시성 테스트에 "그달 첫 요청 동시 전송" 시나리오를 더해 확인합니다.
- 정산과 해제는 예약한 달(`Reservation.month`)의 행을 잠급니다. 그 행은 예약 때 이미 만들어졌으므로 이 경로의 `QUOTA_NOT_FOUND`는 버그가 있을 때만 납니다.
- 부서 한도는 없습니다(결정 Q4). 부서 상한을 더하는 확장 단계에서는 잠글 행이 둘이 되므로 ADR 0002와 이 문서를 함께 다시 봅니다.
