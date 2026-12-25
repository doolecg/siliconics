"""Generated guide pages with settings and quantum-tier figures."""

SERVER_SETTINGS = """---
title: Settings for Server Owners
icon: config_stick
category: world
order: 3
---
Server settings live in config/siliconics-synced.toml and are sent to players when they join. The table lists the ones most often changed and their standard values; every setting is explained in the file itself. Your own settings, such as sound, live in config/siliconics-client.toml.

Drive failure can be OFF, RECOVERABLE or PERMANENT. Hacking starts off. Changes to items per Gb, the simulation figures and drive rules take effect when NeoForge reloads the config.

The settings link.maxDistance and link.otherDimensions hold for [jump pads](page:jump_pads) as well as for entangled links, and jump.on switches jump pads off. The setting pad.mostMobs limits how many mobs of one loader are alive at a time. 0 turns [mob pads](page:pads) off. The entity tag siliconics:not_on_pad names the mobs that nobody can make, and the block tag siliconics:grows_on_pad what a growth pad speeds up.

A [Quantum Sensor](item:quantum_sensor) also shows rooms that players dug. Turn sensor.openSpace off where bases are meant to stay hidden. Blocks in the tag siliconics:not_sensed never show, and sensor.mostChunks 0 turns the sensor off.

[Messages](page:messages) tells how to limit or turn off comms.

{table}
"""

PAGES = {
    "plans": """---
title: Reading a Plan and Jobs
icon: job_monitor
category: crafting
order: 4
items: job_monitor
---
A running [quantum computer](page:quantum_computer) searches for the lowest-cost route through your recipes. Every free qubit also adds 40 operations a tick to running craft jobs, with no limit on the bonus from qubits.

Click an item marked Craft in a terminal and pick an amount. You get a plan before anything is used.

| Column | What it means |
|---|---|
| Available | Already in storage |
| To craft | Will be made for you |
| Missing | You need to get more |

You can start when nothing is missing. Weak hardware slows the job, and so do too few [fabricators](page:fabricators). The plan shows about how long it takes with those you have.

The [Job Monitor](item:job_monitor), or the Jobs button in a terminal, shows every running job. You can watch its progress or cancel it. A slow job names the part that is short.

A job uses 40 operations a tick at full speed. A dual-core computer runs one such job at a time, and more jobs share the speed. Spare CPU time can speed jobs up to eight times. A quantum computer plans at once when the recipe book has at most 256 different results. Larger books are planned in the background.

A circuit or a mould that a recipe gives back after each run is needed only once, however often the recipe runs.

{recipe:job_monitor}
""",
    "quantum_computer": """---
title: Quantum computer
icon: quantum_casing
category: quantum
order: 2
items: quantum_casing, quantum_glass, quantum_port
---
A running quantum computer finds the lowest-cost route through your recipes. Every free qubit adds 40 operations a tick to craft jobs, with no limit on the bonus from qubits. It also holds [64 TB quantum drives](page:quantum_drives) and runs [stored worlds](page:pocket_worlds). Running worlds use qubits that would otherwise help with crafting.

Build a shell 3 blocks wide, 3 deep and 5 tall around a [cryostat](page:cryostat). It stands in a [clean room](page:clean_room) that is at least 7 blocks tall on the outside.

- Lay a floor of 3 × 3.
- Stand the cryostat in the middle of it, with a [Capacitor](item:capacitor) on top.
- Close in all sides and the top with [Quantum Casing](item:quantum_casing) or [Quantum Glass](item:quantum_glass).
- Put at least one [Quantum Port](item:quantum_port) anywhere in the shell.

The seams light up once it is whole. If they stay dark, click the shell and it names the block that is missing.

Data cables and one heavy cable for each side plug into a port. A thin power cable does not fit. Put the QPU and the drives in through the screen, which any part of the shell opens.

It only cools inside the clean room and with water as its coolant. It uses two buckets to get cold, then about one every 17 minutes. Click the shell with a water bucket, pipe water into a port, or store it on the network and the tank fills itself.

When it is cold it takes 2,000,000 FE from the capacitor in one burst and starts, which doubles the qubits of its QPU. A break in the cooling stops it, and the next start costs the same again.

[Pads](page:pads), [jump pads](page:jump_pads), [Quantum Sensors](page:quantum_sensor) and [Portable Terminals](page:wifi) out of range hold qubits while they work. Point at the qubit count in the screen to see who holds them. Worlds come first, and one qubit always stays free.

{recipe:quantum_casing}
{recipe:quantum_glass}
{recipe:quantum_port}
""",
}
