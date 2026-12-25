# Power bank

The user picked look A of `mockups/power_bank/compare.png`, one level over the whole bank, but as a window in a steel casing, like
Create's tanks. The look is Neon's layout A, `mockups/power_bank/neon_a.png`. Built on 26.4.1 first.

## Why

Battery Banks that touch work as one on a power cable, but each keeps its own charge, shows its own bars and gives other mods only
10,000 FE a tick. The best power card moves 2,000,000. Players know Ender IO's capacitor bank: one store with one gauge.

## Approaches

- **A new block beside the Battery Bank**: two blocks would do the same job.
- **A controller and casing**: more to build and explain, and Ender IO has none.
- **The Battery Bank becomes the multiblock (picked)**: its id, saved charge and items stay, so old worlds keep everything. Tanks
  already work this way (`Pool`): one total, shared out over the blocks before they are saved.

## Size and speed

| | One block holds | In and out, each tick | 3x3x3 | Blocks for one best card |
|---|---|---|---|---|
| Battery Bank | 20,000,000 FE | 20,000 FE (10,000 before) | 540 million, 540,000 | 100 |
| Advanced Battery Bank | 160,000,000 FE | 160,000 FE | 4.32 billion, 4,320,000 | 13 |

- Both grow with every block. The rate is a thousandth of the capacity, as in Ender IO, so a full bank lasts at least 50 seconds.
- Two tiers, because one alone needs 100 blocks for a best card. They do not join, so a wall always shows one level.
- All four figures are server settings. The rate has a new name, `energy.bankBlockFePerTick`, because the old one counted for a whole bank: settings files from before take the new figure by themselves.
- Making an advanced bank from a charged one passes the charge on. That takes a recipe type of our own, `siliconics:upgrade`: the
  game's `crafting_transmute` does the same but shows one chip where four are needed.

## Joining

- Any shape whose blocks touch by a side. A box-only rule would be more work.
- At most 512 blocks (8x8x8), as with tanks. One more can be placed, but stays a store of its own.
- **Joined**: the energy is added up. The limits and redstone settings of the larger bank win. Every block remembers those of the
  bank it was in, and most votes count. A new block has no vote.
- **Broken**: every block owns an equal share, and its item takes that along. If the bank splits, each part keeps its shares.
- **Partly unloaded**: those blocks save their shares. The rest works on with its own, and they join again later.
- **Saved, or read by another mod**: the energy is shared out first, so the data of all blocks adds up. Taking a block away ends the pool.
- **Capacity setting lowered**: a bank keeps what no longer fits, and only drains until it does.
- **Item**: keeps its charge and name, as now, but not the limits and redstone settings.

## Connections and screen

- Every outer side takes power cables, port plates and pipes of other mods, and reaches the whole store.
- Limits count for the whole bank, or more pipes would mean more speed. What a power cable delivers always goes in, because its
  source has already paid.
- What a pipe is promised within one transaction counts for all sides together, or two sides would promise the same energy.
- To the power grid a bank is one source and one consumer. It still never fills from another store.
- Capacitors do not join, because their burst is their purpose. They still share a cable with banks they touch.
- Input and output each run always, with a signal, without one, or never. A signal at any block counts. A comparator reads the level.
- The screen that opens on a click shows the gauge, stored and capacity, FE in and out, time to full or empty, the number of blocks, a field for each
  limit and a redstone button for each. It is the same from every block.

## Pushing

- A bank gives energy to machines that touch it, as Ender IO's does. One block does this for the whole bank, once a tick.
- It keeps a list of outer sides with something that takes energy, and renews it only when a neighbour changes.
- What the output limit leaves after pipes and cables is shared evenly. Another side starts each tick, so none is always last. The
  redstone setting for output stops pushing too.
- **Other banks and capacitors** are left out, of either tier.
- **Cables and port plates** offer no energy store to a neighbour, so nothing goes into them. Power cables take from the bank through
  the grid, and port plates through their cards.
- **Generators**: ours refuses energy. A side through which energy came in during the last 40 ticks gets none, which also covers
  generators, batteries and pipes of other mods that both give and take.
