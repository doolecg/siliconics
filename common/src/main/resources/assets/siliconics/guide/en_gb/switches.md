---
title: Switches
icon: switch_8
category: network
order: 1
items: switch_8, switch_24, switch_48, power_injector, repeater
---
A switch joins many machines into one network. A computer has only one port, so this is the next thing to build.

{scene:switching}

1. Place the switch and give it a [Power Cable](item:power_cable). Data cable alone does not run it.
2. Run a data cable from each machine to the switch.

| Switch | Ports | Draws |
|---|---|---|
| [8-port](item:switch_8) | 8 at 1 Gb | 5 W |
| [24-port](item:switch_24) | 24 at 10 Gb and 2 fibre | 30 W |
| [48-port](item:switch_48) | 48 at 10 Gb and 6 fibre, [rack](page:racks) only | 60 W |

- A run is as fast as its slowest part.
- Two runs between the same devices add up.
- Loops are safe. If one path is cut, the other takes over.
- Click a switch to name its ports and to set [VLANs](page:vlans). The 8-port has no such settings.

{recipe:switch_8}
{recipe:switch_24}

## Longer runs and more power

| Block | What it does |
|---|---|
| [Repeater](item:repeater) | Starts the 100 block limit again |
| [Power Injector](item:power_injector) | Adds 60 W to a copper data cable. It needs a Power Cable |

{recipe:repeater}
{recipe:power_injector}
