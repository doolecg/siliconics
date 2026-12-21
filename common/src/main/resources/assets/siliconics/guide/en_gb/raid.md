---
title: RAID
icon: nas_4
category: storage
order: 2
items: nas_4, nas_8, nas_12
---
A RAID array spreads your items over several drives, so that one broken drive loses nothing. You make arrays in a NAS, which is a box full of drives.

| Level | Drives | Survives |
|---|---|---|
| RAID 0 | 2 or more | No failures |
| RAID 1 | 2 or more | All but one |
| RAID 5 | 3 or more | One failure |
| RAID 6 | 4 or more | Two failures |
| RAID 10 | 4, 6, 8 | One in each pair |

{scene:raid_failure}

RAID 5 holds one drive less than you fit, and RAID 6 holds two less. The [4-bay NAS](item:nas_4) offers levels 0, 1 and 5. The [8-bay](item:nas_8) and [12-bay](item:nas_12) add 6 and 10.

When a drive fails, its light turns red and you get a message. Swap in a new drive and the array rebuilds itself. A hot spare does this on its own.

{recipe:nas_4}
