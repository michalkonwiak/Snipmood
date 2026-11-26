from pathlib import Path

import pytest

from snipmood_tools import license_report
from snipmood_tools.license_report import Part, coordinates, libraries, problems, spdx

TREE = """
releaseRuntimeClasspath - Runtime classpath of '/release'.
+--- org.example:alpha:1.0
|    \\--- org.example:beta:2.0 -> 2.1
+--- project ':core'
|    \\--- org.example:beta:2.0 -> 2.1 (*)
+--- org.example:gamma -> 3.0
\\--- org.example:bom:1.0 (c)
"""


def pom(cache: Path, group: str, name: str, version: str, body: str) -> None:
    folder = cache / group / name / version / "abc"
    folder.mkdir(parents=True)
    (folder / f"{name}-{version}.pom").write_text(
        f'<project xmlns="http://maven.apache.org/POM/4.0.0">{body}</project>'
    )


def licenses(name: str, url: str = "") -> str:
    return f"<licenses><license><name>{name}</name><url>{url}</url></license></licenses>"


def test_resolved_versions_skip_constraints_and_projects() -> None:
    assert coordinates(TREE) == {
        ("org.example", "alpha"): "1.0",
        ("org.example", "beta"): "2.1",
        ("org.example", "gamma"): "3.0",
    }


@pytest.mark.parametrize(
    ("name", "url", "expected"),
    [
        ("The Apache Software License, Version 2.0", "", "Apache-2.0"),
        ("", "https://www.apache.org/licenses/LICENSE-2.0.txt", "Apache-2.0"),
        ("MIT License", "", "MIT"),
        ("New BSD License", "", "BSD-3-Clause"),
        ("GNU General Public License v3", "", None),
        ("Admit nothing", "", None),
    ],
)
def test_license_names_map_to_spdx(name: str, url: str, expected: str | None) -> None:
    assert spdx(name, url) == expected


def test_a_license_is_read_from_the_parent_pom(tmp_path: Path) -> None:
    pom(tmp_path, "org.example", "alpha", "1.0", licenses("Apache-2.0"))
    parent = "<parent><groupId>org.example</groupId><artifactId>parent</artifactId><version>9</version></parent>"
    pom(tmp_path, "org.example", "beta", "2.1", parent)
    pom(tmp_path, "org.example", "parent", "9", licenses("MIT License"))
    pom(tmp_path, "org.example", "gamma", "3.0", licenses("GNU GPL v3"))
    parts = libraries(TREE, tmp_path)
    assert [(part.name, part.license) for part in parts] == [
        ("org.example:alpha", "Apache-2.0"),
        ("org.example:beta", "MIT"),
        ("org.example:gamma", "UNKNOWN(GNU GPL v3)"),
    ]


def test_disallowed_licenses_and_missing_texts_are_problems(tmp_path: Path) -> None:
    (tmp_path / "Apache-2.0.txt").write_text("text")
    parts = [
        Part("library", "ok", "1", "Apache-2.0", "Apache-2.0.txt", ""),
        Part("library", "gpl", "1", "UNKNOWN(GPL)", "", ""),
        Part("library", "mit", "1", "MIT", "", ""),
        Part("model", "gone", "1", "MIT", "MIT-gone.txt", ""),
    ]
    assert problems(parts, tmp_path) == [
        "gpl 1: UNKNOWN(GPL) is not allowed",
        "gpl 1: no license text in licenses/ for UNKNOWN(GPL)",
        "mit 1: no license text in licenses/ for MIT",
        "gone 1: missing licenses/MIT-gone.txt",
    ]


def test_check_fails_on_stale_files_and_write_fixes_them(tmp_path: Path) -> None:
    cache = tmp_path / "cache"
    pom(cache, "org.example", "alpha", "1.0", licenses("Apache-2.0"))
    pom(cache, "org.example", "beta", "2.1", licenses("Apache-2.0"))
    pom(cache, "org.example", "gamma", "3.0", licenses("Apache-2.0"))
    root = tmp_path / "repo"
    (root / "licenses").mkdir(parents=True)
    for text in [
        "Apache-2.0.txt",
        "MIT-yunet.txt",
        "OFL-1.1-AtkinsonHyperlegible.txt",
        "OFL-1.1-AtkinsonHyperlegibleNext.txt",
    ]:
        (root / "licenses" / text).write_text("text")
    tree = tmp_path / "tree.txt"
    tree.write_text(TREE)
    args = ["--root", str(root), "--tree", str(tree), "--cache", str(cache)]
    assert license_report.main([*args, "--check"]) == 1
    assert license_report.main(args) == 0
    assert license_report.main([*args, "--check"]) == 0
    assert "org.example:beta | 2.1 | Apache-2.0" in (root / "THIRD_PARTY_NOTICES.md").read_text()
