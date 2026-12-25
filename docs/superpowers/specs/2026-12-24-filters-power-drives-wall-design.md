# Filters, power limits, petabyte drives and the cable wall

Approved by the user in chat on 2026-12-24, with 2,000,000 FE per tick, a 16 PB drive and a frame round the cables as changes.
For 26.4.1 first. The other lines follow once the user has approved it in the game.

## Why

Cards filter by nine samples each and know no tags or mods, power cards have no limit a player can read, the largest drive ends
far below what big packs store, and a cable can only be hidden after it is laid. The numbers follow what players know from AE2,
ExtendedAE, FTB Evolution 2 (1.13.2) and ATM10.

## Approaches

- **Filters**: more slots in the plate window, or a filter as an item. The item wins: it can be copied, shared by up to four per
  card and by terminals, and the plate window keeps its size.
- **Power**: a free limit per server, or AE2's steps. The steps win, because players know them; the top is a server setting.
- **Wall**: a new block, or more use of the block that holds cables. The second wins, because only that block can hold cables.

## Filters

| Item | Holds | Rule |
|---|---|---|
| List Filter | 27 samples | Only these or all but these. Kind only |
| Advanced Filter | 64 lines: an item, a fluid, `#tag` or `@mod` | Each line is Allow or Not. Not wins. Without an Allow line everything passes that no Not line names. Kind only |

- Both go in the module slots of item, fluid and world cards, and in the filter slots of a terminal.
- A card lets a thing through if one of its samples or one of its filters does. Its own "All but these" then turns that round.
- An empty filter does nothing, so a card with only empty filters lets everything through.
- Stock and a filter: every line counts on its own, and a tag or mod line keeps its amount of all its things together.
- The window of the Advanced Filter: a slot for an example, a text field and a list of what the example offers (itself, its tags, its mod).
- Use it in the hand to open it. In a plate, a button beside the modules opens it.
- A filter is sorted into sets once. Tags are asked at the thing itself, so a reload of the data packs needs nothing.

## Power

A card moves its limit every tick while it has work.

| Modules (speed or stack) | 0 | 1 | 2 | 3 | 4 |
|---|---|---|---|---|---|
| Power Card | 1,600 | 12,800 | 51,200 | 102,400 | 153,600 |
| Advanced Power Card | 20,833 | 166,666 | 666,666 | 1,333,333 | 2,000,000 |

- The steps are AE2's 1, 8, 32, 64 and 96. The two figures for four modules are server settings.
- Item and fluid cards have the same steps for each run: 1, 8, 32, 64 and 96 items, or 125 mB for each of those, every 5 ticks. The
  user asked for AE2's speeds. Speed and stack modules count alike. A world card and a machine card still run more often with speed modules.
- The card shows its limit in its tooltip and in the plate window.
- 20,000 FE take as much of a link as one item, so Cat5e carries 320,000 FE a tick and Cat6a 3,200,000. A plate takes no fibre, so
  Cat6a has to carry all that the best card moves. It was 1,000.
- One move costs the CPU one operation, however much energy it is. Before it was one for every 1,000 FE.
- A card on Import that feeds a power cable keeps to its limit too. It had none. A world port gives what its card allows.
- `cards.fePerMove` goes, as it no longer means anything.

## Drives

256 TB, 1 PB, 4 PB and 16 PB Quantum Drives, each made from the one before in the lithography machine. They need the quantum
computer like the 64 TB one. One plain item is 1 MB, so 16 PB holds 16 billion of them.

## Cable wall

The Cable Cover becomes a block. Its name and its use on a laid cable stay.

- Placed like any block, it is a steel frame. Click it with a full block to disguise it, with another to change it. The old one comes back.
- The disguise is placed as by hand, so logs keep their direction. Blocks with contents are refused.
- Cables go through it before and after it is disguised. It stays when the last cable leaves.
- Where cables come out of a disguised block they pass a small steel frame, as large as the bundle needs.
- Glass and other see-through blocks show the cables inside.
- Disguised as clean room wall it counts as one.
- The crimper takes off the disguise first and the frame second. Breaking it gives back everything.

## Not part of this

Faster item cards (asked, not answered), and the new dish, which is approved from its own pictures.
