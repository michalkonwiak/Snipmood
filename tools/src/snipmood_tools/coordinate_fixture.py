"""Write PNG fixtures in which every pixel's color encodes its own coordinates.

A pixel at (x, y) has the 24-bit RGB value y * 4096 + x. Every pixel in an image up to
4096 by 4096 is therefore unique, so a leak test can tell exactly which source pixel,
if any, reached an exported image.
"""

from __future__ import annotations

import argparse
import struct
import zlib
from pathlib import Path

MAX_SIDE = 4096


def pixel_at(x: int, y: int) -> tuple[int, int, int]:
    if not (0 <= x < MAX_SIDE and 0 <= y < MAX_SIDE):
        raise ValueError(f"coordinate ({x}, {y}) is outside 0..{MAX_SIDE - 1}")
    value = y * MAX_SIDE + x
    return (value >> 16) & 0xFF, (value >> 8) & 0xFF, value & 0xFF


def coordinates_of(rgb: tuple[int, int, int]) -> tuple[int, int]:
    value = (rgb[0] << 16) | (rgb[1] << 8) | rgb[2]
    return value % MAX_SIDE, value // MAX_SIDE


def _chunk(kind: bytes, data: bytes) -> bytes:
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)


def encode_png(width: int, height: int) -> bytes:
    if not (1 <= width <= MAX_SIDE and 1 <= height <= MAX_SIDE):
        raise ValueError(f"size {width}x{height} is outside 1..{MAX_SIDE}")
    rows = bytearray()
    for y in range(height):
        rows.append(0)
        for x in range(width):
            rows.extend(pixel_at(x, y))
    header = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + _chunk(b"IHDR", header)
        + _chunk(b"IDAT", zlib.compress(bytes(rows), 9))
        + _chunk(b"IEND", b"")
    )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Write a coordinate-encoded PNG fixture.")
    parser.add_argument("width", type=int)
    parser.add_argument("height", type=int)
    parser.add_argument("output", type=Path)
    args = parser.parse_args(argv)
    args.output.write_bytes(encode_png(args.width, args.height))
    return 0
