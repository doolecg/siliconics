"""Key out a flat background from in-game screenshots into a transparent PNG.

Uses only the Python standard library (struct, zlib). Supports two modes:
1. Two-pass difference matting (preferred): given two shots of the exact same
   frame over a black backdrop and a white backdrop, computes exact alpha and
   decontaminated RGB even for translucent glass, green LEDs, and dyed cables.
2. Single-pass chroma key fallback: removes a flat lime-green backdrop and
   cleans green spill on edges.
"""

from __future__ import annotations

import argparse
import os
import struct
import zlib


PNG_SIG = b"\x89PNG\r\n\x1a\n"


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


def read_png(path: str) -> tuple[int, int, int, bytearray]:
    """Read an 8-bit RGB or RGBA PNG into (width, height, channels, pixels)."""
    with open(path, "rb") as f:
        data = f.read()
    if data[:8] != PNG_SIG:
        raise ValueError(f"Not a PNG file: {path}")

    pos = 8
    width = height = bit_depth = color_type = 0
    idat = bytearray()
    while pos < len(data):
        length, chunk_type = struct.unpack(">I4s", data[pos : pos + 8])
        chunk = data[pos + 8 : pos + 8 + length]
        pos += 12 + length
        if chunk_type == b"IHDR":
            width, height, bit_depth, color_type, comp, filt, interlace = struct.unpack(
                ">IIBBBBB", chunk
            )
            if bit_depth != 8 or color_type not in (2, 6) or comp != 0 or filt != 0 or interlace != 0:
                raise ValueError(
                    f"Unsupported PNG format in {path}: depth={bit_depth}, type={color_type}, interlace={interlace}"
                )
        elif chunk_type == b"IDAT":
            idat.extend(chunk)
        elif chunk_type == b"IEND":
            break

    bpp = 3 if color_type == 2 else 4
    stride = width * bpp
    raw = zlib.decompress(bytes(idat))
    out = bytearray(height * stride)

    src = 0
    for y in range(height):
        flt = raw[src]
        src += 1
        row_start = y * stride
        prev_start = (y - 1) * stride
        if flt == 0:
            out[row_start : row_start + stride] = raw[src : src + stride]
        elif flt == 1:
            for i in range(stride):
                a = out[row_start + i - bpp] if i >= bpp else 0
                out[row_start + i] = (raw[src + i] + a) & 0xFF
        elif flt == 2:
            for i in range(stride):
                b = out[prev_start + i] if y > 0 else 0
                out[row_start + i] = (raw[src + i] + b) & 0xFF
        elif flt == 3:
            for i in range(stride):
                a = out[row_start + i - bpp] if i >= bpp else 0
                b = out[prev_start + i] if y > 0 else 0
                out[row_start + i] = (raw[src + i] + ((a + b) >> 1)) & 0xFF
        elif flt == 4:
            for i in range(stride):
                a = out[row_start + i - bpp] if i >= bpp else 0
                b = out[prev_start + i] if y > 0 else 0
                c = out[prev_start + i - bpp] if (y > 0 and i >= bpp) else 0
                out[row_start + i] = (raw[src + i] + _paeth(a, b, c)) & 0xFF
        else:
            raise ValueError(f"Unknown PNG filter {flt} at row {y}")
        src += stride

    return width, height, bpp, out


def _chunk(tag: bytes, payload: bytes) -> bytes:
    crc = zlib.crc32(tag + payload) & 0xFFFFFFFF
    return struct.pack(">I", len(payload)) + tag + payload + struct.pack(">I", crc)


def write_rgba_png(path: str, width: int, height: int, rgba: bytearray | bytes) -> None:
    """Write an 8-bit RGBA PNG using Sub filtering for compact output."""
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    stride = width * 4
    rows = bytearray((stride + 1) * height)
    dst = 0
    for y in range(height):
        rows[dst] = 1  # Sub filter
        dst += 1
        row_start = y * stride
        row = rgba[row_start : row_start + stride]
        rows[dst : dst + 4] = row[:4]
        for i in range(4, stride):
            rows[dst + i] = (row[i] - row[i - 4]) & 0xFF
        dst += stride

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    compressed = zlib.compress(bytes(rows), level=6)
    with open(path, "wb") as f:
        f.write(PNG_SIG)
        f.write(_chunk(b"IHDR", ihdr))
        f.write(_chunk(b"IDAT", compressed))
        f.write(_chunk(b"IEND", b""))


