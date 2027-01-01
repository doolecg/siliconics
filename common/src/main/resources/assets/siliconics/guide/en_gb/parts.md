---
title: Parts of a Computer
icon: motherboard
category: computers
order: 1
items: motherboard, motherboard_workstation, motherboard_server, cpu_dual, cpu_octo, cpu_server, cooler, cooler_liquid, psu, psu_gold, psu_server, ram_4, ram_16, ram_64, gpu, gpu_server, nic, nic_10g, nic_100g, hdd, hdd_16, hdd_64, hdd_archive, ssd_16, ssd, nvme, ssd_enterprise, water_drive, lava_drive, cobblestone_drive
---
Better parts make a computer faster and give it more room. The motherboard decides what fits.

| Motherboard | RAM | Drives | M.2 | Cards |
|---|---|---|---|---|
| [Basic](item:motherboard) | 2 | 2 | 0 | 1 |
| [Workstation](item:motherboard_workstation) | 4 | 4 | 1 | 2 |
| [Server](item:motherboard_server) | 4 | 4 | 2 | 3 |

M.2 is a small slot for the quickest drives. Every board also has one bay for an [OS drive](page:os_drive).

## What each board takes

A board takes its own row and the rows above it. For drives see [Storage](page:storage).

| Board | CPU | RAM | Power supply |
|---|---|---|---|
| Basic | [Dual-Core](item:cpu_dual) | [4 GB](item:ram_4) | [350 W](item:psu) |
| Workstation | [8-Core](item:cpu_octo) | [16 GB](item:ram_16) | [850 W](item:psu_gold) |
| Server | [32-Core](item:cpu_server) | [64 GB](item:ram_64) | [2,000 W](item:psu_server) |

## CPU and RAM

| CPU | Work each tick | Draws |
|---|---|---|
| Dual-Core | 40 | 35 W |
| 8-Core | 240 | 95 W |
| 32-Core | 1,120 | 205 W |

Moving one item takes 1 work, and a craft step 20. 1 GB of RAM has room for 1,000 kinds of item.

## Cards

| Card | What it gives | Board | Draws |
|---|---|---|---|
| [Graphics Card](item:gpu) | Crafts 4 more at once | Workstation | 150 W |
| [Compute Card](item:gpu_server) | Crafts 16 more at once | Server | 300 W |
| [1 Gb Network Card](item:nic) | 1 more port | Basic | 5 W |
| [10 Gb Network Card](item:nic_10g) | 2 fast ports | Workstation | 12 W |
| [100 Gb Network Card](item:nic_100g) | 2 [fibre](page:fibre) ports | Server | 20 W |

Each computer has one 1 Gb port of its own. Radio cards are for [relays](page:relays).

{recipe:motherboard}
{recipe:motherboard_workstation}
{recipe:cpu_octo}
