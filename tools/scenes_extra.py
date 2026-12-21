"""The clean room, the quantum line and the part pictures of their blocks. Usage: python scenes_extra.py [scene ...]"""
import sys
import models as M
import models_extra as E
from render import Scene

STONE = [M.Box((0, 8, 0), (16, 16, 16), "smooth_stone")]

def rack(s, x, z):
    s.put(M.rack(("switch", "patch", "server", "server"), False, True), (x, 1, z), "south")
    s.put(M.rack(("server", "server", "nas", "battery"), True, False), (x, 2, z), "south")

def cleanroom():
    """A 9 x 5 x 7 clean room, cut open on the south and east, with a strip of ceiling left on round the controller."""
    s = Scene()
    wall = lambda *cells: s.join("clean_wall", *cells)
    wall(*((x, 0, z) for x in range(9) for z in range(7)))
    for x in range(9, 12):
        for z in range(7): s.put(STONE, (x, -1, z))
    for x in range(12): s.put(STONE, (x, -1, 7))

    window, door = [(x, y, 0) for x in (6, 7) for y in (2, 3)], {(5, 1), (5, 2)}
    wall(*((x, y, 0) for x in range(9) for y in (1, 2, 3) if (x, y, 0) not in window))
    s.join("clean_glass", *window)
    wall(*((0, y, z) for z in range(1, 7) for y in (1, 2, 3) if (z, y) not in door))
    s.put(E.clean_door("bottom"), (0, 1, 5), "east").put(E.clean_door("top"), (0, 2, 5), "east")
    # East side cut down to one course, so the cables can be seen going through it.
    for z in range(1, 7):
        if z in (1, 4): s.put(E.wall_socket(("east", "west")), (8, 1, z))
        else: wall((8, 1, z))

    wall(*((x, 4, 0) for x in range(9)), *((0, 4, z) for z in range(1, 7)))
    s.join("clean_filter", (3, 4, 1), (5, 4, 1)).put(E.clean_controller(True), (4, 4, 1))

    s.put(M.cryostat(), (1, 1, 3), "south")
    s.put(E.lithography(True), (4, 1, 3), "south")
    rack(s, 5, 1)

    top = (1, 3, 3)
    fibre = [(4, 1, 1), (3, 1, 1), (2, 1, 1), (1, 1, 1), (1, 2, 1), (1, 3, 1), (1, 3, 2), top]
    s.line("fibre", 0, fibre, ((4, 1, 1), "east"), (top, "down"))
    power = [(7, 1, 4), (6, 1, 4), (5, 1, 4), (5, 1, 3), (5, 1, 2), (4, 1, 2), (3, 1, 2), (2, 1, 2), (1, 1, 2), (1, 2, 2), (1, 3, 2), top]
    s.line("power", 0, power, ((7, 1, 4), "east"), ((5, 1, 3), "west"), (top, "down"))
    data = [(7, 1, 1), (7, 2, 1), (6, 2, 1)]
    s.line("cat6a", 0, data, ((7, 1, 1), "east"), ((6, 2, 1), "west"))

    # Outside: the generator, which is too dirty to stand inside, and the switch that feeds the rack.
    s.put(E.generator(True), (11, 1, 4), "south").line("power", 0, [(9, 1, 4), (10, 1, 4)], ((9, 1, 4), "west"), ((10, 1, 4), "east"))
    s.put(M.cube("switch_24"), (11, 1, 1), "south").line("cat6a", 0, [(9, 1, 1), (10, 1, 1)], ((9, 1, 1), "west"), ((10, 1, 1), "east"))
    s.draw("cleanroom", yaw=32, pitch=42, scale=7)

def quantum_line():
    """The blocks used outside the clean room, a block apart, on one power run and one data run."""
    s = Scene()
    for x in range(-1, 14):
        for z in (-1, 0, 1): s.put(STONE, (x, -1, z))
    blocks = (E.generator(True), E.matter_condenser(), E.scanner(), E.replicator(), E.recovery_bench(), E.tape_library(), M.entangled())
    for i, boxes in enumerate(blocks): s.put(boxes, (2 * i, 0, 0), "south")
    row = lambda a, b: [(x, 1, 0) for x in range(a, b + 1)]
    plugs = lambda *xs: [((x, 1, 0), "down") for x in xs]
    s.line("power", 1, row(0, 12), *plugs(0, 2, 4, 6, 8, 10, 12))
    s.line("cat6a", 2, row(2, 12), *plugs(2, 4, 6, 10, 12))
    s.draw("quantum_line", yaw=24, pitch=30, scale=6)

def icons():
    fronts = dict(generator=E.generator(), lithography=E.lithography(), matter_condenser=E.matter_condenser(), scanner=E.scanner(), replicator=E.replicator(),
                  recovery_bench=E.recovery_bench(), tape_library=E.tape_library(), clean_wall=E.clean_wall(), clean_glass=E.clean_glass(),
                  clean_filter=E.clean_filter(), clean_controller=E.clean_controller(), wall_socket=E.wall_socket(),
                  conduit=E.conduit(), cable_cover=E.cable_cover(), ruined_casing=E.ruined_casing(), ruined_rack=E.ruined_rack(), cracked_screen=E.cracked_screen())
    for name, boxes in fronts.items(): Scene().put(boxes, (0, 0, 0), "south").draw(f"part_{name}", yaw=-20, pitch=20, scale=6, pad=.5)
    door = Scene().put(E.clean_door("bottom"), (0, 0, 0), "south").put(E.clean_door("top"), (0, 1, 0), "south")
    door.draw("part_clean_door", yaw=-35, pitch=25, scale=6, pad=1)

if __name__ == "__main__":
    for n in sys.argv[1:] or ["cleanroom", "quantum_line", "icons"]: globals()[n]()
