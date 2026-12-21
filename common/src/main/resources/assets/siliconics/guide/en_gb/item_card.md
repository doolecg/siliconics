---
title: Item Card
icon: item_card
category: cards
order: 2
items: item_card
---
The item card moves items between a block and your network.

{scene:cards}

| Mode | What it does |
|---|---|
| Import | Takes from the block |
| Export | Sends into the block |
| Stock | Keeps a set amount in the block |
| Store | Adds the block to your storage |
| Sense | Gives redstone past an amount |

Store works with any block that lets other mods reach its items, from a chest to another mod's drawers or crates. What is inside shows in your terminals and can be used for crafting, and the filter limits what goes in. A [fluid card](page:fluid_card) does the same for tanks.

Set a filter of up to nine samples, and choose to allow or deny them. Under More, **Order** says which sample or block comes first: the first one, each in turn, or one at random.

A card moves one item a run, or up to 64 with [stack modules](page:modules). A plate on a fast link moves more: 64 more for every 10 Gb, so 640 a run on 100 Gb [fibre](page:fibre). A [power card](page:power_card) has no such limit.

{recipe:item_card}
