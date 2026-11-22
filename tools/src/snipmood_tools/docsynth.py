"""Generate synthetic text screens (settings, articles, notifications) with their true blocks, and a fixture that mixes
chats, feed posts, and text screens with their true kind for the screen classifier.

Layouts are made up, texts are fake, and nothing copies a real app, so the output may be committed.
"""

from __future__ import annotations

import argparse
import json
import random
from dataclasses import dataclass, field
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

from snipmood_tools.feedsynth import generate_feed
from snipmood_tools.synth import FONT_PATH, WORDS, Line, _box, fake_name, generate

SETTINGS = (
    "Wi-Fi",
    "Bluetooth",
    "Display",
    "Sound",
    "Battery",
    "Storage",
    "Privacy",
    "Location",
    "Accounts",
    "About phone",
    "Wyświetlacz",
    "Dźwięk",
    "Bateria",
    "Pamięć",
    "Prywatność",
    "Lokalizacja",
    "Konta",
)


@dataclass
class TextScreen:
    name: str
    width: int
    height: int
    dark: bool
    page: tuple[int, int, int]
    blocks: list[dict[str, object]] = field(default_factory=list)
    lines: list[Line] = field(default_factory=list)


def _sentence(rnd: random.Random, n: int) -> str:
    words = [rnd.choice(WORDS) for _ in range(n)]
    return " ".join(words).capitalize() + "."


def generate_text_screen(seed: int, width: int = 1080, height: int = 2400) -> tuple[Image.Image, TextScreen]:
    rnd = random.Random(seed)
    dark = rnd.random() < 0.5
    page = (16, 16, 18) if dark else (248, 248, 250)
    card = (34, 34, 38) if dark else (255, 255, 255)
    ink = (236, 236, 240) if dark else (20, 20, 24)
    muted = (150, 150, 158) if dark else (100, 100, 108)
    big = ImageFont.truetype(str(FONT_PATH), 64)
    body = ImageFont.truetype(str(FONT_PATH), 40)
    small = ImageFont.truetype(str(FONT_PATH), 32)
    image = Image.new("RGB", (width, height), page)
    draw = ImageDraw.Draw(image)
    kind = rnd.choice(("settings", "article", "notifications"))
    screen = TextScreen(f"text-{seed:06d}.png", width, height, dark, page)

    def text(
        xy: tuple[int, int],
        value: str,
        font: ImageFont.FreeTypeFont,
        fill: tuple[int, int, int],
        bg: tuple[int, int, int],
    ) -> int:
        draw.text(xy, value, font=font, fill=fill)
        # OCR line boxes follow the font size, not the ink of each glyph, so the box spans the font's line height.
        ink = _box(draw.textbbox(xy, value, font=font))
        box = (ink[0], xy[1], ink[2], xy[1] + int(font.size * 1.2))
        screen.lines.append(Line(box, value, bg))
        return box[3]

    text((40, 18), f"{rnd.randint(0, 23):02d}:{rnd.randint(0, 59):02d}", small, ink, page)
    y = 140
    title = {
        "settings": rnd.choice(("Settings", "Ustawienia")),
        "article": _sentence(rnd, rnd.randint(3, 6))[:-1],
        "notifications": rnd.choice(("Notifications", "Powiadomienia")),
    }[kind]
    y = text((56, y), title, big, ink, page) + 60
    screen.blocks.append({"heading": True, "text": title})
    if kind == "settings":
        for label in rnd.sample(SETTINGS, rnd.randint(5, 8)):
            if y > height - 360:
                break
            draw.rounded_rectangle((40, y, width - 40, y + 150), radius=36, fill=card)
            draw.ellipse((80, y + 45, 140, y + 105), fill=tuple(rnd.randint(60, 200) for _ in range(3)))
            text((180, y + 30), label, body, ink, card)
            sub = _sentence(rnd, rnd.randint(2, 4))
            text((180, y + 86), sub, small, muted, card)
            screen.blocks.append({"heading": False, "text": f"{label}\n{sub}"})
            y += 170
    elif kind == "article":
        for _ in range(rnd.randint(2, 4)):
            words = [rnd.choice(WORDS) for _ in range(rnd.randint(12, 40))]
            words[0] = words[0].capitalize()
            lines: list[str] = []
            current: list[str] = []
            for word in words:
                trial = " ".join([*current, word])
                if draw.textlength(trial, font=body) > width - 112 and current:
                    lines.append(" ".join(current))
                    current = [word]
                else:
                    current.append(word)
            lines.append(" ".join(current))
            if y + len(lines) * 56 > height - 300:
                break
            for line in lines:
                text((56, y), line, body, ink, page)
                y += 56
            screen.blocks.append({"heading": False, "text": " ".join(lines)})
            y += 50
    else:
        for _ in range(rnd.randint(4, 7)):
            if y > height - 380:
                break
            draw.rounded_rectangle((40, y, width - 40, y + 170), radius=36, fill=card)
            app = fake_name(rnd)
            text((80, y + 26), app, small, muted, card)
            message = _sentence(rnd, rnd.randint(3, 7))
            text((80, y + 80), message, body, ink, card)
            screen.blocks.append({"heading": False, "text": f"{app}\n{message}"})
            y += 190
    for i in range(3):
        x = 200 + i * 340
        draw.rectangle((x - 22, height - 110, x + 22, height - 70), outline=ink, width=4)
    return image, screen


