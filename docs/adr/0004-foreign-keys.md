# 0004. DB FK는 같은 컨텍스트 안에서만 건다

- 상태: 제안(사람이 확정하기 전). type:decision Issue #18
- 관련: [erd.md](../erd.md), [contexts.md](../../.claude/skills/backend-architecture/references/contexts.md)

## 배경

컨텍스트 7개가 한 MySQL을 씁니다. 코드에서는 애그리거트 사이를 id로만 참조합니다(`memberId`, `modelId`). DB에도 FK를 걸지 정해야 합니다. 판단에 걸리는 사실은 세 가지입니다.

- InnoDB는 자식 행을 넣거나 FK 컬럼을 바꿀 때 부모 행에 공유 잠금을 잡습니다. `monthly_quota`처럼 `FOR UPDATE`가 잦은 행이나 `member` 행과 잠금이 얽힐 수 있습니다.
- `usage_record`와 `audit_log`는 Outbox 워커가 비동기로 넣는 append-only 원장입니다. 부모가 나중에 바뀌어도(부서 이동) 요청 당시 값을 남겨야 합니다.
- 컨텍스트 경계는 나중에 모듈이나 서비스로 나뉠 수 있는 선입니다. 경계를 넘는 FK는 그 분리를 DB가 막습니다.

## 선택지

1. **모든 참조에 FK.** 고아 행을 DB가 막습니다. 대신 위 잠금 얽힘과, 컨텍스트 사이의 삭제 순서·마이그레이션 순서 의존이 생깁니다.
2. **FK 없음.** 가장 느슨합니다. 같은 컨텍스트 안의 확실한 부모-자식(`message` → `conversation`)까지 애플리케이션이 지켜야 합니다.
3. **같은 컨텍스트 안에서만 FK.** 한 컨텍스트가 두 테이블을 모두 소유하는 경우만 겁니다. 컨텍스트를 넘는 참조는 id 컬럼과 인덱스만 둡니다.

## 제안

3번입니다. FK를 거는 곳은 네 군데입니다.

| 자식 | 부모 | 컨텍스트 |
| --- | --- | --- |
| `member.department_id` | `department.id` | auth |
| `message.conversation_id` | `conversation.id` | chat |
| `llm_model.fallback_model_id` | `llm_model.id` | gateway |
| `department_allowed_model.model_id` | `llm_model.id` | gateway |

`monthly_quota`, `usage_record`, `audit_log`, `conversation`, `prompt_template`, `department_allowed_model.department_id`처럼 다른 컨텍스트의 id를 가리키는 컬럼에는 FK가 없습니다.

## 결과

- 좋은 점: 잠금이 잦은 한도 행과 원장 INSERT 경로에 FK 검사가 없습니다. 컨텍스트 경계가 DB 스키마에도 그대로 보입니다(ERD의 점선).
- 감수하는 점: 컨텍스트를 넘는 고아 행은 DB가 막지 않습니다. 대신 회원·모델·대화는 지우지 않고 상태로 끄거나(`enabled`, `status`) 소프트 삭제(`deleted_at`)해서 가리키는 대상이 사라지지 않게 합니다.
- 회원 탈퇴나 실제 삭제가 필요해지면 컨텍스트마다 정리 이벤트를 받는 방식으로 따로 설계합니다.
