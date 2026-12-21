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
| Access | Lets the pipes of other mods take from and put into your storage |

Store works with any block that lets other mods reach its items, from a chest to another mod's drawers or crates. What is inside shows in your terminals and can be used for crafting, and the filter limits what goes in. A [fluid card](page:fluid_card) does the same for tanks.

Set a filter of up to nine samples, and choose to allow or deny them. Under More, **Order** says which sample or block comes first: the first one, each in turn, or one at random.

Access turns the face of the plate into a chest that holds your storage. Put a pipe of another mod in the block in front of the plate. The filter limits what the pipe sees and may put in, and without a filter it sees up to 512 kinds. In one tick the pipe gets no more than one run of the card moves, so fit stack modules, and the owner of the plate needs the right to take, or to put, on that network. While a machine card on the same plate takes results in, pipes put into that instead.

A card moves one item a run, or up to 64 with [stack modules](page:modules). A plate on a fast link moves more: 64 more for every 10 Gb, so 640 a run on 100 Gb [fibre](page:fibre). A [power card](page:power_card) has no such limit.

{recipe:item_card}
