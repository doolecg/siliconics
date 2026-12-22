"""Additional 16x16 item icons drawn directly on the pixel grid using the shared palette."""
from PIL import Image
from blocks import S, C, G, N, B, R, P, W, T, ring, INK, PAL
from items import Sprite, grid, inked, module, OUT
from pixelize import darker


class RgbSprite:
    """16x16 RGBA sprite for neutral tintable textures that need exact greyscale values."""
    def __init__(self):
        self.p = [[None] * 16 for _ in range(16)]

    def save(self, name):
        im = Image.new("RGBA", (16, 16))
        im.putdata([(0, 0, 0, 0) if c is None else (*c, 255) for r in self.p for c in r])
        OUT.mkdir(parents=True, exist_ok=True)
        inked(im).save(OUT / f"{name}.png", optimize=True)


# --- Silicon materials ---

def raw_silicon():
    """Rough unrefined silicon crystal cluster: angular quartz-grey chunks with pale blue facets."""
    s = Sprite()
    # Irregular stepped clump filling ~13x12
    for x, y, w, h, c in (
        (5, 2, 5, 4, S + 7), (3, 5, 10, 6, S + 6), (2, 8, 12, 4, S + 5), (4, 11, 8, 3, S + 4),
    ):
        s.rect(x, y, w, h, c)
    s.dots(None, (5, 2), (9, 2), (2, 8), (13, 8), (2, 11), (13, 11), (4, 13), (11, 13))
    s.outline(2)
    # Faceted crystal highlights (top-left light) and pale blue crystalline glints
    s.dots(S + 9, (6, 3), (7, 3), (5, 5), (4, 6), (9, 5))
    s.dots(B + 4, (7, 4), (6, 6), (8, 7), (10, 6))
    s.dots(B + 3, (8, 5), (5, 8), (9, 8), (11, 9))
    s.dots(S + 3, (6, 9), (8, 10), (10, 10), (7, 11), (4, 9))
    return s


def silicon():
    """Refined silicon: a cast ingot in slate blue, pale along the top and dark down the end."""
    return grid(""".........v99.... ......vv99vu.... ...vvv99vvvuut.. ..v999vvvuuuuts. ..uvvvuuuuuttss. ..tuuuuutttsssr.
 ..stttttsssssrr. ..sstttsssrrr... ...ssssrrr...... ....rrr.........""", 0, 3)


# --- Lithography chips (4 distinct packages, distinct from network_chip) ---

def chip_basic():
    """Tier 1: classic horizontal DIP-8 epoxy IC with 4 chunky silver legs top and bottom."""
    s = Sprite()
    for x in (3, 6, 9, 12):
        s.rect(x, 3, 1, 2, S + 8).rect(x, 11, 1, 2, S + 6)
    s.rect(2, 5, 12, 6, S + 2).rect(2, 5, 12, 1, S + 4).rect(2, 10, 12, 1, S).rect(13, 5, 1, 6, S)
    # Semi-circular orientation notch on left edge + subtle copper pin-1 mark
    s.rect(2, 7, 2, 2, S).dots(C + 3, (4, 6)).rect(6, 7, 5, 1, S + 4)
    return s


def chip_advanced():
    """Tier 2: square QFP on green PCB carrier with gold pins on all sides and copper trace."""
    s = Sprite()
    # Fine gold pins protruding around a 10x10 green carrier
    for k in (4, 6, 8, 10, 12):
        s.dots(G + 3, (k, 1), (1, k)).dots(G + 2, (k, 14), (14, k))
    s.rect(2, 2, 12, 12, N + 2).rect(2, 2, 12, 1, N + 4).rect(2, 2, 1, 12, N + 3).rect(2, 13, 12, 1, N).rect(13, 2, 1, 12, N)
    # Central dark charcoal die with top-left bevel and copper/gold corner fiducials
    s.rect(5, 5, 6, 6, S + 2).rect(5, 5, 6, 1, S + 4).rect(5, 10, 6, 1, S)
    s.dots(C + 4, (6, 6), (7, 6), (6, 7)).dots(G + 3, (3, 3), (12, 12))
    return s


def chip_elite():
    """Tier 3: chamfered blue-steel & gold LGA package with brushed silver heatspreader."""
    s = Sprite()
    s.rect(2, 2, 12, 12, B + 1)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        s.dots(None, (x, y))
    s.outline(1)
    # Gold contact border around inner frame
    s.rect(3, 3, 10, 10, G + 2).rect(3, 3, 10, 1, G + 4).rect(3, 3, 1, 10, G + 3)
    # Chamfered dark-blue substrate + bright silver/blue core lid
    s.rect(4, 4, 8, 8, B + 2).rect(5, 5, 6, 6, S + 7).rect(5, 5, 6, 1, S + 9).rect(5, 10, 6, 1, S + 4)
    s.rect(7, 7, 2, 2, B + 4).dots(S + 9, (7, 7))
    # Gold corner tabs
    for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
        s.dots(G + 4, (x, y))
    return s


def chip_quantum():
    """Tier 4: dark indigo square quantum IC with gold corner leads and glowing violet/cyan diamond core."""
    s = Sprite()
    # Gold corner contact wings (distinct square IC silhouette vs round gold qpu)
    for x, y in ((2, 1), (11, 1), (2, 14), (11, 14)):
        s.rect(x, y, 3, 1, G + 3)
    for x, y in ((1, 2), (14, 2), (1, 11), (14, 11)):
        s.rect(x, y, 1, 3, G + 3)
    # Dark blue-indigo ceramic substrate
    s.rect(2, 2, 12, 12, S + 1).rect(2, 2, 12, 1, B + 3).rect(2, 2, 1, 12, B + 2)
    s.rect(2, 13, 12, 1, S).rect(13, 2, 1, 12, S)
    # Inner gold waveguide ring
    s.rect(4, 4, 8, 8, G + 2).rect(4, 4, 8, 1, G + 4).rect(4, 4, 1, 8, G + 3)
    s.rect(5, 5, 6, 6, S + 1)
    # Vivid violet & cyan diamond Josephson junction core
    for y in range(5, 11):
        for x in range(5, 11):
            d = abs(x - 7.5) + abs(y - 7.5)
            if d <= 2.6:
                s.p[y][x] = P + 3 if x + y < 15 else P + 2
    s.dots(S + 9, (7, 7)).dots(B + 4, (8, 7), (7, 8)).dots(P + 1, (8, 8))
    # Cryo teal mid-edge pins
    s.rect(7, 1, 2, 1, B + 4).rect(7, 14, 2, 1, B + 2).rect(1, 7, 1, 2, B + 4).rect(14, 7, 1, 2, B + 2)
    return s


