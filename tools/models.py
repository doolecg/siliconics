"""Models as Minecraft-style boxes (0..16 per block). Parts and block fronts face north, as in game."""
from dataclasses import dataclass

@dataclass
class Box:
    a: tuple; b: tuple; tex: object          # texture name, or {face or "*": name | (name, uv, rotation)}
    glow: tuple = ()                         # faces drawn at full brightness
    turn: tuple = None                       # (axis, degrees, origin)
    cull: str = None                         # the side of the block that hides it when covered; by default the edge it lies on

# A block holds a bundle of separate cables. Each cable keeps one of nine places, and a place is a point in space,
# so a cable stays in line through every bend: no two places overlap when seen along x, y or z.
PLACE = [tuple(8 + 3 * k for k in (a - 1, b - 1, (a + b + 2) % 3 - 1)) for a, b in ((1, 1), (0, 0), (2, 2), (0, 2), (2, 0), (0, 1), (2, 1), (1, 0), (1, 2))]
THICK = dict(power=1.35, heavy=2.4, fibre=.65)
PLUG = 1.2; BEND = 2.25    # plug length, and how far from a corner a cable starts to curve
BOOT = .12                # how far a plug stands out from its cable; two plugs side by side still clear each other
SIDES = (("west", "east"), ("down", "up"), ("north", "south"))
def spin(axis, face): return 90 if axis == 1 or (axis == 2 and face in ("up", "down")) else 0
def jacket(p, axis, lo, hi, kind):
    """A round cable along one axis, as two crossed boxes."""
    r = THICK.get(kind, 1.2); e = r * .42; out = []
    for wide in range(3):
        if wide == axis: continue
        a, b = [], []
        for q in range(3):
            h = 0 if q == axis else r if q == wide else r - e; a.append(lo if q == axis else p[q] - h); b.append(hi if q == axis else p[q] + h)
        tex = {f: (f"strand_{kind}", (lo, 0, hi, 4), spin(axis, f)) for f in sum(SIDES, ())}; tex["*"] = f"strand_{kind}"
        for f in SIDES[axis]: tex[f] = f"strand_{kind}"
        out.append(Box(tuple(a), tuple(b), tex))
    return out
def sleeve(p, axis, lo, hi, r, tex):
    return Box(tuple(lo if q == axis else p[q] - r for q in range(3)), tuple(hi if q == axis else p[q] + r for q in range(3)), tex)
def strap(points, axis, r):
    """Hook-and-loop strap around everything in the block."""
    a = [min(p[q] for p in points) - r for q in range(3)]; b = [max(p[q] for p in points) + r for q in range(3)]; a[axis], b[axis] = 7.2, 8.8; return [Box(tuple(a), tuple(b), "rubber")]

def b(x0, x1, z0, z1, tex, **k): return Box((x0, x0, z0), (x1, x1, z1), tex, **k)
PART = {
  # Where a cable meets a machine: one flat plate with a status light. Cards sit inside it, out of sight.
  "plate":   [b(2, 14, 0, 1.2, "port_plate"), Box((2, 2, 1.2), (14, 3, 1.7), "port_plate"), Box((2, 13, 1.2), (14, 14, 1.7), "port_plate"),
              Box((2, 3, 1.2), (3, 13, 1.7), "port_plate"), Box((13, 3, 1.2), (14, 13, 1.7), "port_plate"), Box((7, 13, 1.7), (9, 14, 1.72), "glow_green", glow=("*",))],
  "terminal": [b(1, 15, 0, 2, {"north": "terminal_panel", "*": "plate1"}, glow=("north",))],
  "display": [b(2, 14, 0, 2, {"north": "display_front", "*": "plate2"})],
  "wifi":    [b(3, 13, 0, 2, {"north": "wifi_front", "*": "wifi_front"})],
}
def cube(front, side="machine_side", top="machine_top", glow=()): return [Box((0,) * 3, (16,) * 3, {"north": front, "up": top, "down": top, "*": side}, glow=glow)]
def chest():
    q = lambda x0, y0, x1, y1: ("chest_entity", (x0 / 4, y0 / 4, x1 / 4, y1 / 4), 0)
    return [Box((1, 0, 1), (15, 10, 15), {"north": q(42, 43, 56, 33), "up": q(14, 19, 28, 33), "down": q(14, 19, 28, 33), "*": q(14, 43, 28, 33)}),
            Box((1, 10, 1), (15, 14, 15), {"north": q(42, 19, 56, 15), "up": q(28, 0, 42, 14), "*": q(14, 19, 28, 15)}), Box((7, 8, 0), (9, 12, 1), "plate5")]
