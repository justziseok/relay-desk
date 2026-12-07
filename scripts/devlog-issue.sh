#!/usr/bin/env bash
# 그날(KST)의 devlog Issue "개발일지 YYYY-MM-DD" 번호를 출력합니다. 없으면 만듭니다.
# 실행: scripts/devlog-issue.sh [--find] [YYYY-MM-DD]   (날짜 생략 시 KST 오늘)
#   --find  만들지 않고 찾기만 합니다. 없으면 아무것도 출력하지 않습니다.
# devlog 스킬과 devlog 워크플로가 함께 씁니다.
set -euo pipefail

find_only=false
day=""
for arg in "$@"; do
  case "$arg" in
    --find) find_only=true ;;
    *) day="$arg" ;;
  esac
done
day="${day:-$(TZ=KST-9 date +%F)}"
[[ "$day" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]] || { echo "날짜는 YYYY-MM-DD 형식입니다: $day" >&2; exit 1; }
title="개발일지 $day"
exact="map(select(.title == \"$title\")) | .[0].number // empty"

# 검색은 오래된 Issue도 찾고, 최근 목록은 검색 색인에 아직 없는 방금 만든 Issue를 찾습니다.
number=$(gh issue list --label devlog --state all --search "\"$title\" in:title" --json number,title --jq "$exact")
if [[ -z "$number" ]]; then
  number=$(gh issue list --label devlog --state all --limit 30 --json number,title --jq "$exact")
fi

if [[ -z "$number" ]] && ! $find_only; then
  url=$(gh issue create --title "$title" --label devlog \
    --body "본문 표는 devlog-daily 워크플로가 다음 날 00:10 KST에 채우고 이 Issue를 닫습니다. 세션 기록은 댓글로 남깁니다(닫힌 뒤에도 가능).")
  number="${url##*/}"
fi
[[ -n "$number" ]] && echo "$number"
exit 0