# --- Lithography photomasks (4 distinct glass-in-frame reticle tiers) ---

def _mask_base(frame_c, glass_c, hi_c):
    s = Sprite().rect(1, 1, 14, 14, frame_c)
    s.rect(2, 2, 12, 1, frame_c + 2).rect(2, 2, 1, 12, frame_c + 1)
    s.outline(1)
    s.rect(3, 3, 10, 10, glass_c).rect(3, 3, 10, 1, hi_c).rect(3, 3, 1, 10, hi_c)
    return s


def mask_basic():
    """Tier 1 photomask: plain steel frame, pale glass, coarse horizontal/vertical bar stencil."""
    s = _mask_base(S + 4, S + 8, S + 9)
    # Simple coarse stencil bars in dark chrome
    s.rect(4, 5, 8, 2, S + 1).rect(4, 9, 8, 2, S + 1).rect(7, 4, 2, 8, S + 1)
    return s


def mask_advanced():
    """Tier 2 photomask: copper-cornered frame, pale blue quartz glass, stepped L-bus stencil."""
    s = _mask_base(S + 4, B + 4, S + 9)
    for x, y in ((1, 1), (12, 1), (1, 12), (12, 12)):
        s.rect(x, y, 3, 3, C + 3).dots(C + 4, (x, y)).dots(C + 1, (x + 2, y + 2))
    # Asymmetric circuit trace stencil + gold fiducial dots
    s.rect(5, 4, 2, 7, S + 1).rect(5, 9, 6, 2, S + 1).rect(8, 5, 3, 2, S + 1)
    s.dots(G + 3, (4, 4), (11, 11))
    return s


def mask_elite():
    """Tier 3 photomask: dark steel & gold precision frame with 2x2 multi-die reticle and side clamps."""
    s = _mask_base(S + 3, B + 3, B + 4)
    # Gold inner bezel + side alignment clamps
    s.rect(3, 3, 10, 1, G + 3).rect(3, 12, 10, 1, G + 1).rect(3, 3, 1, 10, G + 3).rect(12, 3, 1, 10, G + 1)
    s.rect(0, 6, 2, 4, C + 3).rect(14, 6, 2, 4, C + 2).dots(C + 4, (0, 6))
    # 2x2 quad die stencil inside
    for ox in (5, 9):
        for oy in (5, 9):
            s.rect(ox, oy, 2, 2, S + 1)
    s.dots(S + 9, (7, 7), (8, 7), (7, 8))
    return s


def mask_quantum():
    """Tier 4 photomask: notched gold frame, violet-tinted fused silica, diamond resonator stencil."""
    s = Sprite().rect(1, 1, 14, 14, G + 2)
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        s.dots(None, (x, y))
    s.outline(1)
    s.rect(2, 2, 12, 1, G + 4).rect(2, 2, 1, 12, G + 3)
    s.rect(3, 3, 10, 10, P + 3).rect(3, 3, 10, 1, S + 9).rect(3, 3, 1, 10, B + 4)
    # Etched superconducting diamond reticle
    for y in range(4, 12):
        for x in range(4, 12):
            d = abs(x - 7.5) + abs(y - 7.5)
            if 1.8 <= d <= 3.2:
                s.p[y][x] = S + 1
    s.rect(7, 7, 2, 2, P + 1).dots(G + 4, (4, 4), (11, 4), (4, 11), (11, 11))
    return s


# --- CPUs (3 distinct tiers, distinct from diamond `cpu`) ---

def cpu_dual():
    """Desktop dual-core CPU: upright square green PCB with compact twin-notch silver IHS."""
    s = Sprite().rect(3, 3, 10, 10, N + 3).rect(3, 3, 10, 1, N + 4).outline(1)
    # Compact silver IHS lid with twin top/bottom alignment notches
    s.rect(5, 5, 6, 6, S + 7).rect(5, 5, 6, 1, S + 9).rect(5, 5, 1, 6, S + 8).rect(5, 10, 6, 1, S + 5).rect(10, 5, 1, 6, S + 5)
    s.dots(N + 2, (5, 7), (10, 7))
    # Gold pin-1 corner triangle + tiny SMD caps
    s.dots(G + 4, (4, 11)).dots(G + 3, (4, 4), (11, 4), (11, 11))
    return s


def cpu_octo():
    """Workstation 8-core CPU: larger green-teal PCB with wide stepped silver IHS and copper inlay."""
    s = Sprite().rect(2, 2, 12, 12, N + 2).rect(2, 2, 12, 1, N + 4).outline(1)
    # Stepped/T-lug heavy brushed-aluminium IHS
    s.rect(4, 3, 8, 10, S + 7).rect(3, 5, 10, 6, S + 7)
    s.rect(4, 3, 8, 1, S + 9).rect(3, 5, 1, 6, S + 8).rect(4, 12, 8, 1, S + 5).rect(12, 5, 1, 6, S + 5)
    # Copper heat-spreader inlay bar in centre
    s.rect(6, 6, 4, 4, C + 3).rect(6, 6, 4, 1, C + 4).rect(6, 9, 4, 1, C + 1)
    # Gold contact pads on corners
    s.dots(G + 4, (3, 3), (3, 12), (12, 3), (12, 12))
    return s


def cpu_server():
    """Server CPU: tall full-frame EPYC/Xeon rectangular LGA package with gold carrier and multi-tile lid."""
    s = Sprite().rect(2, 1, 12, 14, B + 1).outline(1)
    # Gold retention carrier rail around left/right
    s.rect(2, 2, 1, 12, G + 3).rect(13, 2, 1, 12, G + 2).rect(3, 1, 10, 1, G + 4).rect(3, 14, 10, 1, G + 1)
    # Heavy segmented dual-bank IHS with copper divider
    s.rect(4, 3, 8, 10, S + 7).rect(4, 3, 8, 1, S + 9).rect(4, 3, 1, 10, S + 8).rect(4, 12, 8, 1, S + 4).rect(11, 3, 1, 10, S + 5)
    s.rect(4, 7, 8, 2, C + 3).rect(4, 7, 8, 1, C + 4)
    # Four compute tile grooves
    s.rect(7, 4, 2, 2, S + 8).rect(7, 10, 2, 2, S + 6).dots(G + 4, (3, 13))
    return s


