"""Enlarged review sheet of every finished texture. Usage: python contact_sheet.py out.png [item|block ...]"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw
ROOT = Path(__file__).resolve().parent.parent / "textures"
files = [f for k in (sys.argv[2:] or ["item", "block"]) for f in sorted((ROOT / k).glob("*.png"))]; COLS, S = 10, 112
out = Image.new("RGBA", (COLS * (S + 14), -(-len(files) // COLS) * (S + 26)), (139, 139, 139, 255)); d = ImageDraw.Draw(out)
for i, f in enumerate(files):
    x, y = i % COLS * (S + 14) + 7, i // COLS * (S + 26) + 5
    out.alpha_composite(Image.open(f).convert("RGBA").resize((S, S), Image.NEAREST), (x, y)); d.text((x, y + S + 2), f.stem, fill=(20, 20, 20, 255))
out.convert("RGB").save(sys.argv[1]); print(len(files), "textures")