def _sample_corners(w: int, h: int, bpp: int, pix: bytearray) -> tuple[float, float, float]:
    """Median RGB of the four 16x16 corners (guaranteed backdrop)."""
    rs, gs, bs = [], [], []
    for cy in (4, h - 20):
        for cx in (4, w - 20):
            for y in range(cy, cy + 16):
                base = (y * w + cx) * bpp
                for x in range(16):
                    i = base + x * bpp
                    rs.append(pix[i])
                    gs.append(pix[i + 1])
                    bs.append(pix[i + 2])
    rs.sort()
    gs.sort()
    bs.sort()
    mid = len(rs) // 2
    return float(rs[mid]), float(gs[mid]), float(bs[mid])


def key_diff_matte(black_path: str, white_path: str) -> tuple[int, int, bytearray]:
    """Exact difference matting from black-backdrop and white-backdrop shots."""
    w, h, bpp0, p0 = read_png(black_path)
    w1, h1, bpp1, p1 = read_png(white_path)
    if (w, h) != (w1, h1):
        raise ValueError(f"Image size mismatch: {w}x{h} vs {w1}x{h1}")

    b0 = _sample_corners(w, h, bpp0, p0)
    b1 = _sample_corners(w, h, bpp1, p1)
    dr = b1[0] - b0[0]
    dg = b1[1] - b0[1]
    db = b1[2] - b0[2]
    denom = (dr + dg + db) / 3.0
    if denom < 80.0:
        raise ValueError(f"Backdrop contrast too low: black={b0}, white={b1}")

    print(f"Sampled backdrops: black={tuple(round(v, 1) for v in b0)} white={tuple(round(v, 1) for v in b1)}")

    # Compute alpha & foreground colour per pixel.
    # For opaque foreground pixels, p1 == p0 (diff == 0).
    # For pure background pixels, (p1 - p0) ~= (b1 - b0), with small concrete texture noise (~+-10).
    # For translucent glass pixels, (p1 - p0) = (1 - alpha) * (b1 - b0).
    rgba = bytearray(w * h * 4)
    n = w * h
    b0r, b0g, b0b = b0
    inv_dr = 1.0 / dr
    inv_dg = 1.0 / dg
    inv_db = 1.0 / db

    for idx in range(n):
        i0 = idx * bpp0
        i1 = idx * bpp1
        r0, g0, bl0 = p0[i0], p0[i0 + 1], p0[i0 + 2]
        r1, g1, bl1 = p1[i1], p1[i1 + 1], p1[i1 + 2]

        diff_r = r1 - r0
        diff_g = g1 - g0
        diff_b = bl1 - bl0

        # Opaque foreground check: zero or negligible difference between black and white backdrops
        if abs(diff_r) <= 3 and abs(diff_g) <= 3 and abs(diff_b) <= 3:
            o = idx * 4
            rgba[o] = r0
            rgba[o + 1] = g0
            rgba[o + 2] = bl0
            rgba[o + 3] = 255
            continue

        # Transparency t = 1 - alpha
        t = (diff_r * inv_dr + diff_g * inv_dg + diff_b * inv_db) / 3.0
        if t >= 0.90:
            # Pure backdrop (allowing for subtle concrete texture noise +-10%)
            continue

        if t <= 0.03:
            o = idx * 4
            rgba[o] = r0
            rgba[o + 1] = g0
            rgba[o + 2] = bl0
            rgba[o + 3] = 255
            continue

        alpha = 1.0 - t
        inv_a = 1.0 / alpha
        # Reconstruct true unpremultiplied foreground colour from the black-backdrop shot
        # (black concrete has near-zero texture variance, keeping reconstructed glass super clean)
        fr = int(max(0.0, min(255.0, (r0 - t * b0r) * inv_a)) + 0.5)
        fg = int(max(0.0, min(255.0, (g0 - t * b0g) * inv_a)) + 0.5)
        fb = int(max(0.0, min(255.0, (bl0 - t * b0b) * inv_a)) + 0.5)
        fa = int(max(1.0, min(255.0, alpha * 255.0)) + 0.5)
        o = idx * 4
        rgba[o] = fr
        rgba[o + 1] = fg
        rgba[o + 2] = fb
        rgba[o + 3] = fa

    return w, h, rgba


