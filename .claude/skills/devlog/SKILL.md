---
name: devlog
description: 이번 세션의 목표, 한 일(PR·Issue 번호), 막힌 것, AI 검증 사례, 다음 할 일을 오늘(KST) devlog Issue "개발일지 YYYY-MM-DD"에 댓글로 남깁니다. 그날 Issue가 없으면 만듭니다. 사용자가 /devlog를 부를 때, 세션을 마칠 때, 자동 압축(autocompact) 전이나 압축 뒤 안내를 받았을 때 사용합니다.
---

# devlog

세션 하나를 댓글 하나로 남깁니다. Issue 본문은 `devlog-daily` 워크플로가 다음 날 00:10 KST에 덮어쓰고 Issue를 닫으므로 본문은 고치지 않습니다. 닫힌 Issue에도 댓글은 그대로 남깁니다. 다시 열지 않습니다.

## 1. 재료 모으기

- 대화(압축됐으면 압축 요약)에서 목표, 한 일, 막힌 것, AI 검증 사례, 다음 할 일을 찾습니다.
- 번호는 확인해서 씁니다: `gh pr list --author @me --state all --limit 10`, `gh issue list --state all --limit 10`, `git log --oneline -10`.
- 처리하지 않은 실패: `bash .claude/hooks/run-python.sh .claude/hooks/failure_log.py list`. 남길 만한 것이 있으면 "막힌 것"에 적고 `/record-issue`를 권합니다.

## 2. 오늘 Issue 찾기

```bash
number=$(bash scripts/devlog-issue.sh)   # KST 오늘. 없으면 만들고 번호를 출력합니다
```

## 3. 댓글 남기기

`gh issue comment "$number" --body-file <파일>`

```markdown
### 세션 기록 HH:MM KST

**목표**
한두 문장.

**한 일**
- 무엇을 했는지 — #PR, #Issue

**막힌 것**
- 무엇이 막혔고 지금 어떤 상태인지 — trouble Issue가 있으면 #번호. 없으면 "없음"

**AI 검증**
- AI가 만든 결과물에서 테스트·리뷰·실행으로 찾아 고친 것: 무엇이 틀렸고 / 어떻게 찾았고 / 어떻게 고쳤는지. 없으면 "없음"

**다음 할 일**
- [ ] 다음 세션에서 이어갈 것
```

- 시각은 `TZ=KST-9 date +%H:%M`으로 구합니다. Windows Git Bash는 `Asia/Seoul`을 모릅니다.
- 채팅·프롬프트 원문, 시크릿은 쓰지 않습니다. 수치는 실제 출력에 있던 것만 씁니다.
- 세션 중간에 다시 부르면 새 댓글을 하나 더 남깁니다. 지난 댓글은 고치지 않습니다.

마지막에 댓글 링크를 사용자에게 알립니다.
