---
title: Chips and Lithography
icon: chip_basic
category: start
order: 3
items: raw_silicon, silicon, wafer, chip_basic, chip_advanced, chip_elite, chip_quantum, network_chip, mask_basic, mask_advanced, mask_elite, mask_quantum, lithography
---
Chips go into computer parts, cards and machines. The [Lithography Machine](item:lithography) prints them.

{scene:lithography}

1. Craft [Raw Silicon](item:raw_silicon) from quartz and sand or coal.
2. Smelt it into [Silicon](item:silicon).
3. Craft three silicon into two [Wafers](item:wafer).
4. Put a wafer, the material and the mask in the machine.
5. Give it power. One Flux Generator is enough.

| Chip | Material | Mask | Time | Power |
|---|---|---|---|---|
| [Basic](item:chip_basic) | Redstone | [Basic](item:mask_basic) | 10 s | 4,000 FE |
| [Network](item:network_chip) | Copper Ingot | Basic | 10 s | 4,000 FE |
| [Advanced](item:chip_advanced) | Gold Ingot | [Advanced](item:mask_advanced) | 20 s | 8,000 FE |
| [Elite](item:chip_elite), makes 4 | Netherite Scrap | [Elite](item:mask_elite) | 40 s | 24,000 FE |
| [Quantum](item:chip_quantum) | Popped Chorus Fruit | [Quantum](item:mask_quantum) | 80 s | 64,000 FE |

A mask is never used up. Each finer mask is made from the one before.

## Let it run by itself

Hoppers and pipes work on every side. Or open the **Sides** tab to use the chests beside it. Click a side to change it:

| Side | What it does |
|---|---|
| None | Nothing by itself |
| In | Takes what it needs from that block |
| Out | Puts chips into that block |
| In and out | Both |

[Modules](page:modules) make it faster or save power.

## If it does not work

| Problem | What to do |
|---|---|
| Nothing starts | Check that material and mask match the table |
| Needs a clean room | Quantum parts are only made in a [clean room](page:clean_room) |
| Take out the results | The result slot is full |

{recipe:lithography}
{recipe:mask_basic}
{recipe:raw_silicon}
{recipe:wafer}
