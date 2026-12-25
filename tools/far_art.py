"""Pictures of the dish antenna and the entangled link, 16x16 and at most five shades each. Their boxes are in models.py."""


def _hex(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


# The colours of docs/STYLE_LANGUAGE.md
N1 = _hex("#232226")
N2 = _hex("#2F2D33")
N3 = _hex("#3D3B42")
N4 = _hex("#4D4A53")
N5 = _hex("#5F5C66")

# Hopper iron (smooth dish face)
H2 = _hex("#393E45")
H3 = _hex("#4D535C")
H4 = _hex("#656C77")
H5 = _hex("#7E8692")

# Warm Nodeworks orange (feed tip + one thin band on post)
O1 = _hex("#A84E16")
O2 = _hex("#DA7420")
O3 = _hex("#F29E38")

# EnderIO green status lamp
G0 = _hex("#16331B")
G1 = _hex("#226E2E")
G2 = _hex("#3CC44B")
G3 = _hex("#8CFF86")

# Amber waiting lamp
A1 = _hex("#9E5B14")
A2 = _hex("#E89220")
A3 = _hex("#FFD46B")


# Violet of the quantum machines
V1 = _hex("#442670")
V2 = _hex("#7544BA")
V3 = _hex("#B382F2")
V4 = _hex("#E8D6FF")


class _Map:
    def __init__(self, fill):
        self.p = [[fill for _ in range(16)] for _ in range(16)]

    def rect(self, x, y, w, h, c):
        for j in range(y, y + h):
            for i in range(x, x + w):
                if 0 <= j < 16 and 0 <= i < 16:
                    self.p[j][i] = c
        return self

    def dot(self, x, y, c):
        if 0 <= y < 16 and 0 <= x < 16:
            self.p[y][x] = c
        return self

    def dots(self, c, *pts):
        for x, y in pts:
            self.dot(x, y, c)
        return self

    def frame(self, x, y, w, h, c):
        return (
            self.rect(x, y, w, 1, c)
            .rect(x, y + h - 1, w, 1, c)
            .rect(x, y, 1, h, c)
            .rect(x + w - 1, y, 1, h, c)
        )


def textures():
    """All pictures by name, as rows of colours."""
    out = {}

    # Plain dark steel with thin lighter edge
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.frame(1, 1, 14, 14, N4)
    t.dots(N5, (1, 1), (14, 1), (1, 14), (14, 14))
    out["dish_steel"] = t.p

    # Dark steel: back, bracket, hub and feed arm
    t = _Map(N2)
    t.frame(0, 0, 16, 16, N1)
    t.frame(1, 1, 14, 14, N3)
    t.dots(N4, (1, 1), (14, 1), (1, 14), (14, 14))
    out["dish_back"] = t.p

    # Plain square post
    t = _Map(N3)
    t.rect(0, 0, 2, 16, N2).rect(14, 0, 2, 16, N2)
    t.rect(0, 0, 16, 1, N2).rect(0, 15, 16, 1, N2)
    t.rect(2, 1, 1, 14, N4).rect(13, 1, 1, 14, N4)
    out["dish_post"] = t.p

    # Neck collar with one thin orange band
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.rect(1, 1, 14, 2, N4).rect(1, 13, 14, 2, N4)
    t.rect(2, 7, 12, 2, O2).rect(5, 7, 6, 2, O3)
    out["dish_collar"] = t.p

    # Thin dark steel dish rim
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.frame(1, 1, 14, 14, N4)
    out["dish_rim"] = t.p

    # Eight-sided dish face
    t = _Map(H4)
    for y in range(16):
        for x in range(16):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            d_oct = max(dx, dy, (dx + dy) * 0.72)
            if d_oct <= 1.6:
                c = N2
            elif d_oct <= 3.6:
                c = H2
            elif d_oct <= 5.8:
                c = H3
            elif d_oct <= 7.2:
                c = H4
            else:
                c = H5
            t.p[y][x] = c
    out["dish_face"] = t.p

    # Small orange feed tip
    t = _Map(O2)
    t.frame(0, 0, 16, 16, N2)
    t.frame(1, 1, 14, 14, O1)
    t.rect(3, 3, 10, 10, O2)
    t.rect(5, 5, 6, 6, O3)
    t.dots(N3, (1, 1), (14, 1), (1, 14), (14, 14))
    out["dish_tip"] = t.p

    # Lamp on the post (off, linked)
    t = _Map(G0)
    t.frame(0, 0, 16, 16, N1).frame(1, 1, 14, 14, N3)
    t.rect(3, 3, 2, 2, N4)
    out["dish_lamp_off"] = t.p

    t = _Map(G2)
    t.frame(0, 0, 16, 16, N1).frame(1, 1, 14, 14, G1)
    t.rect(4, 4, 8, 8, G3)
    out["dish_lamp_green"] = t.p

    # Dark steel cap face (top of block + inner floor/ceiling of chamber)
    t = _Map(N2)
    t.frame(0, 0, 16, 16, N2)
    t.frame(1, 1, 14, 14, N4)
    t.frame(2, 2, 12, 12, N3)
    t.frame(3, 3, 10, 10, N1)
    out["link_cap"] = t.p

    # The frame that all machines have, with its bolts, but violet strips in place of the orange ones. Its middle is open
    t = _Map(N1)
    t.frame(0, 0, 16, 16, N2).frame(1, 1, 14, 14, N4).frame(2, 2, 12, 12, N3)
    t.dots(N5, (1, 1), (14, 1), (1, 14), (14, 14), (2, 2), (13, 2), (2, 13), (13, 13))
    for y in (2, 13):
        t.rect(4, y, 8, 1, V2).rect(6, y, 4, 1, V3).dots(V1, (4, y), (11, y))
    out["link_side"] = t.p

    # Plain thin dark steel core holder
    t = _Map(N2)
    t.frame(0, 0, 16, 16, N1)
    t.frame(1, 1, 14, 14, N3)
    t.frame(2, 2, 12, 12, N4)
    t.rect(4, 4, 8, 8, N1)
    out["link_holder"] = t.p

    # Glowing violet core
    t = _Map(V3)
    t.frame(0, 0, 16, 16, V1)
    t.frame(1, 1, 14, 14, V2)
    t.rect(4, 4, 8, 8, V4)
    out["link_core"] = t.p

    # Front base link lamp
    t = _Map(N1)
    t.frame(0, 0, 16, 16, N2)
    t.rect(2, 3, 12, 10, G0)
    t.rect(3, 4, 2, 2, N3)
    out["link_lamp_dark"] = t.p

    t = _Map(A2)
    t.frame(0, 0, 16, 16, N1)
    t.frame(1, 1, 14, 14, A1)
    t.rect(3, 3, 10, 10, A3)
    out["link_lamp_amber"] = t.p

    t = _Map(G2)
    t.frame(0, 0, 16, 16, N1)
    t.frame(1, 1, 14, 14, G1)
    t.rect(3, 3, 10, 10, G3)
    out["link_lamp_green"] = t.p

    return out