# --- RAM (3 distinct tiers, distinct from bare 4-chip `ram`) ---

def ram_4():
    """Entry 4 GB RAM: slim bare green PCB with only 2 chips and notched gold fingers."""
    s = Sprite().rect(1, 6, 14, 5, N + 3).rect(1, 6, 14, 1, N + 4).rect(1, 10, 14, 1, N + 1)
    s.rect(1, 6, 1, 5, N + 2).rect(14, 6, 1, 5, N + 1)
    # Just 2 chips -> clearly low capacity
    s.rect(3, 7, 3, 2, S + 2).rect(3, 7, 3, 1, S + 4)
    s.rect(10, 7, 3, 2, S + 2).rect(10, 7, 3, 1, S + 4)
    # Gold edge connector with notch
    s.rect(2, 11, 5, 1, G + 3).rect(8, 11, 6, 1, G + 3)
    for x in (3, 5, 9, 11, 13):
        s.dots(G + 1, (x, 11))
    return s


def ram_16():
    """Mid-tier 16 GB RAM: dark steel heatspreader shroud with warm copper accent ridge."""
    s = Sprite().rect(0, 4, 16, 7, S + 3).rect(0, 4, 16, 1, S + 6).rect(0, 10, 16, 1, S + 1)
    # Angled chamfered top corners of heatspreader
    s.dots(None, (0, 4), (15, 4)).dots(S + 5, (1, 4), (14, 4))
    # Copper top accent band + recessed ventilation grooves
    s.rect(2, 5, 12, 2, C + 3).rect(2, 5, 12, 1, C + 4)
    for x in (3, 6, 9, 12):
        s.rect(x, 8, 2, 1, S + 5)
    # Gold pins along bottom
    s.rect(1, 11, 6, 1, G + 3).rect(8, 11, 7, 1, G + 3)
    s.rect(1, 12, 6, 1, G + 1).rect(8, 12, 7, 1, G + 1)
    return s


def ram_64():
    """Server 64 GB ECC RAM: tall finned aluminium & blue-steel heatsink crest with gold ECC badge."""
    s = Sprite()
    # Crenellated tall heatsink fins along y=2..4
    for x in (1, 4, 7, 10, 13):
        s.rect(x, 2, 2, 3, S + 8).dots(S + 9, (x, 2))
    # Heavy dark-blue/steel shroud body y=4..10
    s.rect(0, 4, 16, 7, B + 1).rect(0, 4, 16, 1, B + 3).rect(0, 10, 16, 1, S)
    s.rect(1, 6, 14, 3, S + 3).rect(6, 6, 4, 3, G + 3).rect(6, 6, 4, 1, G + 4)
    # Subtle side rivets + full-length gold edge connector
    s.dots(B + 4, (2, 7), (13, 7))
    s.rect(1, 11, 6, 1, G + 3).rect(8, 11, 7, 1, G + 3)
    s.rect(1, 12, 6, 1, G + 1).rect(8, 12, 7, 1, G + 1)
    return s


# --- GPU, NICs, Motherboards, PSUs, Cooler, Drives ---

def gpu_server():
    """Datacentre compute GPU: passive full-height dark shroud, ribbed silver heatsink, gold trim."""
    s = Sprite()
    # Silver full-height PCIe bracket on left
    s.rect(1, 2, 1, 12, S + 8).rect(0, 2, 1, 2, S + 8).dots(S + 5, (0, 3), (1, 13))
    # Tall sleek datacentre shroud (8px tall vs 7px consumer gpu)
    s.rect(2, 3, 14, 8, S + 3).rect(2, 3, 14, 1, S + 6).rect(2, 10, 14, 1, S + 1).rect(15, 3, 1, 8, S + 1)
    # Gold server stripe along top & bottom of shroud
    s.rect(3, 4, 11, 1, G + 3).rect(3, 9, 11, 1, B + 3)
    # Passive ribbed aluminium heatsink window across the middle (no axial fan!)
    for x in (4, 6, 8, 10, 12):
        s.rect(x, 5, 1, 4, S + 8).rect(x + 1, 5, 1, 4, S + 1)
    # Rear intake duct + full-width gold PCIe x16 connector
    s.rect(14, 5, 1, 4, C + 3)
    s.rect(3, 11, 10, 1, G + 3).rect(3, 12, 10, 1, G + 1)
    return s


def nic_10g():
    """10 Gb NIC: longer green-teal PCB with copper heatsink and dual metallic ports."""
    s = Sprite()
    s.rect(1, 2, 1, 12, S + 8).rect(0, 2, 1, 2, S + 8).dots(S + 5, (0, 3), (1, 13))
    s.rect(2, 3, 13, 7, N + 2).rect(2, 3, 13, 1, N + 4).rect(2, 9, 13, 1, N).rect(14, 3, 1, 7, N)
    # Twin stacked RJ45/SFP+ metallic cages at the bracket
    s.rect(2, 4, 4, 5, S + 7).rect(2, 4, 4, 1, S + 9).dots(S, (3, 5), (4, 5), (3, 7), (4, 7))
    # Prominent copper finned controller heatsink
    s.rect(8, 4, 5, 5, C + 3).rect(8, 4, 5, 1, C + 4).rect(8, 8, 5, 1, C + 1)
    for x in (9, 11):
        s.rect(x, 5, 1, 3, C + 1)
    # Blue speed accent + gold PCIe edge
    s.dots(B + 4, (6, 4)).rect(4, 10, 9, 1, G + 3).rect(4, 11, 9, 1, G + 1)
    return s


def nic_100g():
    """100 Gb optical NIC: dark blue-steel card, heavy finned black/silver heatsink, dual fibre QSFP ports."""
    s = Sprite()
    s.rect(1, 2, 1, 12, S + 8).rect(0, 2, 1, 2, S + 8).dots(S + 5, (0, 3), (1, 13))
    s.rect(2, 3, 14, 8, B + 1).rect(2, 3, 14, 1, B + 3).rect(2, 10, 14, 1, S).rect(15, 3, 1, 8, S)
    # Dual optical transceiver cages with glowing teal fibre pull-tabs sticking left
    s.rect(2, 4, 4, 2, S + 8).rect(2, 7, 4, 2, S + 8)
    s.dots(T + 2, (2, 4), (2, 7)).dots(B + 4, (3, 5), (3, 8))
    # Heavy silver-finned datacentre heatsink spanning the board
    for x in (7, 9, 11, 13):
        s.rect(x, 4, 1, 6, S + 7).dots(S + 9, (x, 4)).rect(x + 1, 4, 1, 6, S + 1)
    # Wide gold PCIe connector
    s.rect(4, 11, 10, 1, G + 3).rect(4, 12, 10, 1, G + 1)
    return s


