#!/usr/bin/env python3
"""Generate every Emmaus app-icon asset from tools/icon-master.png.

The artwork is the owner-approved "Book-path emblem" (mockup 3), revised
2026-12-22: a warm chestnut-brown rounded tile with subtle thin-line gold
mosaic and a gold border, an open book whose page becomes a winding path, and a
fine gold lantern whose glass housing and gently wavy flame glow on top.  The master artwork is
kept at tools/icon-master.png (1024x1024, opaque, white outside the tile).
This script crops the tile out of the master, applies the rounded tile mask
(matching the macOS/Linux/Windows rounded-tile convention with a transparent
margin) and derives every platform asset with no third-party dependencies
(Python 3 standard library only, so it runs on Linux CI and macOS).

Outputs
-------
macOS:
  Resources/AppIcon.icns                      multi-resolution ICNS (16..1024)
  Resources/AppIcon.iconset/icon_*.png        local iconset (gitignored)
  Resources/AppIcon-1024.png                  local 1024 master (gitignored)
iOS:
  ios/Emmaus/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png
                                              opaque 1024 RGB, brown tile bg
Android:
  android/app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/
      ic_launcher.png                          48/72/96/144/192 legacy
      ic_launcher_foreground.png               108/162/216/324/432 adaptive
Linux / Play / Compose desktop:
  docs/play/icon-512.png                      Play listing and AppImage icon
  desktop/src/main/resources/icon.png         512 window/Linux package icon
Windows / Compose desktop:
  desktop/src/main/resources/icon.ico         multi-size 16..256 ICO

Regenerate with:

    python3 tools/make_icons.py

Requires tools/icon-master.png (checked in).  Do not edit derived icons by
hand; re-run the script instead.
"""

from __future__ import annotations

import math
import struct
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MASTER_PATH = ROOT / "tools" / "icon-master.png"

# --- Geometry in 1024-unit master coordinates ------------------------------
# The master is a 1024x1024 opaque render: white background, drop shadow and a
# rounded parchment tile with a gold border.  These bounds sit just inside the
# tile's outer edge (measured from the master) so no white halo or shadow is
# ever included.
CROP_X0 = 34
CROP_Y0 = 34
CROP_X1 = 989  # exclusive
CROP_Y1 = 989  # exclusive

CANVAS = 1024
TILE_INSET = 44  # transparent margin around the rounded tile in 1024 units
TILE_RADIUS = 200  # corner radius on the 936px tile (source radius ~196)

# iOS/Android legacy use the same tile; iOS composites it on this opaque
# brown tone matching the mosaic tile edge (so the rounded corners blend in).
IOS_BG = (0xA5, 0x49, 0x1C)

# Android adaptive foreground: 744x744 of the tile interior (inside the gold
# border), edge-clamped outwards to fill the full 108dp layer (seamless
# parchment, no border, no seams).  In the master, the emblem's farthest dark
# pixel from the tile centre is 392 px away (book lower-left corner); scaling
# the 1132px edge-clamped square to the layer keeps that at 0.346 * layer =
# 37.4dp radius, the same extent as the previous adaptive foreground.
INNER_X0 = 140
INNER_Y0 = 140
INNER_X1 = 884  # exclusive
INNER_Y1 = 884  # exclusive
ADAPTIVE_EXTENT = 1132  # 744 + 2 * 194 of edge-clamped parchment

# Android legacy launcher margin: 8/192 = 44/1024 (~4.2%).
# macOS/Linux/Windows/Play icon: same rounded-tile composition as before.

# --- File targets -----------------------------------------------------------
IOS_ICON = ROOT / "ios/Emmaus/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png"
ANDROID_RES = ROOT / "android/app/src/main/res"
ANDROID_DENSITIES = {
    "mdpi": 1.0,
    "hdpi": 1.5,
    "xhdpi": 2.0,
    "xxhdpi": 3.0,
    "xxxhdpi": 4.0,
}
PLAY_ICON = ROOT / "docs/play/icon-512.png"
DESKTOP_RES = ROOT / "desktop/src/main/resources"
DESKTOP_ICON_PNG = DESKTOP_RES / "icon.png"
DESKTOP_ICON_ICO = DESKTOP_RES / "icon.ico"
MAC_ICNS = ROOT / "Resources/AppIcon.icns"
MAC_ICONSET = ROOT / "Resources/AppIcon.iconset"
MAC_PNG_1024 = ROOT / "Resources/AppIcon-1024.png"

