---
title: Putting a world to work
icon: world_socket
category: quantum
order: 6
items: world_socket
---
A [World Port](item:world_socket) is a plate that joins a [stored world](page:pocket_worlds) to the network of the computer that runs it. Place it on a block, then click it to give it a name and choose what it does.

| Setting | What it does |
|---|---|
| Input, blue | Puts things from storage into the block it is on |
| Output, orange | Stores what the block it is on gives out |
| Cables | Joins data and power cables inside the world |

The side button chooses which side of the block it works on, so the plate itself can lie where you can reach it.

## A world of furnaces

- Place a furnace on the pad.
- Put a port on its top, name it `ore` and set it to Input. Click a slot with raw iron.
- Put a port on its back, name it `fuel` and set it to Input with coal.
- Put a port on its left or right, name it `iron` and set its side to Bottom, where a furnace gives its ingots out. Then set it to Output. On the other sides it would take the fuel.
- Repeat this along the pad. Ports with the same name share the work.
- Store the world and press Run.

Raw iron in your storage now turns into ingots.

## Names are like variables

A port without samples waits until something uses its name.

In a [job](page:tasks):

```
every 30 seconds do
  move 64 raw_iron from store to ore
end
```

In a [recipe file](page:recipe_sticks): type `ore` as the machine name. When you order the item, the ingredients go to that port, and the result comes back through any output.

## Energy

Click a port with a [Power Card](item:power_card), or put one in the slot at the top right of its screen. It then also gives energy to the block it is on, up to 1,000 FE a tick, whatever else it does. Sneak and click with an empty hand to take the card out. The energy comes over the heavy cable of the quantum computer, so put a battery bank with enough generators on it.

## Try it first

A port also works on the pad, with a cable from your network to it. The cable plugs into the front of the plate.

{recipe:world_socket}
