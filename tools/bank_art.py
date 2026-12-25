"""The steel of the power bank, 16x16 each. A block's face is put together from quarters of five joined pictures, and all five have
the same middle, so that a plate or a vent runs on from one quarter to the next. BankModel says which faces have a vent."""
from far_art import _hex, _Map, N1, N2, N3, N4, N5, H4, O1, O2, O3

N0, H5 = _hex("#171619"), _hex("#828A96")
JOINED = {"": (True, True), "_h": (False, True), "_v": (True, False), "_corner": None, "_none": (False, False)}


def _nudge(c, d): return tuple(max(0, min(255, v + d)) for v in c)


def _worn(t, spots):
    for x, y, d in spots: t.p[y][x] = _nudge(t.p[y][x], d)
    return t


def _plate(t):
    """One plate up to the seams of the block: light above and on the left, dark below and on the right, with a bolt in each corner.
    What wear it has stays away from the middle, where most blocks have a window."""
    t.rect(1, 1, 14, 1, _nudge(N3, 9)).rect(1, 1, 1, 14, _nudge(N3, 9)).rect(1, 14, 14, 1, _nudge(N3, -8)).rect(14, 1, 1, 14, _nudge(N3, -8))
    for x in (3, 12):
        for y in (3, 12): t.dot(x, y, N5).dot(x, y + 1, N2)
    return _worn(t, [(5, 2, 6), (6, 2, 6), (7, 2, 4), (10, 2, -5), (2, 6, 6), (2, 7, 6), (2, 8, 4), (13, 5, -6), (13, 6, -6), (12, 9, 6), (13, 10, 6), (3, 9, -6),
                     (3, 10, -6), (4, 10, -6), (4, 5, 5), (5, 6, 5), (9, 12, -6), (10, 12, -6), (10, 13, -6), (6, 13, 5), (7, 13, 5), (8, 4, -5), (9, 4, -5), (11, 7, -5),
                     (6, 9, 5), (7, 10, 5), (8, 7, 4), (9, 9, -4), (5, 12, 5), (11, 4, 5), (12, 7, -4), (7, 6, -4)])


def _vent(t):
    """The same plate with the louvres that the machines have on their sides."""
    _plate(t).frame(3, 3, 10, 10, N1)
    for y in (4, 6, 8, 10): t.rect(4, y, 8, 1, N4).rect(4, y + 1, 8, 1, N0)
    return _worn(t, [(6, 4, 8), (7, 4, 8), (9, 6, 8), (5, 8, 8), (10, 10, -6), (4, 6, -6), (11, 8, -6), (6, 10, 6)])


def _edge(t, joined, rim, bolt, strip):
    """The dark seam round each block, and inside it the light rim along every edge that does not join."""
    t.frame(0, 0, 16, 16, N2)
    if JOINED[joined] is None:
        # Only the outer corner of an L is left of the rim here.
        t.dots(bolt, (0, 0), (15, 0), (0, 15), (15, 15)).dots(rim, (1, 1), (14, 1), (1, 14), (14, 14))
        return t
    side, vertical = JOINED[joined]
    if vertical: t.rect(0 if not side else 1, 1, 16 if not side else 14, 1, rim).rect(0 if not side else 1, 14, 16 if not side else 14, 1, rim)
    if side: t.rect(1, 0 if not vertical else 1, 1, 16 if not vertical else 14, rim).rect(14, 0 if not vertical else 1, 1, 16 if not vertical else 14, rim)
    if side and vertical: t.dots(bolt, (1, 1), (14, 1), (1, 14), (14, 14))
    if vertical and strip:
        x, w = (4, 8) if side else (2, 12)
        t.rect(x, 1, w, 1, O3).dots(O1, (x, 1), (x + w - 1, 1)).dots(O2, (x + 1, 1), (x + w - 2, 1))
    return t


def textures():
    """All pictures by name, as rows of colours."""
    out = {}
    for tier, rim, bolt, strip in (("", N4, N5, True), ("adv_", H4, H5, False)):
        for middle, draw in (("", _plate), ("_vent", _vent)):
            for joined in JOINED:
                for face, lamp in (("side", strip), ("top", False)):
                    if face == "top" and middle: continue
                    t = draw(_Map(N3))
                    out[f"{tier}bank_{face}{middle}{joined}"] = _edge(t, joined, rim, bolt, lamp).p
    return out
