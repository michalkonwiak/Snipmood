"""Check Snipmood's Markdown docs for broken links and plan consistency.

Run from anywhere inside the repository: uv run --project tools check-docs
Exits with status 1 and prints one line per problem if any check fails.
"""

from __future__ import annotations

import argparse
import re
import sys
from collections import Counter
from dataclasses import dataclass, field
from pathlib import Path

TASK_FIELDS = (
    "Status",
    "Priority",
    "Depends on",
    "Objective",
    "Value",
    "Scope",
    "Out of scope",
    "Modules",
    "Guidance",
    "Acceptance criteria",
    "Tests",
    "Security and privacy",
    "Done when",
    "References",
    "Evidence",
)
STATUSES = ("TODO", "IN_PROGRESS", "BLOCKED", "DONE")
ADR_SECTIONS = (
    "Context",
    "Problem",
    "Considered alternatives",
    "Decision",
    "Rationale",
    "Trade-offs",
    "Consequences",
    "Revisit when",
)
REQUIRED_FILES = (
    "AGENTS.md",
    "plan.md",
    "domain.md",
    "README.md",
    "docs/product.md",
    "docs/requirements.md",
    "docs/architecture.md",
    "docs/ux-flows.md",
    "docs/privacy-security.md",
    "docs/testing-strategy.md",
    "docs/ai-ml-strategy.md",
    "docs/performance.md",
    "docs/legal-compliance.md",
    "docs/open-source.md",
    "docs/assumptions-and-risks.md",
    "docs/research-and-sources.md",
    "docs/adr/0001-technology-stack.md",
    "docs/adr/0002-offline-first-architecture.md",
    "docs/adr/0003-image-processing-pipeline.md",
    "docs/adr/0004-privacy-and-data-lifecycle.md",
    "docs/adr/0005-local-ai-strategy.md",
)
BANNED_CHARS = {"\u2014": "em dash", "\u2013": "en dash", "\u201c": "curly quote", "\u201d": "curly quote"}
SKIPPED_DIRS = {".git", "node_modules", "build", ".venv", ".gradle", ".pytest_cache", ".mypy_cache", ".ruff_cache"}

LINK_RE = re.compile(r"(?<!!)\[[^\]]*\]\(([^)\s]+)\)")
HEADING_RE = re.compile(r"^(#{1,6})\s+(.*?)\s*#*\s*$")
TASK_HEADING_RE = re.compile(r"^### (SNIP-M\d+-\d{3}): (.+)$")
TASK_ID_RE = re.compile(r"SNIP-M\d+-\d{3}")
TEST_ID_RE = re.compile(r"\bT-[A-Z0-9]+(?:-[A-Z0-9]+)*(?:-\*)?")
FENCE_RE = re.compile(r"^(```|~~~)")


@dataclass
class Task:
    task_id: str
    line: int
    fields: dict[str, str] = field(default_factory=dict)


def find_root(start: Path) -> Path:
    for candidate in (start, *start.parents):
        if (candidate / "plan.md").is_file() and (candidate / "AGENTS.md").is_file():
            return candidate
    raise SystemExit(f"no Snipmood repository (plan.md and AGENTS.md) found above {start}")


def markdown_files(root: Path) -> list[Path]:
    return sorted(p for p in root.rglob("*.md") if not SKIPPED_DIRS.intersection(p.relative_to(root).parts))


def strip_code(text: str) -> list[str]:
    """Return lines with fenced code blocks blanked, so links in code are ignored."""
    out: list[str] = []
    in_fence = False
    for line in text.splitlines():
        if FENCE_RE.match(line.strip()):
            in_fence = not in_fence
            out.append("")
            continue
        out.append("" if in_fence else line)
    return out


def slugify(heading: str) -> str:
    text = re.sub(r"`([^`]*)`", r"\1", heading)
    text = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", text)
    text = text.strip().lower()
    text = re.sub(r"[^\w\- ]", "", text)
    return text.replace(" ", "-")


def anchors(path: Path) -> set[str]:
    seen: Counter[str] = Counter()
    result: set[str] = set()
    for line in strip_code(path.read_text(encoding="utf-8")):
        match = HEADING_RE.match(line)
        if not match:
            continue
        base = slugify(match.group(2))
        slug = base if seen[base] == 0 else f"{base}-{seen[base]}"
        seen[base] += 1
        result.add(slug)
    return result


def check_required_files(root: Path, problems: list[str]) -> None:
    for rel in REQUIRED_FILES:
        path = root / rel
        if not path.is_file():
            problems.append(f"{rel}: required file missing")
        elif len(path.read_text(encoding="utf-8").split()) < 150:
            problems.append(f"{rel}: fewer than 150 words, likely a placeholder")


def check_links(root: Path, files: list[Path], problems: list[str]) -> None:
    anchor_cache: dict[Path, set[str]] = {}
    for path in files:
        rel = path.relative_to(root)
        for number, raw_line in enumerate(strip_code(path.read_text(encoding="utf-8")), start=1):
            line = re.sub(r"`[^`]*`", "", raw_line)
            for target in LINK_RE.findall(line):
                if re.match(r"^[a-z]+:", target):
                    continue
                file_part, _, anchor = target.partition("#")
                dest = path if not file_part else (path.parent / file_part).resolve()
                if not dest.exists():
                    problems.append(f"{rel}:{number}: link target not found: {target}")
                    continue
                if anchor and dest.is_file() and dest.suffix == ".md":
                    if dest not in anchor_cache:
                        anchor_cache[dest] = anchors(dest)
                    if anchor not in anchor_cache[dest]:
                        problems.append(f"{rel}:{number}: anchor not found: {target}")


