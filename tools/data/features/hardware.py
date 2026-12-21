"""The tower case, computer parts, drives, and the chain that makes chips. Part figures are data files that packs can change."""
import models as M
from lib import MOD, block, flat, item, item_model, raw, shaped, smelt, text

block("tower_case", "Tower Case", M.tower_case(), facing="horizontal")


def part(name, label, kind, tier, picture=None, **stats):
    item(name, label, picture or name)
    raw(f"data/{MOD}/{MOD}/part/{name}.json", {"type": kind, "tier": tier, "stats": {k.replace("__", "."): float(v) for k, v in stats.items()}})


# Boards. slots.<kind> is how many parts of a kind they take. Cards for graphics, network and radio share the PCIe slots.
part("motherboard", "Motherboard", "board", 1, watts=15, slots__cpu=1, slots__cooler=1, slots__psu=1, slots__ram=2, slots__gpu=1, slots__nic=1, slots__radio=1, slots__drive=2)
part("motherboard_workstation", "Workstation Motherboard", "board", 2, watts=25, slots__cpu=1, slots__cooler=1, slots__psu=1, slots__ram=4, slots__gpu=2, slots__nic=2, slots__radio=2, slots__drive=4, slots__m2=1)
part("motherboard_server", "Server Motherboard", "board", 3, watts=40, slots__cpu=1, slots__cooler=1, slots__psu=1, slots__ram=4, slots__gpu=3, slots__nic=3, slots__radio=3, slots__drive=4, slots__m2=2)
part("cpu_dual", "Dual-Core CPU", "cpu", 1, cores=2, ghz=2, watts=35)
part("cpu_octo", "8-Core CPU", "cpu", 2, cores=8, ghz=3, watts=95)
part("cpu_server", "32-Core Server CPU", "cpu", 3, cores=32, ghz=3.5, watts=205)
part("cooler", "CPU Cooler", "cooler", 1, cooling=120, watts=3)
part("cooler_liquid", "Liquid Cooler", "cooler", 2, cooling=400, watts=10)
part("psu", "350 W Power Supply", "psu", 1, watts=350)
part("psu_gold", "850 W Gold Power Supply", "psu", 2, watts=850)
part("psu_server", "2,000 W Server Power Supply", "psu", 3, watts=2000)
part("ram_4", "4 GB RAM", "ram", 1, gb=4, watts=3)
part("ram_16", "16 GB RAM", "ram", 2, gb=16, watts=5)
part("ram_64", "64 GB RAM", "ram", 3, gb=64, watts=8)
# Graphics cards carry their own fans, so they take most of their own heat away.
part("gpu", "Graphics Card", "gpu", 2, units=4, watts=150, cooling=125)
part("gpu_server", "Compute Card", "gpu", 3, units=16, watts=300, cooling=260)
part("nic", "1 Gb Network Card", "nic", 1, gbps=1, ports=1, watts=5)
part("nic_10g", "10 Gb Network Card", "nic", 2, gbps=10, ports=2, watts=12)
part("nic_100g", "100 Gb Fibre Network Card", "nic", 3, gbps=100, ports=2, watts=20)
part("nic_800g", "800 Gb Fibre Network Card", "nic", 3, gbps=800, ports=2, watts=45)
# Drives. ops is items each tick, hours is time powered on, and writes is items written before the drive wears out.
part("hdd", "4 GB Hard Drive", "drive", 1, gb=4, ops=8, hours=100, watts=6)
part("hdd_16", "16 GB Hard Drive", "drive", 1, gb=16, ops=16, hours=150, watts=8)
part("ssd", "64 GB Solid State Drive", "drive", 2, gb=64, ops=64, writes=4_000_000, watts=3)
part("nvme", "256 GB NVMe Drive", "drive", 2, gb=256, ops=256, writes=16_000_000, watts=6, m2=1)
part("ssd_enterprise", "1 TB Enterprise Drive", "drive", 3, gb=1000, ops=128, writes=200_000_000, watts=9)
part("quantum_drive", "64 TB Quantum Drive", "drive", 4, gb=64000, ops=1024, watts=10, cold=1)

