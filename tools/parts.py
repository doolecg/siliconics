"""Textures for the parts that sit inside a cable block, and for blocks modelled in more than one box."""
from blocks import S, C, G, N, B, R, P, W, T, Face, OUT, casing, ring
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
def steel(): return Face(S + 5).rect(0, 0, 16, 2, S + 6).rect(0, 8, 16, 5, S + 4).rect(0, 13, 16, 3, S + 3)
def copper(): return band(C + 3)
def gold(): return band(G + 3)
def screen(c): return Face(c)

def port_plate(): return Face(S + 7).rect(2, 8, 12, 6, S + 6).rect(2, 2, 12, 1, S + 9).rect(2, 2, 1, 12, S + 8).rect(2, 13, 12, 1, S + 4).rect(13, 2, 1, 12, S + 4)
def panel(draw):
    """A flat screen in a steel frame, with a lamp and keys below it, for a terminal on a cable."""
    f = Face(S + 5).rect(0, 0, 16, 1, S + 8).rect(0, 0, 1, 16, S + 7).rect(15, 1, 1, 15, S + 3).rect(0, 15, 16, 1, S + 2)
    f.rect(1, 1, 14, 11, S + 1).rect(1, 11, 14, 1, S + 7).rect(2, 2, 12, 9, T)
    f.rect(2, 13, 2, 1, C + 4).rect(5, 13, 2, 1, S + 8).rect(8, 13, 2, 1, S + 8).dots(N + 4, (13, 13))
    return draw(f, 2, 2)
def terminal_panel(): return panel(stock)
def crafting_panel(): return panel(craft)
def pattern_panel(): return panel(pattern)
def stock(f, x, y):
    """A title bar and rows of items."""
    f.rect(x, y, 12, 1, T + 1)
    for i, c in enumerate((C + 4, S + 8, G + 3, B + 4, N + 4, W + 3, T + 2, S + 8)): f.rect(x + 1 + i % 4 * 3, y + 2 + i // 4 * 3, 2, 2, c)
    return f
def craft(f, x, y):
    """A three by three grid with a pickaxe laid out in it, and the result."""
    for i, c in enumerate((S + 8, S + 8, S + 8, T + 1, W + 3, T + 1, T + 1, W + 3, T + 1)): f.rect(x + i % 3 * 3, y + i // 3 * 3, 2, 2, c)
    return f.rect(x + 10, y + 3, 2, 3, G + 3)
def pattern(f, x, y):
    """A written page next to the stick it goes on."""
    f.rect(x, y, 6, 8, S + 8).rect(x + 5, y, 1, 1, T)
    for j, n in ((2, 4), (4, 3), (6, 4)): f.rect(x + 1, y + j, n, 1, B + 2)
    return f.rect(x + 9, y, 2, 2, S + 8).rect(x + 8, y + 2, 4, 6, C + 3).rect(x + 9, y + 4, 2, 2, T + 2)
def screen_grid():
    f = Face(T).rect(0, 0, 16, 2, T + 1).dots(N + 4, (14, 1))
    for i, c in enumerate((C + 4, S + 8, G + 3, B + 4, W + 3, N + 4, S + 8, T + 2, T + 2, G + 3, C + 4, S + 8)): f.rect(1 + i % 4 * 4, 4 + i // 4 * 4, 2, 2, c)
    return f
def screen_craft(): return craft(Face(T).rect(0, 0, 16, 2, T + 1).dots(N + 4, (14, 1)), 2, 5)
def screen_pattern(): return pattern(Face(T).rect(0, 0, 16, 2, T + 1).dots(N + 4, (14, 1)), 2, 5)
def screen_calm():
    """Nothing wrong: a tick."""
    f = Face(T).rect(0, 0, 16, 2, T + 1).dots(N + 4, (14, 1))
    for x, y in ((4, 9), (5, 10), (6, 11), (7, 10), (8, 9), (9, 8), (10, 7), (11, 6)): f.rect(x, y - 1, 1, 2, N + 4)
    return f
def alarm(c):
    f = Face(T).rect(0, 0, 16, 2, c)
    for i, w in enumerate((2, 2, 4, 4, 6, 6, 8, 8, 10, 10)): f.rect(8 - w // 2, 4 + i, w, 1, c)
    return f.rect(7, 7, 2, 4, S).rect(7, 12, 2, 1, S)
def screen_warning(): return alarm(G + 4)
def screen_fault(): return alarm(R + 3)
def screen_stats():
    f = Face(T).rect(0, 0, 16, 2, T + 1)
    for x, h in enumerate((2, 3, 3, 5, 4, 6, 8, 7, 5, 6, 4, 3)): f.rect(2 + x, 13 - h, 1, h, T + 2 if h < 7 else G + 3)
    return f.rect(1, 13, 14, 1, T + 1)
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
PARTS |= {"rubber": lambda: Face(S + 1).rect(0, 0, 16, 7, S + 2), "boot": lambda: Face(S + 8).rect(0, 0, 16, 7, S + 9), "alu": lambda: Face(S + 7).rect(0, 0, 16, 3, S + 8).rect(0, 10, 16, 4, S + 6).rect(0, 14, 16, 2, S + 5), "glow_purple": lambda: plate(5, P + 2).rect(5, 5, 6, 1, P + 3).rect(5, 5, 1, 6, P + 3).rect(5, 10, 6, 1, P + 1).rect(10, 5, 1, 6, P + 1), "glow_green": lambda: screen(N + 4), "glow_blue": lambda: screen(B + 4)}
PARTS |= {f.__name__: f for f in (dark, steel, copper, gold, port_plate, terminal_panel, crafting_panel, pattern_panel, screen_grid, screen_craft, screen_pattern, screen_calm, screen_warning, screen_fault, screen_stats, display_front, wifi_front, keys, drive_tray)}
if __name__ == "__main__":
    import blocks; blocks.OUT = OUT
    for name, fn in PARTS.items(): fn().save(name)
