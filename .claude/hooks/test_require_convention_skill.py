"""require_convention_skill.py 검사. 실행: python3 .claude/hooks/test_require_convention_skill.py"""

import json
import os
import subprocess
import sys
import tempfile

HOOK = os.path.join(os.path.dirname(os.path.abspath(__file__)), "require_convention_skill.py")
SKILL_USE = '{"type":"tool_use","name":"Skill","input":{"skill":"%s"}}'
READ_SKILL = '{"name":"Read","input":{"file_path":"%s"}}'


def run(event, project):
    result = subprocess.run(
        [sys.executable, HOOK],
        input=event if isinstance(event, str) else json.dumps(event),
        capture_output=True,
        text=True,
        encoding="utf-8",
        env={**os.environ, "CLAUDE_PROJECT_DIR": project, "PYTHONIOENCODING": "utf-8"},
    )
    return result.returncode, result.stderr


def transcript(directory, name, *lines):
    path = os.path.join(directory, name)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(['{"type":"user","message":"hi"}', *lines]) + "\n")
    return path


def edit(project, relative, transcript_path, **extra):
    return {
        "tool_name": "Edit",
        "tool_input": {"file_path": os.path.join(project, relative)},
        "transcript_path": transcript_path,
        "cwd": project,
        **extra,
    }


def main():
    checks = 0

    def check(condition, detail=None):
        nonlocal checks
        assert condition, detail
        checks += 1

    with tempfile.TemporaryDirectory() as root:
        project = os.path.join(root, "relay-desk")
        os.makedirs(project)
        empty = transcript(root, "empty.jsonl")
        with_backend = transcript(root, "backend.jsonl", SKILL_USE % "backend-architecture")
        with_web_read = transcript(
            root, "web.jsonl", READ_SKILL % "/x/.claude/skills/web-code-standards/SKILL.md"
        )
        with_web_read_windows = transcript(
            root, "web-win.jsonl",
            READ_SKILL % "C:\\\\x\\\\.claude\\\\skills\\\\web-code-standards\\\\SKILL.md",
        )
        with_web_command = transcript(
            root, "web-cmd.jsonl", '{"content":"<command-name>/web-code-standards</command-name>"}'
        )

        code, err = run(edit(project, "backend/src/main/java/A.java", empty), project)
        check(code == 2 and "backend-architecture" in err, (code, err))
        check(run(edit(project, "backend/src/main/java/A.java", with_backend), project)[0] == 0)

        code, err = run(edit(project, "web/src/A.tsx", with_backend), project)
        check(code == 2 and "web-code-standards" in err, (code, err))
        check(run(edit(project, "web/src/A.tsx", with_web_read), project)[0] == 0)
        check(run(edit(project, "web/src/A.tsx", with_web_read_windows), project)[0] == 0)
        check(run(edit(project, "web/src/A.tsx", with_web_command), project)[0] == 0)

        mention_only = transcript(
            root, "mention.jsonl", '{"type":"text","text":"see .claude/skills/web-code-standards/SKILL.md"}'
        )
        check(run(edit(project, "web/src/A.tsx", mention_only), project)[0] == 2)
        edited_only = transcript(
            root, "edited.jsonl", '{"name":"Edit","input":{"file_path":"/x/.claude/skills/web-code-standards/SKILL.md"}}'
        )
        check(run(edit(project, "web/src/A.tsx", edited_only), project)[0] == 2)

        # 예전 앱 폴더나 레포 밖, 다른 최상위 폴더는 검사하지 않습니다
        check(run(edit(project, "app/src/A.tsx", empty), project)[0] == 0)
        check(run(edit(project, "CLAUDE.md", empty), project)[0] == 0)
        check(run(edit(project, "docs/service-overview.md", empty), project)[0] == 0)
        check(run(edit(project, "../elsewhere/backend/A.java", empty), project)[0] == 0)
        check(run(edit(project, "backend/A.java", os.path.join(root, "missing.jsonl")), project)[0] == 0)
        check(run("not json", project)[0] == 0)

        notebook = {"tool_name": "NotebookEdit", "tool_input": {"notebook_path": os.path.join(project, "web/n.ipynb")},
                    "transcript_path": empty, "cwd": project}
        check(run(notebook, project)[0] == 2)

        # 서브에이전트는 메인 세션이 아니라 자기 기록에서 스킬을 읽었는지 봅니다
        main_path = transcript(root, "session.jsonl", SKILL_USE % "backend-architecture")
        transcript(root, "session/subagents/agent-sub1.jsonl")
        transcript(root, "session/subagents/agent-sub2.jsonl", SKILL_USE % "backend-architecture")
        check(run(edit(project, "backend/A.java", main_path, agent_id="sub1"), project)[0] == 2)
        check(run(edit(project, "backend/A.java", main_path, agent_id="sub2"), project)[0] == 0)

    print(f"require_convention_skill: {checks} checks passed")


if __name__ == "__main__":
    main()
