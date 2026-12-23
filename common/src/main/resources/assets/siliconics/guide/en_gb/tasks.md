---
title: Jobs
icon: terminal
category: computers
order: 5
---
A computer with an [OS drive](page:os_drive) can run jobs by itself. Open it and click **Jobs** on the desktop. It holds eight.

## Nodes

Click **New job**. The first node says [when the job runs](page:cron). Click a plus to add a step, and click a node to change it. An **If** node goes down for yes and right for no.

## Script

Every job is also a script. Click **Script** at the top to see it:

```
# Stock the workshop
every day at 6:30 do
  move 64 iron_ingot from store to chest1
  if failed then
    warn Out of iron
  end
end
```

[Your First Script](page:first_script) goes through one line by line. Change either one and the other follows. A note at the top names the job. Below you read what the job does, or which line is wrong. [What a Job Can Do](page:commands) lists the steps, and [When a Script Fails](page:script_faults) helps you mend one.

## Hosts

A job reaches the world through [port plates](page:port_plates). Click a plate and give it a name, such as `chest1`. That is its host name. The plate needs no card. Click **Hosts** to list the names.

Plates with the same name share the work. `store` always means the drives of your network. Add a side to use another face of the block, as in `furnace1:top`.
