# Working with AE2, Refined Storage, Mekanism and framed blocks

24 December 2026. It follows the list in `2026-12-24-pack-compat.md`. The user's choices on the same day are marked **Decided**.

## What we want

A player of FTB Evolution 2 (Minecraft 26.1.2) or All the Mods 10 (1.21.1) can put Siliconics beside the storage and machines they have, and both see the same numbers.

- **Decided:** all four older versions first get everything that 26.4.1 has. Then this list. One set of jars at the end.
- **Decided:** AE2 and Refined Storage networks are used as storage: list, take out, put in, and craft with. Ordering what they can craft is not part of this.
- **Decided:** chemicals are kept in our Fluid Tank and not on drives. The network shows them, moves them and crafts with them.
- **Decided:** the cover takes full blocks only.
- **Decided:** Pipe Connector does not lay our cables. It only has to stay out of our blocks.

Not wanted: a hard need for any of these mods. Each part works only if the other mod is there, and the jar starts without it.

## Which part goes where

| Part | 26.4.1 | 26.3, 26.2 | 26.1.2 | 1.21.1 |
|---|---|---|---|---|
| AE2 | yes | yes | yes | yes |
| Refined Storage | | | yes | yes |
| Blocks with data in the cover | yes | yes | yes | yes |
| Chemicals | | | | yes |

The cover code is the same everywhere. On versions without FramedBlocks it is tested with a block of our own tests.

## AE2 and Refined Storage

### Ways considered

1. **Through the item and fluid interfaces of the loader, as today.** No new code, but on 1.21.1 a slot shows one stack, 512 kinds is the limit, and an ME Interface only gives its nine slots.
2. **Through each mod's own storage interface.** True numbers and whole networks. One small class for each mod and direction. Chosen.
3. **A block of our own that joins both networks.** One more thing to make and explain, for the same result.

### How it works

- **Theirs from ours:** an item or fluid card set to Store or Import, on an ME Interface or a Refined Storage Interface with nothing set in its slots, uses the whole network behind it. No new setting.
- **Ours from theirs:** an ME Storage Bus or a Refined Storage External Storage on a plate with an Access card sees every kind with its true amount, on every version. Rights, filter, VLAN and speed of the card count as before.
- **Rings:** a network never offers on to AE2 or Refined Storage what it holds in one of those. So two networks that each read the other do not count anything twice. Pipes still get everything.
- Things we have no name for, such as the chemicals of an addon, are left out.
- The other mod may throw. The card then stops with the fault it has today for that, and the rest goes on.

## Chemicals (1.21.1)

- A Fluid Tank holds one fluid or one chemical. Tanks with the same join up as before. Radioactive chemicals are refused, because breaking a tank would have to spill them.
- Mekanism's tubes and machines meet the tank by Mekanism's own interface.
- The **Fluid Card** moves chemicals as well as fluids, at the same speed. No new card.
- The terminal shows a chemical with its colour and name, in buckets, beside fluids. Filters take its name.
- The machine card gives chemicals to a machine together with the items and fluids of a recipe. JEI fills them into the pattern terminal.
- Drives never take a chemical. With no tank that has room, a craft or import that makes one waits and says so.

## Blocks with data in the cover

- The frame takes a full block that keeps its look in a block entity, together with that look. It is drawn as that mod draws it.
- FramedBlocks and Ender IO keep the look on the item. A Create or Copycats+ block carries none, so it goes in empty and takes its material with a second click.
- Taking it out gives back the item with its look, and the material.
- Refused as before: blocks that are not full, and blocks that hold things, such as chests and machines. Only blocks of the tag `siliconics:cover_with_data` are taken. Packs can add to it.

## Nodeworks

It puts into the target first and takes from the source after. If the source then gives less than it showed, the difference is doubled. A test on 26.1.2 with its jar decides whether this happens between two Access plates of one busy network. If so, what an Access plate showed in a tick can still be taken in that tick, and the speed is paid back in the next ones.

## How it is checked

- Game tests with the real mods on 26.1.2 and 1.21.1, for each row of the table: numbers in both terminals, put in, take out, ring, restart.
- The full suites with and without the other mods on all five versions.
- Pictures of a framed cube, a copycat and a painted block in the frame, and of a tank with a chemical.
- Pipe Connector on 26.1.2: a path into a rack is refused and nothing is dug.
