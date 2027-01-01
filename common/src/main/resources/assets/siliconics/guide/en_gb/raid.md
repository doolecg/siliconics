---
title: RAID
icon: nas_4
category: storage
order: 2
items: nas_4, nas_8, nas_12
---
RAID keeps your items when a drive breaks. Several drives in a NAS work as one **array**. A NAS is a box for drives.

| Level | Drives | Room you get | Survives |
|---|---|---|---|
| RAID 0 | 2 or more | All | No failures |
| RAID 1 | 2 or more | One drive | All but one |
| RAID 5 | 3 or more | All but one | One failure |
| RAID 6 | 4 or more | All but two | Two failures |
| RAID 10 | 4, 6, 8, 10, 12 | Half | One in each pair |

Use drives of one size, as the smallest counts for all.

| NAS | Levels |
|---|---|
| [4-Bay](item:nas_4) | 0, 1, 5 |
| [8-Bay](item:nas_8) and [12-Bay](item:nas_12) | 0, 1, 5, 6, 10 |

## Make an array

1. Join the NAS to your network and to power.
2. Put in empty drives.
3. Open **Array**, choose the drives and the level.
4. Press **Make Array**.

Without an array a NAS still uses its drives, each by itself.

## When a drive fails

{scene:raid_failure}

1. The drive turns red, and you get a message.
2. Click it to take it out.
3. Put in an empty one of the same size or larger. The array rebuilds itself.

A **hot spare** does this alone. Press **HS** under a bay with an empty drive.

If too many drives fail, the array goes offline. Put its drives back or [repair them](page:recovery).

{recipe:nas_4}
{recipe:nas_8}
