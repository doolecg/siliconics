"""The quantum sensor, which maps ores, open space and ruins under the ground."""
import models_extra as X
from lib import MOD, block, shaped, tag, text

block("quantum_sensor", "Quantum Sensor", X.quantum_sensor(), on=X.quantum_sensor(True), facing="horizontal")
shaped("quantum_sensor", ["gsg", "cqc", "nhn"], {"g": "quantum_glass", "s": "minecraft:sculk_sensor", "c": "quantum_casing", "q": "chip_quantum", "n": "minecraft:netherite_ingot", "h": "heavy_cable"})

# Nothing is hidden at first. The tag is there for packs.
tag("block", "not_sensed")
# What counts as a ruin, and its name in the list. The game has no names for its structures.
for structure, name in (("office", "Office Ruin"), ("server_room", "Server Room"), ("radio_hut", "Radio Hut"), ("buried_data_centre", "Buried Data Centre"),
                        ("minecraft:mineshaft", "Mineshaft"), ("minecraft:mineshaft_mesa", "Badlands Mineshaft"), ("minecraft:stronghold", "Stronghold"),
                        ("minecraft:trial_chambers", "Trial Chambers"), ("minecraft:ancient_city", "Ancient City"), ("minecraft:trail_ruins", "Trail Ruins")):
    tag("worldgen/structure", "sensed", structure)
    text(f"structure.{structure.replace(':', '.') if ':' in structure else f'{MOD}.{structure}'}", name)

for key, value in {
    "sensor.scan": "Scan", "sensor.stop": "Stop", "sensor.range": "%s chunks, %s qubits", "sensor.range_one": "1 chunk, %s qubits", "sensor.progress": "%s of %s",
    "sensor.open": "Open space", "sensor.blocks": "%s blocks", "sensor.places": "Found: %s", "sensor.spot": "%s %s", "sensor.highest": "Highest at %s, %s, %s", "sensor.middle": "Middle at %s, %s, %s",
    "sensor.gap": "This land was not loaded", "sensor.done_missing": "Done. %s chunks were not loaded",
    "sensor.status.idle": "Ready to scan", "sensor.status.working": "Reading the ground", "sensor.status.done": "Done", "sensor.status.switched_off": "The server has switched this off",
    "sensor.status.no_computer": "Needs a running quantum computer on its network", "sensor.status.no_qubits": "Too few free qubits", "sensor.status.no_power": "Not enough energy yet",
    "sensor.status.lost": "The last map was too large to keep. Scan again",
}.items(): text(f"siliconics.{key}", value)
