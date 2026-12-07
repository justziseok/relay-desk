"""개발 중 실패를 .claude/logs/failures.jsonl에 남기고, 기록을 Issue로 옮기도록 안내합니다.

hook으로 부르는 하위 명령은 stdin으로 이벤트 JSON을 받습니다.
  record      PostToolUseFailure: 실패 한 건을 한 줄로 남깁니다. 아무것도 출력하지 않습니다.
  remind      Stop: 이 세션에 처리하지 않은 실패가 있으면 세션당 한 번 /record-issue를 안내합니다.
  precompact  PreCompact: 압축 요약에 devlog 재료와 /devlog 안내를 남기라는 지시를 출력합니다.

record-issue 스킬이 부르는 하위 명령입니다.
  list [--session ID] [--all]   처리하지 않은 실패(--all이면 전부)를 JSON 한 줄씩 출력합니다.
  mark ID... --issue N          실패를 Issue N으로 옮겼다고 표시합니다.
  mark ID... --dismiss          배울 것이 없는 실패를 Issue로 만들지 않고 넘깁니다.

로그에는 메시지·파일 원문을 남기지 않습니다. 명령과 오류는 첫 줄만 자르고 시크릿 모양의 값을 가립니다.
"""

import argparse
import json
import os
import re
import sys
import uuid
from datetime import datetime, timedelta, timezone

LOG_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "logs")
FAILURES = os.path.join(LOG_DIR, "failures.jsonl")
REMINDED = os.path.join(LOG_DIR, "reminded-sessions.txt")
KST = timezone(timedelta(hours=9))
TARGET_LIMIT = 160
ERROR_LIMIT = 200
EXIT_CODE_LINE = re.compile(r"Exit code \d+")

SECRET_NAME = r"[A-Za-z0-9_-]*(?:key|token|secret|pass(?:word|wd)?|credential|authorization)[A-Za-z0-9_-]*"
SECRET_PATTERNS = [
    # https://user:pass@host
    (re.compile(r"(://)[^/\s:@]+:[^/\s@]+@"), r"\1***@"),
    # Authorization: Bearer xxx
    (re.compile(r"(?i)\b(bearer|basic)\s+\S+"), r"\1 ***"),
    # API_KEY=x, access_token=x, "password":"x", password: x, --token=x
    (
        re.compile(rf"(?i)(?<![A-Za-z0-9])({SECRET_NAME})(\"?\s*[:=]\s*\"?)[^\s\"',&]+"),
        r"\1\2***",
    ),
    # --token x, token x
    (re.compile(r"(?i)(?<![A-Za-z0-9])(-{0,2}(?:token|password|passwd|secret|authorization))(\s+)\S+"), r"\1\2***"),
    # mysql -pSECRET
    (re.compile(r"(?<!\S)-p\S+"), "-p***"),
    (
        re.compile(
            r"\b(?:sk-[A-Za-z0-9_-]{8,}|gh[pousr]_[A-Za-z0-9]{10,}|github_pat_\w{10,}"
            r"|AKIA[0-9A-Z]{16}|AIza[0-9A-Za-z_-]{20,}|gsk_[A-Za-z0-9]{10,}|xox[abprs]-[A-Za-z0-9-]{10,})"
        ),
        "***",
    ),
]


def mask(text):
    for pattern, replacement in SECRET_PATTERNS:
        text = pattern.sub(replacement, text)
    return text


def summarize(text, limit):
    """첫 번째 내용 있는 줄만 남기고 시크릿을 가린 뒤 자릅니다.

    Bash 실패는 첫 줄이 `Exit code N`뿐이라, 그 경우 다음 줄을 붙여 원인이 보이게 합니다.
    """
    lines = [line.strip() for line in str(text).splitlines() if line.strip()]
    first = lines[0] if lines else ""
    if EXIT_CODE_LINE.fullmatch(first) and len(lines) > 1:
        first = f"{first} · {lines[1]}"
    first = mask(first)
    return first if len(first) <= limit else first[: limit - 1] + "…"


def target_of(tool_name, tool_input):
    """무엇을 하다 실패했는지. Bash는 명령, 파일 도구는 경로만 남기고 내용은 남기지 않습니다."""
    if tool_name == "Bash":
        return summarize(tool_input.get("command", ""), TARGET_LIMIT)
    for key in ("file_path", "notebook_path", "path", "url"):
        if tool_input.get(key):
            return summarize(tool_input[key], TARGET_LIMIT)
    return ""


def read_failures():
    if not os.path.exists(FAILURES):
        return []
    entries = []
    with open(FAILURES, encoding="utf-8", errors="replace") as lines:
        for number, line in enumerate(lines, 1):
            if not line.strip():
                continue
            try:
                entries.append(json.loads(line))
            except ValueError:
                print(f"failures.jsonl {number}번째 줄을 읽을 수 없어 건너뜁니다", file=sys.stderr)
    return entries


