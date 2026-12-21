"""Textures for the parts that sit inside a cable block, and for blocks modelled in more than one box."""
from blocks import S, C, G, N, B, R, P, W, T, INK, Face, OUT, casing, ring
OUT = OUT.parent / "part"

def plate(a, base=S + 4):
    """Bevelled steel panel from pixel a to 16 - a; the rest is filled so the thin sides of a box have colour too."""
    n = 16 - 2 * a; top = min(base + 2, S + 8) if base < C else base + 1
    f = Face(base).rect(a, a, n, n, base + (base < C)).rect(a, 9, n, 7 - a, base).rect(a, a, n, 1, top).rect(a, a, 1, n, top - (base < C)).rect(a, 15 - a, n, 1, base - 2).rect(15 - a, a, 1, n, base - 1)
    if n > 9:
        for x in (a + 1, 14 - a):
            for y in (a + 1, 14 - a): f.dots(S + 7, (x, y))
    return f
def band(c): return Face(c).rect(0, 0, 16, 4, c + 1).rect(0, 8, 16, 4, c - 1).rect(0, 12, 16, 4, c - 2)
def dark(): return Face(S + 1).rect(0, 0, 16, 1, S + 2).rect(0, 10, 16, 6, S)
def steel(): return Face(S + 4)
def cap_side():
    """Three-pixel bevelled steel trim at top (y=0..2) and foot (y=13..15) matching machine_top's outer rim."""
    f = Face(S + 2)
    for y in (0, 13):
        f.rect(0, y, 16, 3, S + 2).dots(S + 1, (0, y), (15, y), (0, y + 2), (15, y + 2))
        f.rect(1, y + 1, 14, 1, S + 6).dots(S + 7, (1, y + 1)).dots(S + 4, (14, y + 1))
    return f
def copper(): return band(C + 3)
def gold(): return band(G + 3)
def screen(c): return Face(c)

def port_plate(): return Face(S + 7).rect(2, 8, 12, 6, S + 6).rect(2, 2, 12, 1, S + 9).rect(2, 2, 1, 12, S + 8).rect(2, 13, 12, 1, S + 4).rect(13, 2, 1, 12, S + 4)
def panel(draw, accent):
    """A dark, chunky steel bezel with a deep screen cavity and a slim status strip, for a terminal on a cable.
    The wall terminal box is 1..15 with auto-UV, so the visible face is pixels 1..14."""
    f = Face(S + 1)
    # Dark outer rim (1..14) with a subtle top-left catchlight, matching the machine casings.
    f.rect(2, 1, 12, 1, S + 2).rect(1, 2, 1, 12, S + 2)
    # Chunky bevelled steel bezel (2..13), calibrated darker because the lit north face renders fullbright.
    f.rect(2, 2, 12, 12, S + 3).rect(2, 2, 12, 1, S + 5).rect(2, 2, 1, 12, S + 4)
    f.rect(2, 13, 12, 1, S + 2).rect(13, 2, 1, 12, S + 2)
    f.dots(S + 6, (2, 2)).dots(S + 4, (13, 2), (2, 13)).dots(S + 3, (13, 13))
    # Deep dark screen cavity (3..12, 3..11) with a crisp lower bevel lip (y=12) and recessed status LEDs (y=13).
    f.rect(3, 3, 10, 9, INK).rect(4, 4, 8, 7, S)
    f.rect(3, 12, 10, 1, S + 3).dots(S + 2, (12, 12))
    f.rect(4, 13, 8, 1, INK).dots(accent, (5, 13)).dots(S + 3, (7, 13), (8, 13)).dots(N + 4, (10, 13))
    return draw(f)
def panel_stock(f):
    """A crisp cyan search bar above a 3x2 grid of high-contrast item tiles."""
    f.rect(4, 4, 8, 1, T + 1).rect(4, 4, 3, 1, T + 2).dots(S + 9, (11, 4))
    tiles = ((4, 6, T + 2, T + 1), (7, 6, S + 9, S + 7), (10, 6, B + 4, B + 3),
             (4, 9, B + 4, B + 2), (7, 9, T + 2, T + 1), (10, 9, S + 9, S + 7))
    for x, y, hi, lo in tiles: f.rect(x, y, 2, 2, hi).dots(lo, (x + 1, y + 1))
    return f
