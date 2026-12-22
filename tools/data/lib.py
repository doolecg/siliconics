"""Collects models, recipes, loot, tags and names, and writes them as game files. Standard library only.

Each feature has one file in tools/data/features/. It imports this module and calls the functions below.
Run `python tools/data/build.py` to write everything again."""
import json, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "common/src/generated/resources"
sys.path.insert(0, str(ROOT / "tools"))
from glow import LIGHT  # noqa: E402
from models import Box  # noqa: E402  (pure data, no image libraries)

MOD = "siliconics"
FILES, LANG, TAGS = {}, {}, {}
FACES = ("north", "south", "west", "east", "up", "down")


def rid(name): return name if ":" in name else f"{MOD}:{name}"
def local(name): return name.split(":")[-1]


def raw(path, value):
    """Any file, with a path such as data/siliconics/recipe/x.json."""
    if path in FILES and FILES[path] != value: raise ValueError(f"{path} is written twice with different contents")
    FILES[path] = value


def text(key, value):
    if LANG.get(key, value) != value: raise ValueError(f"{key} has two different texts")
    LANG[key] = value


def tag(kind, name, *values):
    """kind is block, item, fluid or similar. Values from all features are joined."""
    TAGS.setdefault((kind, name if ":" in name else f"{MOD}:{name}"), []).extend(v if v[0] == "#" else rid(v) for v in values)


# ---------------------------------------------------------------- textures and models
def texture(name):
    """The game path of a texture named as in tools/models.py."""
    if ":" in name: return name
    for folder, into in (("block", "block"), ("part", "block/part"), ("item", "item")):
        if (ROOT / "textures" / folder / f"{name}.png").exists(): return f"{MOD}:{into}/{name}"
    raise ValueError(f"No texture {name} in textures/. Vanilla textures need the minecraft: prefix")


def boxes(parts, particle=None, shift=(0, 0, 0), display=None):
    """A block model from a list of Box, as used by the mock-up renderer."""
    names, elements = {}, []

    def key(t):
        t = texture(t)
        return "#" + names.setdefault(t, f"t{len(names)}")

    for p in parts:
        tex = p.tex if isinstance(p.tex, dict) else {"*": p.tex}
        a, b = [p.a[i] + shift[i] for i in range(3)], [p.b[i] + shift[i] for i in range(3)]
        faces = {}
        for f in FACES:
            t = tex.get(f, tex.get("*"))
            if t is None: continue
            face = {}
            if isinstance(t, tuple):
                face["uv"] = list(t[1])
                if len(t) > 2 and t[2]: face["rotation"] = t[2]
                t = t[0]
            face["texture"] = key(t)
            edge = {"north": a[2] == 0, "south": b[2] == 16, "west": a[0] == 0, "east": b[0] == 16, "up": b[1] == 16, "down": a[1] == 0}[f]
            if p.cull: face["cullface"] = p.cull
            elif edge and not p.turn: face["cullface"] = f
            faces[f] = face
        glowing = set(FACES) if "*" in p.glow else set(p.glow)
        for lit in (False, True):
            some = {f: v for f, v in faces.items() if (f in glowing) == lit}
            if not some: continue
            e = {"from": a, "to": b, "faces": some}
            if lit: e.update(LIGHT)
            if p.turn:
                axis, angle, origin = p.turn
                e["rotation"] = {"origin": [origin[i] + shift[i] for i in range(3)], **({"axis": axis, "angle": angle} if len(axis) == 1 else {q: angle for q in axis})}
            elements.append(e)
    first = next(iter(names))
    model = {"parent": "minecraft:block/block", "textures": {"particle": texture(particle) if particle else first, **{v: k for k, v in names.items()}}, "elements": elements}
    if display: model["display"] = display
    return model


def model(path, value): raw(f"assets/{MOD}/models/{path}.json", value)
def blockstate(name, value): raw(f"assets/{MOD}/blockstates/{name}.json", value)
def ref(path, **turn): return {"model": f"{MOD}:{path}", **{k: v for k, v in turn.items() if v}}


def item_model(name, value): raw(f"assets/{MOD}/items/{name}.json", {"model": value})
def flat(name, *layers, parent="minecraft:item/generated"):
    """A flat item picture. Layers default to the texture with the item's own name."""
    model(f"item/{name}", {"parent": parent, "textures": {f"layer{i}": texture(t) for i, t in enumerate(layers or (name,))}})
    return {"type": "minecraft:model", "model": f"{MOD}:item/{name}"}


def item(name, label, *layers, hint=None, parent="minecraft:item/generated"):
    """An item with a flat picture and a name. hint adds a tooltip line, shown when the item class asks for it."""
    item_model(name, flat(name, *layers, parent=parent))
    text(f"item.{MOD}.{name}", label)
    if hint: text(f"item.{MOD}.{name}.hint", hint)


TURNS = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270}}
TURNS_ALL = {**TURNS, "up": {"x": 270}, "down": {"x": 90}}


