---
title: Power Card
icon: power_card
category: cards
order: 4
items: power_card, advanced_power_card
---
Power cards send FE from one block to another over a data cable. Use them in pairs.

1. Put a card on **Import** at the block that gives power.
2. Put a card on **Export** at the block that needs it.

| Mode | What it does |
|---|---|
| Import | Offers the power of this block to other cards |
| Export | Fills this block |
| Stock | Keeps a set amount in this block |
| Sense | Gives redstone from a set amount up |

## Speed

Speed and stack modules both raise the limit for each tick:

| Modules | [Power Card](item:power_card) | [Advanced Power Card](item:advanced_power_card) |
|---|---|---|
| none | 1,600 FE | 20,833 FE |
| 1 | 12,800 FE | 166,666 FE |
| 2 | 51,200 FE | 666,666 FE |
| 3 | 102,400 FE | 1,333,333 FE |
| 4 | 153,600 FE | 2,000,000 FE |

- Between two cards the lower limit counts.
- Cat5e carries 320,000 FE a tick and Cat6a 3,200,000 FE, less what else is on it.
- Without a computer, cards work at a tenth of their speed.

## More uses of Import
- It also feeds a [Power Cable](item:power_cable) at the same plate.
- Pipes of other mods can push FE into the plate.

In a [world port](page:world_ports) the card powers the block that the port is on.

{recipe:power_card}
{recipe:advanced_power_card}
