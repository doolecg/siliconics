---
title: Terminals
icon: terminal
category: crafting
order: 1
items: terminal, crafting_terminal, wall_terminal, crafting_wall_terminal, view_filter_card, unknown_item
---
A terminal shows everything your network holds. Here you store items and take them out.

{scene:terminal_back}

1. Place it with a free block behind it. Its port is at the back.
2. Run [Cat5e Cable](item:cat5e_cable) from there to a running computer. It needs no other power.

| Terminal | What it adds |
|---|---|
| [Terminal](item:terminal) | Stores, takes and orders |
| [Crafting Terminal](item:crafting_terminal) | A crafting grid that refills itself |
| [Pattern Terminal](page:recipe_sticks) | Teaches recipes to the network |
| [Wall Terminal](item:wall_terminal) | A flat screen for a cable block |
| [Portable Terminal](page:wifi) | Works by Wi-Fi |

Craft a terminal by itself to make it a wall terminal, and back again.

## Clicks

| Click | What happens |
|---|---|
| Left | Takes a stack |
| Right | Takes half a stack |
| Shift | Moves it to your inventory |
| On an item marked Craft | [Orders it](page:plans) |

With an item in hand, click the list to store it. Shift-click stores from your inventory. A full bucket puts in its fluid.

## Search

| Type | Finds |
|---|---|
| iron | Names |
| @create | Mods |
| #ingots | Tags, which are groups of items |
| $fire | Words in the tooltip |

Several words must all match.

## Buttons at the side
- Sort by name, count or mod, and turn the order round
- Show all, only what is stored, or only what can be crafted
- Change the height of the list
- Link the search box to JEI or EMI

Point at an item to see where it is stored. The four lights show drives, network, memory and RAID.

## Show only some items

Put a [View Filter Card](item:view_filter_card) in the terminal. Use the card in the air first to choose up to 18 items. A [filter](page:filters) works too.

Items of a removed mod show as [Unknown Items](item:unknown_item). They come back with the mod.

{recipe:terminal}
{recipe:crafting_terminal}
{recipe:view_filter_card}
