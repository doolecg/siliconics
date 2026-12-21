"""Draws the ruins and writes them as structure templates. Standard library only.

Each ruin is a small place someone once worked in. Layer y = 0 is the floor and replaces the top block of the ground.
Cells that are never set keep whatever the world had there; cells set to air are cleared. The seeds are fixed, so every run
writes the same files."""
import gzip, random, struct
from structures import OUT, compounds, ints, name, tag

DATA_VERSION = 4790  # Minecraft 26.1.2
AIR = "air"
SIDES = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}


class Ruin:
    def __init__(self, table, w, h, d, seed):
        self.table, self.size, self.cells, self.chance = table, (w, h, d), {}, random.Random(seed)

    def set(self, x, y, z, state):
        if not all(0 <= v < s for v, s in zip((x, y, z), self.size)): raise ValueError(f"{self.table}: {(x, y, z)} is outside")
        self.cells[x, y, z] = state

    def get(self, x, y, z): return self.cells.get((x, y, z))

    def fill(self, a, b, *states):
        """Fills the box between two corners. With several states each cell takes one by chance, the first being the likeliest."""
        for x in range(a[0], b[0] + 1):
            for y in range(a[1], b[1] + 1):
                for z in range(a[2], b[2] + 1):
                    self.set(x, y, z, states[0] if len(states) == 1 or self.chance.random() < 0.7 else self.chance.choice(states[1:]))

    def walls(self, a, b, *states):
        """The four sides of a box, without floor or ceiling."""
        for x0, z0, x1, z1 in ((a[0], a[2], b[0], a[2]), (a[0], b[2], b[0], b[2]), (a[0], a[2], a[0], b[2]), (b[0], a[2], b[0], b[2])):
            self.fill((x0, a[1], z0), (x1, b[1], z1), *states)

    def chest(self, x, y, z, facing): self.set(x, y, z, f"chest[facing={facing}]")

    def column(self, x, z, y0, y1, state):
        for y in range(y0, y1 + 1): self.set(x, y, z, state)

    def breach(self, x, y, z, reach, rubble=()):
        """Knocks a hole with a ragged edge and leaves some of it lying underneath."""
        for (cx, cy, cz), state in list(self.cells.items()):
            if cy < 1 or state == AIR or state.startswith(("chest", "siliconics:")): continue
            if abs(cx - x) + abs(cy - y) + abs(cz - z) + self.chance.random() < reach: self.cells[cx, cy, cz] = AIR
        if rubble:
            for dx in range(-reach, reach + 1):
                for dz in range(-reach, reach + 1):
                    at = (x + dx, 1, z + dz)
                    if self.cells.get(at) == AIR and self.chance.random() < 0.35: self.cells[at] = self.chance.choice(rubble)

    def cobwebs(self, count):
        """Webs gather in the air next to something solid, mostly high up."""
        spots = [p for p, s in sorted(self.cells.items()) if s == AIR and p[1] >= 2 and sum(self.solid(p[0] + dx, p[1], p[2] + dz) for dx, dz in SIDES.values()) >= 1]
        for p in self.chance.sample(spots, min(count, len(spots))): self.cells[p] = "cobweb"

    def solid(self, x, y, z):
        state = self.get(x, y, z)
        return state is not None and not state.startswith((AIR, "cobweb", "chest", "iron_chain", "lightning_rod", "ladder", "potted", "flower_pot", "lantern"))

    def connected(self):
        """Jigsaw pieces are placed without shape updates, so panes and bars have to be joined here."""
        for (x, y, z), state in list(self.cells.items()):
            if not state.startswith(("glass_pane", "iron_bars")): continue
            joins = [side for side, (dx, dz) in SIDES.items() if self.solid(x + dx, y, z + dz)]
            if joins: self.cells[x, y, z] = state.split("[")[0] + "[" + ",".join(f"{s}=true" for s in joins) + "]"

    def write(self, file):
        self.connected()
        palette, blocks = [], []
        for pos, state in sorted(self.cells.items()):
            if state not in palette: palette.append(state)
            body = tag(9, "pos", ints(pos)) + tag(3, "state", struct.pack(">i", palette.index(state)))
            if state.startswith("chest"):
                body += tag(10, "nbt", tag(8, "id", name("minecraft:chest")) + tag(8, "LootTable", name(f"siliconics:chests/{self.table}")) + b"\0")
            blocks.append(body)
        entries = []
        for state in palette:
            block, _, rest = state.partition("[")
            body = tag(8, "Name", name(block if ":" in block else f"minecraft:{block}"))
            if rest:
                body += tag(10, "Properties", b"".join(tag(8, k, name(v)) for k, v in (p.split("=") for p in rest[:-1].split(","))) + b"\0")
            entries.append(body)
        root = (tag(3, "DataVersion", struct.pack(">i", DATA_VERSION)) + tag(9, "size", ints(self.size)) + tag(9, "palette", compounds(entries))
                + tag(9, "blocks", compounds(blocks)) + tag(9, "entities", compounds([])))
        path = OUT / "ruins" / f"{file}.nbt"
        path.parent.mkdir(parents=True, exist_ok=True)
        data = gzip.compress(bytes([10]) + name("") + root + b"\0", mtime=0)
        if not path.exists() or path.read_bytes() != data: path.write_bytes(data)


