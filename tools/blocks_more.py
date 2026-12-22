"""Additional 16x16 block faces drawn on the pixel grid to match blocks.py."""
from PIL import Image
from blocks import S, C, G, N, B, R, P, W, T, INK, Face, OUT, COLS, casing, machine, machine_side, bay, strip, frame, tray, rails, ring, lithography_front, router_front, worn, PAL


class AlphaFace(Face):
    """16x16 RGBA block face where None is fully transparent (for glass and windows)."""
    def __init__(self, base=None):
        self.p = [[base] * 16 for _ in range(16)]

    def save(self, name):
        im = Image.new("RGBA", (16, 16))
        im.putdata([(0, 0, 0, 0) if c is None else (*worn(c, x, y), 255) for y, row in enumerate(self.p) for x, c in enumerate(row)])
        OUT.mkdir(parents=True, exist_ok=True)
        im.save(OUT / f"{name}.png", optimize=True)


def _clean_panel():
    """Sterile pale-aluminium clean room panel matching the mod's top-left light."""
    f = Face(S + 8).rect(0, 0, 16, 16, S + 6).rect(1, 1, 14, 14, S + 8)
    f.rect(1, 1, 14, 1, S + 9).rect(1, 2, 1, 12, S + 9).rect(1, 14, 14, 1, S + 7).rect(14, 2, 1, 13, S + 7)
    return f.dots(S + 5, (0, 15), (15, 0), (15, 15))


# --- Fuel generator (off and on) ---

def generator_front():
    f = machine(S + 2, S)
    for x in (4, 6, 9, 11): f.rect(x, 4, 1, 7, S + 4)
    return f


def generator_front_on():
    f = machine(c=S).rect(4, 7, 8, 4, C + 2).rect(5, 8, 6, 3, C + 4).rect(6, 9, 4, 2, G + 3)
    for x in (4, 6, 9, 11): f.rect(x, 4, 1, 7, S + 3)
    return f


# --- Clean room set ---

def clean_wall():
    f = _clean_panel()
    # Subtle sterile horizontal trim line & corner bolts
    f.rect(2, 7, 12, 1, S + 7).rect(2, 8, 12, 1, S + 9)
    return f.dots(S + 5, (2, 2), (13, 2), (2, 13), (13, 13))


def clean_glass():
    f = AlphaFace(None)
    # 2px sterile cleanroom perimeter frame with bevel
    f.rect(0, 0, 16, 2, S + 7).rect(0, 14, 16, 2, S + 6).rect(0, 0, 2, 16, S + 7).rect(14, 0, 2, 16, S + 6)
    f.rect(1, 1, 14, 1, S + 9).rect(1, 1, 1, 14, S + 9).rect(1, 14, 14, 1, S + 5).rect(14, 1, 1, 14, S + 5)
    f.dots(S + 4, (0, 0), (15, 0), (0, 15), (15, 15))
    # Subtle icy-blue & white diagonal glass reflection streaks
    f.dots(S + 9, (3, 4), (4, 3), (4, 4), (3, 5))
    f.dots(B + 4, (5, 3), (3, 6), (4, 5), (5, 4), (11, 12), (12, 11))
    f.dots(S + 9, (12, 10), (10, 12))
    return f


def clean_filter():
    f = _clean_panel()
    # Recessed pleated HEPA filter louvres
    f.rect(2, 2, 12, 12, S + 5)
    for y in range(2, 14, 2):
        f.rect(2, y, 12, 1, S + 7)
    for x in (5, 10):
        f.rect(x, 2, 1, 12, S + 6)
    # Subtle pale-blue clean-air indicator dot
    return f.dots(B + 4, (13, 1)).dots(B + 3, (12, 1))


def clean_controller(c=S + 1, bar=S + 3, lamp=S + 4): return frame(strip(bay(_clean_panel(), c=c), lamp), 4, 4, 8, 6, bar).rect(6, 6, 4, 2, bar)


def clean_controller_on(): return clean_controller(S, T + 1, N + 4).rect(6, 6, 4, 2, N + 5)