def _page_of(image: Image.Image) -> tuple[int, int, int]:
    colors = image.getcolors(maxcolors=1 << 20) or []
    if not colors:
        return (0, 0, 0)
    _, color = max(colors, key=lambda c: c[0])
    assert isinstance(color, tuple)
    return (int(color[0]), int(color[1]), int(color[2]))


def write_kinds_fixture(path: Path, count: int, seed: int) -> Path:
    """Text-only fixture of chats, feed posts, and text screens: true kind, page color, lines, and media."""
    samples = []
    for index in range(count):
        s = seed + index
        for kind in ("CHAT", "POST", "TEXT"):
            if kind == "CHAT":
                image, chat = generate(s, group=index % 2 == 1)
                lines, media = [*chat.chrome, *chat.lines], None
            elif kind == "POST":
                image, post = generate_feed(s)
                lines, media = post.lines, list(post.media)
            else:
                image, screen = generate_text_screen(s)
                lines, media = screen.lines, None
            samples.append(
                {
                    "kind": kind,
                    "width": image.width,
                    "height": image.height,
                    "page": list(_page_of(image)),
                    "media": media,
                    "lines": [
                        {"text": ln.text, "box": list(ln.box), "background": list(ln.background or (0, 0, 0))}
                        for ln in lines
                    ],
                }
            )
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps({"generator": "snipmood-docsynth/1", "seed": seed, "samples": samples}, ensure_ascii=False, indent=1)
    )
    return path


def write_text_fixture(path: Path, count: int, seed: int) -> Path:
    screens = []
    for index in range(count):
        _, screen = generate_text_screen(seed + index)
        screens.append(
            {
                "width": screen.width,
                "height": screen.height,
                "blocks": screen.blocks,
                "lines": [
                    {"text": ln.text, "box": list(ln.box), "background": list(ln.background or (0, 0, 0))}
                    for ln in screen.lines
                ],
            }
        )
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps({"generator": "snipmood-docsynth/1", "seed": seed, "screens": screens}, ensure_ascii=False, indent=1)
    )
    return path


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Generate synthetic text screens, or fixtures for the screen classifier."
    )
    parser.add_argument("out", type=Path)
    parser.add_argument("--count", type=int, default=20)
    parser.add_argument("--seed", type=int, default=1)
    parser.add_argument("--kinds-fixture", action="store_true", help="write a mixed-kind JSON fixture")
    parser.add_argument("--text-fixture", action="store_true", help="write a text-screen JSON fixture")
    args = parser.parse_args(argv)
    if args.kinds_fixture:
        print(f"wrote {write_kinds_fixture(args.out, args.count, args.seed)}")
    elif args.text_fixture:
        print(f"wrote {write_text_fixture(args.out, args.count, args.seed)}")
    else:
        (args.out / "images").mkdir(parents=True, exist_ok=True)
        for index in range(args.count):
            image, screen = generate_text_screen(args.seed + index)
            image.save(args.out / "images" / screen.name)
        print(f"wrote {args.count} images to {args.out}")
    return 0
