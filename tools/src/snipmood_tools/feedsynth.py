"""Generate synthetic feed post screenshots with their true media box, author, and caption.

The layout is a made-up social app, not a copy of any real one. Media are generated gradients with shapes, names
are fake syllables, and counts are random, so the output may be committed and used in public tests.
"""

from __future__ import annotations

import argparse
import json
import random
from dataclasses import asdict, dataclass, field
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

from snipmood_tools.synth import FONT_PATH, SYLLABLES, WORDS, Line, _box

CHROME_TEMPLATES = (
    ("{n} likes", "en"),
    ("Liked by {u} and {n} others", "en"),
    ("View all {c} comments", "en"),
    ("{h} hours ago", "en"),
    ("{n} polubień", "pl"),
    ("Zobacz wszystkie komentarze ({c})", "pl"),
    ("{h} godz. temu", "pl"),
)


@dataclass
class FeedSample:
    name: str
    width: int
    height: int
    dark: bool
    media: tuple[int, int, int, int]
    author: str
    caption: str
    lines: list[Line] = field(default_factory=list)


def _username(rnd: random.Random) -> str:
    return (
        "".join(rnd.choice(SYLLABLES) for _ in range(rnd.randint(2, 4)))
        + rnd.choice(("", "_", "."))
        + str(rnd.randint(1, 99))
    )


def _media(rnd: random.Random, size: tuple[int, int]) -> Image.Image:
    """A synthetic photo: a vertical gradient with a few soft shapes, never uniform enough to look like a page."""
    w, h = size
    top = tuple(rnd.randint(40, 220) for _ in range(3))
    bottom = tuple(rnd.randint(40, 220) for _ in range(3))
    image = Image.new("RGB", size)
    draw = ImageDraw.Draw(image)
    for y in range(h):
        t = y / max(1, h - 1)
        draw.line((0, y, w, y), fill=tuple(int(a + (b - a) * t) for a, b in zip(top, bottom, strict=True)))
    for _ in range(rnd.randint(3, 7)):
        x0, y0 = rnd.randint(0, w - 80), rnd.randint(0, h - 80)
        r = rnd.randint(40, w // 3)
        draw.ellipse((x0, y0, x0 + r, y0 + r), fill=tuple(rnd.randint(0, 255) for _ in range(3)))
    return image


def generate_feed(seed: int, width: int = 1080, height: int = 2400) -> tuple[Image.Image, FeedSample]:
    rnd = random.Random(seed)
    dark = rnd.random() < 0.5
    page = (12, 12, 14) if dark else (255, 255, 255)
    ink = (240, 240, 244) if dark else (16, 16, 20)
    muted = (150, 150, 158) if dark else (110, 110, 118)
    font = ImageFont.truetype(str(FONT_PATH), 40)
    small = ImageFont.truetype(str(FONT_PATH), 34)
    image = Image.new("RGB", (width, height), page)
    draw = ImageDraw.Draw(image)
    author = _username(rnd)
    caption_words = [rnd.choice(WORDS) for _ in range(rnd.randint(4, 22))]
    sample = FeedSample(f"feed-{seed:06d}.png", width, height, dark, (0, 0, 0, 0), author, " ".join(caption_words))

    def text(xy: tuple[int, int], value: str, f: ImageFont.FreeTypeFont, fill: tuple[int, int, int]) -> None:
        draw.text(xy, value, font=f, fill=fill)
        sample.lines.append(Line(_box(draw.textbbox(xy, value, font=f)), value, page))

    text((40, 18), f"{rnd.randint(0, 23):02d}:{rnd.randint(0, 59):02d}", small, ink)
    text((40, 100), rnd.choice(("Home", "Feed", "Główna")), font, ink)
    y = 200 + rnd.randint(0, 120)
    draw.ellipse((40, y, 120, y + 80), fill=tuple(rnd.randint(60, 220) for _ in range(3)))
    text((140, y + 20), author, font, ink)
    draw.text((width - 90, y + 14), "...", font=font, fill=ink)
    y += 110
    media_h = rnd.choice((width, int(width * 1.25), int(width * 0.75)))
    media_h = min(media_h, height - y - 700)
    image.paste(_media(rnd, (width, media_h)), (0, y))
    sample.media = (0, y, width, y + media_h)
    y += media_h + 30
    for i in range(3):
        draw.ellipse((40 + i * 90, y, 100 + i * 90, y + 60), outline=ink, width=5)
    y += 100
    lang_en = rnd.random() < 0.5
    chrome = [t for t, lang in CHROME_TEMPLATES if (lang == "en") == lang_en]
    fill_in = {
        "n": f"{rnd.randint(2, 9999):,}".replace(",", " "),
        "u": _username(rnd),
        "c": rnd.randint(2, 300),
        "h": rnd.randint(1, 23),
    }
    text((40, y), chrome[0].format(**fill_in), font, ink)
    y += 70
    # The caption starts with the author's name, as feeds usually show it, and wraps like body text.
    words = [author, *caption_words]
    line_words: list[str] = []
    for word in words:
        trial = " ".join([*line_words, word])
        if draw.textlength(trial, font=font) > width - 80 and line_words:
            text((40, y), " ".join(line_words), font, ink)
            y += 56
            line_words = [word]
        else:
            line_words.append(word)
    text((40, y), " ".join(line_words), font, ink)
    y += 76
    for template in chrome[1:]:
        if y > height - 260:
            break
        text((40, y), template.format(**fill_in), small, muted)
        y += 60
    for i in range(5):
        x = 80 + i * (width - 160) // 4
        draw.rectangle((x - 26, height - 130, x + 26, height - 78), outline=ink, width=5)
    return image, sample


def write_feed_fixture(path: Path, count: int, seed: int) -> Path:
    """Writes the lines, media box, author, and caption of synthetic feed posts as text-only JSON."""
    posts = []
    for index in range(count):
        _, sample = generate_feed(seed + index)
        data = asdict(sample)
        data["lines"] = [
            {"text": ln.text, "box": list(ln.box), "background": list(ln.background or (0, 0, 0))}
            for ln in sample.lines
        ]
        posts.append(data)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps({"generator": "snipmood-feedsynth/1", "seed": seed, "posts": posts}, ensure_ascii=False, indent=1)
    )
    return path


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Generate synthetic feed post screenshots or a text fixture.")
    parser.add_argument("out", type=Path)
    parser.add_argument("--count", type=int, default=20)
    parser.add_argument("--seed", type=int, default=1)
    parser.add_argument("--fixture", action="store_true", help="write OUT as a JSON fixture instead of images")
    args = parser.parse_args(argv)
    if args.fixture:
        print(f"wrote {write_feed_fixture(args.out, args.count, args.seed)}")
        return 0
    (args.out / "images").mkdir(parents=True, exist_ok=True)
    manifest = []
    for index in range(args.count):
        image, sample = generate_feed(args.seed + index)
        image.save(args.out / "images" / sample.name)
        manifest.append({**asdict(sample), "lines": [asdict(ln) for ln in sample.lines]})
    (args.out / "labels.json").write_text(
        json.dumps({"generator": "snipmood-feedsynth/1", "samples": manifest}, ensure_ascii=False, indent=1)
    )
    print(f"wrote {args.count} images to {args.out}")
    return 0
