"""Score detector findings against labeled synthetic screenshots.

A finding matches a label of the same category when their IoU is at least 0.5, or when the
finding covers at least 90% of the label. Each label and each finding match at most once.

When the findings file also lists recognized lines, the report adds the character error rate
(CER): for each labeled text line, the recognized lines whose centers fall inside it are joined
left to right and compared with the label by edit distance.
"""

from __future__ import annotations

import argparse
import json
from dataclasses import asdict, dataclass
from pathlib import Path

Box = tuple[int, int, int, int]

IOU_THRESHOLD = 0.5
COVERAGE_THRESHOLD = 0.9


def area(box: Box) -> int:
    return max(0, box[2] - box[0]) * max(0, box[3] - box[1])


def intersection(a: Box, b: Box) -> int:
    return area((max(a[0], b[0]), max(a[1], b[1]), min(a[2], b[2]), min(a[3], b[3])))


def iou(a: Box, b: Box) -> float:
    shared = intersection(a, b)
    union = area(a) + area(b) - shared
    return shared / union if union else 0.0


def coverage(label: Box, finding: Box) -> float:
    return intersection(label, finding) / area(label) if area(label) else 0.0


def matches(label: Box, finding: Box) -> bool:
    return iou(label, finding) >= IOU_THRESHOLD or coverage(label, finding) >= COVERAGE_THRESHOLD


@dataclass
class CategoryScore:
    category: str
    true_positives: int = 0
    false_negatives: int = 0
    false_positives: int = 0
    images: int = 0

    @property
    def recall(self) -> float | None:
        total = self.true_positives + self.false_negatives
        return self.true_positives / total if total else None

    @property
    def precision(self) -> float | None:
        total = self.true_positives + self.false_positives
        return self.true_positives / total if total else None

    @property
    def false_negative_rate(self) -> float | None:
        recall = self.recall
        return None if recall is None else 1 - recall

    @property
    def false_positives_per_image(self) -> float | None:
        return self.false_positives / self.images if self.images else None


def _match(truth_boxes: list[Box], found_boxes: list[Box]) -> tuple[set[int], set[int]]:
    """One-to-one matching, best IoU first. Returns the matched truth and finding indices."""
    pairs = sorted(
        ((iou(t, f), ti, fi) for ti, t in enumerate(truth_boxes) for fi, f in enumerate(found_boxes) if matches(t, f)),
        reverse=True,
    )
    used_truth: set[int] = set()
    used_found: set[int] = set()
    for _, ti, fi in pairs:
        if ti not in used_truth and fi not in used_found:
            used_truth.add(ti)
            used_found.add(fi)
    return used_truth, used_found


def score(
    labels: dict[str, list[tuple[str, Box]]],
    findings: dict[str, list[tuple[str, Box]]],
    aliases: dict[str, str] | None = None,
) -> dict[str, CategoryScore]:
    """Labels and findings map image name to (category, box) pairs. Every labeled image counts.

    `aliases` maps a label category to a finding category that may also cover it, for example a face detector's FACE
    findings covering AVATAR labels. Findings match their own category first, and only the rest can match an alias.
    A finding counts as a false positive only if no label used it.
    """
    aliases = aliases or {}
    categories = {c for items in labels.values() for c, _ in items} | {
        c for items in findings.values() for c, _ in items
    }
    scores = {c: CategoryScore(c, images=len(labels)) for c in sorted(categories)}
    for image, truth in labels.items():
        found = findings.get(image, [])
        free: dict[str, list[Box]] = {}
        ordered = [c for c in sorted(categories) if c not in aliases] + [c for c in sorted(categories) if c in aliases]
        for category in ordered:
            truth_boxes = [box for c, box in truth if c == category]
            own = [box for c, box in found if c == category]
            borrowed = free.get(aliases[category], []) if category in aliases else []
            used_truth, used_found = _match(truth_boxes, own + borrowed)
            scores[category].true_positives += len(used_truth)
            scores[category].false_negatives += len(truth_boxes) - len(used_truth)
            free[category] = [box for i, box in enumerate(own) if i not in used_found]
            if category in aliases:
                taken = {i - len(own) for i in used_found if i >= len(own)}
                free[aliases[category]] = [box for i, box in enumerate(borrowed) if i not in taken]
        for category in categories:
            scores[category].false_positives += len(free.get(category, []))
    return scores


POLISH_DIACRITICS = set("ąćęłńóśźżĄĆĘŁŃÓŚŹŻ")


def edit_distance(a: str, b: str) -> int:
    previous = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        current = [i]
        for j, cb in enumerate(b, 1):
            current.append(min(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + (ca != cb)))
        previous = current
    return previous[-1]


def _inside(box: Box, point: tuple[float, float]) -> bool:
    return box[0] <= point[0] <= box[2] and box[1] <= point[1] <= box[3]


