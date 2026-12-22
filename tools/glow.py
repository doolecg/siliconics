"""Which pixels of a lit block picture give light: the ones that change when the block switches on. The models draw those at full brightness."""
import build_all_blocks as art

# How a model element says that it is drawn at full brightness, the same from every side and without the dark corners beside other blocks.
LIGHT = {"light_emission": 15, "shade_direction_override": "up", "neoforge_data": {"ambient_occlusion": False}}


def _pixels(off, *on):
    """Openings that only grow darker behind the lights do not count."""
    return {(x, y) for y in range(16) for x in range(16) for t in on if t.p[y][x] != off.p[y][x] and max(t.p[y][x]) > 48}


LIT = {f"{name}_on": _pixels(getattr(art, name)(), getattr(art, f"{name}_on")())
       for name in ("router_front", "lithography_front", "quantum_port", "world_loader_front", "world_socket", "world_port_in", "world_port_out", "clean_controller")}
LIT["generator_front_on"] = _pixels(art.generator_front(), *(art.generator_front(True, frame) for frame in range(4)))
LIT["generator_side_on"] = _pixels(art.generator_side(), art.generator_side(True))
for _n in range(1, 5): LIT[f"battery_bank_{_n}"] = _pixels(art.battery_bank(0), art.battery_bank(_n))
for _name, _paint in (("quantum_casing", art.ct_quantum_casing), ("quantum_glass", art.ct_quantum_glass)):
    for _tile, *_joins in art.TILES:
        LIT[f"{_name}_on{_tile}"] = _pixels(art.build_tile(_paint(False), _joins, None), art.build_tile(_paint(True), _joins, None))
