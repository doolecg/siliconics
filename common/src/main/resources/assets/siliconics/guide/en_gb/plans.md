---
title: Reading a Plan and Jobs
icon: job_monitor
category: crafting
order: 4
items: job_monitor
---
A running [quantum computer](page:quantum_computer) searches for the lowest-cost route through your recipes. Every free qubit also adds 40 operations a tick to running craft jobs, with no limit on the bonus from qubits.

Click an item marked Craft in a terminal and pick an amount. If you already have some of it, point at it and press the craft key (middle-click unless you changed it). You get a plan before anything is used.

| Column | What it means |
|---|---|
| Available | Already in storage |
| To craft | Will be made for you |
| Missing | You need to get more |

You can start when nothing is missing. Weak hardware slows the job, and so do too few [fabricators](page:fabricators). The plan shows about how long it takes with those you have.

The [Job Monitor](item:job_monitor), or the Jobs button in a terminal, shows every running job. You can watch its progress or cancel it. A slow job names the part that is short.

A job uses 40 operations a tick at full speed. A dual-core computer runs one such job at a time, and more jobs share the speed. Spare CPU time can speed jobs up to eight times. A quantum computer plans at once when the recipe book has at most 256 different results. Larger books are planned in the background.

A circuit or a mould that a recipe gives back after each run is needed only once, however often the recipe runs.

{recipe:job_monitor}