for key, value in {
    "device.computer": "Computer",
    "part.cpu": "%s cores at %s GHz", "part.ram": "%s GB: holds %s item types", "part.gpu": "Crafts %s more copies of a step at once",
    "part.nic": "%s ports at %s Gb", "part.psu": "Supplies up to %s W", "part.cooler": "Removes %s W of heat",
    "part.drive": "Holds %s, moves %s items each tick", "part.wear_hours": "Wears out after %s hours switched on", "part.wear_writes": "Wears out after %s items written",
    "part.needs_cold": "Works only in a running cryostat", "part.qpu": "%s qubits", "part.radio": "Reaches %s blocks at %s Gb", "part.draws": "Draws %s W", "part.tier": "Tier %s",
    "part.slots.ram": "RAM slots: %s", "part.slots.gpu": "Graphics slots: %s", "part.slots.nic": "Network card slots: %s", "part.slots.drive": "SATA drives: %s", "part.slots.m2": "M.2 drives: %s",
    "drive.health": "Health: %s", "drive.failed": "This drive has failed. Repair it at a recovery bench", "drive.stored": "Stored: %s in %s types",
    "drive.member": "Part of a %s array", "drive.array_stored": "The array holds %s in %s types", "drive.holds": "%s %s", "drive.more": "and %s more types",
    "computer.pulled_any": "Shut down because a part was taken out",
    "computer.pulled.board": "Shut down: the board was taken out", "computer.pulled.cpu": "Shut down: the CPU was taken out", "computer.pulled.cooler": "Shut down: the cooler was taken out",
    "computer.pulled.psu": "Shut down: the power supply was taken out", "computer.pulled.ram": "Shut down: RAM was taken out", "computer.pulled.pcie": "Shut down: a PCIe card was taken out",
    "computer.pulled.m2": "Shut down: an M.2 drive was taken out",
    "computer.tasks": "Jobs", "computer.tasks.tip": "Programs that run by themselves, built from nodes or written as a script",
    "computer.power": "Power", "computer.reset": "Reset", "computer.fit_board": "Fit a motherboard", "computer.no_power": "Connect a power cable",
    "computer.watts": "%s of %s W", "computer.celsius": "%s °C", "computer.operations": "%s of %s operations a tick", "computer.memory": "%s of %s in use",
    "light.power": "Power", "light.heat": "Heat", "light.cpu": "CPU", "light.ram": "RAM", "light.disk": "Storage", "light.network": "Network", "light.raid": "RAID",
    "drawer.power": "Power", "drawer.heat": "Heat", "drawer.cpu": "CPU", "drawer.ram": "RAM", "drawer.disk": "Disk",
    "slot.cpu": "CPU", "slot.cooler": "COOL", "slot.ram": "RAM", "slot.pcie": "PCIE", "slot.m2": "M.2", "slot.sata": "SATA", "slot.psu": "PSU", "slot.board": "BOARD",
    "problem.no_board": "No motherboard fitted", "problem.no_cpu": "No CPU fitted", "problem.no_ram": "No RAM fitted", "problem.no_psu": "No power supply fitted",
    "problem.part_too_new": "A part is too new for this motherboard",
    "advice.add_computer": "There is no computer. Add one to work at full speed", "advice.add_power": "Short of power. Add a generator or a bigger power supply",
    "advice.add_cpu": "The CPU is the limit. Fit a faster one or add a computer", "advice.add_ram": "RAM is the limit. Add more memory", "advice.add_cooling": "The case is too hot. Fit a better cooler",
}.items(): text(f"siliconics.{key}", value)
for kind, name in {"board": "motherboards", "cpu": "CPUs", "ram": "RAM sticks", "gpu": "graphics cards", "nic": "network cards", "psu": "power supplies", "cooler": "coolers", "drive": "SATA drives", "m2": "M.2 drives", "radio": "radio cards", "qpu": "quantum processors"}.items():
    text(f"siliconics.problem.too_many.{kind}", f"Too many {name} for this motherboard")
