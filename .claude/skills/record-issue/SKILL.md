---
name: record-issue
description: 개발 중에 겪은 실패와 그 해결을 type:trouble Issue로 기록합니다. .claude/logs/failures.jsonl의 실패 기록과 대화에서 증상, 원인 추정, 시도한 것, 해결, 바뀐 파일을 모아 Issue를 만들고, 기록한 실패를 로그에서 처리됨으로 표시합니다. 사용자가 /record-issue를 부르거나 Stop hook이 기록을 안내했을 때, 실패를 해결한 직후에 사용합니다.
---

# record-issue

실패 하나(또는 같은 원인에서 나온 실패 묶음)를 type:trouble Issue 하나로 남깁니다.

## 1. 실패 모으기

```bash
bash .claude/hooks/run-python.sh .claude/hooks/failure_log.py list
```

처리하지 않은 실패가 JSON 한 줄씩 나옵니다(`id`, `at`(KST), `session_id`, `tool`, `target`, `error`). 대화에서 다룬 실패와 맞는 것을 고릅니다.

- 같은 원인에서 나온 실패는 한 Issue로 묶습니다.
- 오타, 검색 결과 없음, 곧바로 다시 실행해 지나간 일처럼 배울 것이 없는 실패는 Issue로 만들지 않고 넘김으로 표시합니다: `bash .claude/hooks/run-python.sh .claude/hooks/failure_log.py mark <id> [<id>...] --dismiss`. 넘긴 실패는 목록과 안내에서 빠집니다.
- 로그에 없지만 대화에서 겪은 실패(테스트가 틀린 값을 기대함, 리뷰에서 잡힌 버그 등)도 기록할 수 있습니다.

## 2. Issue 본문

`gh issue create --title "trouble: <한 줄 증상>" --label type:trouble --label <area:backend|area:web|area:infra> --body-file <파일>`

```markdown
## 증상
무엇이 어떻게 실패했는지. 오류 메시지는 요약하고, 필요한 한 줄만 인용합니다.

## 원인 추정
확인한 원인과 추정을 구분해 씁니다. 추정이면 "추정"이라고 적습니다.

## 시도한 것
- 시도 → 결과. 실패한 시도도 적습니다.

## 해결
무엇을 바꿔서 풀었는지. 아직이면 "미해결"과 다음에 해볼 것.

## 바뀐 파일
- `경로` — 무엇을 바꿨는지 (git diff --name-only, 커밋, PR에서 확인)

## 관련 기록
- 실패 로그: <at> <tool> `<target>` — <error>
- 관련 PR·Issue: #번호
```

- 채팅 메시지·프롬프트 원문, API 키, 토큰, 개인정보는 쓰지 않습니다(CLAUDE.md 보안 규칙).
- 수치(시간, 횟수, 지연)는 실제로 본 출력에 있는 것만 씁니다.

## 3. 열어 두기와 닫기

- 해결했으면 만든 뒤 닫습니다: `gh issue close <번호> --reason completed`.
- 해결 전이면 열어 둡니다. 나중에 해결하면 `## 해결`과 `## 바뀐 파일`을 채우고(`gh issue edit <번호> --body-file`) 닫습니다.
- 면접에 쓸 만한 이야기라면 사용자에게 `story` 라벨을 붙일지 묻습니다. 붙이면 `write-story` 스킬로 초안을 쓸 수 있습니다.

## 4. 로그에 처리됨 표시

Issue에 담은 실패의 `id`를 표시합니다. 표시한 실패는 `list`와 Stop hook 안내에서 빠집니다.

```bash
bash .claude/hooks/run-python.sh .claude/hooks/failure_log.py mark <id> [<id>...] --issue <번호>
```

마지막에 Issue 링크와 처리한 실패 수를 사용자에게 알립니다.