def key_chroma_lime(path: str) -> tuple[int, int, bytearray]:
    """Single-pass lime chroma key with green spill suppression."""
    w, h, bpp, p = read_png(path)
    kr, kg, kb = _sample_corners(w, h, bpp, p)
    rgba = bytearray(w * h * 4)
    n = w * h
    for idx in range(n):
        i = idx * bpp
        r, g, b = p[i], p[i + 1], p[i + 2]
        # Lime concrete has strong green dominance over blue and moderate red
        dist = ((r - kr) ** 2 + (g - kg) ** 2 + (b - kb) ** 2) ** 0.5
        green_excess = g - max(r, b)
        if dist < 28.0 or (green_excess > 24 and g > b + 45 and r > b + 15 and dist < 55.0):
            continue
        o = idx * 4
        # Despill edge pixels slightly
        if green_excess > 12 and dist < 75.0:
            g = min(g, max(r, b) + 12)
        rgba[o] = r
        rgba[o + 1] = g
        rgba[o + 2] = b
        rgba[o + 3] = 255
    return w, h, rgba


def crop_to_content(
    w: int, h: int, rgba: bytearray, pad: int = 32
) -> tuple[int, int, bytearray]:
    """Trim transparent margins, keeping a uniform transparent padding."""
    min_x, min_y = w, h
    max_x, max_y = -1, -1
    for y in range(h):
        row = y * w * 4
        for x in range(w):
            if rgba[row + x * 4 + 3] > 8:
                if x < min_x:
                    min_x = x
                if x > max_x:
                    max_x = x
                if y < min_y:
                    min_y = y
                if y > max_y:
                    max_y = y
    if max_x < min_x:
        raise ValueError("Image is completely transparent after keying!")

    x0 = max(0, min_x - pad)
    y0 = max(0, min_y - pad)
    x1 = min(w - 1, max_x + pad)
    y1 = min(h - 1, max_y + pad)
    nw = x1 - x0 + 1
    nh = y1 - y0 + 1
    out = bytearray(nw * nh * 4)
    for y in range(nh):
        src_start = ((y0 + y) * w + x0) * 4
        dst_start = y * nw * 4
        out[dst_start : dst_start + nw * 4] = rgba[src_start : src_start + nw * 4]
    print(f"Cropped {w}x{h} -> {nw}x{nh} (content box {min_x},{min_y}..{max_x},{max_y}, pad={pad})")
    return nw, nh, out


def main() -> None:
    ap = argparse.ArgumentParser(description="Key promo cut-outs to transparent PNG.")
    ap.add_argument("black_or_lime", help="Black-backdrop PNG (for diff mode) or lime-backdrop PNG (for --lime)")
    ap.add_argument("white_or_out", help="White-backdrop PNG (for diff mode) or output PNG (for --lime)")
    ap.add_argument("out", nargs="?", help="Output PNG path (for diff mode)")
    ap.add_argument("--lime", action="store_true", help="Single-image lime chroma key mode")
    ap.add_argument("--no-crop", action="store_true", help="Keep original image dimensions")
    ap.add_argument("--pad", type=int, default=32, help="Padding pixels when cropping (default: 32)")
    args = ap.parse_args()

    if args.lime:
        w, h, rgba = key_chroma_lime(args.black_or_lime)
        out_path = args.white_or_out
    else:
        if not args.out:
            ap.error("Output path required in two-pass difference matting mode")
        w, h, rgba = key_diff_matte(args.black_or_lime, args.white_or_out)
        out_path = args.out

    if not args.no_crop:
        w, h, rgba = crop_to_content(w, h, rgba, pad=args.pad)

    write_rgba_png(out_path, w, h, rgba)
    print(f"Wrote {out_path} ({w}x{h})")


if __name__ == "__main__":
    main()
