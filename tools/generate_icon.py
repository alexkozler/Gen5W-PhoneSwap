"""Draw the monochrome Phone Swap package and launcher icon."""
import math
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SIZE = 192
BACKGROUND = (45, 48, 51, 255)
FRAME = (243, 245, 246, 255)
SCREEN = (166, 172, 176, 255)
CAMERA = (45, 48, 51, 255)
ARROWS = (
    (30, 13, 69, 13), (63, 7, 69, 13), (63, 19, 69, 13),
    (70, 87, 31, 87), (37, 81, 31, 87), (37, 93, 31, 87),
)


def rounded(x, y, left, top, right, bottom, radius):
    dx = max(left + radius - x, 0, x - right + radius)
    dy = max(top + radius - y, 0, y - bottom + radius)
    return math.hypot(dx, dy) <= radius


def distance(x, y, ax, ay, bx, by):
    length2 = (bx - ax) ** 2 + (by - ay) ** 2
    t = max(0, min(1, ((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / length2))
    return math.hypot(x - ax - t * (bx - ax), y - ay - t * (by - ay))


def sample(x, y):
    x *= 100 / SIZE
    y *= 100 / SIZE
    if not rounded(x, y, 2, 2, 98, 98, 19):
        return (0, 0, 0, 0)
    for left in (15, 55):
        if rounded(x, y, left, 23, left + 30, 77, 5.5):
            if rounded(x, y, left + 2.8, 25.8, left + 27.2, 74.2, 3):
                # An edge-to-edge display, with a front camera and gesture bar.
                if left == 15 and rounded(x, y, left + 10, 27, left + 20, 30.5, 1.75):
                    return CAMERA
                if left == 55 and math.hypot(x - left - 15, y - 29) <= 1.9:
                    return CAMERA
                if rounded(x, y, left + 9, 69.5, left + 21, 71.5, 1):
                    return CAMERA
                return SCREEN
            return FRAME
    if any(distance(x, y, *segment) <= 2.1 for segment in ARROWS):
        return FRAME
    return BACKGROUND


def chunk(name, data):
    body = name + data
    return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)


def main():
    rows = bytearray()
    for y in range(SIZE):
        rows.append(0)
        for x in range(SIZE):
            samples = [sample(x + dx, y + dy) for dx in (.25, .75) for dy in (.25, .75)]
            alpha = sum(pixel[3] for pixel in samples)
            rows.extend(sum(pixel[c] * pixel[3] for pixel in samples) // alpha if alpha else 0
                        for c in range(3))
            rows.append(alpha // 4)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))
    (ROOT / "package/icon.png").write_bytes(png)
    (ROOT / "app/res/drawable-nodpi/ic_phone_swap.png").write_bytes(png)


if __name__ == "__main__":
    main()