RACK, CASING, SCREEN = "siliconics:ruined_rack", "siliconics:ruined_casing", "siliconics:cracked_screen"


def rack(r, x, z, facing, high=2):
    r.column(x, z, 1, high, f"{RACK}[facing={facing}]")


def desk(r, x, z, facing, wood="spruce", screen=True):
    """A desk top with a screen on it. facing is the way the person at the desk looks back from."""
    r.set(x, 1, z, f"{wood}_slab[type=top]")
    if screen: r.set(x, 2, z, f"{SCREEN}[facing={facing}]")


def chair(r, x, z, facing, wood="spruce"):
    r.set(x, 1, z, f"{wood}_stairs[facing={facing}]")


def rooftop(r, x, z, y=5):
    """A dead cooling unit on the roof, standing on a whole block so it does not hang over a slab."""
    r.set(x, y, z, "smooth_stone")
    r.set(x, y + 1, z, CASING)


def cooling_yard(r, x, z0, z1):
    """A gravel strip beside the building with the outdoor halves of the cooling and their pipes."""
    r.fill((x, 0, z0), (x + 2, 0, z1), "gravel", "coarse_dirt", "cobblestone")
    r.fill((x, 1, z0), (x + 2, 3, z1), AIR)
    for i, z in enumerate(range(z0 + 1, z1, 3)):
        r.set(x + 1, 1, z, CASING)
        r.set(x + 1, 2, z, "iron_trapdoor[half=bottom]" if i % 2 == 0 else "cobweb")
        r.set(x, 1, z, "iron_bars")


def shed(r, x, z0, z1):
    """A lean-to for bicycles and crates, its roof partly gone."""
    r.fill((x, 0, z0), (x + 2, 0, z1), "cobblestone", "gravel", "coarse_dirt")
    r.fill((x, 1, z0), (x + 2, 4, z1), AIR)
    for z in (z0, z1): r.column(x + 2, z, 1, 2, "spruce_fence")
    r.fill((x, 3, z0), (x + 2, 3, z1), "spruce_slab", "spruce_slab", AIR)
    r.set(x, 1, z0 + 1, "barrel[facing=up]")
    r.set(x, 1, z0 + 2, "composter")


# ---------------------------------------------------------------- offices
def office_1():
    """An open-plan office: two rows of desks, a filing wall and a corner that has fallen in."""
    r = Ruin("office", 16, 7, 11, 11)
    r.fill((0, 0, 0), (12, 0, 10), "smooth_stone", "cracked_stone_bricks", "coarse_dirt")
    r.fill((0, 1, 0), (12, 6, 10), AIR)
    r.walls((0, 1, 0), (12, 1, 10), "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks")
    r.walls((0, 2, 0), (12, 4, 10), "white_terracotta", "light_gray_terracotta")
    for x in (2, 3, 5, 9, 10):
        for z in (0, 10): r.fill((x, 2, z), (x, 3, z), "glass_pane" if r.chance.random() < 0.6 else AIR)
    for z in (3, 4, 7): r.fill((0, 2, z), (0, 3, z), "glass_pane" if r.chance.random() < 0.6 else AIR)
    r.fill((6, 1, 0), (7, 3, 0), AIR)
    r.fill((0, 5, 0), (12, 5, 10), "smooth_stone_slab", "stone_brick_slab")
    for x in (3, 9):
        for z in (3, 7): r.set(x, 5, z, "redstone_lamp")
    for x in (2, 3, 4):
        desk(r, x, 3, "south")
        chair(r, x, 4, "south")
        desk(r, x, 6, "north", screen=x != 3)
    chair(r, 2, 5, "north")
    r.set(4, 1, 7, CASING)
    r.fill((1, 1, 9), (4, 2, 9), "bookshelf", "cobweb", AIR)
    for z in (6, 7, 8): r.fill((11, 1, z), (11, 2 if z < 8 else 1, z), "barrel[facing=west]")
    r.set(1, 1, 1, "potted_dead_bush")
    r.chest(11, 1, 9, "west")
    r.chest(1, 1, 5, "east")
    r.set(8, 1, 9, "cauldron")
    r.breach(12, 4, 1, 5, ("cobblestone", "gravel", "stone_brick_slab", CASING))
    r.breach(5, 5, 8, 2, ("smooth_stone_slab",))
    shed(r, 13, 4, 9)
    rooftop(r, 2, 8)
    r.cobwebs(9)
    return r


