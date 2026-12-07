# relay-desk

직원이 외부 LLM을 안전하게, 정해진 예산 안에서 쓰도록 중간에서 관리하는 사내 AI 게이트웨이입니다. 1인 포트폴리오 프로젝트이고, 기능 ID(F-xx)와 화면 ID(S-xx)는 [docs/service-overview.md](docs/service-overview.md)를, 실험과 장애 훈련은 [docs/verification-plan.md](docs/verification-plan.md)를 따릅니다.

응답, 커밋 메시지, PR·Issue 본문, 코드 리뷰는 한국어로 쓴다. 코드 식별자와 명령어는 원문 그대로 둔다.

## 레포 구조

```
backend/     Java 21, Spring Boot, Spring Security, JPA, MySQL, Redis
web/         Vite, React, TypeScript, TanStack Query
docs/        서비스 개요, 검증 계획, ADR, 실험·장애 기록
scripts/     레포 운영 스크립트(라벨 설정 등)
.github/     PR·Issue 템플릿, 릴리스 노트 설정, 워크플로
.claude/     스킬, 컨벤션 강제 hook, 팀 공유 설정
```

## 작업 전에 읽을 스킬

| 고치는 곳 | 먼저 읽을 스킬 |
| --- | --- |
| `backend/` | `backend-architecture` |
| `web/` | `web-code-standards` |
| 브랜치를 따거나 작업을 끝맺을 때 | `branch-workflow` |

- 새로 만들기, 수정, 버그 수정, 리팩터링 모두 해당합니다. 작은 수정도 예외가 아닙니다.
- pstack과 함께 쓸 때는 각 스킬의 "pstack과 함께 쓰기"를 따릅니다.
- 변경을 마치면 `backend/`는 `./gradlew test`, `web/`은 타입 검사와 ESLint를 실행합니다.

## 작업 규칙

- 모든 작업은 Issue에서 시작해 `dev`를 대상으로 한 PR로 끝납니다. 브랜치 이름과 끝맺는 방식은 `branch-workflow` 스킬을 따릅니다.
- 병합은 사람이 합니다. AI는 PR을 열기까지만 하고 병합하지 않습니다.
- 커밋 메시지와 PR 제목은 `type: 한국어 요약` 형식입니다. type은 `feat`, `fix`, `docs`, `chore`, `refactor`, `test`입니다(예: `chore: .gitignore 추가`).
- 규칙이나 스택을 바꾸면 type:decision Issue를 남깁니다.

## 기록

- 실패를 해결하면 `/record-issue`로 type:trouble Issue를 남깁니다. 실패는 PostToolUseFailure hook이 `.claude/logs/failures.jsonl`(gitignore)에 모읍니다.
- 세션을 마칠 때는 `/devlog`로 그날 devlog Issue에 세션 기록을 댓글로 남깁니다. 그 Issue는 다음 날 00:10 KST에 `devlog-daily` 워크플로가 표를 채우고 닫으며, 닫힌 뒤에도 댓글은 달 수 있습니다.
- 면접에 쓸 만한 trouble Issue에는 `story` 라벨을 붙이고 `/write-story`로 초안을 씁니다.

## PR과 리뷰

- PR 본문은 [.github/PULL_REQUEST_TEMPLATE.md](.github/PULL_REQUEST_TEMPLATE.md)를 따릅니다. "AI 검증" 항목은 비워 두지 않습니다. AI가 만든 결과물에서 테스트, 리뷰, 실행으로 찾아 고친 것을 "무엇이 틀렸고, 어떻게 찾았고, 어떻게 고쳤는지" 한 줄씩 적고, 없으면 "없음"과 확인한 방법을 적습니다. 고친 것이 있으면 `ai-caught` 라벨을 붙입니다.
- 리뷰할 때는 고친 곳에 맞는 스킬의 리뷰 체크리스트를 적용합니다. `backend/`는 `backend-architecture`의 "리뷰 체크리스트", `web/`은 `web-code-standards`의 3, 6, 14장 체크리스트입니다.
- 테스트 결과는 실제 실행 출력에서 가져옵니다. 실행하지 않은 검사를 통과했다고 쓰지 않습니다.

## 보안

- API 키와 시크릿은 `.env.local`(로컬)과 GitHub Secrets(CI·배포)에만 둡니다. 커밋, PR, Issue, 채팅에 넣지 않습니다.
- 채팅 메시지와 프롬프트 원문은 로그에 남기지 않습니다. 감사 로그에도 마스킹된 본문과 메타데이터만 저장합니다.
- `.claude/settings.local.json`에는 개인 설정이 들어가므로 커밋하지 않습니다. `.claude/settings.json`은 공유 설정이라 커밋합니다.

## 컨벤션 강제 hook

- `.claude/settings.json`의 PreToolUse hook(`.claude/hooks/require_convention_skill.py`)이 `backend/`나 `web/` 파일을 고치기(Edit, Write, MultiEdit, NotebookEdit) 전에, 그 세션이나 서브에이전트가 해당 스킬을 읽었는지 검사합니다. 읽지 않았으면 수정을 막습니다.
- 막히면 Skill 도구로 안내된 스킬을 불러온 뒤 다시 시도합니다. hook을 끄거나 우회하지 않습니다.
- hook은 `.claude/hooks/run-python.sh`가 실제로 실행되는 Python 3(python3, python, py -3 순서)를 찾아 실행합니다. Python이 없으면 경고만 남기고 건너뜁니다.
- hook을 고치면 `bash .claude/hooks/run-python.sh .claude/hooks/test_require_convention_skill.py`와 `bash .claude/hooks/run-python.sh .claude/hooks/test_failure_log.py`로 검사합니다.
