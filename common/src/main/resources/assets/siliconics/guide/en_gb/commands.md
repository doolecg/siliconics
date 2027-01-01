---
title: What a Job Can Do
icon: minecraft:command_block
category: computers
order: 8
---
Each line of a [job](page:tasks) after the first is a step. This page lists them all.

## Steps

- `move 16 coal from store to furnace1` moves things. `all` moves everything.
- `craft 8 torch` orders a craft.
- `keep 64 torch in chest1` tops up a chest. With `store` it crafts what is missing.
- `signal lamp1 on` gives a redstone signal until a job turns it off.
- `mail ironfarm Out of coal` sends [mail](page:messages).
- `send ironfarm restock` starts the jobs there that wait for that word.
- `echo` writes in the log. `warn` also shows on the warning monitor.

{scene:warnings}

## Conditions

```
if iron_ingot in store < 64 then
  warn Low on iron
else
  move 64 iron_ingot from store to chest1
end
```

- Compare with `<`, `>`, `<=`, `>=`, `=` or `!=`.
- `if signal lever1 on then` asks for redstone.
- `if failed then` and `if worked then` ask about the step before.

## Names

| Write | For |
|---|---|
| `iron_ingot` | An item of the game |
| `create:shaft` | An item of a mod |
| `#ingots` | A tag, which is a group of items |
| `create:*` | Everything of a mod |
| `*` | Anything |
| `fluid water` | A fluid, in mB |

Type a name you know, such as `cobble`, and Tab writes the rest.