def office_2():
    """A brick office with a meeting room, a manager's room behind a partition and a tea corner."""
    r = Ruin("office", 18, 7, 11, 12)
    r.fill((0, 0, 0), (14, 0, 10), "spruce_planks", "dark_oak_planks", "coarse_dirt")
    r.fill((0, 1, 0), (14, 6, 10), AIR)
    r.walls((0, 1, 0), (14, 4, 10), "bricks", "stone_bricks", "cracked_stone_bricks")
    for x in (2, 3, 6, 7, 11, 12):
        for z in (0, 10): r.fill((x, 2, z), (x, 3, z), "glass_pane" if r.chance.random() < 0.5 else AIR)
    r.fill((4, 1, 0), (4, 3, 0), AIR)
    r.fill((9, 1, 1), (9, 4, 9), "stripped_spruce_wood", "spruce_planks")
    r.fill((9, 1, 4), (9, 2, 5), AIR)
    r.fill((0, 5, 0), (14, 5, 10), "stone_brick_slab", "cobblestone_slab")
    for x, z in ((4, 5), (12, 5)): r.set(x, 5, z, "redstone_lamp")
    for x in (3, 4, 5):
        r.set(x, 1, 5, "dark_oak_slab[type=top]")
        chair(r, x, 4, "north", "dark_oak")
        if x != 4: chair(r, x, 6, "south", "dark_oak")
    r.fill((2, 2, 9), (5, 3, 9), "white_wool", "light_gray_wool")
    r.set(1, 1, 9, "cauldron")
    r.set(1, 1, 8, "barrel[facing=east]")
    r.set(2, 1, 9, "smoker[facing=north]")
    desk(r, 12, 6, "north", "dark_oak")
    chair(r, 12, 7, "north", "dark_oak")
    r.set(11, 1, 6, "dark_oak_slab[type=top]")
    r.set(11, 2, 6, "flower_pot")
    r.fill((10, 1, 9), (13, 2, 9), "bookshelf", AIR)
    r.set(13, 1, 1, CASING)
    r.set(12, 1, 1, f"{RACK}[facing=south]")
    r.chest(13, 1, 8, "west")
    r.chest(1, 1, 1, "south")
    r.breach(0, 3, 4, 3, ("bricks", "brick_slab", "gravel"))
    r.breach(9, 5, 9, 4, ("cobblestone", "stone_brick_slab", "spruce_slab"))
    shed(r, 15, 1, 6)
    rooftop(r, 5, 2)
    rooftop(r, 6, 2)
    r.cobwebs(10)
    return r