def write_failures(entries):
    with open(FAILURES, "w", encoding="utf-8") as out:
        for entry in entries:
            out.write(json.dumps(entry, ensure_ascii=False) + "\n")


def record(event):
    if event.get("is_interrupt"):
        return
    tool_name = event.get("tool_name", "")
    entry = {
        "id": event.get("tool_use_id") or uuid.uuid4().hex,
        "at": datetime.now(KST).isoformat(timespec="seconds"),
        "session_id": event.get("session_id", ""),
        "tool": tool_name,
        "target": target_of(tool_name, event.get("tool_input") or {}),
        "error": summarize(event.get("error", ""), ERROR_LIMIT),
        "status": "open",
    }
    os.makedirs(LOG_DIR, exist_ok=True)
    with open(FAILURES, "a", encoding="utf-8") as out:
        out.write(json.dumps(entry, ensure_ascii=False) + "\n")


def reminded_sessions():
    if not os.path.exists(REMINDED):
        return set()
    with open(REMINDED, encoding="utf-8") as lines:
        return {line.strip() for line in lines if line.strip()}


def remind(event):
    session = event.get("session_id", "")
    if event.get("stop_hook_active") or not session or session in reminded_sessions():
        return
    open_count = sum(1 for f in read_failures() if f["session_id"] == session and f["status"] == "open")
    if open_count == 0:
        return
    os.makedirs(LOG_DIR, exist_ok=True)
    with open(REMINDED, "a", encoding="utf-8") as out:
        out.write(session + "\n")
    print(json.dumps({
        "decision": "block",
        "reason": (
            f"이번 세션에 Issue로 옮기지 않은 실패가 {open_count}건 .claude/logs/failures.jsonl에 있습니다. "
            "다른 작업은 하지 말고, 사용자에게 \"/record-issue로 기록할까요?\"라고 한 줄로 안내한 뒤 멈추세요. "
            "이 안내는 세션에 한 번만 나옵니다."
        ),
    }))


PRECOMPACT_INSTRUCTIONS = """\
요약에 다음을 빠짐없이 남겨라. 압축 뒤 /devlog가 이 요약만 보고 개발일지를 쓴다.
- 이번 세션의 목표
- 한 일과 그 PR·Issue 번호
- 막힌 것과 아직 풀리지 않은 실패
- AI가 만든 결과물에서 테스트·리뷰·실행으로 찾아 고친 것(무엇이 틀렸고, 어떻게 찾았고, 어떻게 고쳤는지)
- 다음 할 일
요약 끝에 이 문장을 그대로 넣어 압축 뒤 첫 응답에서 사용자에게 전하게 하라:
"대화가 압축되었습니다. 이번 세션 기록을 남기려면 /devlog로 기록하세요."
"""


def precompact(_event):
    sys.stdout.write(PRECOMPACT_INSTRUCTIONS)


def list_failures(session, include_all):
    for entry in read_failures():
        if session and entry["session_id"] != session:
            continue
        if include_all or entry["status"] == "open":
            print(json.dumps(entry, ensure_ascii=False))


def mark(ids, issue):
    """issue가 None이면 Issue로 만들지 않고 넘긴(dismissed) 실패로 표시합니다."""
    wanted = set(ids)
    entries = read_failures()
    found = set()
    for entry in entries:
        if entry["id"] in wanted:
            if issue is None:
                entry["status"] = "dismissed"
            else:
                entry["status"] = "recorded"
                entry["issue"] = issue
            found.add(entry["id"])
    write_failures(entries)
    missing = wanted - found
    if missing:
        print("로그에 없는 ID: " + ", ".join(sorted(missing)), file=sys.stderr)
        return 1
    return 0


HOOKS = {"record": record, "remind": remind, "precompact": precompact}


def main(argv):
    for stream in (sys.stdout, sys.stderr):
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(encoding="utf-8")
    if argv and argv[0] in HOOKS:
        # Windows에서 파이프 stdin은 cp949로 열리므로 바이트를 UTF-8로 직접 읽습니다.
        try:
            event = json.loads(sys.stdin.buffer.read().decode("utf-8", errors="replace"))
        except ValueError:
            return 0
        HOOKS[argv[0]](event)
        return 0

    parser = argparse.ArgumentParser(prog="failure_log.py")
    commands = parser.add_subparsers(dest="command", required=True)
    listing = commands.add_parser("list")
    listing.add_argument("--session")
    listing.add_argument("--all", action="store_true")
    marking = commands.add_parser("mark")
    marking.add_argument("ids", nargs="+")
    target = marking.add_mutually_exclusive_group(required=True)
    target.add_argument("--issue", type=int)
    target.add_argument("--dismiss", action="store_true", help="Issue로 만들지 않고 넘김")
    args = parser.parse_args(argv)
    if args.command == "list":
        list_failures(args.session, args.all)
        return 0
    return mark(args.ids, args.issue)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
