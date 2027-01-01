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
| Access | Opens your storage to pipes of other mods |

## Speed

A busy card runs every 5 ticks. Speed and stack [modules](page:modules) both raise what it moves, by the same steps as in AE2.

| Modules | Items a run | Items a second |
|---|---|---|
| none | 1 | 4 |
| 1 | 8 | 32 |
| 2 | 32 | 128 |
| 3 | 64 | 256 |
| 4 | 96 | 384 |

A slow drive or cable can hold it back.

## Filter

Put up to nine samples in the slots, and allow or deny them. A [filter item](page:filters) adds more, with tags and mods. **Order**, under More, says which comes first: the first one, each in turn, or one at random.

## Store

Store works with chests, drawers and crates of any mod. Their items show in your terminals and can be crafted with. The filter limits what goes in.

An Interface of AE2 or Refined Storage with nothing set in it adds its whole network.

## Access

Put a pipe in front of the plate, and it meets your storage as a chest.

- The filter limits what the pipe sees and puts in. Without one it sees 512 kinds.
- A Storage Bus of AE2 or an External Storage of Refined Storage sees every kind on your drives and in your chests.
- AE2 and Refined Storage do not see each other's items through it.
- In one tick it gets what one run of the card moves.
- A Packager of Create sees every kind and amount, and moves whole packages.
- The owner of the plate needs the right to take or put.
- With a machine card on the same plate, pipes put into the machine card.

{recipe:item_card}