# ---------------------------------------------------------------- server rooms
def server_room_1():
    """A windowless room with two rows of racks either side of an aisle and cooling on the back wall."""
    r = Ruin("server_room", 14, 7, 13, 21)
    r.fill((0, 0, 0), (10, 0, 12), "smooth_stone", "gravel")
    r.fill((0, 1, 0), (10, 6, 12), AIR)
    r.walls((0, 1, 0), (10, 4, 12), "light_gray_concrete", "gray_concrete", "cracked_stone_bricks")
    r.fill((4, 1, 0), (6, 3, 0), AIR)
    r.fill((3, 1, 0), (3, 3, 0), "iron_bars")
    r.fill((0, 5, 0), (10, 5, 12), "smooth_stone_slab", "stone_brick_slab")
    r.fill((5, 0, 1), (5, 0, 11), "iron_block", "smooth_stone")
    for z in range(2, 10):
        if z != 6:
            rack(r, 2, z, "east", 3 if z != 8 else 1)
            rack(r, 8, z, "west", 3 if z != 3 else 2)
        r.set(2, 4, z, "iron_chain[axis=z]")
        r.set(8, 4, z, "iron_chain[axis=z]")
    for x in (2, 3, 7, 8):
        r.set(x, 1, 11, CASING)
        r.set(x, 2, 11, "iron_bars")
    for z in (3, 9): r.set(5, 5, z, "redstone_lamp")
    r.chest(5, 1, 11, "north")
    r.chest(1, 1, 1, "east")
    r.set(9, 1, 1, "cauldron")
    desk(r, 8, 1, "south", "oak")
    r.breach(10, 4, 10, 5, ("cobblestone", "gravel", CASING))
    r.breach(3, 5, 4, 2, ("smooth_stone_slab",))
    cooling_yard(r, 11, 2, 10)
    rooftop(r, 2, 8)
    rooftop(r, 2, 10)
    r.cobwebs(12)
    return r


def server_room_2():
    """A rack hall seen through the glass of its control desk."""
    r = Ruin("server_room", 18, 7, 13, 22)
    r.fill((0, 0, 0), (14, 0, 12), "smooth_stone", "stone_bricks", "gravel")
    r.fill((0, 1, 0), (14, 6, 12), AIR)
    r.walls((0, 1, 0), (14, 4, 12), "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks")
    r.fill((0, 5, 0), (14, 5, 12), "stone_brick_slab", "smooth_stone_slab")
    r.fill((2, 1, 0), (3, 3, 0), AIR)
    r.fill((5, 1, 1), (5, 1, 11), "stone_bricks", "cracked_stone_bricks")
    r.fill((5, 2, 1), (5, 3, 11), "glass_pane", AIR)
    r.fill((5, 4, 1), (5, 4, 11), "stone_bricks")
    r.fill((5, 1, 2), (5, 3, 3), AIR)
    for x in (8, 11):
        for z in range(2, 11):
            if z != 7:
                rack(r, x, z, "west", 3 if (x + z) % 5 else 2)
            r.set(x, 4, z, "iron_chain[axis=z]")
    for z in range(5, 11):
        desk(r, 4, z, "west", "oak", screen=z != 8)
        if z in (6, 9): chair(r, 3, z, "west", "oak")
    r.fill((13, 1, 2), (13, 2, 4), CASING, "iron_bars")
    r.fill((1, 1, 11), (2, 2, 11), "bookshelf", "barrel[facing=north]")
    for x, z in ((3, 4), (3, 8), (10, 3), (10, 9)): r.set(x, 5, z, "redstone_lamp")
    r.chest(1, 1, 8, "east")
    r.chest(13, 1, 11, "west")
    r.breach(14, 3, 8, 4, ("cobblestone", "stone_brick_slab", "gravel"))
    r.breach(1, 5, 2, 3, ("stone_brick_slab", "cobblestone_slab"))
    cooling_yard(r, 15, 1, 11)
    rooftop(r, 9, 5)
    rooftop(r, 12, 9)
    r.cobwebs(14)
    return r


# ---------------------------------------------------------------- radio huts
def mast(r, x, z, foot, top):
    r.column(x, z, foot, top - 1, "iron_bars")
    r.set(x, top, z, "lightning_rod[facing=up]")