def clean_door_bottom():
    f = Face(S + 8)
    # Outer dark airtight rubber seal gasket left/right/bottom
    f.rect(0, 0, 1, 16, S + 3).rect(15, 0, 1, 16, S + 2).rect(0, 15, 16, 1, S + 2)
    f.rect(1, 0, 1, 15, S + 9).rect(14, 0, 1, 15, S + 6)
    # Pale-blue cleanroom safety stripe across upper middle
    f.rect(2, 3, 12, 2, B + 3).rect(2, 3, 12, 1, B + 4)
    # Heavy stainless kick-plate at the bottom
    f.rect(2, 10, 12, 5, S + 6).rect(2, 10, 12, 1, S + 7).rect(2, 14, 12, 1, S + 5)
    # Vertical steel pull-bar handle near top-right
    f.rect(11, 0, 2, 3, S + 4).rect(11, 0, 1, 3, S + 6).dots(S + 8, (11, 1))
    return f


def clean_door_top():
    f = AlphaFace(S + 8)
    # Outer dark airtight rubber seal gasket left/right/top
    f.rect(0, 0, 1, 16, S + 3).rect(15, 0, 1, 16, S + 2).rect(0, 0, 16, 1, S + 3)
    f.rect(1, 1, 14, 1, S + 9).rect(1, 1, 1, 15, S + 9).rect(14, 1, 1, 15, S + 6)
    # Seal status LED above viewport
    f.rect(6, 2, 4, 1, S + 4).dots(N + 4, (7, 2), (8, 2))
    # Transparent reinforced viewport window with dark gasket
    f.rect(3, 4, 10, 8, S + 4)
    f.rect(4, 5, 8, 6, None)
    f.dots(S + 9, (5, 6), (6, 5)).dots(B + 4, (5, 7), (6, 6), (7, 5), (10, 9))
    # Handle bar continuing down to clean_door_bottom
    f.rect(11, 13, 2, 3, S + 4).rect(11, 13, 1, 3, S + 6).dots(S + 8, (11, 14))
    return f


# --- Quantum machines & active variants ---

def matter_condenser_front():
    """Four blocks closing on a core."""
    f = machine(P + 3)
    for x in (4, 9):
        for y in (4, 8): f.rect(x, y, 3, 2, P + 1).rect(x, y, 3, 1, P + 2)
    return f.rect(6, 6, 4, 2, P + 3)


def scanner_front():
    """Level scan lines."""
    f = machine(P + 3)
    for y in (4, 9): f.rect(4, y, 8, 1, P + 2)
    return f.rect(4, 6, 8, 2, P + 3)


def replicator_front():
    """A lit column between two others."""
    f = machine(P + 3)
    for x in (4, 10): f.rect(x, 4, 2, 6, P + 1).rect(x, 4, 2, 1, P + 2)
    return f.rect(7, 4, 2, 6, P + 3)


def lithography_front_on(): return lithography_front(C + 3, B + 4, C + 4)


# --- Library, fittings ---

def tape_library_side(): return machine_side()


def wall_socket():
    # Clean flush light-steel wall plate with central RJ45 socket & screws (matches item/wall_plate)
    f = Face(S + 7).rect(0, 0, 16, 16, S + 5).rect(1, 1, 14, 14, S + 8)
    f.rect(1, 1, 14, 1, S + 9).rect(1, 1, 1, 14, S + 9).rect(1, 14, 14, 1, S + 6).rect(14, 1, 1, 14, S + 6)
    # Recessed RJ45 socket with gold pins & link LED
    f.rect(4, 5, 8, 6, S + 4).rect(5, 6, 6, 4, S).rect(5, 9, 6, 1, G + 3)
    f.dots(G + 1, (6, 9), (8, 9), (10, 9)).dots(N + 4, (11, 5))
    # Top & bottom mounting screws
    return f.rect(7, 2, 2, 1, S + 5).rect(7, 13, 2, 1, S + 5)


def conduit_block():
    f = casing()
    for y in (4, 10): f.rect(2, y, 12, 2, C + 2)
    return f


def cable_cover_block():
    # Uncamouflaged default cable cover block (matches item/cable_cover)
    return casing().rect(4, 4, 8, 8, S + 6).rect(4, 4, 8, 1, S + 7).rect(4, 11, 8, 1, S + 5).rect(4, 12, 8, 1, S + 2)


# --- Quantum computer and pocket worlds ---