def panel_craft(f):
    """A 3x3 crafting grid pointing cleanly to a glowing gold output slot."""
    for gx in (3, 5, 7):
        for gy in (5, 7, 9): f.dots(C + 5 if gy == 5 else C + 4, (gx, gy))
    f.dots(S + 7, (9, 6), (9, 8)).dots(S + 9, (9, 7), (10, 7))
    return f.rect(11, 6, 2, 3, G + 3).rect(11, 7, 2, 1, G + 4).dots(G + 4, (11, 6))
def panel_pattern(f):
    """A blueprint schematic sheet with a folded corner and crisp white recipe lines."""
    f.rect(4, 4, 7, 7, B + 2).rect(11, 5, 1, 6, B + 2).rect(4, 4, 7, 1, B + 3).rect(4, 4, 1, 7, B + 3)
    f.rect(5, 5, 6, 5, B + 1).dots(B + 4, (10, 4), (10, 5), (11, 5)).dots(INK, (11, 4))
    return f.dots(B + 4, (5, 5), (5, 7), (5, 9)).rect(7, 5, 2, 1, S + 9).rect(7, 7, 4, 1, S + 9).rect(7, 9, 3, 1, S + 9)
def terminal_panel(): return panel(panel_stock, T + 2)
def crafting_panel(): return panel(panel_craft, G + 4)
def pattern_panel(): return panel(panel_pattern, B + 4)
def _glass():
    """Dark OLED/CRT glass base for a 16x16 standing monitor face (1px INK rim around dark S glass)."""
    return Face(INK).rect(1, 1, 14, 14, S)
def screen_grid():
    """Standing terminal: slim cyan search bar above a 4x2 grid of crisp shaded item tiles."""
    f = _glass().rect(1, 2, 14, 1, T + 1).rect(1, 2, 5, 1, T + 2).dots(S + 9, (13, 2), (14, 2))
    tiles = ((1, 5, T + 2, T + 1), (5, 5, S + 9, S + 7), (9, 5, B + 4, B + 3), (13, 5, T + 2, T + 1),
             (1, 10, B + 4, B + 2), (5, 10, T + 2, T + 1), (9, 10, S + 9, S + 7), (13, 10, B + 4, B + 3))
    for x, y, hi, lo in tiles: f.rect(x, y, 2, 3, hi).rect(x, y + 2, 2, 1, lo).dots(lo, (x + 1, y + 1))
    return f
def screen_craft():
    """Standing crafting terminal: warm amber 3x3 grid, crisp white arrow, and glowing gold output slot."""
    f = _glass()
    for gx in (1, 4, 7):
        for gy in (4, 7, 10):
            hi, lo = (C + 5, C + 4) if gy == 4 else (C + 4, C + 3)
            f.rect(gx, gy, 2, 2, hi).dots(lo, (gx + 1, gy + 1))
    f.dots(S + 7, (10, 6), (10, 9)).rect(10, 7, 2, 2, S + 9)
    return f.rect(13, 6, 2, 4, G + 3).rect(13, 7, 2, 2, G + 4).dots(G + 4, (13, 6))
def screen_pattern():
    """Standing pattern terminal: blueprint-blue sheet with folded corner and crisp white recipe lines."""
    f = _glass()
    f.rect(3, 2, 8, 12, B + 2).rect(11, 4, 2, 10, B + 2).rect(3, 2, 8, 1, B + 3).rect(3, 2, 1, 12, B + 3)
    f.rect(4, 3, 8, 10, B + 1).rect(11, 2, 2, 2, INK).dots(B + 4, (11, 3), (11, 4), (12, 4))
    for y, w in ((5, 3), (8, 5), (11, 4)): f.dots(B + 4, (5, y)).rect(7, y, w, 1, S + 9)
    return f
def screen_calm():
    """Nothing wrong: a quiet green tick on dark glass."""
    f = _glass().rect(2, 2, 12, 1, N + 1).dots(N + 4, (13, 2))
    for x, y in ((4, 9), (5, 10), (6, 11), (7, 10), (8, 9), (9, 8), (10, 7), (11, 6)): f.rect(x, y - 1, 1, 3, N + 4).dots(N + 5, (x, y - 1))
    return f
