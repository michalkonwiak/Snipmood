import re
import shutil
from pathlib import Path

import pytest

from snipmood_tools.check_docs import check, find_root, slugify

REPO = find_root(Path(__file__).resolve().parent)


@pytest.fixture
def repo_copy(tmp_path: Path) -> Path:
    target = tmp_path / "repo"
    shutil.copytree(REPO, target, ignore=shutil.ignore_patterns(".git", "build", ".gradle", ".venv", "*cache*"))
    return target


def test_real_repository_has_no_problems() -> None:
    problems, _, tasks = check(REPO)
    assert problems == []
    assert tasks > 0


@pytest.mark.parametrize(
    ("heading", "slug"),
    [
        ("Render and security regression tests", "render-and-security-regression-tests"),
        ("RedactionMethod (MVP: one variant)", "redactionmethod-mvp-one-variant"),
        ("Repository layout (target after M0)", "repository-layout-target-after-m0"),
        ("`core` rules", "core-rules"),
    ],
)
def test_slugify_matches_github_anchors(heading: str, slug: str) -> None:
    assert slugify(heading) == slug


def test_reports_broken_link_and_anchor(repo_copy: Path) -> None:
    with (repo_copy / "docs" / "product.md").open("a", encoding="utf-8") as f:
        f.write("\n[gone](missing.md) [bad anchor](../plan.md#no-such-heading)\n")
    problems, _, _ = check(repo_copy)
    assert any("link target not found: missing.md" in p for p in problems)
    assert any("anchor not found: ../plan.md#no-such-heading" in p for p in problems)


def test_reports_unknown_task_and_test_ids(repo_copy: Path) -> None:
    with (repo_copy / "docs" / "product.md").open("a", encoding="utf-8") as f:
        f.write("\nSee SNIP-M9-999 and T-NOPE-ID.\n")
    problems, _, _ = check(repo_copy)
    assert any("unknown task id SNIP-M9-999" in p for p in problems)
    assert any("test id T-NOPE-ID not defined" in p for p in problems)


def test_reports_stale_progress_summary(repo_copy: Path) -> None:
    plan = repo_copy / "plan.md"
    text = plan.read_text(encoding="utf-8")
    line = next(row for row in text.splitlines() if row.startswith("| M1 |"))
    plan.write_text(text.replace(line, "| M1 | 99 | 0 | 0 | 0 | 99 |"), encoding="utf-8")
    problems, _, _ = check(repo_copy)
    assert any("progress summary for M1" in p for p in problems)


def test_reports_duplicate_and_missing_progress_rows(repo_copy: Path) -> None:
    plan = repo_copy / "plan.md"
    text = plan.read_text(encoding="utf-8")
    m1 = next(row for row in text.splitlines() if row.startswith("| M1 |"))
    m2 = next(row for row in text.splitlines() if row.startswith("| M2 |"))
    plan.write_text(text.replace(m2, m1), encoding="utf-8")
    problems, _, _ = check(repo_copy)
    assert any("lists M1 twice" in p for p in problems)
    assert any("no row for M2" in p for p in problems)


def test_reports_done_task_without_evidence(repo_copy: Path) -> None:
    plan = repo_copy / "plan.md"
    text = plan.read_text(encoding="utf-8")
    match = re.search(r"^### (SNIP-M\d-\d{3}):[^\n]*\n\n- Status: TODO$", text, re.MULTILINE)
    assert match, "plan has no TODO task to mutate"
    mutated = match.group(0).replace("- Status: TODO", "- Status: DONE")
    plan.write_text(text[: match.start()] + mutated + text[match.end() :], encoding="utf-8")
    problems, _, _ = check(repo_copy)
    assert any(f"{match.group(1)}: DONE without evidence" in p for p in problems)


def test_checks_two_digit_milestones(repo_copy: Path) -> None:
    plan = repo_copy / "plan.md"
    text = plan.read_text(encoding="utf-8")
    line = next(row for row in text.splitlines() if row.startswith("| M10 |"))
    plan.write_text(text.replace(line, "| M10 | 99 | 0 | 0 | 0 | 99 |"), encoding="utf-8")
    problems, _, _ = check(repo_copy)
    assert any("progress summary for M10" in p for p in problems)


def test_reports_banned_dash(repo_copy: Path) -> None:
    with (repo_copy / "README.md").open("a", encoding="utf-8") as f:
        f.write("\nA — B\n")
    problems, _, _ = check(repo_copy)
    assert any("README.md" in p and "em dash" in p for p in problems)
