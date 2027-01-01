---
title: Settings for Server Owners
icon: config_stick
category: world
order: 3
---
Almost every number in this guide can be changed by the owner of the server. The file is `siliconics-server.toml`, and it explains each setting.

- It is in the folder `config`. In Minecraft 1.20.1 look in `serverconfig`, in the folder of the world.
- Players get the settings of the server when they join.
- Your own settings, such as sound, are in `config/siliconics-client.toml`.

{picture:item/config_stick 32x32}

## Most often changed

| Setting | Standard | What it does |
|---|---|---|
| storage.driveFailure | RECOVERABLE | OFF: drives never fail. PERMANENT: a failed drive loses its items |
| security.hacking | false | Allows [hacking](page:security) |
| security.protectBlocks | true | Only those with the right may break cables and machines |
| security.operatorsMayManage | true | Operators may change the rights of any network |
| terminal.needsComputer | true | Terminals need a running computer |
| guide.giveOnJoin | false | New players get this book |
| computer.operationsPerJob | 40 | CPU work a craft job uses each tick |
| quantum.startFe | 2000000 | FE to start a quantum computer |

## Speed and server load

| Setting | Standard | What it does |
|---|---|---|
| network.itemsPerGb | 16 | Items a tick for each Gb of a cable |
| network.tickBudgetMs | 2 | Most time one network may take in a tick, in milliseconds |
| network.totalBudgetMs | 20 | Most time for all networks together |
| radio.relaysPerPlayer | 4 | Relays that keep chunks loaded, for each player |
| tunnel.keepLoaded, pocket.keepLoaded, portable.remoteKeepLoaded | true | Keep the chunks round that machine loaded |

See also [Commands for Operators](page:server_commands).

## Travel, pads and the sensor

| Setting | Standard | What it does |
|---|---|---|
| link.maxDistance | 0 | Most blocks for entangled links and jump pads. 0 is no limit |
| link.otherDimensions | true | Lets both reach other dimensions |
| jump.on | true | Turns jump pads on |
| pad.mostMobs | 32 | Mobs alive for each loader. 0 turns mob pads off |
| sensor.mostChunks | 8 | Range of the sensor. 0 turns it off |
| sensor.openSpace | true | Shows open space, also rooms that players dug. Turn it off to keep bases hidden |

## Messages

| Setting | Standard | What it does |
|---|---|---|
| comms.mode | EVERYONE | OPERATORS: only they can send. OFF: no messages at all |
| comms.log | false | Writes all messages to a log. Players are told |

## For data packs

| Tag | What it does |
|---|---|
| siliconics:not_on_pad | Mobs that no pad makes |
| siliconics:grows_on_pad | Plants that a growth pad speeds up |
| siliconics:not_sensed | Blocks the sensor never shows |
| siliconics:not_makeable | Items the replicator cannot make |
| siliconics:not_linkable | Blocks no entangled link may bind to |
| siliconics:not_storable | Blocks that cannot go on a world disk |
