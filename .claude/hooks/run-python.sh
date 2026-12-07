#!/usr/bin/env bash
# 실제로 실행되는 첫 Python 3로 인자와 stdin을 그대로 넘깁니다.
# Windows Store의 가짜 python3처럼 PATH에는 있지만 실행이 실패하는 후보는 건너뜁니다.

for candidate in "python3" "python" "py -3"; do
  # shellcheck disable=SC2086
  if $candidate -c "import sys; sys.exit(0)" >/dev/null 2>&1 </dev/null; then
    # shellcheck disable=SC2086
    exec $candidate "$@"
  fi
done

echo "Python 3를 찾을 수 없어 컨벤션 hook을 건너뜁니다" >&2
exit 0
