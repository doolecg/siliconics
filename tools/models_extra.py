"""Models for the quantum-age blocks, in the same box form as models.py. Fronts face north, as in game."""
from models import Box, cube
from relief import block, cut

def generator(on=False): return block("generator_front_on" if on else "generator_front")
def lithography(on=False): return block("lithography_front_on" if on else "lithography_front")
def matter_condenser(): return block("matter_condenser_front")
def scanner(): return block("scanner_front")
def replicator(): return block("replicator_front")
def recovery_bench(): return block("recovery_bench")
def tape_library(): return block("tape_library", side="tape_library_side")

def battery_bank(lit): return block(f"battery_bank_{lit}")
def capacitor(lit):
    """A standing can on a steel foot, with two copper terminals on its lid and a gauge up its front."""
    g = f"capacitor_gauge_{lit}"; c = "capacitor_shell"
    can = lambda a, b, y: Box((a[0], 3, a[1]), (b[0], y, b[1]), {"*": c, "up": "capacitor_end", "down": None})
    return [Box((1, 0, 1), (15, 3, 15), "steel"),
            can((4, 2), (12, 14), 13), can((2, 4), (14, 12), 12.9), can((3, 3), (13, 13), 12.8),
            Box((5, 13, 5), (11, 13.8, 11), "alu"),
            *(Box((x, 13.8, 7), (x + 2, 16, 9), "copper") for x in (5.4, 8.6)),
            Box((6, 4, 1.4), (10, 12, 2), {"north": (g, (6, 0, 10, 16), 0), "*": "steel"}, glow=("north",) if lit else ())]

def quantum_casing(): return block("quantum_casing", "quantum_casing", "quantum_casing")
def quantum_glass(): return block("quantum_glass", "quantum_glass", "quantum_glass")
def fluid_tank(): return block("fluid_tank", "fluid_tank", "fluid_tank")
def quantum_plate(): return block("quantum_plate", "quantum_plate", "quantum_plate")
def quantum_port(on=False):
    t = "quantum_port_on" if on else "quantum_port"
    return block(t, t, t)
def world_loader(on=False): return block("world_loader_front_on" if on else "world_loader_front")
def quantum_sensor(on=False): return block("quantum_sensor_front_on", top="quantum_sensor_top_on") if on else block("quantum_sensor_front", top="quantum_sensor_top")
def world_edge(): return cube("world_edge", "world_edge", "world_edge")

def conduit(): return cube("conduit_block", "conduit_block", "conduit_block")
def cable_cover(): return cube("cable_cover_block", "cable_cover_block", "cable_cover_block")
def ruined_casing(): return block("ruined_casing", "ruined_casing", "ruined_casing")
def ruined_rack(): return block("ruined_rack")
def cracked_screen(): return block("cracked_screen")

def clean_wall(): return block("clean_wall", "clean_wall", "clean_wall")
def clean_filter(): return block("clean_filter", "clean_filter", "clean_filter")
def clean_controller(on=False):
    # The same face all round: it sits in a ceiling and is looked at from both above and below.
    t = "clean_controller_on" if on else "clean_controller"
    return block(t, t, t)
def clean_glass(): return block("clean_glass", "clean_glass", "clean_glass")
def clean_door(half):
    """One half of the door ("bottom" or "top"): a leaf three pixels thick on the front of its block."""
    t = f"clean_door_{half}"
    return [Box((0, 0, 0), (16, 16, 3), {"north": t, "south": t, "west": (t, (0, 0, 3, 16), 0), "east": (t, (13, 0, 16, 16), 0), "up": (t, (0, 0, 16, 3), 0), "down": (t, (0, 13, 16, 16), 0)})]
def wall_socket(faces=("north", "south")):
    """A wall block with a flush socket on two opposite faces; the cable plugs into each side."""
    return [quad for f in ("north", "south", "west", "east", "up", "down") for quad in cut(f, "wall_socket" if f in faces else "clean_wall")]
