from hypothesis import given
from hypothesis import strategies as st

from snipmood_tools.evaluate import Box, character_error_rates, coverage, edit_distance, iou, score

coordinate = st.integers(min_value=0, max_value=500)


@st.composite
def boxes(draw: st.DrawFn) -> Box:
    left, right = sorted((draw(coordinate), draw(coordinate)))
    top, bottom = sorted((draw(coordinate), draw(coordinate)))
    return left, top, right + 1, bottom + 1


@given(boxes(), boxes())
def test_iou_is_symmetric_and_bounded(a: Box, b: Box) -> None:
    assert iou(a, b) == iou(b, a)
    assert 0.0 <= iou(a, b) <= 1.0


@given(boxes())
def test_iou_of_a_box_with_itself_is_one(a: Box) -> None:
    assert iou(a, a) == 1.0
    assert coverage(a, a) == 1.0


@given(boxes(), boxes())
def test_coverage_is_at_least_iou(a: Box, b: Box) -> None:
    assert coverage(a, b) >= iou(a, b) - 1e-12


def test_perfect_findings_score_full_recall_and_precision() -> None:
    labels = {"a.png": [("EMAIL", (0, 0, 100, 20)), ("PHONE", (0, 50, 100, 70))]}
    result = score(labels, labels)
    assert result["EMAIL"].recall == 1.0
    assert result["PHONE"].precision == 1.0
    assert result["PHONE"].false_positives_per_image == 0.0


def test_missing_wrong_category_and_extra_findings_are_counted() -> None:
    labels = {"a.png": [("EMAIL", (0, 0, 100, 20)), ("PHONE", (0, 50, 100, 70))], "b.png": []}
    findings = {"a.png": [("URL", (0, 0, 100, 20)), ("PHONE", (0, 49, 100, 71)), ("PHONE", (300, 300, 340, 320))]}
    result = score(labels, findings)
    assert (result["EMAIL"].true_positives, result["EMAIL"].false_negatives) == (0, 1)
    assert result["URL"].false_positives == 1
    assert (result["PHONE"].true_positives, result["PHONE"].false_positives) == (1, 1)
    assert result["PHONE"].false_positives_per_image == 0.5
    assert result["EMAIL"].false_negative_rate == 1.0


def test_a_box_covering_the_label_counts_even_with_low_iou() -> None:
    labels = {"a.png": [("HANDLE", (10, 10, 30, 20))]}
    wide = {"a.png": [("HANDLE", (0, 0, 200, 40))]}
    assert score(labels, wide)["HANDLE"].true_positives == 1


def test_one_finding_cannot_match_two_labels() -> None:
    labels = {"a.png": [("EMAIL", (0, 0, 50, 20)), ("EMAIL", (0, 0, 50, 20))]}
    findings = {"a.png": [("EMAIL", (0, 0, 50, 20))]}
    result = score(labels, findings)
    assert (result["EMAIL"].true_positives, result["EMAIL"].false_negatives) == (1, 1)


def test_edit_distance_counts_insertions_deletions_and_substitutions() -> None:
    assert edit_distance("kitten", "sitting") == 3
    assert edit_distance("", "abc") == 3
    assert edit_distance("same", "same") == 0


def test_cer_joins_split_lines_and_counts_missing_text() -> None:
    truth = {"a.png": [("Zażółć gęślą", (0, 0, 200, 20)), ("hello", (0, 40, 100, 60))]}
    recognized = {"a.png": [("gęślą", (110, 0, 200, 20)), ("Zazolc", (0, 0, 100, 20))]}
    rates = character_error_rates(truth, recognized)
    assert rates["polish_diacritics"].errors == 4
    assert rates["polish_diacritics"].characters == 12
    assert rates["all"].errors == 4 + 5
    assert rates["all"].cer == 9 / 17


def test_an_alias_lets_leftover_findings_cover_another_category() -> None:
    labels = {"a.png": [("AVATAR", (0, 0, 90, 90)), ("FACE", (200, 200, 300, 300))]}
    findings = {"a.png": [("FACE", (0, 0, 92, 92)), ("FACE", (198, 198, 302, 302)), ("FACE", (500, 500, 540, 540))]}
    plain = score(labels, findings)
    assert plain["AVATAR"].true_positives == 0
    assert plain["FACE"].false_positives == 2
    aliased = score(labels, findings, {"AVATAR": "FACE"})
    assert (aliased["AVATAR"].true_positives, aliased["AVATAR"].false_negatives) == (1, 0)
    assert (aliased["FACE"].true_positives, aliased["FACE"].false_positives) == (1, 1)


def test_a_finding_used_by_its_own_category_is_not_lent_to_an_alias() -> None:
    labels = {"a.png": [("FACE", (0, 0, 90, 90)), ("AVATAR", (0, 0, 90, 90))]}
    findings = {"a.png": [("FACE", (0, 0, 90, 90))]}
    result = score(labels, findings, {"AVATAR": "FACE"})
    assert result["FACE"].true_positives == 1
    assert (result["AVATAR"].true_positives, result["AVATAR"].false_negatives) == (0, 1)
