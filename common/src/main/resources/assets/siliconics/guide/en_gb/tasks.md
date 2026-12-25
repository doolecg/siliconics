---
title: Jobs
icon: terminal
category: computers
order: 5
---
A computer with an [OS drive](page:os_drive) runs up to eight jobs by itself. Open it and click **Jobs**.

## Nodes

Click **New job**. The first node says [when it runs](page:cron). Click a plus to add a step, or a node to change it. An **If** node goes down for yes and right for no.

## Script

Click **Script** at the top to see the same job as text. Change either and the other follows.

```
# Stock the workshop
every day at 6:30 do
  move 64 iron_ingot from store to chest1
  if failed then
    warn Out of iron
  end
end
```

See [Your First Script](page:first_script), [all steps](page:commands) and [When a Script Fails](page:script_faults).

## Hosts

A job works on blocks through [port plates](page:port_plates). Click a plate and name it, such as `chest1`. It needs no card. **Hosts** lists the names.

- `store` is the drives of your network.
- `furnace1:top` uses another side of the block.
- Plates with the same name share the work.
