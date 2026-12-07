#!/usr/bin/env bash
# 그날(KST)의 devlog Issue "개발일지 YYYY-MM-DD" 번호를 출력합니다. 없으면 만듭니다.
# 실행: scripts/devlog-issue.sh [YYYY-MM-DD]   (생략하면 KST 오늘)
# devlog 스킬과 devlog-daily 워크플로가 함께 씁니다.
set -euo pipefail

day="${1:-$(TZ=KST-9 date +%F)}"
[[ "$day" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]] || { echo "날짜는 YYYY-MM-DD 형식입니다: $day" >&2; exit 1; }
title="개발일지 $day"

# 검색 색인은 방금 만든 Issue를 늦게 반영하므로 search가 아니라 목록에서 제목을 찾습니다.
number=$(gh issue list --label devlog --state all --limit 100 --json number,title \
  --jq "map(select(.title == \"$title\")) | .[0].number // empty")

if [[ -z "$number" ]]; then
  url=$(gh issue create --title "$title" --label devlog \
    --body "본문 표는 devlog-daily 워크플로가 매일 23:50 KST에 갱신합니다. 세션 기록은 댓글로 남깁니다.")
  number="${url##*/}"
fi
echo "$number"
