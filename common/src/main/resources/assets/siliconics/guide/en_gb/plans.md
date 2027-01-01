---
title: Reading a Plan and Jobs
icon: job_monitor
category: crafting
order: 4
items: job_monitor
---
Order an item at a terminal, and the network shows you a plan first. Nothing is used before you press Start.

1. Click an item marked **Craft** and choose an amount.
2. If you already have some, point at it and middle-click.
3. Read the plan and press **Start**.

| Column | What it means |
|---|---|
| Available | Already in storage |
| To craft | Will be made for you |
| Missing | You need to get more, or [save a recipe](page:recipe_sticks) for it |

You can start when nothing is missing. The plan also shows about how long it takes.

## Watch it

The [Job Monitor](item:job_monitor), or the **Jobs** button in a terminal, lists every running job. You can cancel one there.

| The job says | What to do |
|---|---|
| There is no fabricator | Join a [Fabricator](page:fabricators) |
| All fabricators are busy | Build more |
| Waiting for a machine | Check the machine and its [card](page:machine_card) |
| Slowed by the CPU or memory | Fit better [parts](page:parts) |
| Storage is full | Add a drive |

## Speed
- A job uses 40 CPU work a tick at full speed. A dual-core computer runs one such job, and more jobs share it.
- Spare CPU time can speed a job up to eight times.
- A running [quantum computer](page:quantum_computer) finds the route that costs least. Each free qubit adds 40 work a tick.
- It plans at once if you have recipes for up to 256 different results. Larger books take a moment.

Something that a recipe gives back, such as a mould, is needed only once.

{recipe:job_monitor}
