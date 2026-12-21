---
title: Recipe Files and Autocrafting
icon: recipe_stick
category: crafting
order: 2
items: recipe_stick, recipe_file, pattern_terminal, pattern_wall_terminal, fabricator
---
A recipe file teaches your network how to make something, so that you can order it from a terminal. A pickaxe is a file called iron_pickaxe.rci.

{scene:recipe_files}

1. Lay out the recipe in a [Pattern Terminal](item:pattern_terminal), or use the plus button in JEI. The grid only holds samples and takes nothing from you.
2. Choose where the file goes with the button under Save.
3. Press Save.

| Saved to | What it is for |
|---|---|
| Stick | Fit it in a [Fabricator](item:fabricator) or a [machine card](page:machine_card) |
| Drives | Every fabricator on the network can use it at once |
| Both | A stick and a copy on the drives |

{recipe:pattern_terminal}
{recipe:recipe_stick}
{recipe:fabricator}

For a furnace or another machine, switch to Processing and type the machine group of its [machine card](page:machine_card). A file on the drives goes to the card with that group.

In a processing recipe:
- Right-click a slot with a filled bucket or tank to set its fluid rather than the container. The slot shows the amount.
- Sneak and right-click an input that the machine gives back, such as a programmed circuit or a mould. A gold frame marks it, and a job needs only one, however often the recipe runs.
- An output that comes only now and then is best left out. The card stores it anyway when it comes.
- A recipe taken from JEI keeps the other items its tags allow, and its fluids.

The Recipes page of any terminal lists every file and where it is. A pattern terminal can open a file again to change it. Saving under the same name replaces the old file.

A fabricator holds nine sticks. Empty buckets and other leftovers come back to your storage.

Next, read [Reading a Plan](page:plans) to see how orders work.
