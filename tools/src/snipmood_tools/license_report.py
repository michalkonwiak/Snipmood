"""Lists every third-party part of the app with its license and fails on a license outside the allowlist.

Libraries come from the release runtime classpath that Gradle prints, and their licenses from the POM files in the
Gradle cache, following parent POMs. Fonts and models are listed here, because no build file describes them.

The report writes `THIRD_PARTY_NOTICES.md` and `licenses/third-party.tsv`, which the app shows on its licenses screen.
With `--check` it changes nothing and fails when either file is out of date.
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from pathlib import Path

ALLOWED = ("Apache-2.0", "MIT", "BSD-2-Clause", "BSD-3-Clause", "OFL-1.1")

# One shared text is enough for Apache-2.0. MIT and BSD need the copyright line of each project, so those libraries
# need an entry in LIBRARY_TEXTS.
LICENSE_FILES = {"Apache-2.0": "Apache-2.0.txt"}


@dataclass(frozen=True)
class Part:
    kind: str
    name: str
    version: str
    license: str
    text: str
    source: str


FONTS = (
    Part(
        "font",
        "Atkinson Hyperlegible",
        "Bold",
        "OFL-1.1",
        "OFL-1.1-AtkinsonHyperlegible.txt",
        "https://github.com/google/fonts/tree/main/ofl/atkinsonhyperlegible",
    ),
    Part(
        "font",
        "Atkinson Hyperlegible Next",
        "variable",
        "OFL-1.1",
        "OFL-1.1-AtkinsonHyperlegibleNext.txt",
        "https://github.com/google/fonts/tree/main/ofl/atkinsonhyperlegiblenext",
    ),
)

MODELS = (
    Part(
        "model",
        "PP-OCRv5 mobile detection",
        "e6f4fa85",
        "Apache-2.0",
        "Apache-2.0.txt",
        "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx/tree/e6f4fa85f00e168c862bc462aebca69eef9b3d3d",
    ),
    Part(
        "model",
        "PP-OCRv5 mobile Latin recognition and dictionary",
        "89d3a50e",
        "Apache-2.0",
        "Apache-2.0.txt",
        "https://huggingface.co/PaddlePaddle/latin_PP-OCRv5_mobile_rec_onnx/tree/89d3a50e2c27e2e7cceeab0e944c25c807d5db4f",
    ),
    Part(
        "model",
        "YuNet 2023mar face detection",
        "3cc26e7f",
        "MIT",
        "MIT-yunet.txt",
        "https://huggingface.co/opencv/face_detection_yunet/tree/3cc26e7f1014a5ee5d74a42acee58bafc9d0a310",
    ),
)

# Libraries whose license needs its own copyright notice, or that bundle other code with its own notices.
LIBRARY_TEXTS = {
    "com.microsoft.onnxruntime:onnxruntime-android": "MIT-onnxruntime.txt ThirdPartyNotices-onnxruntime.txt",
}

POM = "{http://maven.apache.org/POM/4.0.0}"
COORDINATE = re.compile(r"([\w.\-]+):([\w.\-]+)(?::([\w.\-]+))?(?: -> ([\w.\-]+))?")


def coordinates(tree: str) -> dict[tuple[str, str], str]:
    """The resolved version of each module in `gradle dependencies` output. Constraints and projects are skipped."""
    found: dict[tuple[str, str], str] = {}
    for line in tree.splitlines():
        if "---" not in line or "(c)" in line or "project '" in line:
            continue
        match = COORDINATE.search(line.split("---", 1)[1])
        if match is None:
            continue
        group, name, requested, resolved = match.groups()
        version = resolved or requested
        if version is None:
            raise ValueError(f"no version for {group}:{name}")
        found[(group, name)] = version
    return found


def spdx(name: str, url: str) -> str | None:
    text = f"{name} {url}".lower()
    if "apache" in text and "2.0" in text:
        return "Apache-2.0"
    if re.search(r"(^|[^a-z])mit([^a-z]|$)", text):
        return "MIT"
    if "bsd" in text and ("3" in text or "new" in text or "revised" in text):
        return "BSD-3-Clause"
    if "bsd" in text and "2" in text:
        return "BSD-2-Clause"
    return None


def _child(element: ET.Element, tag: str) -> ET.Element | None:
    found = element.find(POM + tag)
    return found if found is not None else element.find(tag)


def _text(element: ET.Element, tag: str) -> str:
    child = _child(element, tag)
    return (child.text or "").strip() if child is not None and child.text else ""


def pom_licenses(cache: Path, group: str, name: str, version: str, depth: int = 0) -> list[str]:
    """SPDX ids from the module's POM, or from its parents when it names none."""
    poms = sorted((cache / group / name / version).glob(f"*/{name}-{version}.pom"))
    if not poms:
        raise FileNotFoundError(f"no POM for {group}:{name}:{version} in {cache}")
    root = ET.parse(poms[0]).getroot()
    licenses = _child(root, "licenses")
    ids: list[str] = []
    if licenses is not None:
        for entry in licenses:
            name_text, url_text = _text(entry, "name"), _text(entry, "url")
            ids.append(spdx(name_text, url_text) or f"UNKNOWN({name_text or url_text})")
    if ids:
        return ids
    parent = _child(root, "parent")
    if parent is not None and depth < 5:
        return pom_licenses(
            cache, _text(parent, "groupId"), _text(parent, "artifactId"), _text(parent, "version"), depth + 1
        )
    return ["UNKNOWN(none)"]