- **Entangled links** are left out, because the far end may be a bank, even this one.

## The window

- **One wall, one window.** On each upright side, a column is the unbroken run of outer faces above and below a block. Columns
  side by side with the same top and bottom form one panel, and each panel has one window.
- An L-shape or a step therefore gives two panels with a window each. A box gives one for each side, and no shape is left over.
- The window lies in the middle of its panel, measured in pixels. With an even width the middle is a seam, and the blocks on both
  sides draw half each.
- A block's part is the window cut to its own 16x16 pixels. It may be nothing, and the block is then plain steel.
- The server works this out when a neighbour changes, for at most 512 blocks, and sends each block its part for its four sides.
  Clients never measure, so a bank at the edge of their view looks right. The rule goes into `core`, where plain tests reach it.
- **Level**: one height for the whole bank, from its lowest pane row to its highest. Every window shows what lies in its own rows,
  so all of them agree, also in an L-shape.

**Cost**

- Steel, frame, dark back and glints belong to the chunk and cost nothing extra each frame. They are rebuilt only when the shape changes.
- Only the level is drawn each frame. Each block with a part of a window draws its own, at most two flat pieces for each side: the
  green and its bright top. One drawer for a whole window would vanish whenever its own block is out of view, and its picture
  could not repeat.
- A block gets the level only when its own rows change, at most every ten ticks. No block state changes, so no chunk is rebuilt.
- The level is drawn up to 192 blocks away instead of the usual 64, or windows would look empty from afar.

## Look

- **Window**: 6, 12, 16, 22 and 26 pixels wide for walls of 1 to 5 blocks, and as high as the panel less four pixels at the top and at
  the foot. At least half of every wall stays steel. `Windows` in `core` is the only place with these sizes.
- **Steel**: a bolted plate for each block with a bevel and some wear, because plain steel looked too flat to the user. The blocks of
  the lowest row have the machines' louvres, except where a window would cut through them. `tools/bank_art.py` draws all of it.
- **Joining**: five 16x16 pictures (alone, beside, above, corner, inside), chosen for each quarter of a face, and a second set for
  top and bottom. The orange line runs along the upper edge.
- **Frame** of one pixel round the window. The advanced tier has an iron edge and frame, and no orange.
- **Depth**: the glass lies one pixel behind the steel, then the level, and the dark back at two and a half. Nothing stands out from the
  block, where plates and cables sit.
- **Glints** are solid pixels, in the upper left corner of each window, and in the lower right one if there is room.
- **Level**: one calm green picture that repeats every 16 pixels both ways, and a bright top. It has no animation.
- The window that opens on a click follows `mockups/windows/power_bank.png`.

## Left out

Sides that only take or give (port plates do that), charging items, Ender IO's display of what goes in and out, a creative bank,
and mixed tiers.

## Tests

- A bank from an old save keeps its charge and joins its neighbours.
- The total stays the same, to the last FE, when blocks are placed, broken, split, joined, unloaded, saved during a transfer and moved.
- The limit holds with several pipes in one tick. A cable's delivery is never lost. The grid counts a bank once.
- 13 advanced blocks feed a best card at 2,000,000 FE a tick.
- 512 blocks join and the 513th stays apart, as do unlike tiers.
- Redstone, comparator, settings after joining, item charge and the upgrade recipe.
- Pushing: a machine beside the bank fills, and the output limit holds for pushing, pipes and cables together. Redstone stops it. Two
  hungry machines get equal shares.
- Pushing never reaches another bank, a capacitor, a link, a Flux Generator or a side that gave energy, and the total stays the same.
- Windows, as plain tests in `core`: one block, even and odd widths, an L-shape, a step, a hole and a ring. The parts of all blocks
  make up each window exactly once, and at least half of every wall is steel.
- Rows at 0, 50 and 100 per cent for a box and an L-shape. No updates while the level stands still, and no change of block state.
- A block added or broken moves the window in every block of that wall.
- In the game, by picture (`tools/shots/bank.txt`): both tiers, all shapes, a bank that fills and its window.