def rack(units, top, bottom):
    lo, hi = (1 if bottom else 0), (15 if top else 16)    # the casing stops inside the floor and the lid, or their faces would flicker
    out = [Box((x, lo, z), (x + 1.5, hi, z + 1.5), "rack_frame") for x in (0, 14.5) for z in (0, 14.5)] + [Box((.5, lo - .1 * bottom, 1.6), (15.5, hi + .1 * top, 15.5), {"*": "rack_side", "north": "dark"})]
    if top: out.append(Box((0, 15, 0), (16, 16, 16), {"up": "machine_top", "*": "rack_frame"}))
    if bottom: out.append(Box((0, 0, 0), (16, 1, 16), "rack_frame"))
    for i, u in enumerate(units):
        out.append(Box((1.5, 12.1 - 4 * i, .9 if i % 2 else .6), (14.5, 15.9 - 4 * i, 2), {"north": (f"unit_{u}", (0, 0, 13, 4 if u in ("server", "nas", "battery") else 2), 0), "*": "rack_foot"}))
    return out
def rack_unit(front, height):
    """A unit out of its rack: a slab as high as its place, behind a front plate that is wider than its body."""
    lo, hi = 8 - height * 2, 8 + height * 2
    return [Box((0, lo, 0), (16, hi, 1), {"north": (front, (0, 8, 8, 8 + 2 * height), 0), "*": "rack_foot"}),
            Box((1, lo, 1), (15, hi, 16), {"up": ("machine_top", (0, 0, 16, 16), 0), "down": ("machine_top", (0, 0, 16, 16), 0), "north": None, "*": "rack_foot"})]
def monitor(tex):
    """Flat desk monitor with a keyboard in front of it."""
    return [Box((0, 3.5, 7), (16, 15, 8.5), "dark"), Box((3, 5, 8.5), (13, 13, 10), "alu"), Box((.8, 4.5, 6.8), (15.2, 14.2, 7.1), {"*": "dark", "north": (tex, (0, 0, 16, 16), 0)}, glow=("north",)), Box((7, .5, 8.6), (9, 6, 9.8), "alu"), Box((4.5, 0, 6), (11.5, .5, 11), "alu"),
            Box((1.5, 0, 1), (12.5, .7, 4.6), {"up": ("keys", (0, 0, 16, 6), 0), "*": "steel"}), Box((13.5, 0, 2), (15, .6, 4), "boot")]
def desk(left, right):
    legs = ([1] if left else []) + ([13] if right else [])
    return [Box((0, 14, 0), (16, 16, 16), {"up": "spruce_planks", "*": "stripped_spruce_log"})] + [Box((x, 0, z), (x + 2, 14, z + 2), "steel") for x in legs for z in (1, 13)]
def tower_case():
    from relief import block
    return [Box(p.a, p.b, p.tex) for p in block("case_front", side="case_side", top="case_top", back="case_back", a=(3, 1, 1), b=(13, 15, 15))] + [Box((4, 0, 2), (6, 1, 14), "dark"), Box((10, 0, 2), (12, 1, 14), "dark")]
def whole(name): return {"*": (name, (0, 0, 16, 16), 0)}
def dish_base(lamp="off"):
    """Foot, post and collar of the dish, with a lamp that shows from the front and the back."""
    return [Box((3, 0, 3), (13, 2, 13), whole("dish_steel")), Box((6.2, 2, 6.2), (9.8, 13.8, 9.8), whole("dish_post")),
            Box((5.4, 13.8, 5.4), (10.6, 16, 10.6), {"up": ("dish_steel", (0, 0, 16, 16), 0), "down": ("dish_steel", (0, 0, 16, 16), 0), **whole("dish_collar")}),
            Box((7.1, 12.1, 6.05), (8.9, 13.2, 9.95), whole(f"dish_lamp_{lamp}"), glow=() if lamp == "off" else ("*",))]
