---
title: RAID
icon: nas_4
category: storage
order: 2
items: nas_4, nas_8, nas_12
---
An array in a NAS keeps your items when a drive breaks.

| Level | Drives | Survives |
|---|---|---|
| RAID 0 | 2 or more | No failures |
| RAID 1 | 2 or more | All but one |
| RAID 5 | 3 or more | One failure |
| RAID 6 | 4 or more | Two failures |
| RAID 10 | 4, 6, 8 | One in each pair |

{scene:raid_failure}

RAID 5 gives up the room of one drive, RAID 6 of two. The [4-bay NAS](item:nas_4) offers 0, 1 and 5. The [8-bay](item:nas_8) and [12-bay](item:nas_12) add 6 and 10.

A failed drive turns red and you get a message. Swap in a new one and the array rebuilds itself. A hot spare does this alone.

{recipe:nas_4}
