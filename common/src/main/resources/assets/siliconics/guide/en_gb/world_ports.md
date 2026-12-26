---
title: Putting a world to work
icon: world_socket
category: quantum
order: 6
items: world_socket
---
A [World Port](item:world_socket) joins a [stored world](page:pocket_worlds) to your network. Place it on a block, click it, name it and choose what it does.

| Setting | What it does |
|---|---|
| Input, blue | Puts things from storage into its block |
| Output, orange | Stores what its block gives out |
| Cables | Joins data and power cables inside the world |

The side button chooses which side of the block it works on.

## A world of furnaces

1. Place a furnace on the pad.
2. Port on its top: name it `ore`, Input, with raw iron in a slot.
3. Port on its back: name it `fuel`, Input, with coal.
4. Port on its left: name it `iron`, Output, side Bottom.
5. Repeat along the pad. Ports with the same name share the work.
6. Store the world and press Run.

## Names

A port without samples waits until something uses its name.

In a [job](page:tasks):

```
every 30 seconds do
  move 64 raw_iron from store to ore
end
```

In a [recipe file](page:recipe_sticks), type `ore` as the machine name. The result comes back through any output.

## Energy

Put a [power card](page:power_card) in the slot at the top right of its screen. The port then also powers its block. The energy comes over the heavy cable of the quantum computer.

A port also works on the pad, with a cable plugged into its front, so you can try things before you store them.

{recipe:world_socket}