def block(name, label, parts=None, on=None, facing=None, prop="lit", drops=True, tool="pickaxe", tier=None, item_parts=None, particle=None):
    """A block with a model, name, loot and tool.

    parts: Box list, or None to write the block state yourself.   on: Box list used while the boolean `prop` is true.
    facing: None, "horizontal" or "all". The model faces north.   drops: True to drop itself, or None to write the loot yourself."""
    text(f"block.{MOD}.{name}", label)
    if parts is not None:
        model(f"block/{name}", boxes(parts, particle))
        if on is not None: model(f"block/{name}_on", boxes(on, particle))
        turns = {None: {"": {}}, "horizontal": TURNS, "all": TURNS_ALL}[facing]
        variants = {}
        for side, turn in turns.items():
            for lit in (("", "") if on is None else ("", "_on")) if on is not None else ("",):
                key = ",".join(filter(None, (f"facing={side}" if side else "", f"{prop}={'true' if lit else 'false'}" if on is not None else "")))
                variants[key] = ref(f"block/{name}{lit}", **turn)
        blockstate(name, {"variants": variants})
        if item_parts is not None: model(f"item/{name}", boxes(item_parts, particle))
        item_model(name, {"type": "minecraft:model", "model": f"{MOD}:{'item' if item_parts is not None else 'block'}/{name}"})
    if drops: self_loot(name)
    if tool: tag("block", f"minecraft:mineable/{tool}", name)
    if tier: tag("block", f"minecraft:needs_{tier}_tool", name)


def self_loot(name, modifier=None):
    entry = {"type": "minecraft:item", "name": rid(name)}
    if modifier: entry["modifier"] = modifier
    raw(f"data/{MOD}/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "condition": {"type": "minecraft:survives_explosion"}, "entries": [entry]}]})


# ---------------------------------------------------------------- recipes
def what(v): return [what(x) for x in v] if isinstance(v, (list, tuple)) else v if v[0] == "#" or ":" in v else rid(v)
def result(v, count, components=None): return {"id": rid(v), **({"count": count} if count > 1 else {}), **({"components": components} if components else {})}
def recipe(name, value): raw(f"data/{MOD}/recipe/{name}.json", value)


def shaped(out, rows, key, count=1, name=None, components=None):
    used = {c for r in rows for c in r} - {" "}
    if used != set(key): raise ValueError(f"{out}: pattern and key do not match")
    recipe(name or local(out), {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": list(rows), "key": {k: what(v) for k, v in key.items()}, "result": result(out, count, components)})


def shapeless(out, inputs, count=1, name=None, components=None):
    recipe(name or local(out), {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [what(i) for i in inputs], "result": result(out, count, components)})


def smelt(out, source, xp=0.2, time=200, blast=True):
    for kind, t in (("smelting", time),) + ((("blasting", time // 2),) if blast else ()):
        recipe(f"{local(out)}_from_{kind}", {"type": f"minecraft:{kind}", "category": "misc", "ingredient": what(source), "result": result(out, 1), "experience": xp, "cookingtime": t})


# ---------------------------------------------------------------- formats
# The features write loot and criteria as 26.3 reads them. 26.2 names the parts of a condition and a function differently.
SILK_TOUCH = {"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [{"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}


def condition(c):
    if c == "minecraft:tool/can_silk_touch": return SILK_TOUCH
    kind, rest = c["type"], {k: v for k, v in c.items() if k != "type"}
    if kind == "minecraft:match_block":
        return {"condition": "minecraft:block_state_property", "block": rest["blocks"], **({"properties": rest["state"]} if "state" in rest else {})}
    if "term" in rest: rest["term"] = condition(rest["term"])
    if "terms" in rest: rest["terms"] = [condition(t) for t in rest["terms"]]
    return {"condition": kind, **rest}


def loot(node):
    if isinstance(node, list): return [loot(x) for x in node]
    if not isinstance(node, dict): return node
    out = {}
    for k, v in node.items():
        if k == "condition": out["conditions"] = [condition(v)]
        elif k == "modifier": out["functions"] = [{"function": v["type"], **{n: x for n, x in v.items() if n != "type"}}]
        else: out[k] = loot(v)
    return out


def criteria(value):
    for c in value["criteria"].values():
        for k in ("location", "player"):
            if k in c.get("conditions", {}): c["conditions"] = {**c["conditions"], k: [condition(c["conditions"][k])]}
    return value


def for_this_version(path, value):
    if "/loot_table/" in path: return loot(value)
    if "/advancement/" in path: return criteria(value)
    return value


# ---------------------------------------------------------------- output
def write():
    for (kind, name), values in TAGS.items():
        space, path = name.split(":")
        raw(f"data/{space}/tags/{kind}/{path}.json", {"values": sorted(set(values))})
    raw(f"assets/{MOD}/lang/en_us.json", dict(sorted(LANG.items())))
    raw(f"assets/{MOD}/lang/en_gb.json", dict(sorted(LANG.items())))
    want = {OUT / p: (json.dumps(for_this_version(p, v), indent=2, ensure_ascii=False) + "\n") if not isinstance(v, str) else v for p, v in FILES.items()}
    old = {p for p in OUT.rglob("*") if p.is_file()} if OUT.exists() else set()
    for p in old - set(want): p.unlink()
    changed = 0
    for p, body in want.items():
        data = body.encode("utf-8")
        if p in old and p.read_bytes() == data: continue
        p.parent.mkdir(parents=True, exist_ok=True); p.write_bytes(data); changed += 1
    print(f"{len(want)} files, {changed} changed, {len(old - set(want))} removed")