def radio_hut_1():
    """A timber cabin with a bunk and a radio bench, and its mast standing beside it."""
    r = Ruin("radio_hut", 11, 13, 9, 31)
    r.fill((0, 0, 0), (6, 0, 8), "cobblestone", "mossy_cobblestone")
    r.fill((7, 0, 2), (10, 0, 6), "coarse_dirt", "gravel")
    r.fill((0, 1, 0), (10, 6, 8), AIR)
    r.walls((0, 1, 1), (6, 3, 7), "spruce_planks", "mossy_cobblestone")
    for x, z in ((0, 1), (6, 1), (0, 7), (6, 7)): r.column(x, z, 1, 3, "spruce_log")
    r.fill((6, 1, 4), (6, 2, 4), AIR)
    r.set(0, 2, 4, "glass_pane")
    r.set(3, 2, 7, "glass_pane")
    r.set(3, 2, 1, AIR)
    r.fill((0, 4, 0), (6, 4, 8), "spruce_slab", "dark_oak_slab")
    r.fill((1, 4, 0), (5, 4, 8), "spruce_planks", "dark_oak_planks")
    r.fill((2, 5, 0), (4, 5, 8), "spruce_slab", "dark_oak_slab")
    r.set(1, 1, 2, "red_bed[facing=north,part=head]")
    r.set(1, 1, 3, "red_bed[facing=north,part=foot]")
    desk(r, 2, 6, "north")
    r.set(3, 1, 6, "spruce_slab[type=top]")
    r.set(3, 2, 6, CASING)
    r.set(4, 1, 6, CASING)
    chair(r, 2, 5, "north")
    r.set(5, 1, 6, "barrel[facing=up]")
    r.chest(5, 1, 2, "west")
    r.set(2, 1, 2, "crafting_table")
    r.set(3, 3, 4, "lantern[hanging=true]")
    mast(r, 9, 4, 1, 12)
    for dz in (-1, 1): r.set(9, 1, 4 + dz, "cobblestone_wall")
    r.set(8, 1, 4, f"{RACK}[facing=west]")
    r.breach(2, 5, 6, 3, ("spruce_slab", "gravel"))
    r.cobwebs(6)
    return r


def radio_hut_2():
    """A stone blockhouse with the mast on its roof and a dead generator outside."""
    r = Ruin("radio_hut", 9, 13, 11, 32)
    r.fill((0, 0, 0), (8, 0, 8), "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks")
    r.fill((2, 0, 9), (6, 0, 10), "gravel", "coarse_dirt")
    r.fill((0, 1, 0), (8, 6, 10), AIR)
    r.walls((0, 1, 0), (8, 3, 8), "stone_bricks", "cracked_stone_bricks", "cobblestone")
    r.fill((4, 1, 8), (4, 2, 8), AIR)
    for x, z in ((0, 4), (8, 4), (4, 0)): r.set(x, 2, z, "iron_bars")
    r.fill((0, 4, 0), (8, 4, 8), "smooth_stone", "cracked_stone_bricks")
    r.walls((0, 5, 0), (8, 5, 8), "stone_brick_slab", AIR)
    r.column(1, 1, 1, 4, "ladder[facing=south]")
    mast(r, 6, 2, 5, 12)
    r.set(5, 5, 2, CASING)
    for z in (3, 4, 5): desk(r, 1, z, "east", "oak", screen=z != 4)
    chair(r, 2, 3, "east", "oak")
    r.set(1, 2, 4, CASING)
    rack(r, 7, 1, "west")
    r.set(7, 1, 7, "barrel[facing=up]")
    r.chest(7, 1, 5, "west")
    r.set(1, 1, 7, "bookshelf")
    r.set(2, 1, 9, CASING)
    r.set(3, 1, 9, "iron_bars")
    r.breach(8, 4, 8, 4, ("cobblestone", "stone_brick_slab", "gravel"))
    r.cobwebs(7)
    return r


# ---------------------------------------------------------------- buried data centres
def vault(r, w, h, d):
    r.fill((0, 0, 0), (w - 1, 0, d - 1), "polished_deepslate", "deepslate_tiles", "cracked_deepslate_tiles")
    r.fill((0, 1, 0), (w - 1, h - 1, d - 1), AIR)
    r.walls((0, 1, 0), (w - 1, h - 2, d - 1), "deepslate_tiles", "cracked_deepslate_tiles", "deepslate_bricks", "cracked_deepslate_bricks")
    r.fill((0, h - 1, 0), (w - 1, h - 1, d - 1), "deepslate_bricks", "cracked_deepslate_bricks", "cobbled_deepslate")


