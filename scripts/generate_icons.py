#!/usr/bin/env python3
"""Pure-Python anti-aliased generator for UNCAP launcher icons (Midnight Black + Electric Blue)."""
import math
import os
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}


def write_png(path: str, w: int, h: int, pixels: bytes) -> None:
    def chunk(tag: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = bytearray()
    stride = w * 4
    for y in range(h):
        raw.append(0)
        raw.extend(pixels[y * stride : (y + 1) * stride])
    ihdr = struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b"")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)


def blend(bg, fg, a: float):
    t = max(0.0, min(1.0, a))
    return (bg[0] * (1 - t) + fg[0] * t, bg[1] * (1 - t) + fg[1] * t, bg[2] * (1 - t) + fg[2] * t)


def render(size: int, round_mask: bool = False) -> bytes:
    out = bytearray(size * size * 4)
    s = size / 108.0
    for y in range(size):
        for x in range(size):
            px = (x + 0.5) / s
            py = (y + 0.5) / s
            rx = px - 54.0
            ry = py - 54.0
            r = math.hypot(rx, ry)

            # Deep midnight blue/black radial ambient base
            glow = max(0.0, 1.0 - r / 64.0) ** 2.0
            col = (5.0 + glow * 16.0, 8.0 + glow * 34.0, 16.0 + glow * 72.0)

            # Outer glowing electric-blue unlocked arc (gap at top-right)
            angle = math.degrees(math.atan2(ry, rx))
            in_gap = -68.0 < angle < -18.0
            d_ring = abs(r - 36.0)
            if not in_gap:
                a_glow = math.exp(-d_ring * 0.28) * 0.45
                # Gradient from electric blue to cyan
                t = (rx + 40.0) / 80.0
                fg = blend((56.0, 123.0, 255.0), (0.0, 212.0, 255.0), t)
                col = blend(col, fg, a_glow)
                core = max(0.0, min(1.0, 4.2 - d_ring))
                col = blend(col, fg, core * 0.96)

            # Inner subtle glass disc
            if r < 29.0:
                col = blend(col, (14.0, 26.0, 52.0), 0.65)
            d_in = abs(r - 28.5)
            col = blend(col, (200.0, 225.0, 255.0), max(0.0, min(1.0, 1.1 - d_in)) * 0.28)

            # Stylized unlocked U-portal arrow in center
            d_left = abs(rx + 10.5) if -8.0 <= ry <= 10.0 else math.hypot(rx + 10.5, max(0.0, abs(ry - 1.0) - 9.0))
            d_right = abs(rx - 10.5) if -8.0 <= ry <= 10.0 else math.hypot(rx - 10.5, max(0.0, abs(ry - 1.0) - 9.0))
            d_bot = abs(math.hypot(rx, ry - 9.0) - 10.5) if ry >= 9.0 else 999.0
            d_u = min(d_left, d_right, d_bot)
            col = blend(col, (0.0, 212.0, 255.0), math.exp(-max(0.0, d_u - 2.0) * 0.45) * 0.35)
            col = blend(col, (240.0, 248.0, 255.0), max(0.0, min(1.0, 3.0 - d_u)) * 0.96)

            # Bright cyan spark dot in the "uncapped" gap
            d_dot = math.hypot(rx - 26.5, ry - (-24.5))
            col = blend(col, (0.0, 212.0, 255.0), math.exp(-d_dot * 0.26) * 0.55)
            col = blend(col, (220.0, 252.0, 255.0), max(0.0, min(1.0, 4.4 - d_dot)) * 0.98)

            if round_mask:
                alpha = max(0.0, min(1.0, (51.5 - r) * s * 0.9))
            else:
                qx = max(abs(rx) - 38.0, 0.0)
                qy = max(abs(ry) - 38.0, 0.0)
                alpha = max(0.0, min(1.0, (13.0 - math.hypot(qx, qy)) * s * 0.9))

            i = (y * size + x) * 4
            out[i] = int(max(0, min(255, col[0])))
            out[i + 1] = int(max(0, min(255, col[1])))
            out[i + 2] = int(max(0, min(255, col[2])))
            out[i + 3] = int(max(0, min(255, alpha * 255.0)))
    return bytes(out)


def main() -> None:
    for folder, sz in SIZES.items():
        write_png(os.path.join(RES, folder, "ic_launcher.png"), sz, sz, render(sz, False))
        write_png(os.path.join(RES, folder, "ic_launcher_round.png"), sz, sz, render(sz, True))
    os.makedirs(os.path.join(ROOT, "docs"), exist_ok=True)
    write_png(os.path.join(ROOT, "docs", "uncap-logo.png"), 512, 512, render(512, False))
    print("Generated UNCAP icons.")


if __name__ == "__main__":
    main()