def nic_800g():
    """800 Gb optical NIC: black card, copper-based vapour chamber, four optical cages with violet pull-tabs."""
    s = Sprite()
    s.rect(1, 2, 1, 12, S + 8).rect(0, 2, 1, 2, S + 8).dots(S + 5, (0, 3), (1, 13))
    s.rect(2, 3, 14, 8, S + 1).rect(2, 3, 14, 1, S + 3).rect(2, 10, 14, 1, S).rect(15, 3, 1, 8, S)
    # Four stacked cages, so it is told apart from the 100 Gb card at a glance
    for y in (4, 6, 8):
        s.rect(2, y, 4, 1, S + 8).dots(P + 3, (2, y))
    # Copper vapour chamber under short black fins
    s.rect(7, 4, 8, 6, C + 2).rect(7, 4, 8, 1, C + 4)
    for x in (8, 10, 12):
        s.rect(x, 5, 1, 4, S).dots(S + 4, (x, 5))
    s.rect(4, 11, 10, 1, G + 3).rect(4, 12, 10, 1, G + 1)
    return s


def qsfp_transceiver():
    """800 Gb optics: longer and wider than the SFP, a violet pull-tab and a finned top."""
    s = Sprite().rect(2, 4, 14, 8, S + 7).rect(2, 4, 14, 1, S + 9).outline()
    for x in (4, 6, 8, 10):
        s.rect(x, 5, 1, 3, S + 5).dots(S + 9, (x, 5))
    s.rect(12, 6, 3, 4, S)
    s.rect(0, 5, 2, 6, P + 3).rect(0, 5, 2, 1, P + 4).rect(0, 10, 2, 1, P + 1)
    return s.rect(4, 12, 8, 1, G + 3).dots(G + 1, (5, 12), (7, 12), (9, 12), (11, 12))


def motherboard_workstation():
    """Workstation ATX motherboard: dark teal-slate PCB, copper VRM heatsinks, 4 RAM slots, silver PCIe."""
    s = Sprite().rect(1, 1, 14, 14, S + 2).outline(1).rect(2, 2, 12, 1, S + 4)
    # IO shield top-left + copper L-shaped VRM heatsink around CPU socket
    s.rect(1, 2, 2, 5, S + 7).rect(1, 2, 2, 1, S + 9)
    s.rect(4, 2, 5, 1, C + 4).rect(3, 3, 1, 5, C + 3)
    # CPU socket
    s.rect(5, 4, 4, 4, S + 6).rect(6, 5, 2, 2, S + 9)
    # 4 vertical RAM slots on right
    for x in (10, 11, 12, 13):
        s.rect(x, 2, 1, 6, B + 2 if x % 2 else S + 1)
    # 3 PCIe slots (top one steel-reinforced silver, lower two dark with gold pins) + copper chipset
    s.rect(2, 9, 8, 1, S + 8).rect(2, 11, 7, 1, S + 1).rect(2, 13, 7, 1, G + 3)
    s.rect(11, 10, 3, 3, C + 3).rect(11, 10, 3, 1, C + 4).dots(G + 3, (4, 10), (7, 10))
    return s


def motherboard_server():
    """Dual-socket server E-ATX motherboard: dark blue PCB, TWO silver CPU sockets, flanking RAM banks."""
    s = Sprite().rect(0, 1, 16, 14, B + 1).outline(1).rect(1, 2, 14, 1, B + 3)
    # Left & right RAM banks flanking twin CPU sockets
    for x in (1, 2, 13, 14):
        s.rect(x, 3, 1, 7, S + 1 if x in (1, 14) else S + 4)
    # TWO side-by-side silver LGA sockets
    for ox in (4, 9):
        s.rect(ox, 4, 3, 5, S + 7).rect(ox, 4, 3, 1, S + 9).rect(ox + 1, 5, 1, 3, S + 5)
    # Top dual network/power header + bottom gold/copper backplane bus
    s.rect(4, 2, 2, 1, S + 8).rect(10, 2, 2, 1, S + 8).rect(7, 2, 2, 1, C + 3)
    s.rect(2, 11, 12, 1, S + 8).rect(2, 13, 12, 1, G + 3).dots(G + 4, (3, 13), (7, 13), (11, 13))
    return s


def psu_gold():
    """80+ Gold modular PSU: charcoal box with gold octagonal fan ring and modular socket bank."""
    s = Sprite().rect(1, 2, 14, 12, S + 3).rect(1, 2, 14, 1, S + 5).outline()
    # Gold-framed fan grille
    ring(s, 6, 8, 4.3, G + 3)
    ring(s, 6, 8, 3.3, S)
    s.rect(5, 5, 2, 6, S + 6).rect(3, 7, 6, 2, S + 6).rect(5, 7, 2, 2, G + 4)
    # Right side: modular connector grid + green efficiency LED
    s.rect(11, 4, 3, 2, S + 1).dots(G + 3, (11, 4), (13, 4))
    s.rect(11, 7, 3, 2, S + 1).dots(G + 3, (11, 7), (13, 7))
    s.rect(11, 10, 3, 2, S + 1).dots(N + 4, (13, 10)).dots(C + 3, (11, 10))
    return s


def psu_server():
    """Hot-swap 1U server PSU: slim brushed-aluminium brick, copper pull bail on left, gold blade on right."""
    s = Sprite()
    # Copper pull-handle bail on the left
    s.rect(0, 5, 2, 6, C + 3).rect(0, 5, 2, 1, C + 4).rect(1, 6, 1, 4, None)
    # Main brushed-aluminium 1U chassis brick
    s.rect(2, 4, 12, 8, S + 6).rect(2, 4, 12, 1, S + 8).rect(2, 11, 12, 1, S + 3).outline(1)
    # Re-apply bail highlight after outline
    s.rect(0, 5, 2, 1, C + 4).dots(C + 3, (0, 6), (0, 7), (0, 8), (0, 9)).rect(0, 10, 2, 1, C + 2)
    # Front honeycomb exhaust slots + green status LED + gold backplane connector on right
    for x in (4, 6, 8, 10):
        s.rect(x, 6, 1, 4, S + 1)
    s.dots(N + 4, (12, 6)).dots(G + 3, (12, 9))
    s.rect(14, 6, 2, 4, G + 3).rect(14, 6, 2, 1, G + 4).rect(14, 9, 2, 1, G + 1)
    return s


