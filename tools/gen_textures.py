"""Generate raw 1024px sprite sheets (four textures each) with the OpenAI Images API.

Usage: python gen_textures.py sheet [sheet ...]   (or: all)
Reads OPENAI_API_KEY from the environment. Skips sheets that already have a raw file unless --force is given.

Why sheets of four: the model paints art pixels about 32px wide whatever the prompt says. At 512px per sprite that is a true 16x16.
"""
import base64, io, json, os, sys, urllib.error, urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from PIL import Image
from texture_specs import SHEETS, ITEM_STYLE, BLOCK_STYLE, QUARTERS

RAW = Path(__file__).resolve().parent.parent / "textures" / "raw"
MODEL = "gpt-image-2.6-sunburst"
LEDGER = RAW / "spend.json"          # running total, survives between runs
BUDGET_USD, SHEET_USD = 2.00, 0.06   # hard stop, and a deliberately high guess per sheet (measured: about 0.055)

def canvas():
    im = Image.new("L", (32, 32)); im.putdata([214 if (x + y) % 2 else 190 for y in range(32) for x in range(32)])
    b = io.BytesIO(); im.resize((1024, 1024), Image.NEAREST).save(b, "PNG")
    return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()

def generate(sheet):
    kind, sprites = SHEETS[sheet]
    prompt = (ITEM_STYLE if kind == "item" else BLOCK_STYLE) + "\n\n" + "\n".join(f"{q}: {subject}." for q, (_, subject) in zip(QUARTERS, sprites))
    body = {"model": MODEL, "quality": "medium", "size": "1024x1024", "output_format": "png", "store": False,
            "background": "transparent" if kind == "item" else "opaque", "images": [{"image_url": canvas()}], "prompt": prompt}
    req = urllib.request.Request("https://api.openai.com/v1/images/edits", json.dumps(body).encode(),
        {"Authorization": "Bearer " + os.environ["OPENAI_API_KEY"], "Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=300) as r:
            d = json.load(r)
    except urllib.error.HTTPError as e:
        return sheet, 0, f"HTTP {e.code}: {e.read().decode(errors='replace')[:300]}"
    except OSError as e:
        return sheet, 0, repr(e)
    (RAW / f"{sheet}.png").write_bytes(base64.b64decode(d["data"][0]["b64_json"]))
    u = d.get("usage", {})
    # Output is $30 per million tokens. Input is billed here at $10 per million, the dearer end, so the ledger errs high.
    return sheet, u.get("output_tokens", 0) * 30e-6 + u.get("input_tokens", 0) * 10e-6, None

if __name__ == "__main__":
    args = [a for a in sys.argv[1:] if a != "--force"]
    names = list(SHEETS) if args == ["all"] else args
    if "--force" not in sys.argv:
        names = [n for n in names if not (RAW / f"{n}.png").exists()]
    RAW.mkdir(parents=True, exist_ok=True)
    spent = json.loads(LEDGER.read_text())["usd"] if LEDGER.exists() else 0.0
    if spent + len(names) * SHEET_USD > BUDGET_USD:
        sys.exit(f"Refused: ${spent:.2f} spent, {len(names)} more sheets could pass the ${BUDGET_USD:.2f} limit.")
    failed = 0
    with ThreadPoolExecutor(5) as pool:
        for name, usd, err in pool.map(generate, names):
            spent += usd; LEDGER.write_text(json.dumps({"usd": round(spent, 4)}))
            if err: failed += 1
            print("FAIL" if err else "ok  ", name, err or f"${usd:.3f}")
    print(f"{len(names) - failed} made, {failed} failed, ${spent:.2f} of ${BUDGET_USD:.2f} spent in total")
    sys.exit(bool(failed))