def check_banned_chars(root: Path, files: list[Path], problems: list[str]) -> None:
    for path in files:
        rel = path.relative_to(root)
        for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), start=1):
            for char, name in BANNED_CHARS.items():
                if char in line:
                    problems.append(f"{rel}:{number}: contains {name}")


def parse_tasks(plan: Path, problems: list[str]) -> list[Task]:
    tasks: list[Task] = []
    current: Task | None = None
    for number, line in enumerate(plan.read_text(encoding="utf-8").splitlines(), start=1):
        heading = TASK_HEADING_RE.match(line)
        if heading:
            current = Task(heading.group(1), number)
            tasks.append(current)
            continue
        if line.startswith("#"):
            current = None
            continue
        if current and line.startswith("- "):
            name, sep, value = line[2:].partition(": ")
            if sep:
                current.fields[name] = value
    for task_id, count in Counter(t.task_id for t in tasks).items():
        if count > 1:
            problems.append(f"plan.md: duplicate task id {task_id}")
    return tasks


def check_tasks(root: Path, tasks: list[Task], files: list[Path], problems: list[str]) -> None:
    order = {t.task_id: i for i, t in enumerate(tasks)}
    for task in tasks:
        where = f"plan.md:{task.line}: {task.task_id}"
        for name in TASK_FIELDS:
            if not task.fields.get(name, "").strip():
                problems.append(f"{where}: missing field '{name}'")
        status = task.fields.get("Status", "")
        if status and status not in STATUSES:
            problems.append(f"{where}: invalid status '{status}'")
        if status == "DONE" and task.fields.get("Evidence", "").strip() == "pending":
            problems.append(f"{where}: DONE without evidence")
        for dep in TASK_ID_RE.findall(task.fields.get("Depends on", "")):
            if dep not in order:
                problems.append(f"{where}: depends on unknown task {dep}")
            elif order[dep] >= order[task.task_id]:
                problems.append(f"{where}: depends on {dep}, which appears later in the plan")
    for path in files:
        rel = path.relative_to(root)
        for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), start=1):
            for ref in TASK_ID_RE.findall(line):
                if ref not in order:
                    problems.append(f"{rel}:{number}: unknown task id {ref}")


def check_progress(plan: Path, tasks: list[Task], problems: list[str]) -> None:
    section = plan.read_text(encoding="utf-8").split("## Progress summary", 1)
    if len(section) < 2:
        problems.append("plan.md: no progress summary section")
        return
    actual: dict[str, Counter[str]] = {}
    for task in tasks:
        milestone = task.task_id.split("-")[1]
        actual.setdefault(milestone, Counter())[task.fields.get("Status", "")] += 1
    seen: set[str] = set()
    for line in section[1].splitlines():
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) != 6 or not re.fullmatch(r"M\d+", cells[0]):
            continue
        if cells[0] in seen:
            problems.append(f"plan.md: progress summary lists {cells[0]} twice")
        seen.add(cells[0])
        counts = actual.get(cells[0], Counter())
        expected = [sum(counts.values()), counts["DONE"], counts["IN_PROGRESS"], counts["BLOCKED"], counts["TODO"]]
        if [int(c) for c in cells[1:]] != expected:
            problems.append(f"plan.md: progress summary for {cells[0]} is {cells[1:]}, statuses give {expected}")
    for milestone in sorted(set(actual) - seen):
        problems.append(f"plan.md: progress summary has no row for {milestone}")


def check_test_ids(root: Path, files: list[Path], problems: list[str]) -> None:
    defined: set[str] = set()
    for line in (root / "docs" / "testing-strategy.md").read_text(encoding="utf-8").splitlines():
        match = re.match(r"^\|\s*(T-[A-Z0-9-]+)\s*\|", line)
        if match:
            defined.add(match.group(1))
    prefixes = {"-".join(d.split("-")[:2]) for d in defined} | {d.rsplit("-", 1)[0] for d in defined}
    for path in files:
        rel = path.relative_to(root)
        for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), start=1):
            for ref in TEST_ID_RE.findall(line):
                if ref.endswith("-*"):
                    if ref[:-2] not in prefixes:
                        problems.append(f"{rel}:{number}: test group {ref} matches no defined test")
                elif ref not in defined:
                    problems.append(f"{rel}:{number}: test id {ref} not defined in docs/testing-strategy.md")


def check_adrs(root: Path, problems: list[str]) -> None:
    for path in sorted((root / "docs" / "adr").glob("*.md")):
        text = path.read_text(encoding="utf-8")
        rel = path.relative_to(root)
        if not re.search(r"^- Status: (Proposed|Accepted|Superseded|Deprecated)", text, re.MULTILINE):
            problems.append(f"{rel}: missing or invalid status line")
        headings = [m.group(2) for m in (HEADING_RE.match(line) for line in text.splitlines()) if m]
        for section in ADR_SECTIONS:
            if not any(h == section or h.startswith(section + " ") for h in headings):
                problems.append(f"{rel}: missing section '{section}'")


def check(root: Path) -> tuple[list[str], int, int]:
    problems: list[str] = []
    files = markdown_files(root)
    plan = root / "plan.md"
    check_required_files(root, problems)
    check_links(root, files, problems)
    check_banned_chars(root, files, problems)
    tasks = parse_tasks(plan, problems)
    check_tasks(root, tasks, files, problems)
    check_progress(plan, tasks, problems)
    check_test_ids(root, files, problems)
    check_adrs(root, problems)
    return problems, len(files), len(tasks)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0] if __doc__ else None)
    parser.add_argument("--root", type=Path, help="repository root (default: found from the current directory)")
    args = parser.parse_args(argv)
    root = args.root.resolve() if args.root else find_root(Path.cwd().resolve())
    problems, file_count, task_count = check(root)
    for problem in problems:
        print(problem)
    print(f"{file_count} files, {task_count} tasks, {len(problems)} problems")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
