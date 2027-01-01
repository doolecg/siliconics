---
title: Machine Card
icon: machine_card
category: cards
order: 6
items: machine_card
---
The machine card lets a machine craft for you. It puts in the ingredients of a job, and collects the results.

1. Run a data cable to the machine. A [port plate](page:port_plates) appears.
2. Fit the card in the plate.
3. Save a Processing recipe on a [recipe stick](page:recipe_sticks), and put the stick in the card.
4. Set the sides of the machine.
5. Order the item at a [terminal](page:plans).

A card holds nine sticks, and nine more for each [Extra Filter Module](page:modules).

## Sides

Click a side of the machine to change its colour. At first it puts in at the top and takes out at the bottom.

| Colour | Meaning |
|---|---|
| Blue | Ingredients go in |
| Orange | Results come out |
| Purple | Both |
| Struck out | Not used |

## Push and pull

| Button | What it does |
|---|---|
| Push in: on | Puts ingredients in |
| Push in: off | Only handles results. Another card must put in |
| Pull out: jobs | Takes only results a job waits for |
| Pull out: all | Takes everything that is finished |
| Pull out: off | The machine must push its results into the plate |

## Groups

Cards with the same **machine group** share their sticks. Work goes to each machine in turn, or to the highest priority.

## Blocking

This says when the next set goes in.

| Button | It waits until |
|---|---|
| No blocking | Never. It sends what fits |
| Block: inputs | None of the ingredients are left in the machine |
| Block: empty | The coloured sides are empty |
| Block: results | The results of the last set are back |
| Block: pulse | A redstone pulse comes. One set for each |

## If a job waits for the machine
- The machine needs its own power.
- Check that the coloured sides take and give items.
- The machine group must match the one in the recipe.

{recipe:machine_card}
