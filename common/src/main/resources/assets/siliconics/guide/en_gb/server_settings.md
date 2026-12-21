---
title: Settings for Server Owners
icon: config_stick
category: world
order: 3
---
Server settings live in config/siliconics-synced.toml and are sent to players when they join. The table lists the ones most often changed and their standard values; every setting is explained in the file itself. Personal settings, including sound and terminal preferences, live in config/siliconics-client.toml.

Drive failure can be OFF, RECOVERABLE or PERMANENT. Hacking starts off. Changes to items per Gb, the simulation figures and drive rules take effect when NeoForge reloads the config.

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
