---
title: When a Script Fails
icon: minecraft:redstone_torch
category: computers
order: 10
---
The light beside each job tells you where to look. Point at it to read what it means.

| Light | Meaning |
|---|---|
| Green | The last run worked |
| Blue | It is running |
| Amber | It ran, but a step failed. Read the log |
| Red | A line cannot be read |

## The light is red

The wrong line is marked red, and the text below says what is wrong with it. These come up most:

- **An if has no end.** Count them. The job needs one `end`, and so does each `if`.
- **There is no command.** The first word of a step is misspelt. Words the computer knows are gold.
- **Only the first line says when.** Use a second job for a second time.
- **The line should end before.** There is a word too many. Names have no spaces: write `iron_ingot`.

## The light is amber

- **No host is called chest1.** Click **Hosts** to see every name the computer can reach. The plate may have no name, or its cable may not lead to this computer.
- **Nothing moved.** The place it takes from has none of it, or the other is full. For a furnace, check the side: `furnace1:top` for ore.
- **Cannot craft it.** There is no [recipe](page:recipe_sticks) for it on the network, or something is missing. The log names what.

Nothing to do is also a failure for `move`. If an empty farm should not turn the light amber, ask about it:

```
every 10 seconds do
  move all * from farm1 to store
  if failed then
    echo The farm is empty
  end
end
```

## Nothing happens at all

- The computer may be off. Then the log says so.
- Read the time in the text below the script. `every day` without a time runs at midnight.
- Click **Run now**. If that works, only the first line is wrong.

## Find the step

{scene:warnings}

Put `echo Got here` between two steps. If it is in the log, everything above it has run. `warn` does the same and shows on a warning monitor too.