def cooler_liquid():
    """AIO liquid cooler: copper-and-blue pump block linked by twin curved tubes to a finned radiator."""
    s = Sprite()
    # Radiator block top-right
    s.rect(7, 1, 8, 7, S + 4).rect(7, 1, 8, 1, S + 7).rect(7, 7, 8, 1, S + 2).rect(14, 1, 1, 7, S + 2)
    for y in (3, 5):
        s.rect(8, y, 6, 1, S + 1)
    # Twin curved dark coolant hoses from radiator to pump block
    for x, y in ((6, 2), (5, 2), (4, 3), (3, 4), (3, 5), (3, 6), (3, 7)):
        s.dots(S + 2, (x, y))
    for x, y in ((6, 4), (5, 5), (5, 6), (5, 7), (6, 8)):
        s.dots(S + 3, (x, y))
    s.dots(S + 5, (5, 2), (4, 3), (5, 5))
    # Round copper/steel pump & coldplate block bottom-left with blue coolant ring
    s.rect(1, 8, 8, 7, S + 3).rect(1, 8, 8, 1, S + 6).rect(1, 14, 8, 1, C + 2).rect(2, 13, 6, 1, C + 3)
    s.dots(None, (1, 8), (8, 8), (1, 14), (8, 14))
    s.rect(3, 9, 4, 4, B + 3).rect(4, 10, 2, 2, B + 4).dots(S + 9, (4, 10))
    return s


def ssd_enterprise():
    """Enterprise 1 TB U.2 SSD: heavy finned aluminium heatsink body, gold/blue badge, wide connector."""
    s = Sprite().rect(2, 1, 12, 13, S + 5).outline(1)
    # Horizontal machined cooling ribs
    for y in (2, 4, 6, 8, 10, 12):
        s.rect(3, y, 10, 1, S + 7 if y < 8 else S + 6)
    # Central enterprise badge (dark slate with gold & blue accent bars)
    s.rect(4, 4, 8, 6, S + 2).rect(4, 4, 8, 1, G + 4).rect(4, 5, 8, 1, G + 3).rect(4, 8, 8, 1, B + 3)
    s.dots(N + 4, (11, 11)).dots(S + 9, (3, 2), (12, 2))
    # Wide gold U.2 edge connector at bottom
    s.rect(4, 14, 8, 1, G + 3)
    for x in (5, 7, 9, 11):
        s.dots(G + 1, (x, 14))
    return s


def quantum_drive():
    """64 TB cryogenic quantum drive: frost-steel & gold cylinder with glowing violet core and blue cryo fins."""
    s = Sprite()
    # Cylindrical cryo cartridge with gold endcaps
    s.rect(4, 1, 8, 2, G + 3).rect(4, 1, 8, 1, G + 4)
    s.rect(4, 13, 8, 2, G + 2).rect(4, 14, 8, 1, G + 1)
    s.rect(3, 3, 10, 10, S + 7).rect(3, 3, 1, 10, S + 8).rect(12, 3, 1, 10, S + 4)
    s.outline(1)
    # Icy blue cryogenic cooling fins on left & right flanks
    for y in (4, 6, 8, 10):
        s.dots(B + 4, (3, y), (4, y)).dots(B + 3, (11, y), (12, y))
    # Recessed violet quantum crystal core window
    s.rect(5, 4, 6, 8, S + 1)
    s.rect(6, 5, 4, 6, P + 2).rect(7, 6, 2, 4, P + 3).dots(S + 9, (7, 6))
    # Copper cryo latches top & bottom
    s.rect(6, 2, 4, 1, C + 4).rect(6, 13, 4, 1, C + 3)
    return s


# --- Radio cards & Intrusion kit ---

def radio_card_basic():
    """Basic PCIe radio card: green PCB, silver bracket, single copper SMA antenna stub & RF shield."""
    s = Sprite()
    # Antenna stub sticking up-left from bracket
    s.rect(0, 1, 1, 4, C + 3).dots(C + 4, (0, 1)).dots(G + 3, (1, 4))
    s.rect(1, 3, 1, 11, S + 8).dots(S + 5, (1, 13))
    # Green board
    s.rect(2, 4, 12, 6, N + 3).rect(2, 4, 12, 1, N + 4).rect(2, 9, 12, 1, N + 1).rect(13, 4, 1, 6, N + 1)
    # Brushed steel RF shield can + copper coil trace
    s.rect(4, 5, 5, 4, S + 7).rect(4, 5, 5, 1, S + 9).rect(4, 8, 5, 1, S + 5)
    s.rect(10, 6, 2, 2, C + 3).dots(C + 4, (10, 6))
    # Gold PCIe connector
    s.rect(5, 10, 7, 1, G + 3).rect(5, 11, 7, 1, G + 1)
    return s


def radio_card_advanced():
    """Advanced 10 Gb MIMO radio card: dark blue PCB, twin gold SMA antennas, copper amp & teal signal."""
    s = Sprite()
    # Dual high-gain gold SMA antenna stubs on bracket
    s.rect(0, 1, 1, 3, G + 3).dots(G + 4, (0, 1))
    s.rect(0, 5, 1, 3, G + 3).dots(G + 4, (0, 5))
    s.rect(1, 2, 1, 12, S + 8).dots(S + 5, (1, 13))
    # Full-length dark blue-steel PCB
    s.rect(2, 3, 14, 8, B + 1).rect(2, 3, 14, 1, B + 3).rect(2, 10, 14, 1, S).rect(15, 3, 1, 8, S)
    # Large copper-and-gold RF amplifier heatsink + glowing teal transceiver chip
    s.rect(4, 4, 6, 5, C + 3).rect(4, 4, 6, 1, C + 4).rect(4, 8, 6, 1, C + 1)
    for x in (5, 7, 9):
        s.rect(x, 5, 1, 3, G + 3)
    s.rect(11, 5, 3, 4, S + 2).rect(12, 6, 1, 2, T + 2).dots(B + 4, (12, 6))
    # Wide gold PCIe connector
    s.rect(4, 11, 10, 1, G + 3).rect(4, 12, 10, 1, G + 1)
    return s


