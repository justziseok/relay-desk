# 0005. 거절된 요청도 감사 로그에 남긴다

- 상태: 승인(2026-12-07, Issue #11)
- 관련: [api/chat.md "처리 순서"](../api/chat.md), [api/audit.md](../api/audit.md), [erd.md `audit_log`](../erd.md#audit_log)

## 배경

F-22는 "모든 요청"의 감사 로그입니다. 처음 설계는 모델 호출까지 간 요청(`CompletionRecorded`, `CompletionFailed`)만 남겼습니다. 분당 제한, 차단 정책, 월 한도로 거절된 요청은 트랜잭션 1이 롤백되면서 같은 트랜잭션에 쓴 Outbox 기록도 함께 사라지기 때문입니다. 그러면 민감정보 정책이 몇 건을 막았는지, 누가 한도에 자주 걸리는지를 감사 로그로 볼 수 없습니다.

## 선택지

1. **남기지 않는다.** 가장 단순하지만 F-22의 "모든 요청"과 맞지 않고, 차단 효과를 보여 줄 수 없습니다.
2. **트랜잭션 1 롤백 뒤 별도의 짧은 트랜잭션으로 Outbox에 기록한다.** 감사 기록 경로(Outbox → audit 핸들러)가 하나로 유지됩니다.
3. **거절 시 `audit_log`에 바로 INSERT한다.** Outbox를 거치지 않아 빠르지만, chat이 audit 테이블을 직접 쓰게 되어 컨텍스트 경계를 넘습니다.

## 결정

2번을 씁니다.

- 기록하는 거절은 `RATE_LIMITED`(분당 제한), `BLOCKED`(차단 정책), `QUOTA_EXCEEDED`(월 한도) 세 가지입니다. `CONVERSATION_NOT_FOUND`, `MODEL_NOT_ALLOWED` 같은 다른 거절은 남기지 않습니다.
- chat 유스케이스가 거절 예외를 받으면, 트랜잭션 1이 롤백된 뒤 `REQUIRES_NEW` 트랜잭션 하나로 `RequestRejected` 이벤트만 Outbox에 기록하고 원래 에러로 답합니다. 분당 제한은 트랜잭션 1 앞에서 거절하므로 바로 짧은 트랜잭션을 엽니다.
- 이벤트에는 원문도 마스킹된 본문도 넣지 않습니다. 탐지 종류별 건수(`detected`)와 합계(`piiCount`)만 넣습니다. `audit_log.masked_prompt`는 NULL입니다.
- `audit_log.outcome`에 `BLOCKED`, `QUOTA_EXCEEDED`, `RATE_LIMITED`를 더하고, 탐지 종류를 담을 `detected` JSON 컬럼을 둡니다.

## 결과

- 좋은 점: 감사 로그 하나로 모든 요청의 결과를 봅니다. 대시보드가 거절 건수를 `outcome`별로 보여 줍니다. 기록 경로가 Outbox 하나라 E5의 유실·중복 검증이 거절에도 그대로 적용됩니다.
- 감수하는 점: 분당 제한에 걸린 요청도 DB에 한 행씩 씁니다. 제한을 넘는 폭주가 오면 그만큼 Outbox와 `audit_log` INSERT가 늘어납니다. 부하 테스트에서 문제가 보이면 같은 회원의 `RATE_LIMITED`를 분 단위로 묶어 한 행만 남기는 방식을 검토합니다.
- 별도 트랜잭션 기록이 실패하면(DB 장애) 감사 행이 빠질 수 있습니다. 이때는 원래 거절 응답을 그대로 보내고 오류 로그를 남깁니다. 거절된 요청은 모델에 가지 않았고 한도도 쓰지 않았으므로 원장에는 영향이 없습니다.
- `RequestRejected`는 chat이 내는 새 이벤트라서 contexts.md의 "chat → audit" 관계에 추가합니다.