def dish():
    """The head: an eight-sided bowl on a short bracket. Three slabs share one picture, and eight bars make the rim."""
    t = ("x", 18, (8, 8, 8)); mid, across = 10.2, 18.8; rim = whole("dish_rim"); back = whole("dish_back")
    def slab(x, y, z0, z1):
        u = lambda v: round(max(0, min(16, (v / across + .5) * 16)), 3)
        face = ("dish_face", (u(-x), u(-y), u(x), u(y)), 0)
        return Box((8 - x, mid - y, z0), (8 + x, mid + y, z1), {"north": face, "south": ("dish_back", (0, 0, 16, 16), 0), **rim}, turn=t)
    out = [Box((6.2, 0, 6.6), (9.8, 8.6, 10.2), back), Box((6, mid - 2.2, 7.4), (10, mid + 2.2, 9.2), back, turn=t), Box((7.4, mid - .6, .2), (8.6, mid + .6, 5.4), back, turn=t),
           Box((7, mid - 1, -1.2), (9, mid + 1, .2), {"south": ("dish_back", (0, 0, 16, 16), 0), **whole("dish_tip")}, turn=t),
           slab(8.6, 5.32, 5.2, 6.5), slab(5.32, 8.6, 5.24, 6.46), slab(6.9, 6.9, 5.28, 7.4)]
    # The bars lie at slightly different depths, or their faces would flicker where they meet.
    for x0, y0, x1, y1, d in ((-5.4, 8.1, 5.4, 9.6, 0), (-5.4, -9.6, 5.4, -8.1, 0), (-9.6, -5.4, -8.1, 5.4, .04), (8.1, -5.4, 9.6, 5.4, .04),
                              (-7.95, 5.35, -5.35, 7.95, .08), (5.35, 5.35, 7.95, 7.95, .08), (-7.95, -7.95, -5.35, -5.35, .08), (5.35, -7.95, 7.95, -5.35, .08)):
        out.append(Box((8 + x0, mid + y0, 3.2 + d), (8 + x1, mid + y1, 5.3 - d), rim, turn=t))
    return out
def cryostat():
    """Two blocks tall: the gold stages of a dilution refrigerator hung in an open frame."""
    top_trim = ("cap_side", (0, 0, 16, 3), 0); foot_trim = ("cap_side", (0, 13, 16, 16), 0)
    out = [Box((0, 29, 0), (16, 32, 16), {"up": "machine_top", "down": "machine_top", "*": top_trim}), Box((0, 0, 0), (16, 3, 16), {"up": "machine_top", "down": "machine_top", "*": foot_trim})]
    out += [Box((x, 3, z), (x + 1.5, 29, z + 1.5), "steel") for x in (0, 14.5) for z in (0, 14.5)]
    for y, r in ((25, 6.5), (20, 5.5), (15.5, 4.5), (11.5, 3.5)):
        out += [Box((8 - r, y, 8 - r * .6), (8 + r, y + 1, 8 + r * .6), "gold"), Box((8 - r * .6, y + .01, 8 - r), (8 + r * .6, y + .99, 8 + r), "gold")]
        for dx in (-r * .55, r * .55 - .8): out += [Box((8 + dx, y - 5, 8 + dz), (8.8 + dx, y, 8.8 + dz), "copper") for dz in (-r * .45, r * .45 - .8)]
    return out + [Box((7.3, 11, 7.3), (8.7, 29, 8.7), "steel"), Box((6, 5.5, 6), (10, 8.5, 10), "glow_purple", glow=("*",)), Box((5, 8, 5), (11, 9, 11), "gold"), Box((1.5, 27.5, .3), (14.5, 29, .8), "glow_blue", glow=("*",)), Box((.3, 27.5, 1.5), (.8, 29, 14.5), "glow_blue", glow=("*",))]
def entangled(lamp="dark"):
    """A held pair of particles in the frame of the other machines, open on every side. The lamp is on the front of the base."""
    plate = lambda y, up, down: Box((0, y, 0), (16, y + 3, 16), {"up": up, "down": down, "*": "link_side"})
    return [plate(0, "link_cap", "machine_top"), plate(13, "machine_top", "link_cap")] \
        + [Box((x, 3, z), (x + 3, 13, z + 3), "link_side") for x in (0, 13) for z in (0, 13)] \
        + [Box((6, 3, 6), (10, 3.8, 10), whole("link_holder")), Box((6, 12.2, 6), (10, 13, 10), whole("link_holder")),
           Box((5.9, 5.9, 5.9), (10.1, 10.1, 10.1), whole("link_core"), glow=("*",), turn=("xyz", 45, (8, 8, 8))),
           Box((7, 1, -.06), (9, 2, 0), whole(f"link_lamp_{lamp}"), glow=() if lamp == "dark" else ("*",))]
