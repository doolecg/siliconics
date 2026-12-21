---
title: What a Job Can Do
icon: minecraft:command_block
category: computers
order: 8
---
Each step of a [job](page:tasks) is a node, or a line of the script. For whole scripts, see [Scripts to Copy](page:script_examples).

## Steps

- `move 16 coal from store to furnace1` moves things. `all` moves everything.
- `craft 8 torch` orders a craft.
- `keep 64 torch in chest1` tops up a chest. With `store` it crafts what is missing.
- `signal lamp1 on` makes the plate give a redstone signal until a job turns it off.
- `echo` writes in the log. `warn` also shows on the warning monitor.

## Conditions

```
if iron_ingot in store < 64 then
  warn Low on iron
else
  move 64 iron_ingot from store to chest1
end
```

Compare with `<`, `>`, `<=`, `>=`, `=` or `!=`. You can also ask `if signal lever1 on then`, and `if failed then` or `if worked then` about the step before.

A run that worked ends with exit code 0, and one that failed with 1, as on a server. A failure your script asks about does not count.

## Naming things

`iron_ingot` is an item of the game and `create:shaft` one of a mod. `#ingots` is anything with that tag, `create:*` is anything from a mod, and `*` is anything at all. For fluids write `fluid water`, and amounts count in mB. Start typing and a list shows what fits. You can type the name you know, such as `cobble`, and Tab writes the id.
