---
title: Your First Script
icon: minecraft:writable_book
category: computers
order: 6
---
This job keeps torches in a chest. You need a computer with an [OS drive](page:os_drive), torches in storage and a chest.

## Name the chest

Put a [port plate](page:port_plates) on the chest and join it to the network. Click the plate and type `chest1`.

{scene:port_plate}

## Write it

Click **Jobs**, an empty job and then **Script**. Type:

```
every 10 seconds do
  keep 64 torch in chest1
end
```

A list offers words as you type. **Tab** takes the marked one.

- `every 10 seconds do` says when.
- `keep 64 torch in chest1` is a step: how many, of what, where.
- `end` closes what `do` opened.

The text below says in plain words what your script does.

## Run it

Click **Run now**. The light turns green, the log says **Moved 64** and the torches are in the chest. Nothing needs saving.

## Add a decision

```
every 10 seconds do
  keep 64 torch in chest1
  if torch in store < 100 then
    warn Low on torches
  end
end
```

Each `if` needs its own `end`.

Next: [Scripts to Copy](page:script_examples).
