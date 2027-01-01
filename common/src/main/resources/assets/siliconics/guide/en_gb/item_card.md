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
| Stock | Keeps a set amount in the block, and takes out what is over |
| Store | Adds the block to your storage |
| Sense | Gives redstone from a set amount up |
| Access | Opens your storage to [pipes of other mods](page:card_access) |

## Speed

A busy card runs four times a second. Speed and stack [modules](page:modules) both raise what it moves.

| Modules | Items a run | Items a second |
|---|---|---|
| none | 1 | 4 |
| 1 | 8 | 32 |
| 2 | 32 | 128 |
| 3 | 64 | 256 |
| 4 | 96 | 384 |

A slow drive, cable or computer can hold it back.

## Filter

Put up to nine samples in the slots. A [filter item](page:filters) adds more, with tags and mods. Stock needs at least one sample.

## Store

- It works with chests, drawers and crates of any mod.
- Their items show in your terminals, and can be crafted with.
- The filter limits what goes in.
- **Fill first** and **Empty first** say which [storage](page:storage) is used first.
- An Interface of AE2 or Refined Storage with nothing set in it adds its whole network.

If it does not work, see [Card Settings](page:card_settings).

{recipe:item_card}
