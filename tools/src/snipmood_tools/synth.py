"""Generate synthetic chat screenshots with labeled sensitive regions.

Every identifier is fake by construction: emails use example domains, phone numbers come from
ranges reserved for fiction, and links and invite codes contain the word "example". No real
person's data can appear, so the images may be committed, shared, and used in public CI.
"""

from __future__ import annotations

import argparse
import json
import random
from collections.abc import Sequence
from dataclasses import asdict, dataclass, field
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

REPO_ROOT = Path(__file__).resolve().parents[3]
FONT_PATH = REPO_ROOT / "app" / "src" / "main" / "res" / "font" / "atkinson_hyperlegible_bold.ttf"

CATEGORIES = ("EMAIL", "PHONE", "URL", "INVITE_LINK", "HANDLE", "AVATAR", "DISPLAY_NAME", "FACE")
# Share of messages that are a photo when faces are supplied.
PHOTO_SHARE = 0.12
# Where the face sits inside an aligned SFHQ crop, as fractions of the crop.
FACE_IN_CROP = (0.2, 0.18, 0.8, 0.9)
EXAMPLE_DOMAINS = ("example.com", "example.org", "example.net")

SYLLABLES = ("ka", "lo", "mi", "ra", "zu", "te", "no", "wi", "sa", "pe", "do", "ly", "ne", "ko", "ma")
WORDS = (
    "hej",
    "co",
    "tam",
    "jutro",
    "o",
    "której",
    "widzimy",
    "się",
    "ok",
    "super",
    "pisz",
    "na",
    "ten",
    "link",
    "numer",
    "dzięki",
    "haha",
    "serio",
    "gramy",
    "dziś",
    "wieczorem",
    "mam",
    "nowy",
    "mail",
    "see",
    "you",
    "later",
    "check",
    "this",
    "out",
    "lol",
    "nice",
    "game",
    "tonight",
    "źle",
    "późno",
    "żółw",
    "Świetnie",
    "Łódź",
    "Żart",
    "ćwiczę",
    "Ósma",
)


@dataclass(frozen=True)
class Label:
    category: str
    box: tuple[int, int, int, int]
    text: str | None = None


@dataclass(frozen=True)
class Line:
    box: tuple[int, int, int, int]
    text: str
    background: tuple[int, int, int] | None = None


@dataclass(frozen=True)
class Message:
    """A message as the chat holds it: ME for outgoing bubbles, THEM for incoming ones."""

    side: str
    text: str
    speaker: int | None = None


@dataclass
class Sample:
    name: str
    width: int
    height: int
    dark: bool
    labels: list[Label] = field(default_factory=list)
    lines: list[Line] = field(default_factory=list)
    messages: list[Message] = field(default_factory=list)
    chrome: list[Line] = field(default_factory=list)


@dataclass(frozen=True)
class Theme:
    background: tuple[int, int, int]
    header: tuple[int, int, int]
    text: tuple[int, int, int]
    incoming: tuple[int, int, int]
    outgoing: tuple[int, int, int]
    outgoing_text: tuple[int, int, int]


LIGHT = Theme((245, 245, 248), (255, 255, 255), (20, 20, 24), (225, 225, 232), (70, 110, 240), (255, 255, 255))
DARK = Theme((18, 18, 22), (30, 30, 36), (235, 235, 240), (44, 44, 52), (60, 90, 210), (255, 255, 255))


def fake_name(rnd: random.Random) -> str:
    return "".join(rnd.choice(SYLLABLES) for _ in range(rnd.randint(2, 3))).capitalize()


def fake_identifier(category: str, rnd: random.Random) -> str:
    name = fake_name(rnd).lower()
    if category == "EMAIL":
        return f"{name}.{rnd.randint(1, 99)}@{rnd.choice(EXAMPLE_DOMAINS)}"
    if category == "PHONE":
        return rnd.choice(
            (
                f"+44 7700 900{rnd.randint(0, 999):03d}",
                f"07700 900{rnd.randint(0, 999):03d}",
                f"+1 555-01{rnd.randint(0, 99):02d}",
            )
        )
    if category == "URL":
        return rnd.choice(
            (f"https://{rnd.choice(EXAMPLE_DOMAINS)}/{name}", f"www.{rnd.choice(EXAMPLE_DOMAINS)}/{name}")
        )
    if category == "INVITE_LINK":
        code = "".join(rnd.choice("abcdefghjkmnpqrstuvwxyz23456789") for _ in range(4))
        return rnd.choice((f"discord.gg/example{code}", f"t.me/example_{name}"))
    if category == "HANDLE":
        return f"@{name}{rnd.randint(1, 999)}"
    raise ValueError(f"no text identifier for {category}")


TEXT_CATEGORIES = ("EMAIL", "PHONE", "URL", "INVITE_LINK", "HANDLE")


