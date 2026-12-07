"""failure_log.py 검사. 실행: bash .claude/hooks/run-python.sh .claude/hooks/test_failure_log.py"""

import json
import os
import shutil
import subprocess
import sys
import tempfile

SOURCE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "failure_log.py")


class Project:
    """임시 프로젝트의 .claude/hooks/에 스크립트를 복사해, 로그가 그 옆 .claude/logs/에 쌓이게 합니다."""

    def __init__(self, root):
        hooks = os.path.join(root, ".claude", "hooks")
        os.makedirs(hooks)
        self.script = shutil.copy(SOURCE, hooks)
        self.failures = os.path.join(root, ".claude", "logs", "failures.jsonl")

    def run(self, *args, event=None):
        stdin = event if isinstance(event, str) or event is None else json.dumps(event)
        result = subprocess.run(
            [sys.executable, self.script, *args],
            input=stdin or "",
            capture_output=True,
            text=True,
            encoding="utf-8",
            env={**os.environ, "PYTHONIOENCODING": "utf-8"},
        )
        return result.returncode, result.stdout, result.stderr

    def entries(self):
        with open(self.failures, encoding="utf-8") as lines:
            return [json.loads(line) for line in lines]


def failure(session, tool_use_id, tool_name="Bash", tool_input=None, error="boom", **extra):
    return {
        "hook_event_name": "PostToolUseFailure",
        "session_id": session,
        "tool_use_id": tool_use_id,
        "tool_name": tool_name,
        "tool_input": tool_input if tool_input is not None else {"command": "./gradlew test"},
        "error": error,
        **extra,
    }


def stop(session, **extra):
    return {"hook_event_name": "Stop", "session_id": session, "stop_hook_active": False, **extra}


def main():
    checks = 0

    def check(condition, detail=None):
        nonlocal checks
        assert condition, detail
        checks += 1

    with tempfile.TemporaryDirectory() as root:
        project = Project(root)

        # record: 한 줄에 도구, 대상, 시각(KST), 세션, 오류 첫 줄을 남기고 아무것도 출력하지 않습니다
        code, out, err = project.run("record", event=failure(
            "s1", "t1", error="\n  Task :test FAILED\n  at FooTest.java:42\n"))
        check((code, out, err) == (0, "", ""), (code, out, err))
        [entry] = project.entries()
        check(entry["id"] == "t1" and entry["session_id"] == "s1" and entry["status"] == "open", entry)
        check(entry["tool"] == "Bash" and entry["target"] == "./gradlew test", entry)
        check(entry["error"] == "Task :test FAILED", entry)
        check(entry["at"].endswith("+09:00"), entry["at"])

        # Bash 실패의 `Exit code N` 줄에는 원인이 담긴 다음 줄을 붙입니다
        project.run("record", event=failure(
            "s0", "t0", error="Exit code 2\nls: cannot access '/x': No such file or directory\nmore"))
        check(project.entries()[-1]["error"] == "Exit code 2 · ls: cannot access '/x': No such file or directory",
              project.entries()[-1])

        # 파일 도구는 경로만 남기고 내용은 남기지 않습니다
        project.run("record", event=failure(
            "s1", "t2", "Write", {"file_path": "/p/a.md", "content": "채팅 원문 비밀"}, "denied"))
        written = project.entries()[-1]
        check(written["target"] == "/p/a.md" and "원문" not in json.dumps(written, ensure_ascii=False), written)
        project.run("record", event=failure("s1", "t3", "mcp__x__send", {"text": "메시지 원문"}, "fail"))
        check(project.entries()[-1]["target"] == "", project.entries()[-1])

        # 시크릿 모양의 값은 가립니다
        secrets = [
            ("curl -H 'Authorization: Bearer abc.def' https://x", "abc.def"),
            ("GEMINI_API_KEY=AIzaSyA1234567890abcdefghij ./run", "AIzaSyA1234567890"),
            ("gh auth login --with-token ghp_abcdefghij1234567890", "ghp_abcdefghij"),
            ("mysql -u root --password=hunter2", "hunter2"),
            ("git clone https://user:s3cret@github.com/a/b", "s3cret"),
            ("echo sk-ant-api03-abcdefghijk", "sk-ant-api03"),
        ]
        for index, (command, secret) in enumerate(secrets):
            project.run("record", event=failure("s2", f"secret{index}", tool_input={"command": command},
                                                error=f"failed: {command}"))
            logged = json.dumps(project.entries()[-1])
            check(secret not in logged, logged)

        # 긴 명령과 오류는 자릅니다
        project.run("record", event=failure("s2", "long", tool_input={"command": "x" * 500}, error="y" * 500))
        check(len(project.entries()[-1]["target"]) <= 160 and len(project.entries()[-1]["error"]) <= 200)

        # 사용자가 중단한 호출은 실패로 남기지 않습니다
        before = len(project.entries())
        project.run("record", event=failure("s2", "int", is_interrupt=True))
        check(len(project.entries()) == before)
        check(project.run("record", event="not json")[0] == 0)

        # remind: 처리하지 않은 실패가 있으면 Claude가 멈추기 전에 한 번 안내하게 합니다
        code, out, _ = project.run("remind", event=stop("s1"))
        decision = json.loads(out)
        check(code == 0 and decision["decision"] == "block", out)
        check("/record-issue" in decision["reason"] and "3건" in decision["reason"], decision)
        # 같은 세션에서는 다시 막지 않습니다
        check(project.run("remind", event=stop("s1"))[1] == "")
        # stop hook으로 이어진 응답에서도 막지 않습니다
        check(project.run("remind", event=stop("s2", stop_hook_active=True))[1] == "")
        # 실패가 없는 세션은 조용히 끝납니다
        check(project.run("remind", event=stop("s3"))[1] == "")

        # list와 mark: Issue로 옮긴 실패는 open 목록에서 빠지고, 다음 세션의 안내 대상도 아닙니다
        code, out, _ = project.run("list", "--session", "s1")
        check(code == 0 and [json.loads(l)["id"] for l in out.splitlines()] == ["t1", "t2", "t3"], out)
        check(project.run("mark", "t1", "t2", "t3", "--issue", "31")[0] == 0)
        check(project.run("list", "--session", "s1")[1] == "")
        recorded = [e for e in project.entries() if e["session_id"] == "s1"]
        check(all(e["status"] == "recorded" and e["issue"] == 31 for e in recorded), recorded)
        _, out, _ = project.run("list", "--session", "s1", "--all")
        check(len(out.splitlines()) == 3, out)
        code, _, err = project.run("mark", "nope", "--issue", "31")
        check(code == 1 and "nope" in err, err)

        project.run("mark", *[f"secret{i}" for i in range(len(secrets))], "long", "--issue", "32")
        check(project.run("remind", event=stop("s2"))[1] == "")

        # precompact: 요약 지시에 devlog 재료와 /devlog 안내를 담습니다
        code, out, _ = project.run("precompact", event={"hook_event_name": "PreCompact", "trigger": "auto"})
        check(code == 0 and "/devlog" in out and "PR·Issue" in out, out)

    print(f"failure_log: {checks} checks passed")


if __name__ == "__main__":
    main()
