---
title: Machines of Other Mods
icon: minecraft:blast_furnace
category: computers
order: 11
---
Scripts work with any mod's block that takes items or fluids from pipes. Put a [port plate](page:port_plates) on it, name it, and write the mod's name before the item.

This one runs a Pulverizer of Oritech:

```
every 5 seconds do
  keep 16 raw_iron in pulverizer1
  move all oritech:* from pulverizer1 to store
end
```

- Press F3 + H to see the full names of items.
- The machine still needs its own power. A [Power Card](page:power_card) can bring it.
- If one slot holds both the input and the result, name the result. `*` would take the input out too.
- If nothing moves, try another side, such as `pulverizer1:top`.
- To order things from a machine, use a [Machine Card](page:machine_card).
- Mana, blood networks and other magic power stay with their own mod.