def generate(
    seed: int, width: int = 1080, height: int = 2400, faces: Sequence[Image.Image] = (), group: bool = False
) -> tuple[Image.Image, Sample]:
    """Version 4 adds the input field at the bottom. Face, group, and input field choices use their own random
    streams. In a group chat, incoming runs from 2 to 4 people start with a small name label, and incoming
    messages record their speaker in order of first appearance."""
    rnd = random.Random(seed)
    face_rnd = random.Random(seed * 7919 + 17)
    group_rnd = random.Random(seed * 104729 + 5)
    speakers = [fake_name(group_rnd) for _ in range(group_rnd.randint(2, 4))] if group else []
    order: list[int] = []
    previous_speaker: int | None = None
    dark = rnd.random() < 0.5
    theme = DARK if dark else LIGHT
    scale = width / 1080
    font = ImageFont.truetype(str(FONT_PATH), int(40 * scale))
    small = ImageFont.truetype(str(FONT_PATH), int(30 * scale))
    image = Image.new("RGB", (width, height), theme.background)
    draw = ImageDraw.Draw(image)
    sample = Sample(name=f"chat-{seed:06d}.png", width=width, height=height, dark=dark)

    status_height = int(70 * scale)
    clock = f"{rnd.randint(0, 23):02d}:{rnd.randint(0, 59):02d}"
    clock_xy = (int(40 * scale), int(18 * scale))
    draw.text(clock_xy, clock, font=small, fill=theme.text)
    sample.chrome.append(Line(_box(draw.textbbox(clock_xy, clock, font=small)), clock, theme.background))
    for i in range(3):
        x = width - int((60 + 50 * i) * scale)
        draw.rectangle((x, int(24 * scale), x + int(30 * scale), int(48 * scale)), fill=theme.text)

    header_top = status_height
    header_bottom = header_top + int(140 * scale)
    draw.rectangle((0, header_top, width, header_bottom), fill=theme.header)
    avatar = (int(40 * scale), header_top + int(25 * scale), int(130 * scale), header_top + int(115 * scale))
    avatar_fill = tuple(rnd.randint(60, 220) for _ in range(3))
    if faces:
        _paste_circle(image, face_rnd.choice(faces), avatar)
    else:
        draw.ellipse(avatar, fill=avatar_fill)
    sample.labels.append(Label("AVATAR", avatar))
    display_name = f"{fake_name(rnd)} {fake_name(rnd)}"
    name_xy = (int(160 * scale), header_top + int(45 * scale))
    name_box = draw.textbbox(name_xy, display_name, font=font)
    draw.text(name_xy, display_name, font=font, fill=theme.text)
    sample.labels.append(Label("DISPLAY_NAME", _box(name_box), display_name))
    sample.lines.append(Line(_box(name_box), display_name, theme.header))

    y = header_bottom + int(40 * scale)
    margin = int(40 * scale)
    pad = int(28 * scale)
    max_text = int(width * 0.68)
    while y < height - int(320 * scale):
        if faces and face_rnd.random() < PHOTO_SHARE:
            side = int(face_rnd.randint(260, 440) * scale)
            if y + side >= height - int(320 * scale):
                break
            left = width - margin - side if face_rnd.random() < 0.5 else margin
            photo = (left, y, left + side, y + side)
            image.paste(face_rnd.choice(faces).resize((side, side)), photo[:2])
            fl, ft, fr, fb = FACE_IN_CROP
            sample.labels.append(
                Label("FACE", (left + int(fl * side), y + int(ft * side), left + int(fr * side), y + int(fb * side)))
            )
            y += side + int(face_rnd.randint(18, 40) * scale)
            continue
        mine = rnd.random() < 0.5
        category = rnd.choice(TEXT_CATEGORIES) if rnd.random() < 0.45 else None
        words = [rnd.choice(WORDS) for _ in range(rnd.randint(2, 6))]
        token = fake_identifier(category, rnd) if category else None
        if token:
            words.insert(rnd.randint(0, len(words)), token)
        while len(words) > 1 and draw.textlength(" ".join(words), font=font) > max_text:
            removable = [i for i, w in enumerate(words) if w != token]
            words.pop(rnd.choice(removable))
        text = " ".join(words)
        speaker: int | None = None
        if group and not mine:
            who = (
                group_rnd.randrange(len(speakers))
                if previous_speaker is None or group_rnd.random() < 0.6
                else previous_speaker
            )
            if who not in order:
                order.append(who)
            speaker = order.index(who)
            if who != previous_speaker:
                label_xy = (margin + pad // 2, y)
                draw.text(label_xy, speakers[who], font=small, fill=theme.text)
                sample.lines.append(
                    Line(_box(draw.textbbox(label_xy, speakers[who], font=small)), speakers[who], theme.background)
                )
                y += int(small.size * 1.3)
            previous_speaker = who
        elif mine:
            previous_speaker = None
        text_width = int(draw.textlength(text, font=font))
        bubble_width = text_width + 2 * pad
        bubble_height = int(font.size * 1.25) + 2 * pad
        left = width - margin - bubble_width if mine else margin
        bubble = (left, y, left + bubble_width, y + bubble_height)
        draw.rounded_rectangle(bubble, radius=int(36 * scale), fill=theme.outgoing if mine else theme.incoming)
        origin = (left + pad, y + pad)
        color = theme.outgoing_text if mine else theme.text
        draw.text(origin, text, font=font, fill=color)
        fill = theme.outgoing if mine else theme.incoming
        sample.lines.append(Line(_box(draw.textbbox(origin, text, font=font)), text, fill))
        sample.messages.append(Message("ME" if mine else "THEM", text, speaker))
        if token:
            start = text.index(token)
            prefix_width = draw.textlength(text[:start], font=font)
            token_box = draw.textbbox((origin[0] + prefix_width, origin[1]), token, font=font)
            sample.labels.append(Label(category or "", _box(token_box), token))
        y += bubble_height + int(rnd.randint(18, 40) * scale)
    # The input field, as chat apps draw it above the navigation area. Its placeholder is app chrome, not a message.
    chrome_rnd = random.Random(seed * 31337 + 3)
    composer = (margin, height - int(200 * scale), width - margin, height - int(110 * scale))
    draw.rounded_rectangle(composer, radius=int(45 * scale), fill=theme.incoming)
    placeholder = chrome_rnd.choice(("Message", "Aa", "Napisz wiadomość", "Wiadomość"))
    placeholder_xy = (composer[0] + int(40 * scale), composer[1] + int(22 * scale))
    draw.text(placeholder_xy, placeholder, font=font, fill=theme.text)
    sample.chrome.append(Line(_box(draw.textbbox(placeholder_xy, placeholder, font=font)), placeholder, theme.incoming))
    return image, sample


def _paste_circle(image: Image.Image, face: Image.Image, box: tuple[int, int, int, int]) -> None:
    size = (box[2] - box[0], box[3] - box[1])
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).ellipse((0, 0, size[0] - 1, size[1] - 1), fill=255)
    image.paste(face.resize(size), box[:2], mask)


