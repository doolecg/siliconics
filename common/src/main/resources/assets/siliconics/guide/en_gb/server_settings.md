---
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

| Setting | Default | What it changes |
|---|---|---|
| computer.operationsPerJob | 40.0 | Operations per craft job |
| network.itemsPerGb | 16.0 | Items per Gb |
| network.tickBudgetMs | 2.0 | Time budget per network |
| network.totalBudgetMs | 20.0 | Time budget for all networks |
| quantum.startFe | 2000000 | Starting burst |
| security.hacking | false | Allow break-ins |
| storage.driveFailure | RECOVERABLE | Drive failure |
| terminal.needsComputer | true | Terminals need a computer |
