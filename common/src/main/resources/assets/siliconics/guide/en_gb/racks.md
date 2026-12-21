---
title: Racks
icon: server_rack
category: network
order: 5
items: server_rack, rack_server, patch_panel, power_strip, battery_backup, fan_unit, rack_lead, fibre_rack_lead
---
A rack packs servers, switches and storage into one column two blocks tall. It has 12 units.

{scene:rack}

Click a free place with a unit in hand to fit it. Sneak and click with an empty hand to take it out, with everything inside kept.

| Unit | What it does |
|---|---|
| [Rack Server](item:rack_server) | A computer of 2 units |
| [Patch Panel](item:patch_panel) | Lands up to 24 runs |
| [Power Strip](item:power_strip) | Feeds every unit |
| [Battery Backup](item:battery_backup) | Rides out a power cut |
| [Fan Unit](item:fan_unit) | Cools every unit |

## Cables

Two entries on each side of the rack take the cables of the room.

- Orange, low: power. It feeds the [Power Strip](item:power_strip), which feeds every unit.
- Blue, high: network. It leads to the row of sockets at the foot of the back.

Inside the rack, use a [Rack Lead](item:rack_lead). Go to the back, click one unit and then the other. To let the rack out to the room, join its switch to the sockets at the foot.

The [crimper](item:crimper) takes out the newest lead of the unit you click. A [Fibre Rack Lead](item:fibre_rack_lead) is faster and needs fibre ports.

The patch panel is for many separate cables from the room. They plug straight into its back, and you choose the unit for each port on its screen.

{recipe:server_rack}
{recipe:rack_server}
