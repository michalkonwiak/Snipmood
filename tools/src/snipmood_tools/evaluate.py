"""Score detector findings against labeled synthetic screenshots.

A finding matches a label of the same category when their IoU is at least 0.5, or when the
finding covers at least 90% of the label. Each label and each finding match at most once.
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


def score(
    labels: dict[str, list[tuple[str, Box]]], findings: dict[str, list[tuple[str, Box]]]
) -> dict[str, CategoryScore]:
    """Labels and findings map image name to (category, box) pairs. Every labeled image counts."""
    categories = {c for items in labels.values() for c, _ in items} | {
        c for items in findings.values() for c, _ in items
    }
    scores = {c: CategoryScore(c, images=len(labels)) for c in sorted(categories)}
    for image, truth in labels.items():
        found = findings.get(image, [])
        for category in categories:
            truth_boxes = [box for c, box in truth if c == category]
            found_boxes = [box for c, box in found if c == category]
            pairs = sorted(
                (
                    (iou(t, f), ti, fi)
                    for ti, t in enumerate(truth_boxes)
                    for fi, f in enumerate(found_boxes)
                    if matches(t, f)
                ),
                reverse=True,
            )
            used_truth: set[int] = set()
            used_found: set[int] = set()
            for _, ti, fi in pairs:
                if ti not in used_truth and fi not in used_found:
                    used_truth.add(ti)
                    used_found.add(fi)
            result = scores[category]
            result.true_positives += len(used_truth)
            result.false_negatives += len(truth_boxes) - len(used_truth)
            result.false_positives += len(found_boxes) - len(used_found)
    return scores


def load_labels(path: Path) -> dict[str, list[tuple[str, Box]]]:
    data = json.loads(path.read_text())
    return {s["name"]: [(label["category"], _box(label["box"])) for label in s["labels"]] for s in data["samples"]}


def load_findings(path: Path) -> dict[str, list[tuple[str, Box]]]:
    data = json.loads(path.read_text())
    return {image["image"]: [(f["category"], _box(f["box"])) for f in image["findings"]] for image in data["images"]}


def _box(values: list[int]) -> Box:
    left, top, right, bottom = values
    return int(left), int(top), int(right), int(bottom)


def report(scores: dict[str, CategoryScore], detector: str) -> tuple[dict[str, object], str]:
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
    return {
        "detector": detector,
        "iou_threshold": IOU_THRESHOLD,
        "coverage_threshold": COVERAGE_THRESHOLD,
        "categories": rows,
    }, markdown


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Score detector findings against synthetic labels.")
    parser.add_argument("labels", type=Path)
    parser.add_argument("findings", type=Path)
    parser.add_argument("--out", type=Path, required=True, help="directory for report.json and report.md")
    args = parser.parse_args(argv)
    findings_data = json.loads(args.findings.read_text())
    scores = score(load_labels(args.labels), load_findings(args.findings))
    data, markdown = report(scores, str(findings_data.get("detector", "unknown")))
    args.out.mkdir(parents=True, exist_ok=True)
    (args.out / "report.json").write_text(json.dumps(data, indent=1))
    (args.out / "report.md").write_text(markdown)
    print(markdown)
    return 0
