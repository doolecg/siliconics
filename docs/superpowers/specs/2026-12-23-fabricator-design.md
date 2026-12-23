# Fabricators that do the work, and the Memory Reader

Date: 2026-12-23. For `port/26.4.1` first, then the other ports by hand copy after approval.

## What and why

Until now a fabricator held nine recipe sticks and crafted nothing itself: a craft job made every crafting step at once, and
one fabricator was as good as ten. It should work like the Molecular Assembler of Applied Energistics 2: a machine that does
the crafting, that you can watch, and that you build more of.

- **Fabricator.** Crafts one recipe at a time. More fabricators craft more recipes side by side. Speed modules make one faster.
- **Memory Reader.** A new block. It takes nine recipe sticks and installs their recipes on the drives of the network, where
  every fabricator and machine card uses them.
- **Quick slot.** One stick in a fabricator, an amount and Start, to make something without installing its recipe.

## Decided by the user

| Question | Answer |
|---|---|
| More fabricators | More recipes at the same time. Speed comes from speed modules in the fabricator. |
| Saving to the network from the pattern terminal | Stays as it is. The reader is one more way. |
| Where installed recipes are kept | On the drives of the network, as recipe files, as now. |
| The stick after installing | You get it back, with its recipe on it. |
| Animation | The movement stays. A bright welding laser, only while it works. |
| Look | Mock-ups by Neon with Nano Banana 3, then built in the style of the other blocks and windows. |

## Approaches to the work of a fabricator

1. **The job owns the batch, the fabricator only gives time (chosen).** A job reserves the ingredients of a batch, notes which
   fabricator works on it, and turns ingredients into results when the time is over. Nothing is ever inside the block. If the
   block breaks, unloads or loses its cable, the job takes the batch back and gives it to another fabricator. A saved world
   holds the batch as not yet begun.
2. *The fabricator holds the items*, like a furnace on a machine card. Every way to lose a block then needs its own rescue, and
   a job could wait for results that never come.
3. *Animation only.* Jobs craft at once, as now, and the block plays a film. More fabricators and speed modules would do nothing.

## How it works

**Batch.** One batch is one recipe, once, or as often as the graphics cards of the network allow (as now). It takes
10 ticks. With 1, 2, 3 or 4 speed modules it takes 7, 5, 3 or 2. The server setting `crafting.fabricatorTicks` changes the 10;
0 crafts at once, as before this change.

**Sharing.** Each batch still costs 20 CPU operations, so a slow computer limits many fabricators. Free fabricators are shared
between the jobs that can use them, and the job that waited longest goes first. A job that has work but finds every fabricator
busy shows "All fabricators are busy". A plan shows its time from both CPU and fabricators.

**Quick slot.** Start plans with the installed recipes and the one on the stick, on a computer thread as terminals do. If
something is missing, the window lists it and nothing starts. Otherwise it is an ordinary job, shown and cancelled in every jobs
list. It goes to the fabricator where it was started first, and to others if there is more to do. The slot takes crafting
recipes only; a stick with a machine recipe belongs in a Memory Reader. Start and the stick need the right to craft, and changing
the modules needs the right to manage.

**Memory Reader.** Nine slots and Install. For each stick: "installed", "new", or "no room". A recipe already on the drives is
left alone. A different recipe under the same file name gets a number, so that installing never replaces a recipe. The right
side lists what is installed, with a search field and a button to remove. Installing needs the rights to insert and to craft,
and removing those to take and to craft, as in the pattern terminal. Slots keep the sticks when the window closes.

**Old worlds.** A fabricator loaded with sticks in it installs them by itself and puts the sticks into storage. A stick that
finds no room stays, still offers its recipe as before, and is tried again. Breaking the block drops it.

## What the player sees

- **Block.** The arm moves and welds while a batch is in work, with the item growing under it. Otherwise it parks at the back.
  A machine that works in short bursts does not flicker: it stops one second after the last batch.
- **Fabricator window.** "Current" screen: ingredients, weld head, result, name, order, progress. Beside it four module slots.
  Below it the quick slot with amount and Start.
- **Memory Reader window.** Sticks with a light each, Install, and the installed recipes.

## Left out

No power use for fabricators, as now. No own memory for recipes apart from the drives. No automatic stick feeding by hoppers.

## Checks

Core tests: a batch takes its time, two fabricators work side by side, a lost fabricator gives its batch back, cancel and reload
lose nothing, jobs share. Game tests: an order through a fabricator with and without modules, the quick slot with enough and with
too little, installing, name clashes, a full drive, an old fabricator with sticks. Then the pictures of both windows and blocks.