def intrusion_kit():
    """Handheld network intrusion deck: charcoal slab, red hazard trim, amber/red screen, patch lead & antenna."""
    s = Sprite()
    # Stubby Wi-Fi antenna top-right + short coiled patch cable & plug top-left
    s.rect(12, 0, 1, 4, S + 3).dots(R + 3, (12, 0))
    s.rect(3, 1, 1, 3, S + 6).rect(4, 1, 2, 1, S + 5).rect(2, 1, 1, 2, G + 3)
    # Main rugged deck body
    s.rect(3, 3, 10, 12, S + 2).rect(3, 3, 10, 1, S + 4).outline(1)
    # Red hazard accent bands top & bottom
    s.rect(4, 4, 8, 1, R + 2).rect(4, 13, 8, 1, R + 2)
    # Dark screen with active red/amber intrusion waveform
    s.rect(4, 6, 8, 4, S)
    s.dots(R + 3, (5, 8), (6, 7), (7, 8), (9, 7), (10, 8)).dots(G + 3, (8, 7), (10, 7))
    # Keypad buttons below screen
    for x in (5, 7, 9):
        s.dots(S + 6, (x, 11)).dots(S + 5, (x + 1, 11))
    return s


# --- Clean room suit armour items (4 pieces: pale sterile white, pale blue accents, charcoal trim) ---

def clean_suit_helmet():
    """Cleanroom sealed hood & helmet: rounded white dome, wide pale-blue visor, charcoal breather."""
    s = Sprite()
    # Wide rounded helmet silhouette matching Minecraft helmet proportions
    s.rect(3, 2, 10, 10, S + 8).rect(2, 4, 12, 7, S + 8).rect(4, 1, 8, 1, S + 9)
    s.rect(4, 12, 8, 2, S + 7)
    s.outline(2)
    # Top-left dome shine + blue clean stripe on crown
    s.rect(4, 2, 6, 1, S + 9).dots(S + 9, (3, 3), (3, 4))
    s.rect(7, 2, 2, 2, B + 3)
    # Wide sealed panoramic pale-blue visor
    s.rect(3, 5, 10, 5, S + 3).rect(4, 6, 8, 3, B + 4)
    s.dots(S + 9, (4, 6), (5, 6), (4, 7)).dots(B + 3, (10, 8), (11, 8), (11, 7))
    # Compact charcoal respirator grille on chin
    s.rect(6, 10, 4, 3, S + 3).rect(7, 11, 2, 1, S + 5)
    return s


def clean_suit_chestplate():
    """Cleanroom bunny-suit coverall top: sterile white, blue chest stripe, diagonal zip, dark cuffs."""
    s = Sprite()
    # Standard Minecraft tunic silhouette
    s.rect(2, 2, 12, 5, S + 8).rect(4, 2, 8, 12, S + 8).rect(1, 3, 3, 6, S + 8).rect(12, 3, 3, 6, S + 8)
    s.rect(6, 2, 4, 2, None)  # collar cutout
    s.outline(2)
    # Top-left bright highlights
    s.rect(3, 3, 2, 1, S + 9).rect(5, 4, 2, 1, S + 9)
    # Cleanroom blue chest stripe & shoulder piping
    s.rect(5, 6, 6, 2, B + 3).rect(5, 6, 6, 1, B + 4)
    # Centre sealed zipper + small ID badge + charcoal cuffs & waist seal
    s.rect(8, 4, 1, 9, S + 6).dots(T + 2, (10, 5))
    s.rect(2, 8, 2, 1, S + 3).rect(12, 8, 2, 1, S + 3).rect(5, 13, 6, 1, S + 4)
    return s


def clean_suit_leggings():
    """Cleanroom suit trousers: sterile white with charcoal waistband, blue side piping & knee pads."""
    s = Sprite()
    s.rect(3, 2, 10, 4, S + 8).rect(3, 6, 4, 8, S + 8).rect(9, 6, 4, 8, S + 8)
    s.outline(2)
    # Charcoal waistband with silver clasp
    s.rect(4, 3, 8, 2, S + 3).rect(7, 3, 2, 2, S + 8)
    # Blue cleanroom side piping + light grey knee reinforcement patches
    s.rect(4, 6, 1, 7, B + 3).rect(11, 6, 1, 7, B + 3)
    s.rect(5, 8, 2, 3, S + 7).rect(9, 8, 2, 3, S + 7)
    s.dots(S + 9, (5, 6), (9, 6))
    return s


def clean_suit_boots():
    """Cleanroom anti-static overshoe boots: sterile white tall booties, blue ankle strap, dark soles."""
    s = Sprite()
    # Left boot and right boot (vanilla Minecraft boot pair silhouette)
    s.rect(2, 5, 4, 8, S + 8).rect(1, 10, 5, 3, S + 8)
    s.rect(10, 5, 4, 8, S + 8).rect(10, 10, 5, 3, S + 8)
    s.outline(2)
    # Highlights on top-left of each boot
    s.dots(S + 9, (3, 6), (3, 7), (11, 6), (11, 7))
    # Pale-blue sterile ankle strap
    s.rect(3, 8, 2, 1, B + 3).rect(11, 8, 2, 1, B + 3)
    # Dark charcoal anti-static rubber soles
    s.rect(2, 12, 4, 1, S + 2).rect(10, 12, 4, 1, S + 2)
    return s


# --- Quantum matter & scan items ---

def matter_pellet():
    """Compressed synthetic matter pellet: glowing faceted violet octahedron with icy core glint."""
    s = Sprite()
    for y in range(16):
        for x in range(16):
            d = abs(x - 7.5) + abs(y - 7.5)
            if d <= 5.5:
                s.p[y][x] = P + 3 if x + y < 14 else (P + 2 if d <= 4 else P + 1)
    s.outline(1)
    # Bright crystalline core & specular facet
    s.rect(6, 5, 3, 3, P + 3).dots(S + 9, (6, 5), (7, 5), (6, 6)).dots(B + 4, (8, 6), (7, 8))
    s.dots(P, (9, 9), (10, 8), (8, 10))
    return s


