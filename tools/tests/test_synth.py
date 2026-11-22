import io
import re

from PIL import Image

from snipmood_tools.synth import CATEGORIES, EXAMPLE_DOMAINS, generate


def png_bytes(seed: int) -> bytes:
    image, _ = generate(seed, width=540, height=1200)
    buffer = io.BytesIO()
    image.save(buffer, format="PNG")
    return buffer.getvalue()


def test_same_seed_gives_identical_images_and_labels() -> None:
    assert png_bytes(7) == png_bytes(7)
    assert generate(7, 540, 1200)[1] == generate(7, 540, 1200)[1]
    assert png_bytes(7) != png_bytes(8)


def test_labels_are_inside_the_image_and_text_labels_sit_in_their_line() -> None:
    for seed in range(40):
        _, sample = generate(seed, 540, 1200)
        for label in sample.labels:
            left, top, right, bottom = label.box
            assert 0 <= left < right <= sample.width and 0 <= top < bottom <= sample.height, label
            if label.text is not None:
                owners = [line for line in sample.lines if label.text in line.text and line.box[1] <= top < line.box[3]]
                assert owners, label
                line = owners[0]
                assert line.box[0] - 2 <= left and right <= line.box[2] + 2, (label, line)


def test_every_identifier_is_fake_by_construction() -> None:
    phone = re.compile(r"(\+44 7700 900\d{3}|07700 900\d{3}|\+1 555-01\d{2})")
    for seed in range(200):
        _, sample = generate(seed, 540, 1200)
        for label in sample.labels:
            text = label.text or ""
            if label.category == "EMAIL":
                assert text.split("@")[1] in EXAMPLE_DOMAINS
            elif label.category == "PHONE":
                assert phone.fullmatch(text), text
            elif label.category in ("URL", "INVITE_LINK"):
                assert "example" in text, text


def test_all_categories_appear_in_a_small_dataset() -> None:
    seen = {label.category for seed in range(60) for label in generate(seed, 540, 1200)[1].labels}
    assert seen == set(CATEGORIES) - {"FACE"}


def _fake_faces() -> list[Image.Image]:
    """Plain colored squares stand in for faces: the generator only places and labels them."""
    return [Image.new("RGB", (64, 64), color) for color in ((200, 40, 40), (40, 200, 40), (40, 40, 200))]


def test_faces_become_avatars_and_labeled_photos_inside_the_image() -> None:
    faces = _fake_faces()
    face_labels = 0
    for seed in range(30):
        image, sample = generate(seed, 540, 1200, faces=faces)
        avatar = next(label for label in sample.labels if label.category == "AVATAR")
        cx, cy = (avatar.box[0] + avatar.box[2]) // 2, (avatar.box[1] + avatar.box[3]) // 2
        assert image.getpixel((cx, cy)) in {face.getpixel((0, 0)) for face in faces}
        for label in sample.labels:
            if label.category == "FACE":
                face_labels += 1
                left, top, right, bottom = label.box
                assert 0 <= left < right <= sample.width and 0 <= top < bottom <= sample.height
    assert face_labels > 0


def test_faces_are_deterministic_and_leave_the_faceless_output_alone() -> None:
    faces = _fake_faces()
    assert generate(5, 540, 1200, faces=faces)[1] == generate(5, 540, 1200, faces=faces)[1]
    assert generate(5, 540, 1200)[1] != generate(5, 540, 1200, faces=faces)[1]
