---
title: Storage and Drives
icon: ssd
category: storage
order: 1
---
Drives hold your items. Put them in a computer or a [NAS](page:raid), and they join your storage.

| Drive | Items it holds | Items a tick | Board |
|---|---|---|---|
| [4 GB Hard Drive](item:hdd) | 4,000 | 8 | Basic |
| [16 GB Hard Drive](item:hdd_16) | 16,000 | 16 | Basic |
| [16 GB SSD](item:ssd_16) | 16,000 | 48 | Basic |
| [64 GB Hard Drive](item:hdd_64) | 64,000 | 16 | Workstation |
| [64 GB SSD](item:ssd) | 64,000 | 64 | Workstation |
| [256 GB NVMe](item:nvme), M.2 | 256,000 | 256 | Workstation |
| [1 TB Enterprise](item:ssd_enterprise) | 1,000,000 | 128 | Server |
| [4 TB Archive](item:hdd_archive) | 4,000,000 | 32 | Server |

The board is the [motherboard](page:parts) a computer needs for it. A NAS takes them all. For still larger ones see [Quantum Drives](page:quantum_drives).

| Thing | Takes |
|---|---|
| Item, or bucket of fluid | 1 MB |
| Item with extra data, such as enchantments | 8 MB |

## Wear

Drives wear out. Their tooltip shows the health.

| Drive | Wears out after |
|---|---|
| 4, 16 and 64 GB Hard Drive | 100, 150 and 200 hours switched on |
| 4 TB Archive | 400 hours switched on |
| 16 and 64 GB SSD | 1 and 4 million items written |
| 256 GB NVMe | 16 million items written |
| 1 TB Enterprise | 200 million items written |

These figures differ a little for each drive. A failed drive keeps its items until you [repair it](page:recovery), unless the server says otherwise. [RAID](page:raid) and [Backups](page:backups) keep you safe.

## Which drive is used first

Each computer, NAS and Store card has two numbers, from -99 to 99.

- **Fill first**: the highest gets new items first.
- **Empty first**: the highest gives up its items first.

## Endless drives

These give a fluid or block without end. They never wear, and store nothing.

| Drive | Gives | Board | Draws |
|---|---|---|---|
| [Water Drive](item:water_drive) | Water | Basic | 10 W |
| [Lava Drive](item:lava_drive) | Lava | Server | 200 W |
| [Cobblestone Drive](item:cobblestone_drive) | Cobblestone | Server | 200 W |

{recipe:hdd}
{recipe:ssd_16}
{recipe:water_drive}
{recipe:lava_drive}
{recipe:cobblestone_drive}
