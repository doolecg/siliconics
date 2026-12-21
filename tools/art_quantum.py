"""Draws the item textures of the quantum package that the main art scripts do not. Standard library only.

Run: python tools/art_quantum.py"""
import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "textures" / "item"

PALETTE = {
    ".": (0, 0, 0, 0), "k": (36, 30, 34, 255),
    "g": (222, 172, 58, 255), "h": (255, 222, 120, 255), "d": (160, 112, 36, 255),
    "c": (198, 112, 72, 255), "s": (150, 160, 172, 255),
    "p": (168, 96, 232, 255), "w": (232, 200, 255, 255),
}

# The cold end of the refrigerator: three gold stages on copper legs around a steel stem, with the chip glowing below.
CRYOSTAT_CORE = (
    "......kssk......",
    "..kkkkksskkkkk..",
    "..khhhhhhhhhhk..",
    "..kddddddddddk..",
    "...kckksskkck...",
    "...kckksskkck...",
    "...khhhhhhhhk...",
    "...kddddddddk...",
    "....kcksskkck...",
    "....kcksskkck...",
    "....khhhhhhk....",
    "....kggggggk....",
    ".....kkwpkk.....",
    "......kwpk......",
    "......kppk......",
    ".......kk.......",
)


def png(path, rows):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    raw = b"".join(b"\0" + b"".join(bytes(PALETTE[c]) for c in row) for row in rows)
    header = struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


if any(len(row) != 16 for row in CRYOSTAT_CORE) or len(CRYOSTAT_CORE) != 16:
    raise ValueError("The cryostat core is not 16 by 16")
png(OUT / "cryostat_core.png", CRYOSTAT_CORE)
