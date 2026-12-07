#!/usr/bin/env bash
# 레포 라벨을 만들거나, 이미 있으면 색과 설명을 갱신합니다.
# 실행: scripts/setup-labels.sh [owner/repo]   (생략하면 현재 디렉터리의 레포)
set -euo pipefail

repo_args=()
if [[ $# -gt 0 ]]; then
  repo_args=(--repo "$1")
fi

labels=(
  "type:feat|1d76db|새 기능"
  "type:fix|d73a4a|버그 수정"
  "type:docs|0075ca|문서"
  "type:chore|cfd3d7|설정, 빌드, 레포 관리"
  "type:refactor|a2eeef|동작을 바꾸지 않는 구조 개선"
  "type:decision|5319e7|규칙, 구조, 스택 결정(ADR)"
  "type:test|bfd4f2|테스트, 실험"
  "area:backend|0e8a16|backend/"
  "area:web|fbca04|web/"
  "area:infra|c5def5|배포, CI, 인프라"
  "ai-caught|b60205|AI 결과물에서 테스트·리뷰·실행으로 잘못을 찾아 고침"
  "type:trouble|e99695|개발 중 겪은 실패와 해결 기록(/record-issue)"
  "devlog|fef2c0|개발일지와 주간 회고"
  "story|7057ff|면접 스토리로 쓸 만한 기록(/write-story)"
)

for entry in "${labels[@]}"; do
  IFS='|' read -r name color description <<<"$entry"
  gh label create "$name" --color "$color" --description "$description" --force "${repo_args[@]}"
done