def screen_warning():
    """Amber/yellow warning alert triangle with a crisp dark exclamation mark."""
    f = _glass().rect(1, 1, 14, 1, G + 3).rect(1, 1, 6, 1, G + 4)
    for i, w in enumerate((2, 2, 4, 4, 6, 6, 8, 8, 10, 10)): f.rect(8 - w // 2, 4 + i, w, 1, G + 4 if i < 6 else G + 3)
    return f.rect(7, 7, 2, 4, INK).rect(7, 12, 2, 1, INK)
def screen_fault():
    """Red fault badge (distinct octagon silhouette) with a crisp white exclamation mark."""
    f = _glass().rect(1, 1, 14, 1, R + 2).rect(1, 1, 6, 1, R + 3)
    f.rect(5, 4, 6, 10, R + 3).rect(4, 6, 8, 6, R + 3).rect(5, 13, 6, 1, R + 2).rect(4, 11, 8, 1, R + 2)
    return f.rect(7, 6, 2, 4, S + 9).rect(7, 11, 2, 2, S + 9)
def screen_stats():
    """Job monitor: five bold spaced bars rising cleanly from a dark-glass baseline."""
    f = _glass().rect(2, 2, 12, 1, S + 2).dots(N + 4, (13, 2)).rect(1, 14, 14, 1, S + 3)
    for x, h, body, top in ((1, 4, B + 3, B + 4), (4, 7, T + 1, T + 2), (7, 10, G + 3, G + 4), (10, 8, T + 1, T + 2), (13, 5, B + 3, B + 4)):
        f.rect(x, 14 - h, 2, h, body).rect(x, 14 - h, 2, 2, top)
    return f
def display_front(): return plate(2).rect(3, 3, 10, 10, S).rect(4, 4, 8, 8, S + 1)
def wifi_front(): return ring(ring(Face(S + 8), 8, 8, 5, S + 6), 8, 8, 4, S + 9).rect(7, 7, 2, 2, N + 4)
def drive_tray(): return Face(S + 6).rect(0, 13, 16, 3, S + 4)
def keys():
    f = Face(S + 3)
    for y in range(0, 16, 2):
        for x in range(y // 2 % 2, 16, 2): f.dots(S + 7, (x, y))
    return f
def strand(c):
    """Plain cable jacket: lit along the top, shaded along the foot."""
    f = Face(c)
    for y in range(0, 16, 4): f.rect(0, y, 16, 1, c + 1).rect(0, y + 3, 16, 1, c - 1)
    return f
def unit(kind):
    """Front of one rack unit, four pixels tall, drawn at the top of its texture."""
    f = Face(S + 4).rect(0, 0, 16, 1, S + 6).rect(0, 3, 16, 1, S + 1)
    # The lamps and drive trays are added in the game, so the pictures show empty bays.
    if kind == "switch":
        for x in range(3, 15, 2): f.rect(x, 1, 1, 1, S).rect(x, 2, 1, 1, G + 2)
        return f
    if kind == "server":
        for x in (3, 5): f.rect(x, 1, 1, 2, S + 1)
        return f.rect(7, 1, 8, 2, S)
    if kind == "nas": return f.rect(3, 1, 12, 2, S)
    if kind == "patch":
        for x in range(3, 15, 3): f.rect(x, 1, 2, 1, S).rect(x, 2, 2, 1, G + 2)
        return f
    return f.rect(1, 1, 5, 2, S).rect(8, 1, 3, 2, S + 2).rect(12, 1, 3, 2, S + 2)

PARTS = {f"plate{a}": lambda a=a: plate(a) for a in range(1, 6)} | {f"unit_{k}": lambda k=k: unit(k) for k in ("switch", "server", "nas", "patch", "battery")}
PARTS |= {f"strand_{k}": lambda c=c: strand(c) for k, c in dict(cat5e=S + 8, cat6a=B + 3, yellow=G + 3, red=R + 2, green=N + 3, purple=P + 2, fibre=T + 1, power=S + 2, heavy=C + 3).items()}
PARTS |= {"rubber": lambda: Face(S + 1).rect(0, 0, 16, 7, S + 2), "boot": lambda: Face(S + 8).rect(0, 0, 16, 7, S + 9), "alu": lambda: Face(S + 7), "glow_purple": lambda: plate(5, P + 2).rect(5, 5, 6, 1, P + 3).rect(5, 5, 1, 6, P + 3).rect(5, 10, 6, 1, P + 1).rect(10, 5, 1, 6, P + 1), "glow_green": lambda: screen(N + 4), "glow_blue": lambda: screen(B + 4)}
PARTS |= {f.__name__: f for f in (dark, steel, cap_side, copper, gold, port_plate, terminal_panel, crafting_panel, pattern_panel, screen_grid, screen_craft, screen_pattern, screen_calm, screen_warning, screen_fault, screen_stats, display_front, wifi_front, keys, drive_tray)}
if __name__ == "__main__":
    import blocks; blocks.OUT = OUT
    for name, fn in PARTS.items(): fn().save(name)