def quantum_port(ringed=S + 1, pin=S + 2):
    """The way in through the shell: one wide copper socket among four small ones for data."""
    f = Face(S + 3).rect(0, 0, 16, 16, S + 6).rect(1, 1, 14, 14, S + 5).rect(2, 2, 13, 13, S + 2).rect(2, 2, 12, 12, S + 3)
    ring(f, 8, 8, 5.4, C + 2); ring(f, 8, 8, 4.5, C + 3); ring(f, 8, 8, 3.6, S); ring(f, 8, 8, 2.1, C + 2)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)): f.rect(x, y, 2, 2, pin)
    return f.rect(7, 0, 2, 2, ringed).rect(7, 14, 2, 2, ringed).rect(0, 7, 2, 2, ringed).rect(14, 7, 2, 2, ringed)


def quantum_port_on(): return quantum_port(P + 3, P + 3)


def world_loader_front(edge=P, lamp=S + 4, pad=P + 1):
    """A pad seen from above, with the beam that lifts it."""
    f = machine(lamp)
    for y in (4, 6, 8):
        for x in (4, 7, 10): f.rect(x, y, 2, 1, pad)
    return f.rect(7, 4, 2, 6, edge)


def world_loader_front_on(): return world_loader_front(P + 3, P + 3, P + 2)


def world_socket(lamp=S + 2, hoop=P + 2):
    """The way in and out of a stored world: the same on every side."""
    f = casing().rect(4, 4, 8, 8, INK).rect(5, 5, 7, 7, S + 6).rect(5, 5, 6, 6, S + 1)
    ring(f, 8, 8, 2.9, hoop); ring(f, 8, 8, 1.6, S)
    return f.rect(5, 2, 6, 1, lamp).rect(5, 13, 6, 1, lamp)


def world_socket_on(): return world_socket(P + 3)
# Blue goes in and orange comes out, as on the sides of a machine card.
def world_port_in(): return world_socket(B + 1, B + 2)
def world_port_in_on(): return world_socket(B + 4, B + 3)
def world_port_out(): return world_socket(C + 1, C + 2)
def world_port_out_on(): return world_socket(C + 5, C + 4)


def world_edge():
    """Nothing is behind this wall: near black, with a few far points of light."""
    return Face(INK).dots(P, (3, 2), (12, 5), (6, 9), (1, 13), (14, 12)).dots(P + 1, (9, 13), (5, 5)).dots(S + 3, (11, 1))


# --- Higher-bay NAS, case window, intrusion block, server unit ---

def nas_front_8():
    """8-bay NAS: two rows of four."""
    f = strip(bay(casing(), 2, 3, 12, 8, S))
    for y in (4, 8):
        for x in COLS: tray(f, x, y, 3)
    return f


def nas_front_12():
    """12-bay NAS: three rows of four."""
    f = strip(bay(casing(), 2, 2, 12, 9, S))
    for y in (3, 6, 9):
        for x in COLS: tray(f, x, y, 2)
    return f


def nas_rack():
    """The same twelve trays between a rack's uprights."""
    f = rails(Face(S))
    for y in (2, 6, 10):
        for x in COLS: tray(f, x, y, 3)
    return f.rect(2, 14, 12, 1, S + 4).dots(N + 4, (12, 14))


def case_side_window():
    """Tempered glass side panel in the same frame as the rest of the case."""
    f = AlphaFace(None); f.p = [row[:] for row in casing().p]
    f.rect(2, 2, 12, 12, S + 1).rect(3, 3, 10, 10, None)
    return f.dots(S + 9, (4, 5), (5, 4)).dots(B + 4, (4, 6), (5, 5), (6, 4), (10, 11), (11, 10))


def intrusion_kit_front(): return frame(machine(R + 3), 4, 4, 8, 6, R + 1).rect(6, 6, 4, 2, R + 3)


def server_unit():
    """Two drives under an air intake, between a rack's uprights."""
    f = bay(rails(Face(S + 4)), 3, 3, 10, 4)
    for y in (9, 12): f.rect(3, y, 10, 2, S + 6).rect(11, y, 2, 2, N + 4)
    return f


# --- Salvage / Ruins blocks ---