ICO_SIZES = [16, 24, 32, 48, 64, 128, 256]
ICNS_ENTRIES = [
    ("icp4", 16),
    ("icp5", 32),
    ("icp6", 64),
    ("ic07", 128),
    ("ic08", 256),
    ("ic09", 512),
    ("ic10", 1024),
    ("ic11", 32),   # 16@2x
    ("ic12", 64),   # 32@2x
    ("ic13", 256),  # 128@2x
    ("ic14", 512),  # 256@2x
]


# --- Minimal PNG reader / writer (stdlib only) -----------------------------
def read_png(path: Path):
    """Read an 8-bit RGB or RGBA non-interlaced PNG into (w, h, rows RGB)."""
    data = path.read_bytes()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError(f"{path} is not a PNG")
    pos = 8
    width = height = bit_depth = color_type = interlace = None
    idat = bytearray()
    while pos < len(data):
        length, ctype = struct.unpack(">I4s", data[pos : pos + 8])
        chunk = data[pos + 8 : pos + 8 + length]
        pos += 12 + length
        if ctype == b"IHDR":
            width, height, bit_depth, color_type, _c, _f, interlace = struct.unpack(
                ">IIBBBBB", chunk
            )
        elif ctype == b"IDAT":
            idat += chunk
        elif ctype == b"IEND":
            break
    if bit_depth != 8 or interlace != 0 or color_type not in (2, 6):
        raise ValueError("master PNG must be 8-bit RGB or RGBA, non-interlaced")
    bpp = 3 if color_type == 2 else 4
    raw = zlib.decompress(bytes(idat))
    stride = width * bpp
    rows = []
    prev = bytearray(stride)
    p = 0
    for _y in range(height):
        ftype = raw[p]
        p += 1
        line = bytearray(raw[p : p + stride])
        p += stride
        if ftype == 1:
            for i in range(bpp, stride):
                line[i] = (line[i] + line[i - bpp]) & 0xFF
        elif ftype == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif ftype == 3:
            for i in range(stride):
                a = line[i - bpp] if i >= bpp else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif ftype == 4:
            for i in range(stride):
                a = line[i - bpp] if i >= bpp else 0
                b = prev[i]
                c = prev[i - bpp] if i >= bpp else 0
                pa = abs(b - c)
                pb = abs(a - c)
                pc = abs(a + b - 2 * c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        elif ftype != 0:
            raise ValueError(f"unsupported PNG filter {ftype}")
        prev = line
        rows.append(
            [(line[i], line[i + 1], line[i + 2]) for i in range(0, stride, bpp)]
        )
    return width, height, rows


def _paeth(a: int, b: int, c: int) -> int:
    p = a + b - c
    pa = abs(p - a)
    pb = abs(p - b)
    pc = abs(p - c)
    if pa <= pb and pa <= pc:
        return a
    if pb <= pc:
        return b
    return c


def encode_png(rows, alpha: bool) -> bytes:
    """Encode rows of (r,g,b) or (r,g,b,a) tuples as an 8-bit PNG."""
    height = len(rows)
    width = len(rows[0])
    bpp = 4 if alpha else 3
    stride = width * bpp
    raw = bytearray()
    prev = bytes(stride)
    # Filter heuristic: try None/Sub/Up/Paeth per row, pick lowest sum of abs.
    for y in range(height):
        row = rows[y]
        cur = bytearray()
        for px in row:
            cur += bytes(px)
        cur = bytes(cur)
        candidates = []
        # 0 None
        candidates.append((sum(min(b, 256 - b) for b in cur), 0, cur))
        # 1 Sub
        sub = bytearray(stride)
        for i in range(stride):
            a = cur[i - bpp] if i >= bpp else 0
            sub[i] = (cur[i] - a) & 0xFF
        candidates.append((sum(min(b, 256 - b) for b in sub), 1, bytes(sub)))
        # 2 Up
        up = bytearray(stride)
        for i in range(stride):
            up[i] = (cur[i] - prev[i]) & 0xFF
        candidates.append((sum(min(b, 256 - b) for b in up), 2, bytes(up)))
        # 4 Paeth
        pae = bytearray(stride)
        for i in range(stride):
            a = cur[i - bpp] if i >= bpp else 0
            b = prev[i]
            c = prev[i - bpp] if i >= bpp else 0
            pae[i] = (cur[i] - _paeth(a, b, c)) & 0xFF
        candidates.append((sum(min(b, 256 - b) for b in pae), 4, bytes(pae)))
        _score, ftype, filtered = min(candidates, key=lambda t: t[0])
        raw.append(ftype)
        raw += filtered
        prev = cur

    def chunk(ctype: bytes, payload: bytes) -> bytes:
        return (
            struct.pack(">I", len(payload))
            + ctype
            + payload
            + struct.pack(">I", zlib.crc32(ctype + payload) & 0xFFFFFFFF)
        )

    ihdr = struct.pack(
        ">IIBBBBB", width, height, 8, 6 if alpha else 2, 0, 0, 0
    )
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", ihdr)
        + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
        + chunk(b"IEND", b"")
    )


