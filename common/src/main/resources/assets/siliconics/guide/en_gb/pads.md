---
title: Pads
icon: ore_disk
category: quantum
order: 7
items: ore_disk, fluid_disk, growth_disk, mob_disk
---
A pad makes ore, fluid or mobs for you, or helps plants to grow. The disk in the [World Loader](item:world_loader) decides which.

1. Lay a rectangle of [Quantum Plates](item:quantum_plate) with a loader beside it.
2. Run a power cable to it, and a data cable to the network of a running [quantum computer](page:quantum_computer).
3. Put a disk in the loader. Set its qubits with plus and minus, up to 128.

| Disk | Makes | Cost |
|---|---|---|
| [Ore Disk](item:ore_disk) | Ores, also of other mods | 20,000 FE a block |
| [Fluid Disk](item:fluid_disk) | Water or lava | 10,000 FE a bucket |
| [Growth Disk](item:growth_disk) | Faster plants | 1,000 FE for each extra turn of a plant |
| [Mob Disk](item:mob_disk) | Mobs | 2,000 FE for each point of health |

## Ore
- Mine the ores, and the next come after 10 seconds or more. The whole pad is paid at once.
- For more of one ore, use the disk on it first. Every 16 qubits then add its usual share once more.
- Sneak and use the disk in the air to clear it.

## Fluid
- Use the disk on a spring of water or lava first.
- Close in the pad with solid blocks, one high.

## Plants
- Lay soil on the plates and plant on it, up to 16 blocks high.
- Every 8 qubits add the usual speed once more, so 64 grow 9 times as fast.
- Plants still need light, water and room.

## Mobs
- Use the disk on a mob first. Bosses, the warden and villagers cannot be chosen.
- Every 10 seconds the pad makes one mob for each 16 qubits.
- It stops while 32 of them are alive, and does not kill them.
- Nobody has to be near, and it may be light. Water mobs need water.

## Let it run by itself

Run a cable over the pad. Put a [Port Plate](item:port_plate) over each block, with a [World Card](page:world_card) on Break in it.

To hide it all, build it on a larger pad and store that as a [world](page:pocket_worlds), with a [world port](page:world_ports) set to Cables.

If nothing happens, open the loader. It says what is missing.

{recipe:ore_disk}
{recipe:fluid_disk}
{recipe:growth_disk}
{recipe:mob_disk}