def scan_chip():
    """Item blueprint scan chip: compact chamfered data cartridge with glowing teal/violet scan matrix."""
    s = Sprite().rect(2, 2, 12, 11, S + 3).dots(None, (2, 2), (13, 2))
    s.outline(1)
    s.rect(3, 3, 10, 1, S + 6)
    # Holographic scan window in centre
    s.rect(4, 5, 8, 6, S)
    s.rect(5, 6, 6, 4, T + 1)
    # Bright horizontal laser scan line + scanned violet silhouette dot
    s.rect(5, 7, 6, 1, T + 2).rect(7, 6, 2, 3, P + 3).dots(S + 9, (7, 7))
    # Gold contact pins along bottom
    for x in (4, 6, 8, 10):
        s.rect(x, 13, 1, 2, G + 3).dots(G + 1, (x, 14))
    return s


# --- Salvaged broken parts (cracked, scorched, missing pieces) ---

def broken_board():
    """Salvaged broken motherboard: cracked corner, dark burn crater, exposed snapped copper traces."""
    s = Sprite().rect(1, 1, 14, 14, N + 2)
    # Bite missing from top-right corner
    for x, y in ((11, 1), (12, 1), (13, 1), (14, 1), (12, 2), (13, 2), (14, 2), (13, 3), (14, 3), (14, 4)):
        s.dots(None, (x, y))
    s.outline(1)
    # Surviving ports & broken socket
    s.rect(1, 3, 3, 4, S + 4).rect(5, 4, 4, 4, S + 5).rect(6, 5, 2, 2, S + 7)
    # Diagonal jagged scorch crack across the board
    for x, y in ((11, 3), (10, 4), (9, 5), (8, 6), (8, 7), (7, 8), (6, 9), (5, 10), (4, 11)):
        s.dots(S, (x, y))
    s.dots(S + 1, (9, 4), (7, 7), (6, 8), (5, 9), (7, 9))
    # Exposed snapped gold/copper trace stubs
    s.dots(C + 4, (11, 4), (9, 6), (5, 11)).dots(G + 3, (3, 13), (5, 13), (9, 13))
    s.rect(11, 11, 2, 2, S + 3)
    return s


def broken_cpu():
    """Salvaged broken CPU: diamond processor with sheared corner, scorched lid & bent gold pins."""
    s = grid(
        """.......m....... ......mom...... .....moiom..... ....mo787om.... ...mo78877om... ..mo7888777om.. .mo788877776om. mi78887777766im
         .ln777777766nl. ..ln7777766nl.. ...ln77766nl... ....ln766nl.... .....lninl..... ......lnl...... .......l......."""
    )
    # Shear off top-right chunk
    for x, y in ((9, 2), (10, 3), (11, 4), (12, 5), (10, 4), (11, 5), (9, 3)):
        s.dots(None, (x, y))
    # Jagged crack & soot scorch across silver IHS
    for x, y in ((9, 4), (8, 5), (7, 6), (7, 7), (6, 8), (5, 9)):
        s.dots(S, (x, y))
    s.dots(S + 1, (8, 6), (6, 7), (8, 7), (7, 8))
    # Exposed copper die edge at crack
    s.dots(C + 3, (9, 5), (6, 9)).dots(G + 2, (11, 8), (10, 9))
    return s


def broken_drive():
    """Salvaged broken drive: cracked HDD casing, fractured platter, bent arm, scorched PCB."""
    s = Sprite().rect(3, 0, 10, 16, S + 6).dots(None, (11, 0), (12, 0), (12, 1))
    s.outline(3)
    ring(s, 8, 5.5, 4.0, S + 7)
    ring(s, 8, 5.5, 4.0, S + 5, 3.6)
    s.rect(7, 5, 2, 2, S + 4)
    # Jagged dark shatter crack across platter
    for x, y in ((10, 2), (9, 3), (8, 4), (8, 5), (7, 6), (6, 7), (5, 8)):
        s.dots(S, (x, y))
    s.dots(S + 1, (9, 4), (7, 5), (6, 6))
    # Bent read arm & scorched green bottom PCB
    s.dots(S + 2, (9, 8), (10, 9), (10, 10))
    s.rect(4, 12, 8, 3, N + 1).rect(6, 12, 4, 2, S).dots(C + 3, (5, 13), (10, 13))
    return s


def broken_ram():
    """Salvaged broken RAM: snapped in half with a V-crack, blown chip and bent gold fingers."""
    s = Sprite()
    # Left half (y=4..11) and slightly dropped right half (y=5..12) to read instantly as snapped!
    s.rect(0, 4, 7, 6, N + 2).rect(0, 4, 7, 1, N + 3).rect(0, 9, 7, 1, N)
    s.rect(8, 5, 8, 6, N + 2).rect(8, 5, 8, 1, N + 3).rect(8, 10, 8, 1, N)
    # Dark chips (one blown/scorched near the snap)
    s.rect(2, 6, 2, 2, S + 2).rect(5, 6, 2, 2, S).rect(11, 7, 2, 2, S + 2)
    # Jagged snap gap & exposed copper fibres
    s.dots(S, (7, 5), (7, 6), (7, 8)).dots(C + 3, (7, 7), (8, 7))
    # Chipped gold pins
    s.rect(1, 10, 5, 1, G + 2).rect(9, 11, 5, 1, G + 2).dots(G + 1, (2, 10), (4, 10), (11, 11), (13, 11))
    return s


def broken_psu():
    """Salvaged broken PSU: dented box, cracked fan grille, scorch mark and frayed wires."""
    s = Sprite().rect(1, 2, 12, 12, S + 3)
    # Dented top-right corner
    for x, y in ((11, 2), (12, 2), (12, 3)):
        s.dots(None, (x, y))
    s.outline(1)
    # Cracked dark fan grille
    ring(s, 6, 8, 3.8, S)
    s.rect(5, 5, 2, 5, S + 5).rect(3, 7, 6, 2, S + 5)
    # Dark soot scorch across upper grille
    s.rect(7, 4, 3, 3, S).dots(S + 1, (6, 5), (8, 7), (10, 6))
    # Frayed copper & red cables poking out the right side
    s.dots(C + 3, (13, 7), (14, 6), (15, 7)).dots(R + 2, (13, 9), (14, 10), (15, 9)).dots(G + 3, (13, 11), (14, 11))
    return s


# --- Guidebook & extra upgrade modules ---

