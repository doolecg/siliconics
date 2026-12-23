---
title: Your First Script
icon: minecraft:writable_book
category: computers
order: 6
---
This job keeps torches in a chest. You need a computer that runs, with an [OS drive](page:os_drive) and torches in its storage, and a chest on the same network.

## Name the chest

Put a [port plate](page:port_plates) on the chest and join it to the network. Click the plate, type `chest1` and close it.

{scene:port_plate}

## Write it

Open the computer and click **Jobs** on the desktop. Click an empty job, then **Script**, and type:

```
every 10 seconds do
  keep 64 torch in chest1
end
```

A list opens below the cursor as you type, with items and their pictures. **Tab** takes the marked one, the arrow keys mark another, and you can click one as well. The buttons below write a whole line for you.

## Read it

- `every 10 seconds do` says when. Each job has one such line, and it comes first.
- `keep 64 torch in chest1` is a step. It says how many, of what, and where.
- `end` closes what `do` has opened.

The text below the script says the same in plain words. If it says something else than you meant, so does your script.

## Run it

There is nothing to save. Click **Run now** to try it at once. The light beside the job turns green, the log says **Moved 64**, and the torches are in the chest.

## Add a decision

Click the end of the `keep` line, press Enter and go on:

```
every 10 seconds do
  keep 64 torch in chest1
  if torch in store < 100 then
    warn Low on torches
  end
end
```

The steps between `then` and `end` only run if it is true. Each `if` needs an `end` of its own, so this script has two.

Next, copy one of the [examples](page:script_examples), or see [all the steps](page:commands). If the light turns red or amber, see [When a Script Fails](page:script_faults).