def libraries(tree: str, cache: Path) -> list[Part]:
    parts = []
    for (group, name), version in sorted(coordinates(tree).items()):
        ids = pom_licenses(cache, group, name, version)
        # A choice of licenses is satisfied by any allowed one.
        chosen = next((license for license in ids if license in ALLOWED), ids[0])
        text = LIBRARY_TEXTS.get(f"{group}:{name}", LICENSE_FILES.get(chosen, ""))
        parts.append(
            Part(
                "library",
                f"{group}:{name}",
                version,
                chosen,
                text,
                f"https://central.sonatype.com/artifact/{group}/{name}/{version}",
            )
        )
    return parts


def problems(parts: list[Part], licenses_dir: Path) -> list[str]:
    found = []
    for part in parts:
        if part.license not in ALLOWED:
            found.append(f"{part.name} {part.version}: {part.license} is not allowed")
        if not part.text:
            found.append(f"{part.name} {part.version}: no license text in licenses/ for {part.license}")
        for text in part.text.split():
            if not (licenses_dir / text).is_file():
                found.append(f"{part.name} {part.version}: missing licenses/{text}")
    return found


def notices(parts: list[Part]) -> str:
    def table(kind: str, first: str) -> str:
        rows = [f"| {first} | Version | License | Text | Source |", "|---|---|---|---|---|"]
        for part in parts:
            if part.kind == kind:
                texts = ", ".join(f"[{text}](licenses/{text})" for text in part.text.split())
                rows.append(f"| {part.name} | {part.version} | {part.license} | {texts} | [link]({part.source}) |")
        return "\n".join(rows)

    count = sum(1 for part in parts if part.kind == "library")
    return f"""# Third-party notices

This file lists every third-party part bundled in the Snipmood app, with its license. It is generated by
`uv run --project tools license-report` from the release runtime classpath and the POM files of each library. Do not
edit it by hand. The app shows the same list under Settings, Licenses. Snipmood itself is licensed under the
[Apache License 2.0](LICENSE).

The allowed licenses are {", ".join(ALLOWED)}. The report fails on any other license.

## Fonts

Both fonts are used unmodified. The OFL allows bundling them with software and forbids selling them on their own.

{table("font", "Font")}

## Models

The build pins each model by revision and SHA-256 in `detect/models.lock`. Model weights are traced to the upstream
publisher. The PaddleOCR model cards state Apache-2.0 and ship no license file, so the Apache text applies.

{table("model", "Model")}

## Libraries

{count} libraries on the release runtime classpath. ONNX Runtime bundles other open-source code, listed in its own
notices file.

{table("library", "Library")}
"""


def tsv(parts: list[Part]) -> str:
    lines = ["kind\tname\tversion\tlicense\ttexts"]
    lines += [f"{part.kind}\t{part.name}\t{part.version}\t{part.license}\t{part.text}" for part in parts]
    return "\n".join(lines) + "\n"


def gradle_tree(root: Path) -> str:
    command = [str(root / "gradlew"), ":app:dependencies", "--configuration", "releaseRuntimeClasspath", "-q"]
    return subprocess.run(command, cwd=root, check=True, capture_output=True, text=True).stdout


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[3])
    parser.add_argument("--tree", type=Path, help="saved output of gradle :app:dependencies, instead of running Gradle")
    parser.add_argument("--cache", type=Path, help="the Gradle module cache (files-2.1)")
    parser.add_argument("--check", action="store_true", help="fail when the files are out of date, change nothing")
    args = parser.parse_args(argv)
    root: Path = args.root
    home = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    cache: Path = args.cache or home / "caches" / "modules-2" / "files-2.1"
    tree = args.tree.read_text() if args.tree else gradle_tree(root)
    parts = [*FONTS, *MODELS, *libraries(tree, cache)]
    found = problems(parts, root / "licenses")
    outputs = {root / "THIRD_PARTY_NOTICES.md": notices(parts), root / "licenses" / "third-party.tsv": tsv(parts)}
    for path, content in outputs.items():
        if args.check and (not path.is_file() or path.read_text() != content):
            found.append(f"{path.relative_to(root)} is out of date: run license-report")
        elif not args.check:
            path.write_text(content)
    for problem in found:
        print(problem, file=sys.stderr)
    counts = {kind: sum(1 for part in parts if part.kind == kind) for kind in ("font", "model", "library")}
    print(f"{counts['library']} libraries, {counts['model']} models, {counts['font']} fonts, {len(found)} problems")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
