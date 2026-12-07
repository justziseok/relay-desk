#!/usr/bin/env bash
# 날짜(KST)가 속한 ISO 주(월~일)의 "개발일지 YYYY-MM-DD" Issue 본문과 댓글을 devlog-week.md로 모읍니다.
# 공개 레포이므로 레포 소유자·멤버·협업자가 단 댓글만 모읍니다(회고 프롬프트에 외부 입력이 섞이지 않게).
# 실행: scripts/devlog-weekly-collect.sh [YYYY-MM-DD]
# stdout에 GITHUB_OUTPUT 형식으로 week=YYYY-Www, count=모은 Issue 수를 씁니다.
set -euo pipefail

day="${1:-$(TZ=KST-9 date +%F)}"
[[ "$day" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]] || { echo "날짜는 YYYY-MM-DD 형식입니다: $day" >&2; exit 1; }
week=$(date -d "$day" +%G-W%V)
monday=$(date -d "$day - $(( $(date -d "$day" +%u) - 1 )) days" +%F)
script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
trusted='select(.authorAssociation == "OWNER" or .authorAssociation == "MEMBER" or .authorAssociation == "COLLABORATOR")'

out="devlog-week.md"
echo "# ${week} 개발일지 모음" >"$out"
count=0
for offset in 0 1 2 3 4 5 6; do
  date=$(date -d "$monday + $offset days" +%F)
  number=$("$script_dir/devlog-issue.sh" --find "$date")
  [[ -z "$number" ]] && continue
  count=$((count + 1))
  gh issue view "$number" --json number,title,body,comments \
    --jq "\"\n---\n\n# #\(.number) \(.title)\n\n\(.body)\n\" + ([.comments[] | $trusted | \"\n## 세션 댓글 (\(.createdAt))\n\n\(.body)\n\"] | join(\"\"))" >>"$out"
done

echo "week=$week"
echo "count=$count"
