---
title: Card Settings
icon: config_stick
category: cards
order: 1
---
This page explains the buttons of a card. Click a [port plate](page:port_plates) with an empty hand to see them. You can also use a card in the air to set it up first.

## First page

| Setting | What it does |
|---|---|
| Mode | What the card does, such as Import or Export |
| Filter slots | Samples of what may move. Empty means everything |
| Only these, All but these | Lets the samples through, or keeps them out |
| Kind only | Ignores damage and names. Needs a [Fuzzy Module](item:fuzzy_module) |
| Amount | For Stock and Sense |
| Channel | A colour. Cards only work with cards of the same [channel](page:vlans), or with All |
| Priority | From -99 to 99. The highest goes first |

## More

| Setting | What it does |
|---|---|
| Redstone | Ignored, Runs with signal or Stops with signal |
| Order | **First one** stays with the first sample or block. **In turn** goes round them. **Random** picks by chance |
| Block side | The side of the block to use. A furnace takes ore at the top and fuel at a side, and gives out at the bottom |
| Modules | Four slots for [modules](page:modules) and [filters](page:filters) |
| Name for jobs | Lets a [job](page:tasks) use this block |

## Why a card moves nothing

| The plate says | What to do |
|---|---|
| Nothing to move | The source is empty. Check the block side |
| Its filter lets nothing through | Change the samples, or turn round the rule |
| The target is full | Make room, or try another block side |
| The cable between is full | Use a faster [cable](page:cables) |
| No cable joins the two | Join them, and check the channel of both |
| No block it can use | The block has no room for this kind on that side |
| The owner may not do this here | The owner of the plate needs the [right](page:router) |
| No energy to take, or no room | Check the power in both blocks |
| The network is too slow | See [Why Is It Slow](page:slow) |
| Held off by its redstone setting | Change Redstone, or the signal |

{picture:item/item_card 32x32}
