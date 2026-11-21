import struct
import zlib

import pytest
from hypothesis import given
from hypothesis import strategies as st

from snipmood_tools.coordinate_fixture import MAX_SIDE, coordinates_of, encode_png, pixel_at

coordinate = st.integers(min_value=0, max_value=MAX_SIDE - 1)


def decode_rgb_png(data: bytes) -> tuple[int, int, list[tuple[int, int, int]]]:
    assert data[:8] == b"\x89PNG\r\n\x1a\n"
    offset, idat, width, height = 8, b"", 0, 0
    while offset < len(data):
        (length,) = struct.unpack(">I", data[offset : offset + 4])
        kind = data[offset + 4 : offset + 8]
        body = data[offset + 8 : offset + 8 + length]
        if kind == b"IHDR":
            width, height = struct.unpack(">II", body[:8])
        elif kind == b"IDAT":
            idat += body
        offset += 12 + length
    raw = zlib.decompress(idat)
    stride = 1 + width * 3
    pixels: list[tuple[int, int, int]] = []
    for y in range(height):
        row = raw[y * stride : (y + 1) * stride]
        assert row[0] == 0
        pixels.extend((row[1 + 3 * x], row[2 + 3 * x], row[3 + 3 * x]) for x in range(width))
    return width, height, pixels


@given(coordinate, coordinate)
def test_coordinates_round_trip(x: int, y: int) -> None:
    assert coordinates_of(pixel_at(x, y)) == (x, y)


@given(coordinate, coordinate, coordinate, coordinate)
def test_distinct_coordinates_have_distinct_colors(x1: int, y1: int, x2: int, y2: int) -> None:
    if (x1, y1) != (x2, y2):
        assert pixel_at(x1, y1) != pixel_at(x2, y2)


@given(st.integers(min_value=1, max_value=64), st.integers(min_value=1, max_value=64))
def test_png_pixels_are_unique_and_decode_to_their_coordinates(width: int, height: int) -> None:
    decoded_width, decoded_height, pixels = decode_rgb_png(encode_png(width, height))
    assert (decoded_width, decoded_height) == (width, height)
    assert len(set(pixels)) == width * height
    for index, rgb in enumerate(pixels):
        assert coordinates_of(rgb) == (index % width, index // width)


def test_rejects_sizes_beyond_unique_range() -> None:
    with pytest.raises(ValueError):
        encode_png(MAX_SIDE + 1, 1)
