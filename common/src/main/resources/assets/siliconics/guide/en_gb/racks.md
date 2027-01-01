---
title: Racks
icon: server_rack
category: network
order: 5
items: server_rack, rack_server, patch_panel, power_strip, battery_backup, fan_unit, rack_lead, fibre_rack_lead
---
A [Server Rack](item:server_rack) holds a whole base in a column two blocks tall. It has 12 places, called units.

{scene:rack}

1. Place the rack.
2. Click a free place with a [Power Strip](item:power_strip), then with the other units.
3. Run a [Power Cable](item:power_cable) to the orange entry, low on either side.
4. Run a data cable to the blue entry, high on either side.
5. Join the units at the back, as below.

To take a unit out, sneak and click it with an empty hand. Everything inside is kept.

| Unit | Places | What it does |
|---|---|---|
| [Rack Server](item:rack_server) | 2 | A computer. Click it to fit its [parts](page:parts) |
| 4 and 8-Bay [NAS](page:raid) | 2 | Holds drives |
| 12-Bay NAS | 3 | Holds drives |
| 24 or 48-port [switch](page:switches), [router](page:router) | 1 | Joins the units |
| [Patch Panel](item:patch_panel) | 1 | Lands up to 24 cables |
| [Power Strip](item:power_strip) | 1 | Feeds every unit |
| [Battery Backup](item:battery_backup) | 2 | 720,000 FE for a power cut |
| [Fan Unit](item:fan_unit) | 1 | Takes 300 W of heat from every server |

## Join the units

1. Go to the back with a [Rack Lead](item:rack_lead).
2. Click one unit, then the switch.
3. Click the switch, then the sockets at the foot. They lead out to the room.

- A [Fibre Rack Lead](item:fibre_rack_lead) is faster, and needs [fibre ports](page:fibre).
- The [Crimper](item:crimper) takes out the newest lead.
- The Power Strip and Fan Unit need no lead.

For many separate cables, plug them into the back of a patch panel. Choose a unit for each on its screen.

{recipe:server_rack}
{recipe:rack_server}
{recipe:power_strip}
{recipe:rack_lead}
