---
title: When a Job Runs
icon: minecraft:clock
category: computers
order: 7
---
The first line of a [job](page:tasks) says when it runs:

- `every 5 ticks do`
- `every 10 seconds do`
- `every 2 hours do`
- `every day at 6:30 do`
- `every week on day 3 at 18:00 do`
- `when computer starts do`
- `when signal lever1 do`, at a redstone signal there
- `when message restock do`, when another computer [sends that word](page:messages)

| Time | Lasts |
|---|---|
| Second | 20 ticks |
| Hour | 50 seconds of yours |
| Day | 20 minutes of yours |

The title bar shows day and time. Weeks have days 1 to 7, and the sun rises at about 6:00.

- A job can run every 5 ticks at most.
- If you sleep through a job, it runs once in the morning.
- A job that still runs is not started twice.
- A job only runs while its computer is on and loaded.
