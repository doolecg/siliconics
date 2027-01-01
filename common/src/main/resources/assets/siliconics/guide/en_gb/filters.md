---
title: Filters
icon: list_filter
category: cards
order: 9
items: list_filter, advanced_filter
---
A filter says what a card may move. A card has nine filter slots of its own. A filter item in a module slot adds many more.

| Filter | What it holds |
|---|---|
| [List Filter](item:list_filter) | 27 items. A full bucket stands for its fluid too |
| [Advanced Filter](item:advanced_filter) | 64 lines: items, fluids, tags and mods |

## Set one up

Use the filter in the air, or put it in a card and press **Set up filter**. Click the slot with an item, or type:

| Write | For |
|---|---|
| `iron_ingot` | One item |
| `water` | A fluid |
| `#c:ingots` | A tag: every ingot of every mod |
| `@create` | Everything of one mod |

In Minecraft 1.20.1 these tags start with `forge:` in place of `c:`, as in `#forge:ingots`.

## Allow and Not

Click **Allow** on a line to change it to **Not**. Not always wins.

- `#c:ingots` on Allow and `gold_ingot` on Not: every ingot but gold.
- Only Not lines: everything else passes.

## Where they work
- Up to four fit in an [item](page:item_card), [fluid](page:fluid_card) or [world card](page:world_card). Their lines add up.
- On Stock, each line has the full amount.
- In a [terminal](page:terminals) they choose what the list shows.
- A [Config Stick](page:port_plates) copies them, if you carry blank ones.

{recipe:list_filter}
{recipe:advanced_filter}
