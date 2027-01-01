---
title: Matter Machines
icon: matter_pellet
category: quantum
order: 4
items: matter_condenser, matter_pellet, scanner, scan_chip, replicator
---
Matter machines turn spare items into ones you want.

{scene:matter}

1. The [Condenser](item:matter_condenser) crushes 256 items into one [Matter Pellet](item:matter_pellet).
2. The [Scanner](item:scanner) uses up 64 of an item to write a [Scan Chip](item:scan_chip).
3. The [Replicator](item:replicator) makes that item from pellets, inside a [clean room](page:clean_room).

Each machine needs a Power Cable. The scan chip is never used up.

| Machine | Uses | Most a tick |
|---|---|---|
| Condenser | 200 FE an item | - |
| Scanner | 500,000 FE a chip | 20,000 FE |
| Replicator | See below | 50,000 FE |

## What one item costs

The colour of its name shows how rare an item is.

| Rarity | Pellets | Power |
|---|---|---|
| Common | 4 | 1,000,000 FE |
| Uncommon | 16 | 4,000,000 FE |
| Rare | 64 | 16,000,000 FE |
| Epic | 256 | 64,000,000 FE |

| Exception | Pellets | Power |
|---|---|---|
| Storage blocks, such as a block of diamond | 9 × the item | 9 × the item |
| Netherite Ingot | 16 | 4,000,000 FE |
| Block of Netherite | 144 | 36,000,000 FE |
| Elytra | 96 | 24,000,000 FE |
| Nether Star | 128 | 32,000,000 FE |
| Beacon | 160 | 40,000,000 FE |

## What cannot be made
- Items with items or custom data in them
- Reactor cells and reactor cores
- Replicators
- 16 PB drives, and lava or cobblestone drives

The **Sides** tab joins a machine to [chests beside it](page:chips). [Modules](page:modules) make it faster or save power.

{recipe:matter_condenser}
{recipe:scanner}
{recipe:scan_chip}
{recipe:replicator}
