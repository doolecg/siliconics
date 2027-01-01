---
title: CC Tweaked Networks
icon: terminal
category: computers
order: 13
---
With CC: Tweaked installed, its computers can read and use your network.

1. Put a CC computer or wired modem against a Siliconics block with a data port.
2. Use the peripheral type `siliconics_network`.

It may do what the player who placed our block may do. Rights given to a team count while that player is online. Anyone who can use the CC computer can use your network, so keep it safe.

The terminal below is one block that can offer the peripheral.

{scene:terminal_back}

| Limit | Most |
|---|---|
| Calls for each computer | 8 a tick |
| Craft requests waiting | 4 |
| Rows on a page | 64. The first page is 1 |

Use `nil` as the filter to read everything.

## Methods

| Method | Result |
|---|---|
| `getNetwork()` | Network ID and number of devices. The ID can change when cables are joined or split. |
| `listDevices([page])` | Device IDs, kinds and roles. |
| `getLinkLoad([page])` | Data links at this device, with recent load from 0 to 1. |
| `list([filter], [page])` | Indexed storage rows. The filter matches part of a resource ID. |
| `count(name)` | How much of a resource is in the index. |
| `getCapacity()` | Online drive usage and capacity in KB, and the number of indexed resource types. |
| `pushTo(target, name, count)` | Amount sent to the named CC: Tweaked inventory or tank. Requires the Take right. |
| `pullFrom(target, name, count)` | Amount taken from the named CC: Tweaked inventory or tank. Requires the Insert right. |
| `craftable([filter], [page])` | Resources with recipes. |
| `plan(name, count)` | Request ID for a background craft plan. |
| `craft(name, count)` | Request ID for a background plan that starts a job if it can. |
| `jobs([page])` | Current jobs, with IDs, amounts, progress and status. |
| `cancel(id)` | Whether a job with this ID was found and cancelled. |
| `help([method])` | Method names or help for one method. |

## Names
- `minecraft:stone` is an item without extra data.
- `fluid:minecraft:water` is a fluid, and `gas:` starts a gas. Both are counted in mB, and a bucket is 1,000.
- `pushTo` and `pullFrom` move items and fluids only.

Next: [CC Tweaked Events](page:cc_tweaked_events), with an example.
