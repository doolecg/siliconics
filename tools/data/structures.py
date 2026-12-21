"""Writes the empty platform used by game tests. Standard library only."""
import gzip, struct
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "common/src/main/resources/data/siliconics/structure"


def name(s): b = s.encode(); return struct.pack(">H", len(b)) + b
def tag(kind, key, body): return bytes([kind]) + name(key) + body
def ints(values): return bytes([3]) + struct.pack(">i", len(values)) + b"".join(struct.pack(">i", v) for v in values)
def compounds(items): return bytes([10 if items else 0]) + struct.pack(">i", len(items)) + b"".join(i + b"\0" for i in items)


def platform(file, w, h, d, version):
    palette = [tag(8, "Name", name("minecraft:smooth_stone"))]
    blocks = [tag(9, "pos", ints((x, 0, z))) + tag(3, "state", struct.pack(">i", 0)) for x in range(w) for z in range(d)]
    root = tag(3, "DataVersion", struct.pack(">i", version)) + tag(9, "size", ints((w, h, d))) + tag(9, "palette", compounds(palette)) + tag(9, "blocks", compounds(blocks)) + tag(9, "entities", compounds([]))
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / file).write_bytes(gzip.compress(bytes([10]) + name("") + root + b"\0", mtime=0))


if __name__ == "__main__":
    import sys
    platform("platform.nbt", 32, 16, 32, int(sys.argv[1]))