def guidebook():
    """Siliconics technical manual: charcoal binder, copper spine, cream pages, teal/gold chip emblem."""
    s = Sprite()
    # Book cover rectangle (slightly upright Minecraft book silhouette)
    s.rect(3, 1, 10, 14, S + 3).dots(None, (3, 1), (12, 14))
    s.outline(1)
    # Copper spine binding along left edge
    s.rect(3, 2, 2, 12, C + 3).rect(3, 2, 1, 12, C + 4).dots(C + 1, (4, 13))
    # Cream page edges visible on right and bottom
    s.rect(12, 2, 1, 11, W + 4).rect(5, 13, 7, 1, W + 3).dots(W + 2, (12, 13))
    # Front cover bevel & teal/gold microchip emblem
    s.rect(5, 2, 7, 1, S + 5)
    s.rect(7, 5, 4, 4, T + 1).rect(8, 6, 2, 2, T + 2)
    s.dots(G + 3, (7, 4), (10, 4), (7, 9), (10, 9), (6, 6), (6, 7), (11, 6), (11, 7))
    return s


def range_module():
    """Range upgrade module: crisp radiating Wi-Fi / wireless signal arcs inside the module frame."""
    return grid(
        """.vvvv. v....v ..LL.. .L..L. ..uu.. ..uu..""",
        5, 5, module()
    )


def firewall_module():
    """Firewall upgrade module: silver-rimmed crimson security shield inside the module frame."""
    return grid(
        """.9999. 9zzyy9 9zzyy9 9zzyy9 .9zy9. ..99..""",
        5, 5, module()
    )


def extra_filter_module():
    """Extra filter slots module: silver funnel paired with a bright green '+' sign."""
    return grid(
        """9999p. .88ppp ..8.p. ..8... ..8... ......""",
        5, 5, module()
    )


# --- Neutral tintable cable coils + separate untinted plug overlay ---

def _coil_white(outer_r, thick, shielded=False):
    """Neutral bright greyscale cable coil (no plug), designed for Minecraft dye multiplication."""
    s = RgbSprite()
    # Neutral greyscale ramp: bright body so dye multiplication stays vibrant, darker outline for crisp edge
    SHADES = [(126, 128, 132), (166, 168, 172), (206, 208, 212), (238, 240, 244), (255, 255, 255)]
    grid_i = [[None] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            d = ((x + 0.5 - 7) ** 2 + (y + 0.5 - 7) ** 2) ** 0.5
            if outer_r - thick < d <= outer_r:
                # Top-left lit outer edge, slightly shaded inner turn
                v = 4 - (1 if (d < outer_r - thick * 0.52) else 0) - (1 if (x + y > 15) else 0)
                grid_i[y][x] = max(1, min(4, v))
    # Clean 1px darker outline
    on = lambda x, y: 0 <= x < 16 and 0 <= y < 16 and grid_i[y][x] is not None
    out = [r[:] for r in grid_i]
    for y in range(16):
        for x in range(16):
            if on(x, y) and not (on(x - 1, y) and on(x + 1, y) and on(x, y - 1) and on(x, y + 1)):
                step = 2 if (not on(x + 1, y) or not on(x, y + 1)) else 1
                out[y][x] = max(0, grid_i[y][x] - step)
    if shielded:
        # Cat6a: crisp double-jacketed shielding bands at cardinal points + strain-relief boot collar
        for bx, by in ((6, 1), (7, 1), (6, 2), (7, 2), (1, 6), (2, 6), (1, 7), (2, 7), (12, 6), (13, 6), (6, 12), (7, 12)):
            if out[by][bx] is not None:
                out[by][bx] = 1
        out[10][10] = 4
        out[10][11] = 2
        out[11][9] = 3
        out[12][9] = 1
    # Cable tail stub feeding into the plug overlay at (10..11, 11..12)
    for y in (11, 12):
        for x in (10, 11):
            out[y][x] = 2 if not shielded else 3
    for y in range(16):
        for x in range(16):
            if out[y][x] is not None:
                s.p[y][x] = SHADES[out[y][x]]
    return s


def cable_cat5e_white():
    return _coil_white(6.5, 2.9, shielded=False)


def cable_cat6a_white():
    return _coil_white(6.9, 3.3, shielded=True)


def cable_plug_overlay():
    """Untinted RJ45 plug layer aligning cleanly onto cable_cat5e_white and cable_cat6a_white."""
    return (
        Sprite()
        .rect(11, 11, 4, 4, S + 8)
        .rect(11, 11, 4, 1, S + 9)
        .rect(11, 14, 4, 1, S + 5)
        .rect(12, 13, 3, 1, G + 3)
    )


def unknown_item():
    """A sealed crate with a question mark on its label, for an item whose mod is missing."""
    s = Sprite().rect(1, 2, 14, 12, S + 3).outline()
    s.rect(1, 4, 14, 1, S + 1).rect(7, 2, 2, 2, C + 2).rect(7, 2, 2, 1, C + 3)
    s.dots(S + 6, (2, 6), (13, 6), (2, 12), (13, 12))
    s.rect(4, 5, 8, 9, S + 1).rect(4, 5, 8, 8, S)
    s.dots(C + 4, (6, 6), (7, 6), (8, 6), (9, 6)).dots(C + 3, (5, 7), (6, 7), (9, 7), (10, 7), (9, 8), (10, 8), (8, 9), (9, 9))
    return s.rect(7, 10, 2, 1, C + 2).rect(7, 12, 2, 1, C + 3)


MORE_ITEMS = [
    unknown_item,
    silicon, raw_silicon,
    chip_basic, chip_advanced, chip_elite, chip_quantum,
    mask_basic, mask_advanced, mask_elite, mask_quantum,
    cpu_dual, cpu_octo, cpu_server,
    ram_4, ram_16, ram_64,
    gpu_server, nic_10g, nic_100g, nic_800g, qsfp_transceiver,
    motherboard_workstation, motherboard_server,
    psu_gold, psu_server, cooler_liquid,
    ssd_enterprise, quantum_drive,
    radio_card_basic, radio_card_advanced, intrusion_kit,
    clean_suit_helmet, clean_suit_chestplate, clean_suit_leggings, clean_suit_boots,
    matter_pellet, scan_chip,
    broken_board, broken_cpu, broken_drive, broken_ram, broken_psu,
    guidebook, range_module, firewall_module, extra_filter_module,
    cable_cat5e_white, cable_plug_overlay, cable_cat6a_white,
]

if __name__ == "__main__":
    for fn in MORE_ITEMS:
        fn().save(fn.__name__)