# --- Lanczos resampling ----------------------------------------------------
def _lanczos_weights(src_len: int, dst_len: int):
    """Precompute anti-aliased Lanczos-3 taps for a 1-D resize."""
    scale = src_len / dst_len
    support = 3.0 * max(1.0, scale)
    inv = 1.0 / max(1.0, scale)
    table = []
    for i in range(dst_len):
        center = (i + 0.5) * scale - 0.5
        left = int(math.floor(center - support))
        right = int(math.ceil(center + support))
        taps = []
        total = 0.0
        for j in range(left, right + 1):
            x = (center - j) * inv
            if abs(x) < 3.0:
                if x == 0.0:
                    w = 1.0
                else:
                    px = math.pi * x
                    w = (math.sin(px) / px) * (
                        math.sin(px / 3.0) / (px / 3.0)
                    )
            else:
                w = 0.0
            if w != 0.0:
                jj = 0 if j < 0 else (src_len - 1 if j >= src_len else j)
                taps.append((jj, w))
                total += w
        table.append([(jj, w / total) for jj, w in taps])
    return table


def resize_rgb(rows, src_w: int, src_h: int, dst_w: int, dst_h: int):
    """Resample RGB rows with Lanczos-3 (separable, anti-aliased)."""
    if src_w == dst_w and src_h == dst_h:
        return [list(r) for r in rows]
    # Vertical pass first: src_h -> dst_h, keeping source width.
    vweights = _lanczos_weights(src_h, dst_h)
    inter = []
    for y in range(dst_h):
        taps = vweights[y]
        out_row = []
        for x in range(src_w):
            r = g = b = 0.0
            for jj, w in taps:
                p = rows[jj][x]
                r += p[0] * w
                g += p[1] * w
                b += p[2] * w
            out_row.append((r, g, b))
        inter.append(out_row)
    # Horizontal pass: src_w -> dst_w.
    hweights = _lanczos_weights(src_w, dst_w)
    out = []
    for y in range(dst_h):
        irow = inter[y]
        orow = []
        for x in range(dst_w):
            r = g = b = 0.0
            for jj, w in hweights[x]:
                p = irow[jj]
                r += p[0] * w
                g += p[1] * w
                b += p[2] * w
            orow.append(
                (
                    0 if r < 0 else (255 if r > 255 else int(r + 0.5)),
                    0 if g < 0 else (255 if g > 255 else int(g + 0.5)),
                    0 if b < 0 else (255 if b > 255 else int(b + 0.5)),
                )
            )
        out.append(orow)
    return out


