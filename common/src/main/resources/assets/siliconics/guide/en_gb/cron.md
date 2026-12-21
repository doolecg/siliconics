---
title: When a Job Runs
icon: minecraft:clock
category: computers
order: 7
---
Every Linux server has a program called cron that starts jobs at set times. Your computer does the same, by the clock of your world. The first line of a job says when:

- `every 5 ticks do`
- `every 10 seconds do`
- `every 2 hours do`
- `every day at 6:30 do`
- `every week on day 3 at 18:00 do`

## The clock

The title bar shows the day and the time. Day 1 is the first day of the world, and each week has days 1 to 7.

A tick is the beat of the game, and 20 of them make a second. A day lasts 24 hours or 20 minutes of yours, so an hour is 50 seconds. The sun rises at about 6:00.

Hours, days and weeks follow the sun. Ticks and seconds are only counted. If you sleep through a job, it runs once in the morning.

## Without a clock

- `when computer starts do` runs each time the computer starts.
- `when signal lever1 do` runs when the block at that host begins to give a redstone signal.

A job that still runs is not started a second time. The fastest job runs every 5 ticks.
