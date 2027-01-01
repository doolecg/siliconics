---
title: When a Script Fails
icon: minecraft:redstone_torch
category: computers
order: 10
---
The light of a [job](page:tasks) shows how it went.

| Light | Meaning |
|---|---|
| Green | The last run worked |
| Blue | It is running |
| Amber | A step failed. Read the log |
| Red | A line cannot be read |

## Red

The wrong line is marked, and the text below says why.

- **An if has no end.** The job needs one `end`, and so does each `if`.
- **There is no command.** The first word is misspelt. Known words are gold.
- **Only the first line says when.** Use a second job.
- **The line should end before.** Names have no spaces: `iron_ingot`.

## Amber

- **No host is called chest1.** Look under **Hosts**. The plate has no name, or its cable leads elsewhere.
- **Nothing moved.** Nothing was there, the target is full, or the side is wrong: ore goes in `furnace1:top`.
- **No chain of links leads to that computer.** See [Messages](page:messages).
- **Cannot craft it.** A [recipe](page:recipe_sticks) or something it needs is missing.
- **The network links were full.** Use a faster [cable](page:cables).
- **The owner may not do this here.** Whoever placed the computer needs the [right](page:router).

To allow for an empty farm, ask about it:

```
every 10 seconds do
  move all * from farm1 to store
  if failed then
    echo The farm is empty
  end
end
```

## It never runs

- The computer is off, or its chunk is not loaded.
- `every day` without a time runs at midnight.
- If **Run now** works, only the first line is wrong.

{scene:warnings}

Put `echo Got here` between two steps to see how far it gets.