# --- Rounded tile ----------------------------------------------------------
def _rounded_coverage(px: float, py: float, half: float, radius: float, size: int):
    """Return analytic-ish coverage (0..1) for a rounded square at pixel."""
    # Vector from center; q = distance outside the inner (non-corner) box.
    cx = cy = half
    qx = abs(px - cx) - (half - radius)
    qy = abs(py - cy) - (half - radius)
    if qx > 0 and qy > 0:
        d = math.hypot(qx, qy) - radius
    else:
        d = max(qx, qy) - radius
    if d <= -0.75:
        return 255
    if d >= 0.75:
        return 0
    # Supersample the boundary band 4x4.
    inside = 0
    for sy in range(4):
        yy = py - 0.375 + sy * 0.25
        for sx in range(4):
            xx = px - 0.375 + sx * 0.25
            qx2 = abs(xx - cx) - (half - radius)
            qy2 = abs(yy - cy) - (half - radius)
            if qx2 > 0 and qy2 > 0:
                d2 = math.hypot(qx2, qy2) - radius
            else:
                d2 = max(qx2, qy2) - radius
            if d2 < 0:
                inside += 1
    return (inside * 255 + 8) // 16


def _mask_rounded(content, size: int, radius: float):
    """Apply rounded-square alpha mask centered on a size x size RGB image."""
    half = size / 2.0
    rows = []
    for y in range(size):
        py = y + 0.5
        row = []
        c_row = content[y]
        for x in range(size):
            a = _rounded_coverage(x + 0.5, py, half, radius, size)
            p = c_row[x]
            row.append((p[0], p[1], p[2], a))
        rows.append(row)
    return rows


def make_tile(src, src_w: int, src_h: int, size: int):
    """Rounded parchment tile on a transparent size x size canvas."""
    scale = size / CANVAS
    inset = int(round(TILE_INSET * scale))
    if size <= 32:
        inset = max(1, inset)
    tile_size = size - 2 * inset
    content = resize_rgb(src, src_w, src_h, tile_size, tile_size)
    radius = TILE_RADIUS * tile_size / 936.0
    masked = _mask_rounded(content, tile_size, radius)
    rows = []
    transparent = (0, 0, 0, 0)
    for y in range(size):
        row = [transparent] * size
        if inset <= y < inset + tile_size:
            m_row = masked[y - inset]
            for x in range(inset, inset + tile_size):
                row[x] = m_row[x - inset]
        rows.append(row)
    return rows


def _adaptive_extended(src):
    """Edge-clamp the inner parchment square out to ADAPTIVE_EXTENT."""
    inner_w = INNER_X1 - INNER_X0
    pad = (ADAPTIVE_EXTENT - inner_w) // 2
    ext = []
    for ey in range(ADAPTIVE_EXTENT):
        uy = ey - pad
        uy = 0 if uy < 0 else (inner_w - 1 if uy >= inner_w else uy)
        srow = src[INNER_Y0 - CROP_Y0 + uy]
        row = []
        for ex in range(ADAPTIVE_EXTENT):
            ux = ex - pad
            ux = 0 if ux < 0 else (inner_w - 1 if ux >= inner_w else ux)
            row.append(srow[INNER_X0 - CROP_X0 + ux])
        ext.append(row)
    return ext


def make_adaptive(ext, size: int):
    """Opaque full-bleed adaptive foreground: parchment + emblem, mirrored."""
    full = resize_rgb(ext, ADAPTIVE_EXTENT, ADAPTIVE_EXTENT, size, size)
    return [[(p[0], p[1], p[2], 255) for p in row] for row in full]


