"""Collects models, recipes, loot, tags and names, and writes them as game files. Standard library only.

Each feature has one file in tools/data/features/. It imports this module and calls the functions below.
Run `python tools/data/build.py` to write everything again."""
import json, struct, sys, zlib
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


# ---------------------------------------------------------------- 1.21.1 model files
def _alpha(path):
    """The alpha values in a texture file: an RGBA PNG of eight bits a channel, as tools/ draws them, or none for RGB."""
    data = path.read_bytes()
    i, chunks, width, height, kind = 8, b"", 0, 0, 2
    while i < len(data):
        size, name = struct.unpack(">I4s", data[i:i + 8])
        body = data[i + 8:i + 8 + size]
        if name == b"IHDR": width, height, _, kind = struct.unpack(">IIBB", body[:10])
        if name == b"IDAT": chunks += body
        i += 12 + size
    if kind != 6: return set()
    raw_rows, stride, rows, prev = zlib.decompress(chunks), width * 4, [], bytearray(width * 4)
    for y in range(height):
        f, line = raw_rows[y * (stride + 1)], bytearray(raw_rows[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for x in range(stride):
            a = line[x - 4] if x >= 4 else 0
            b, c = prev[x], prev[x - 4] if x >= 4 else 0
            if f == 1: line[x] = (line[x] + a) & 255
            elif f == 2: line[x] = (line[x] + b) & 255
            elif f == 3: line[x] = (line[x] + (a + b) // 2) & 255
            elif f == 4:
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        rows.append(line); prev = line
    return {line[x] for line in rows for x in range(3, stride, 4)}


_LAYERS = {}


def layer(texture_id):
    """How a texture must be drawn: solid, cutout where it has holes, or translucent where it has clear pixels that are not holes.
    1.21.1 does not work this out from the texture, so the model file says it."""
    if texture_id in _LAYERS: return _LAYERS[texture_id]
    space, path = texture_id.split(":")
    file = None
    if space == MOD:
        for folder, into in (("block/part", "part"), ("block", "block"), ("item", "item")):
            if path.startswith(folder + "/") and (ROOT / "textures" / into / f"{path[len(folder) + 1:]}.png").exists():
                file = ROOT / "textures" / into / f"{path[len(folder) + 1:]}.png"; break
    alpha = _alpha(file) if file else set()
    found = "translucent" if alpha - {0, 255} else "cutout" if 0 in alpha else "solid"
    _LAYERS[texture_id] = found
    return found


def _render_type(textures):
    layers = {layer(t) for t in textures if not t.startswith("#")}
    return "minecraft:translucent" if "translucent" in layers else "minecraft:cutout" if "cutout" in layers else None


ANGLES = (0, 22.5, -22.5, 45, -45)


def _vanilla_turn(r):
    """The rotation of an element as 1.21.1 writes it, or None where it cannot: one axis and only a few angles."""
    if "axis" in r: return r if r["angle"] in ANGLES else None
    turned = [(q, r[q]) for q in "xyz" if r.get(q)]
    if not turned: return {"origin": r["origin"], "axis": "y", "angle": 0}
    if len(turned) == 1 and turned[0][1] in ANGLES: return {"origin": r["origin"], "axis": turned[0][0], "angle": turned[0][1]}
    return None


def _for_1_21(value):
    """A model in the later format, written as 1.21.1 reads it."""
    value = json.loads(json.dumps(value))
    elements = value.get("elements")
    if elements is None: return value
    turned = False
    for e in elements:
        if e.pop("light_emission", 0): e["neoforge_data"] = {"block_light": 15, "sky_light": 15, **e.get("neoforge_data", {})}
        # The later format names the side whose shading a face takes. From above is full light, which here is no shading.
        if e.pop("shade_direction_override", None) == "up": e["shade"] = False
        if "rotation" in e:
            vanilla = _vanilla_turn(e["rotation"])
            if vanilla is None: turned = True
            else: e["rotation"] = vanilla
    kind = _render_type(value.get("textures", {}).values())
    if kind and "render_type" not in value: value["render_type"] = kind
    if turned:
        value["loader"] = f"{MOD}:turned"
        value["parts"] = value.pop("elements")
    return value


def model(path, value): raw(f"assets/{MOD}/models/{path}.json", _for_1_21(value))


def _loader_model(name, n, variant):
    """1.21.1 has no block state model types, so a variant with a type becomes a model file with a loader."""
    kind = variant["type"]
    if kind == f"{MOD}:boxes":
        value = {"loader": kind, "render_type": "minecraft:cutout"}
    elif kind == f"{MOD}:connected":
        texture = variant["texture"]
        clear = isinstance(texture, dict) and texture.get("force_translucent")
        sprite = texture["sprite"] if isinstance(texture, dict) else texture
        value = {"loader": kind, "texture": sprite, "relief": variant["relief"]}
        value["render_type"] = "minecraft:translucent" if clear else _render_type([sprite]) or "minecraft:solid"
    elif kind == f"{MOD}:power_bank":
        value = {"loader": kind, **{k: v for k, v in variant.items() if k != "type"}, "render_type": "minecraft:cutout"}
    else:
        raise ValueError(f"{name}: no 1.21.1 form for block state models of type {kind}")
    path = f"block/{name}_{kind.split(':')[1]}{'' if n == 0 else f'_{n}'}"
    raw(f"assets/{MOD}/models/{path}.json", value)
    return {"model": f"{MOD}:{path}"}


def blockstate(name, value):
    variants = value.get("variants")
    if variants:
        made = {}
        for key, v in variants.items():
            if isinstance(v, dict) and "type" in v:
                seen = json.dumps(v, sort_keys=True)
                if seen not in made: made[seen] = _loader_model(name, len(made), v)
                variants[key] = made[seen]
    raw(f"assets/{MOD}/blockstates/{name}.json", value)
def ref(path, **turn): return {"model": f"{MOD}:{path}", **{k: v for k, v in turn.items() if v}}


def item_model(name, value):
    """1.21.1 finds an item's model at models/item/<name>, with overrides in place of the later item model types."""
    path = f"assets/{MOD}/models/item/{name}.json"
    if value["type"] == "minecraft:model":
        if value["model"] != f"{MOD}:item/{name}": raw(path, {"parent": value["model"]})
    elif value["type"] == "minecraft:condition" and value["property"] == "minecraft:has_component":
        # The client registers an item property of the component's name that is 1 while the item has it.
        base, written = value["on_false"], value["on_true"]
        if base["model"] != f"{MOD}:item/{name}" or path not in FILES: raise ValueError(f"{name}: the model without the component must be its own")
        FILES[path] = {**FILES[path], "overrides": [{"predicate": {value["component"]: 1}, "model": written["model"]}]}
    else:
        raise ValueError(f"{name}: no 1.21.1 form for item models of type {value['type']}")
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
def what(v):
    """An ingredient as 1.21.1 writes it: an item or a tag, or a list of those."""
    if isinstance(v, (list, tuple)): return [what(x) for x in v]
    return {"tag": v[1:]} if v[0] == "#" else {"item": rid(v)}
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


# ---------------------------------------------------------------- 1.21.1 loot and advancements
SILK_TOUCH = {"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [{"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}


def _condition(c):
    """A loot condition as 1.21.1 writes it: named by "condition", and with no predicate files for tools."""
    if isinstance(c, str): return SILK_TOUCH if c == "minecraft:tool/can_silk_touch" else {"condition": "minecraft:reference", "name": c}
    kind = c["type"]
    if kind == "minecraft:match_block":
        return {"condition": "minecraft:block_state_property", "block": c["blocks"], **({"properties": c["state"]} if "state" in c else {})}
    out = {"condition": kind}
    for k, v in c.items():
        if k == "type": continue
        out[k] = [_condition(t) for t in v] if k == "terms" else _condition(v) if k == "term" else v
    return out


def _conditions(c): return [_condition(x) for x in c] if isinstance(c, list) else [_condition(c)]


def _loot(x):
    """Pools and entries hold one "condition" and one "modifier" in the later format, and lists of them on 1.21.1."""
    if isinstance(x, list): return [_loot(v) for v in x]
    if not isinstance(x, dict): return x
    out = {}
    for k, v in x.items():
        if k == "condition": out["conditions"] = _conditions(v)
        elif k == "modifier": out["functions"] = [_function(f) for f in (v if isinstance(v, list) else [v])]
        else: out[k] = _loot(v)
    return out


def _function(f):
    out = {"function": f["type"]}
    for k, v in f.items():
        if k == "type": continue
        if k == "condition": out["conditions"] = _conditions(v)
        else: out[k] = v
    return out


def _advancement(a):
    a = json.loads(json.dumps(a))
    display = a.get("display", {})
    if "background" in display and "textures/" not in display["background"]:
        space, path = display["background"].split(":")
        display["background"] = f"{space}:textures/{path}.png"
    for c in a.get("criteria", {}).values():
        player = c.get("conditions", {}).get("player")
        if isinstance(player, dict) and "type" in player:
            condition = _condition(player)
            if "predicate" in condition: condition["predicate"] = {k.removeprefix("minecraft:"): v for k, v in condition["predicate"].items()}
            c["conditions"]["player"] = [condition]
    return a


def _for_1_21_data(path, value):
    if "/loot_table/" in path or "/loot_modifiers/" in path: return _loot(value)
    if "/advancement/" in path: return _advancement(value)
    return value


# ---------------------------------------------------------------- output
def write():
    for (kind, name), values in TAGS.items():
        space, path = name.split(":")
        raw(f"data/{space}/tags/{kind}/{path}.json", {"values": sorted(set(values))})
    raw(f"assets/{MOD}/lang/en_us.json", dict(sorted(LANG.items())))
    raw(f"assets/{MOD}/lang/en_gb.json", dict(sorted(LANG.items())))
    want = {OUT / p: (json.dumps(_for_1_21_data(p, v), indent=2, ensure_ascii=False) + "\n") if not isinstance(v, str) else v for p, v in FILES.items()}
    old = {p for p in OUT.rglob("*") if p.is_file()} if OUT.exists() else set()
    for p in old - set(want): p.unlink()
    changed = 0
    for p, body in want.items():
        data = body.encode("utf-8")
        if p in old and p.read_bytes() == data: continue
        p.parent.mkdir(parents=True, exist_ok=True); p.write_bytes(data); changed += 1
    print(f"{len(want)} files, {changed} changed, {len(old - set(want))} removed")
