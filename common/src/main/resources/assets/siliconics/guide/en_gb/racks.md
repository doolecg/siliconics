---
title: Racks
icon: server_rack
category: network
order: 5
items: server_rack, rack_server, patch_panel, power_strip, battery_backup, fan_unit, rack_lead, fibre_rack_lead
---
A rack has 12 units for servers, switches and storage, in a column two blocks tall.

{scene:rack}

Click a free place with a unit to fit it. Sneak and click with an empty hand to take it out, with everything inside kept.

| Unit | What it does |
|---|---|
| [Rack Server](item:rack_server) | A computer of 2 units |
| [Patch Panel](item:patch_panel) | Lands up to 24 runs |
| [Power Strip](item:power_strip) | Feeds every unit |
| [Battery Backup](item:battery_backup) | Rides out a power cut |
| [Fan Unit](item:fan_unit) | Cools every unit |

## Cables of the room

Each side of the rack has two entries.

- **Orange, low**: power, for the Power Strip.
- **Blue, high**: network, to the sockets at the foot of the back.

## Inside the rack

At the back, click one unit and then the other with a [Rack Lead](item:rack_lead). Join the switch to the sockets at the foot to reach the room. A [Fibre Rack Lead](item:fibre_rack_lead) is faster and needs fibre ports. The [crimper](item:crimper) takes out the newest lead.

For many separate cables, plug them into the back of a patch panel and choose a unit for each on its screen.

{recipe:server_rack}
{recipe:rack_server}