def buried_data_centre_1():
    """A corridor with the server hall on one side and the control room and stores on the other."""
    r = Ruin("buried_data_centre", 23, 7, 17, 41)
    vault(r, 23, 7, 17)
    r.walls((8, 1, 0), (12, 5, 16), "deepslate_tiles", "cracked_deepslate_tiles")
    r.fill((9, 1, 1), (11, 5, 15), AIR)
    r.fill((8, 1, 7), (8, 3, 9), AIR)
    r.fill((12, 1, 3), (12, 3, 4), AIR)
    r.fill((12, 1, 12), (12, 3, 13), AIR)
    r.fill((13, 1, 8), (21, 5, 8), "deepslate_bricks", "cracked_deepslate_bricks")
    for x in (1, 4, 7):
        for z in range(2, 15):
            if z not in (7, 8, 9):
                rack(r, x, z, "east" if x < 7 else "west", 3 if (x + z) % 6 else 1)
        r.fill((x, 5, 2), (x, 5, 14), "iron_chain[axis=z]")
    r.fill((2, 1, 15), (6, 3, 15), CASING, "iron_bars")
    for x in range(15, 21):
        r.column(x, 1, 2, 3, f"{SCREEN}[facing=south]")
        desk(r, x, 3, "south", "dark_oak", screen=x % 2 == 0)
    for x in (16, 19): chair(r, x, 4, "south", "dark_oak")
    r.chest(21, 1, 6, "west")
    for x in (14, 16, 18, 20):
        r.column(x, 15, 1, 2 if x != 18 else 1, "barrel[facing=north]")
    r.fill((21, 1, 10), (21, 3, 13), "bookshelf", CASING)
    r.chest(21, 1, 14, "west")
    r.chest(13, 1, 14, "east")
    for x, z in ((4, 4), (4, 12), (10, 4), (10, 12), (17, 4), (17, 12)): r.set(x, 6, z, "redstone_lamp")
    r.breach(2, 6, 3, 5, ("cobbled_deepslate", "gravel", CASING))
    r.breach(17, 3, 8, 4, ("cobbled_deepslate", "deepslate_brick_slab"))
    r.breach(10, 6, 15, 3, ("cobbled_deepslate", "gravel"))
    r.cobwebs(30)
    return r


def buried_data_centre_2():
    """Racks around a caged cooling core, with a sealed stair well in one corner."""
    r = Ruin("buried_data_centre", 19, 9, 19, 42)
    vault(r, 19, 9, 19)
    r.fill((7, 0, 7), (11, 0, 11), "iron_block", "cracked_deepslate_tiles")
    r.walls((7, 1, 7), (11, 7, 11), "iron_bars", AIR)
    r.column(9, 9, 1, 7, CASING)
    for y in (3, 6): r.fill((8, y, 9), (10, y, 9), CASING)
    r.fill((9, 1, 7), (9, 2, 7), AIR)
    for at in (3, 5, 13, 15):
        for along in range(4, 15):
            if along != 9:
                rack(r, at, along, "east" if at < 9 else "west", 3 if (at + along) % 7 else 2)
    for along in (3, 15):
        for x in range(7, 12):
            desk(r, x, along, "south" if along < 9 else "north", "dark_oak", screen=x != 9)
    chair(r, 8, 4, "south", "dark_oak")
    chair(r, 10, 14, "north", "dark_oak")
    r.walls((14, 1, 0), (18, 7, 4), "deepslate_tiles", "cracked_deepslate_tiles")
    r.fill((15, 1, 1), (17, 7, 3), AIR)
    r.fill((14, 1, 2), (14, 2, 2), AIR)
    r.column(17, 2, 1, 7, "ladder[facing=west]")
    r.fill((15, 8, 1), (17, 8, 3), "cobbled_deepslate")
    r.fill((1, 1, 1), (4, 2, 1), "barrel[facing=south]", "bookshelf")
    r.chest(1, 1, 2, "east")
    r.chest(1, 1, 16, "east")
    r.chest(17, 1, 16, "west")
    r.chest(15, 1, 1, "south")
    for x, z in ((4, 2), (14, 16), (4, 16), (9, 5), (9, 13)): r.set(x, 8, z, "redstone_lamp")
    r.breach(3, 7, 15, 5, ("cobbled_deepslate", "gravel", "deepslate_brick_slab"))
    r.breach(16, 8, 10, 4, ("cobbled_deepslate", "gravel"))
    r.cobwebs(34)
    return r


ALL = {"office": (office_1, office_2), "server_room": (server_room_1, server_room_2), "radio_hut": (radio_hut_1, radio_hut_2),
       "buried_data_centre": (buried_data_centre_1, buried_data_centre_2)}


def write():
    for kind, variants in ALL.items():
        for i, make in enumerate(variants, 1): make().write(f"{kind}_{i}")