def ruined_casing():
    """Weathered cracked machine casing: dented bevels, dark diagonal gash, rust corrosion."""
    f = casing()
    # Weathered dulling + rust patches
    f.rect(4, 4, 8, 1, S + 4).rect(4, 10, 8, 1, S + 4)
    for x, y in ((2, 2), (3, 2), (2, 3), (11, 11), (12, 11), (12, 12), (11, 12), (13, 12)):
        f.dots(W + 1 if (x + y) % 2 else C + 1, (x, y))
    # Jagged diagonal split exposing dark interior
    for x, y in ((11, 2), (10, 3), (9, 4), (9, 5), (8, 6), (7, 7), (6, 8), (5, 9), (4, 10), (3, 11)):
        f.dots(S, (x, y))
    for x, y in ((10, 4), (8, 5), (7, 6), (6, 7), (5, 8)):
        f.dots(S + 2, (x, y))
    # Exposed broken copper wire end + missing bolt
    f.dots(C + 3, (8, 7), (7, 8)).dots(S + 1, (13, 2), (2, 13))
    return f


def ruined_rack():
    """Abandoned ruined server rack: crooked blades, gaping dark empty slots, hanging frayed wires."""
    f = Face(S + 1).rect(0, 0, 16, 16, S + 2).rect(1, 1, 1, 14, S + 4).rect(14, 1, 1, 14, S + 3).rect(2, 1, 12, 14, S)
    # Rusted patches on rails
    f.dots(C + 1, (1, 4), (1, 11), (14, 6), (14, 12))
    # Row 1: intact-ish tilted/dented unit
    f.rect(3, 1, 9, 2, S + 4).rect(3, 1, 9, 1, S + 5).dots(S + 2, (11, 2))
    # Row 2: gaping empty dark bay with snapped hanging wires
    f.dots(C + 3, (5, 4), (5, 5), (6, 6)).dots(B + 2, (9, 4), (10, 5), (10, 6))
    # Row 3: half-pulled crooked unit
    f.rect(4, 7, 10, 2, S + 3).rect(4, 7, 7, 1, S + 5).dots(R + 2, (12, 8))
    # Row 4: dark gap with red/copper dangling wire
    f.dots(R + 2, (4, 10), (5, 11), (5, 12)).dots(G + 2, (11, 10), (11, 11))
    # Row 5: collapsed unit at bottom
    f.rect(3, 13, 10, 2, S + 3).rect(3, 13, 5, 1, S + 5).dots(W + 1, (9, 13), (10, 14))
    return f


def cracked_screen():
    """Shattered dead terminal screen: dark glass with spiderweb cracks and a few glitched teal pixels."""
    f = bay(casing())
    # Impact point at (6, 6) with radiating jagged pale-grey/teal cracks
    f.dots(S + 9, (6, 6))
    for x, y in ((5, 5), (4, 4), (3, 3), (7, 5), (8, 4), (10, 3), (5, 7), (4, 8), (3, 9), (7, 7), (8, 8), (9, 8), (10, 9), (11, 10), (6, 8), (6, 9)):
        f.dots(S + 7 if (x + y) % 2 else S + 5, (x, y))
    # A couple dead glitch pixels in muted teal
    f.dots(T + 1, (9, 5), (10, 5), (4, 10)).dots(T, (8, 6), (9, 6))
    # Damaged bottom bezel & dark dead LED
    f.rect(3, 12, 4, 1, S + 3).dots(S + 2, (12, 12)).dots(W + 1, (13, 13), (2, 13))
    return f


def router_front_on(): return router_front((N + 4, G + 3, B + 3))


MORE_BLOCKS = [
    generator_front, generator_front_on,
    clean_wall, clean_glass, clean_filter, clean_controller, clean_controller_on,
    clean_door_bottom, clean_door_top,
    matter_condenser_front, scanner_front, replicator_front, lithography_front_on,
    tape_library_side, wall_socket, conduit_block, cable_cover_block,
    nas_front_8, nas_front_12, nas_rack, case_side_window,
    intrusion_kit_front, server_unit,
    ruined_casing, ruined_rack, cracked_screen,
    router_front_on,
    quantum_port, quantum_port_on, world_loader_front, world_loader_front_on, world_socket, world_socket_on, world_port_in, world_port_in_on, world_port_out, world_port_out_on, world_edge,
]

if __name__ == "__main__":
    for fn in MORE_BLOCKS:
        fn().save(fn.__name__)
    # Last, because these pictures take the place of some of the ones above.
    import build_all_blocks
    build_all_blocks.generate_all(OUT)