@dataclass
class TextScore:
    characters: int = 0
    errors: int = 0

    @property
    def cer(self) -> float | None:
        return self.errors / self.characters if self.characters else None


def character_error_rates(
    truth_lines: dict[str, list[tuple[str, Box]]], recognized: dict[str, list[tuple[str, Box]]]
) -> dict[str, TextScore]:
    """Returns CER for all lines and for lines that contain Polish diacritics."""
    rates = {"all": TextScore(), "polish_diacritics": TextScore()}
    for image, lines in truth_lines.items():
        found = recognized.get(image, [])
        for text, box in lines:
            inside = [(r[0], t) for t, r in found if _inside(box, ((r[0] + r[2]) / 2, (r[1] + r[3]) / 2))]
            read = " ".join(t for _, t in sorted(inside))
            errors = edit_distance(text, read)
            keys = ["all"] + (["polish_diacritics"] if POLISH_DIACRITICS & set(text) else [])
            for key in keys:
                rates[key].characters += len(text)
                rates[key].errors += errors
    return rates


def load_truth_lines(path: Path) -> dict[str, list[tuple[str, Box]]]:
    data = json.loads(path.read_text())
    return {s["name"]: [(line["text"], _box(line["box"])) for line in s.get("lines", [])] for s in data["samples"]}


def load_recognized_lines(path: Path) -> dict[str, list[tuple[str, Box]]] | None:
    data = json.loads(path.read_text())
    if not all("lines" in image for image in data["images"]):
        return None
    return {image["image"]: [(line["text"], _box(line["box"])) for line in image["lines"]] for image in data["images"]}


def load_labels(path: Path) -> dict[str, list[tuple[str, Box]]]:
    data = json.loads(path.read_text())
    return {s["name"]: [(label["category"], _box(label["box"])) for label in s["labels"]] for s in data["samples"]}


def load_findings(path: Path) -> dict[str, list[tuple[str, Box]]]:
    data = json.loads(path.read_text())
    return {image["image"]: [(f["category"], _box(f["box"])) for f in image["findings"]] for image in data["images"]}


def _box(values: list[int]) -> Box:
    left, top, right, bottom = values
    return int(left), int(top), int(right), int(bottom)


def report(
    scores: dict[str, CategoryScore], detector: str, text: dict[str, TextScore] | None = None
) -> tuple[dict[str, object], str]:
    rows = []
    for s in scores.values():
        rows.append(
            {
                **asdict(s),
                "recall": s.recall,
                "precision": s.precision,
                "false_negative_rate": s.false_negative_rate,
                "false_positives_per_image": s.false_positives_per_image,
            }
        )

    def fmt(value: float | None) -> str:
        return "n/a" if value is None else f"{value:.3f}"

    table = ["| Category | Recall | Precision | Missed | False positives per image |", "|---|---|---|---|---|"]
    for s in scores.values():
        cells = [s.category, fmt(s.recall), fmt(s.precision), str(s.false_negatives), fmt(s.false_positives_per_image)]
        table.append("| " + " | ".join(cells) + " |")
    markdown = f"# Detection report: {detector}\n\n" + "\n".join(table) + "\n"
    data: dict[str, object] = {
        "detector": detector,
        "iou_threshold": IOU_THRESHOLD,
        "coverage_threshold": COVERAGE_THRESHOLD,
        "categories": rows,
    }
    if text is not None:
        data["character_error_rate"] = {k: {**asdict(v), "cer": v.cer} for k, v in text.items()}
        cer_rows = [f"| {k} | {fmt(v.cer)} | {v.characters} |" for k, v in text.items()]
        markdown += "\n| Lines | CER | Characters |\n|---|---|---|\n" + "\n".join(cer_rows) + "\n"
    return data, markdown


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Score detector findings against synthetic labels.")
    parser.add_argument("labels", type=Path)
    parser.add_argument("findings", type=Path)
    parser.add_argument("--out", type=Path, required=True, help="directory for report.json and report.md")
    parser.add_argument(
        "--alias",
        action="append",
        default=[],
        metavar="LABEL=FINDING",
        help="let findings of one category also cover labels of another, for example AVATAR=FACE",
    )
    args = parser.parse_args(argv)
    findings_data = json.loads(args.findings.read_text())
    aliases = dict(item.split("=", 1) for item in args.alias)
    scores = score(load_labels(args.labels), load_findings(args.findings), aliases)
    recognized = load_recognized_lines(args.findings)
    text = None if recognized is None else character_error_rates(load_truth_lines(args.labels), recognized)
    data, markdown = report(scores, str(findings_data.get("detector", "unknown")), text)
    args.out.mkdir(parents=True, exist_ok=True)
    (args.out / "report.json").write_text(json.dumps(data, indent=1))
    (args.out / "report.md").write_text(markdown)
    print(markdown)
    return 0