def _box(box: tuple[float, float, float, float]) -> tuple[int, int, int, int]:
    left, top, right, bottom = box
    return int(left), int(top), int(right) + 1, int(bottom) + 1


def load_faces(directory: Path | None) -> list[Image.Image]:
    if directory is None:
        return []
    faces = [Image.open(path).convert("RGB") for path in sorted(directory.glob("face-*.png"))]
    if not faces:
        raise ValueError(f"no face-*.png in {directory}; run snipmood-faces first")
    return faces


def write_dataset(out: Path, count: int, seed: int, faces: Sequence[Image.Image] = ()) -> Path:
    images = out / "images"
    images.mkdir(parents=True, exist_ok=True)
    manifest = []
    for index in range(count):
        image, sample = generate(seed + index, faces=faces)
        image.save(images / sample.name, optimize=False)
        manifest.append(asdict(sample))
    labels = out / "labels.json"
    labels.write_text(
        json.dumps(
            {"generator": "snipmood-synth/4", "seed": seed, "samples": manifest},
            indent=1,
        )
    )
    return labels


def write_chat_fixture(path: Path, count: int, seed: int, group: bool = False) -> Path:
    """Writes the line positions, texts, and backgrounds of synthetic chats, with their true messages, as JSON.

    The fixture holds text only, no images, so the chat reader in `core` can be tested on the JVM.
    """
    chats = []
    for index in range(count):
        _, sample = generate(seed + index, group=group)
        lines = sorted([*sample.chrome, *sample.lines], key=lambda line: (line.box[1], line.box[0]))
        chats.append(
            {
                "width": sample.width,
                "height": sample.height,
                "lines": [
                    {"text": line.text, "box": list(line.box), "background": list(line.background or (0, 0, 0))}
                    for line in lines
                ],
                "messages": [{k: v for k, v in asdict(m).items() if v is not None} for m in sample.messages],
            }
        )
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps({"generator": "snipmood-synth/4", "seed": seed, "chats": chats}, ensure_ascii=False, indent=1)
    )
    return path


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Generate labeled synthetic chat screenshots.")
    parser.add_argument("out", type=Path)
    parser.add_argument("--count", type=int, default=100)
    parser.add_argument("--seed", type=int, default=1)
    parser.add_argument("--faces", type=Path, help="directory from snipmood-faces; adds face avatars and photos")
    parser.add_argument(
        "--chat-fixture", action="store_true", help="write OUT as a JSON chat fixture instead of images"
    )
    parser.add_argument("--group", action="store_true", help="group chats with named speakers")
    args = parser.parse_args(argv)
    if args.chat_fixture:
        print(f"wrote {write_chat_fixture(args.out, args.count, args.seed, args.group)}")
        return 0
    labels = write_dataset(args.out, args.count, args.seed, load_faces(args.faces))
    print(f"wrote {args.count} images and {labels}")
    return 0
