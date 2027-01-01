---
title: Jobs
icon: cpu_dual
category: computers
order: 5
---
A job is a small program that a computer runs by itself. A computer with an [OS drive](page:os_drive) runs up to eight. Open it and click **Jobs**.

## Two ways to write one
- **Nodes**: boxes that you click together. The first says [when it runs](page:cron). Click a plus to add a step. An **If** goes down for yes and right for no.
- **Script**: the same job as text. Change one and the other follows.

```
# Stock the workshop
every day at 6:30 do
  move 64 iron_ingot from store to chest1
  if failed then
    warn Out of iron
  end
end
```

Start with [Your First Script](page:first_script). Then see [all steps](page:commands) and [When a Script Fails](page:script_faults).

## Hosts

A host is a block that a job can use. To make one:

1. Put a [port plate](page:port_plates) on the block. It needs no card.
2. Click the plate and type a name, such as `chest1`.

- `store` means all the storage of your network.
- `furnace1:top` uses another side of the block.
- Plates with the same name share the work.
- The button **Hosts** lists all names.

## Buttons

| Button | What it does |
|---|---|
| New job | Starts an empty one |
| Example | Writes an example for you |
| Run now | Runs the job once, whatever its time |
| Undo | Takes back the last change |
| Help | Opens this guide |

## Limits

| Thing | Most |
|---|---|
| Speed of moving | 64 items or 16 buckets a tick |
| How often | Every 5 ticks |
| Length of a script | 2,000 letters |
| An If inside an If | 6 deep |
