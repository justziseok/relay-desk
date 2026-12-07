---
name: write-story
description: story 라벨이 붙은 type:trouble Issue나 ai-caught PR에서 면접 스토리 초안을 docs/stories/<번호>-<주제>.md로 쓰고 dev로 PR을 엽니다. 상황, 문제, 판단, 행동, 결과(수치), 배운 점 순서로 쓰고, 수치는 Issue·PR·결과 파일에 있는 것만 씁니다. 사용자가 /write-story <번호>를 부르거나 기록을 면접 이야기로 정리해 달라고 할 때 사용합니다.
---

# write-story

## 1. 대상 확인

```bash
gh issue view <번호> --json number,title,body,labels,state,comments,closedAt
gh pr view <번호> --json number,title,body,labels,state,comments,reviews,files,mergedAt
```

- 대상은 `story` 라벨이 붙은 `type:trouble` Issue, 또는 `ai-caught` 라벨이 붙은 PR입니다. 아니면 멈추고 사용자에게 라벨을 붙일지 묻습니다.
- 연결된 PR·Issue(`Closes #`, `#번호`)와 그 결과 파일(docs/ 아래 실험·장애 기록, 테스트 출력)도 읽습니다.
- `docs/stories/`에 같은 번호의 파일이 있으면 새로 쓰지 않고 그 파일을 고칩니다.

## 2. 브랜치

`branch-workflow` 스킬을 따릅니다. 최신 `origin/dev`에서 `docs/<번호>-story-<주제>` 브랜치를 땁니다. `<주제>`는 영어 kebab-case 두세 단어입니다(예: `outbox-multi-handler`).

## 3. 초안

`docs/stories/<번호>-<주제>.md`

```markdown
---
status: draft
source: #<번호>
related: [#PR, #Issue]
---

# <한 줄 제목>

## 상황
어떤 서비스의 어떤 부분을 만들고 있었는지. relay-desk가 무엇인지 한 문장.

## 문제
무엇이 잘못됐고 왜 중요한지. 증상과 영향.

## 판단
고려한 선택지와 고른 이유. 버린 선택지도 한 줄씩.

## 행동
실제로 한 일. 코드·테스트·문서 변경을 PR 번호와 함께.

## 결과
수치는 출처와 함께: "p95 820ms → 310ms (#24 PR 본문의 k6 출력)". 출처에 수치가 없으면 "측정한 수치 없음"이라고 쓰고 만들지 않습니다.

## 배운 점
다음에 다르게 할 것, 규칙이나 스킬로 남긴 것.
```

- `status: draft`는 사람이 다듬기 전까지 바꾸지 않습니다.
- Issue·PR·결과 파일에 없는 사실, 수치, 인물 반응을 만들지 않습니다. 추정은 "추정"이라고 씁니다.
- 채팅·프롬프트 원문, 시크릿, 개인정보는 쓰지 않습니다.
- 면접에서 2~3분에 말할 길이(1,000자 안팎)를 넘기지 않습니다.

## 4. PR

`docs: <주제> 면접 스토리 초안` 제목으로 `gh pr create --base dev`를 엽니다. 본문은 PR 템플릿을 따르고, 대상 Issue를 닫지 않도록 `Closes` 대신 `Refs #<번호>`를 씁니다. "AI 검증"에는 초안의 수치와 사실을 출처와 대조한 결과를 적습니다. 병합은 사람이 합니다.