# --- Main ------------------------------------------------------------------
def main() -> int:
    w, h, master = read_png(MASTER_PATH)
    if (w, h) != (1024, 1024):
        raise SystemExit(f"expected 1024x1024 master, got {w}x{h}")
    src = [row[CROP_X0:CROP_X1] for row in master[CROP_Y0:CROP_Y1]]
    src_w = CROP_X1 - CROP_X0
    src_h = CROP_Y1 - CROP_Y0

    tile_cache = {}

    def tile_rgba(size: int):
        if size not in tile_cache:
            tile_cache[size] = make_tile(src, src_w, src_h, size)
        return tile_cache[size]

    png_cache = {}

    def png_rgba(size: int) -> bytes:
        key = ("rgba", size)
        if key not in png_cache:
            png_cache[key] = encode_png(tile_rgba(size), alpha=True)
        return png_cache[key]

    written = []

    def emit(path: Path, data: bytes):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        written.append((path.relative_to(ROOT), len(data)))

    # macOS: ICNS (committed), plus the local iconset and 1024 PNG (gitignored).
    chunks = []
    for ctype, size in ICNS_ENTRIES:
        data = png_rgba(size)
        chunks.append(
            ctype.encode("ascii") + struct.pack(">I", len(data) + 8) + data
        )
    body = b"".join(chunks)
    icns_bytes = b"icns" + struct.pack(">I", len(body) + 8) + body
    emit(MAC_ICNS, icns_bytes)

    iconset_files = {
        "icon_16x16.png": 16,
        "icon_16x16@2x.png": 32,
        "icon_32x32.png": 32,
        "icon_32x32@2x.png": 64,
        "icon_128x128.png": 128,
        "icon_128x128@2x.png": 256,
        "icon_256x256.png": 256,
        "icon_256x256@2x.png": 512,
        "icon_512x512.png": 512,
        "icon_512x512@2x.png": 1024,
    }
    MAC_ICONSET.mkdir(parents=True, exist_ok=True)
    for name, size in iconset_files.items():
        (MAC_ICONSET / name).write_bytes(png_rgba(size))
    MAC_PNG_1024.write_bytes(png_rgba(1024))

    # iOS: opaque 1024 square, brown tile background, no alpha.
    tile1024 = tile_rgba(1024)
    ios_rows = []
    bg = IOS_BG
    for row in tile1024:
        out_row = []
        for r, g, b, a in row:
            if a == 255:
                out_row.append((r, g, b))
            elif a == 0:
                out_row.append(bg)
            else:
                inv = 255 - a
                out_row.append(
                    (
                        (r * a + bg[0] * inv + 127) // 255,
                        (g * a + bg[1] * inv + 127) // 255,
                        (b * a + bg[2] * inv + 127) // 255,
                    )
                )
        ios_rows.append(out_row)
    emit(IOS_ICON, encode_png(ios_rows, alpha=False))

    # Android: legacy launcher + adaptive foreground per density.
    adaptive_ext = None
    for density, factor in ANDROID_DENSITIES.items():
        res_dir = ANDROID_RES / f"mipmap-{density}"
        legacy = int(round(48 * factor))
        emit(res_dir / "ic_launcher.png", png_rgba(legacy))
        fg_size = int(round(108 * factor))
        key = ("adaptive", fg_size)
        if key not in png_cache:
            if adaptive_ext is None:
                adaptive_ext = _adaptive_extended(src)
            fg = make_adaptive(adaptive_ext, fg_size)
            png_cache[key] = encode_png(fg, alpha=True)
        emit(res_dir / "ic_launcher_foreground.png", png_cache[key])

    # Linux / Play listing / Compose desktop.
    emit(PLAY_ICON, png_rgba(512))
    emit(DESKTOP_ICON_PNG, png_rgba(512))

    # Windows / Compose desktop multi-size ICO.
    ico_payloads = {s: png_rgba(s) for s in ICO_SIZES}
    ico_path = DESKTOP_ICON_ICO
    header = struct.pack("<HHH", 0, 1, len(ICO_SIZES))
    entries = []
    payloads = []
    offset = 6 + 16 * len(ICO_SIZES)
    for s in ICO_SIZES:
        data = ico_payloads[s]
        dim = 0 if s >= 256 else s
        entries.append(
            struct.pack("<BBBBHHII", dim, dim, 0, 0, 1, 32, len(data), offset)
        )
        payloads.append(data)
        offset += len(data)
    ico_bytes = header + b"".join(entries) + b"".join(payloads)
    emit(ico_path, ico_bytes)

    for rel, size in written:
        print(f"wrote {rel} ({size:,} bytes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
