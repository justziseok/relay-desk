#!/usr/bin/env bash
# KST 하루 동안 머지된 PR, 닫힌 Issue, 새 trouble Issue, ai-caught PR을 표로 모아
# 그날 devlog Issue 본문에 쓰고 Issue를 닫습니다. 본문만 바꾸고 세션 댓글은 건드리지 않습니다.
# 실행: scripts/devlog-daily.sh [YYYY-MM-DD] [--dry-run]   (날짜 생략 시 KST 오늘, --dry-run은 본문만 출력)
set -euo pipefail

day=""
dry_run=false
for arg in "$@"; do
  case "$arg" in
    --dry-run) dry_run=true ;;
    *) day="$arg" ;;
  esac
done
day="${day:-$(TZ=KST-9 date +%F)}"
[[ "$day" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]] || { echo "날짜는 YYYY-MM-DD 형식입니다: $day" >&2; exit 1; }

# 실행 시각이 아니라 KST 하루 [00:00, 24:00)를 범위로 씁니다.
range="${day}T00:00:00+09:00..${day}T23:59:59+09:00"
start=$(date -u -d "${day}T00:00:00+09:00" +%FT%TZ)
end=$(date -u -d "${day}T00:00:00+09:00 + 1 day" +%FT%TZ)

in_day() { echo "(.$1 != null and .$1 >= \"$start\" and .$1 < \"$end\")"; }
cell='(gsub("\\|"; "\\|"))'
labels='([.labels[].name] | join(", "))'
kst_time() { echo "(.$1 | fromdateiso8601 + 32400 | strftime(\"%H:%M\"))"; }

section() {
  local title="$1" columns="$2" rows="$3"
  local count=0
  [[ -n "$rows" ]] && count=$(grep -c '^|' <<<"$rows")
  printf '### %s (%s)\n\n' "$title" "$count"
  if [[ -z "$rows" ]]; then
    echo "없음"
  else
    printf '%s\n' "$columns" "$rows"
  fi
}

merged=$(gh pr list --state merged --search "merged:$range" --limit 200 \
  --json number,title,labels,mergedAt,baseRefName \
  --jq "sort_by(.number) | .[] | select($(in_day mergedAt))
        | \"| #\(.number) | \(.title | $cell) | \($labels) | \(.baseRefName) | \($(kst_time mergedAt)) |\"")

closed=$(gh issue list --state closed --search "closed:$range -label:devlog" --limit 200 \
  --json number,title,labels,closedAt \
  --jq "sort_by(.number) | .[] | select($(in_day closedAt))
        | \"| #\(.number) | \(.title | $cell) | \($labels) | \($(kst_time closedAt)) |\"")

trouble=$(gh issue list --state all --label type:trouble --search "created:$range" --limit 200 \
  --json number,title,state,createdAt \
  --jq "sort_by(.number) | .[] | select($(in_day createdAt))
        | \"| #\(.number) | \(.title | $cell) | \(.state) |\"")

caught=$(gh pr list --state all --label ai-caught --search "updated:>=${day}T00:00:00+09:00" --limit 200 \
  --json number,title,state,createdAt,mergedAt \
  --jq "sort_by(.number) | .[] | select($(in_day createdAt) or $(in_day mergedAt))
        | \"| #\(.number) | \(.title | $cell) | \(.state) |\"")

body=$(cat <<EOF
## ${day} 개발일지

devlog-daily 워크플로가 KST ${day} 00:00~24:00 기준으로 모은 표입니다. 마지막 갱신: $(TZ=KST-9 date '+%F %H:%M') KST.
세션 기록은 댓글에 있습니다. 이 본문은 다시 실행하면 덮어씁니다.

$(section "머지된 PR" "| PR | 제목 | 라벨 | base | 머지(KST) |
| --- | --- | --- | --- | --- |" "$merged")

$(section "닫힌 Issue" "| Issue | 제목 | 라벨 | 닫힘(KST) |
| --- | --- | --- | --- |" "$closed")

$(section "새 trouble Issue" "| Issue | 제목 | 상태 |
| --- | --- | --- |" "$trouble")

$(section "ai-caught PR" "| PR | 제목 | 상태 |
| --- | --- | --- |" "$caught")
EOF
)

if $dry_run; then
  echo "$body"
  exit 0
fi

script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
if [[ -z "$merged$closed$trouble$caught" ]]; then
  # 활동이 없는 날은 Issue를 새로 만들지 않습니다. 세션 댓글로 이미 만들어진 Issue는 갱신합니다.
  number=$("$script_dir/devlog-issue.sh" --find "$day")
  [[ -z "$number" ]] && { echo "$day 활동이 없어 devlog Issue를 만들지 않았습니다."; exit 0; }
else
  number=$("$script_dir/devlog-issue.sh" "$day")
fi
gh issue edit "$number" --body "$body" >/dev/null
# 지난 일지가 열린 Issue 목록에 쌓이지 않게 닫습니다. 닫힌 Issue에도 댓글은 달 수 있습니다.
if [[ "$(gh issue view "$number" --json state --jq .state)" == "OPEN" ]]; then
  gh issue close "$number" --reason completed >/dev/null
fi
echo "devlog Issue #$number 본문을 갱신하고 닫았습니다 ($day)."
