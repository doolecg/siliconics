"""Draws textures/item/access_key.png. Standard library only, so it needs no image packages."""
import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "textures" / "item" / "access_key.png"

# The palette of the other items: dark outline, copper body, steel blade, blue contact.
COLOURS = {
    ".": (0, 0, 0, 0), "#": (22, 24, 28, 255), "c": (214, 140, 87, 255), "h": (238, 184, 136, 255), "d": (148, 80, 44, 255),
    "a": (163, 170, 177, 255), "w": (196, 202, 207, 255), "s": (130, 138, 147, 255), "b": (90, 169, 230, 255),
}

# A key with a ring at the top right and teeth at the bottom left.
ART = [
    "................",
    ".........####...",
    "........#hhcc#..",
    ".......#hc##cc#.",
    ".......#c#..#c#.",
    ".......#c#..#c#.",
    ".......#cc##cd#.",
    "......#wacccdd#.",
    ".....#wabs###...",
    "....#was##......",
    "...#was#........",
    "..#was##........",
    ".#was#aa#.......",
    ".#as#.##........",
    "..##aa#.........",
    "....##..........",
]


def chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))


def main():
    assert len(ART) == 16 and all(len(row) == 16 for row in ART)
    raw = b"".join(b"\x00" + bytes(v for c in row for v in COLOURS[c]) for row in ART)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    OUT.write_bytes(png)


if __name__ == "__main__":
    main()
