---
title: Backups
icon: tape_library
category: storage
order: 3
items: tape_library, backup_tape
---
A backup is a list of what you had. If your drives are destroyed, **Restore** brings those items back.

## Make a backup

1. Connect a second NAS with drives, or a [Tape Library](item:tape_library) with a [Backup Tape](item:backup_tape).
2. Open **Snaps** on your main NAS and choose it under **To**.
3. Press **Back Up Now**, or set **Schedule**.

| Schedule | How often |
|---|---|
| Hourly | Every 50 seconds of yours |
| Daily | Every 20 minutes of yours |

The target keeps the last three. A tape holds 20 TB, and the library writes 2 items a tick.

## Get your items back

1. Put new drives in your main NAS.
2. Open **Snaps** and press **Restore**.

If the main NAS is gone too, place a new one and choose the same target under **To**.

| What happened | Restore gives |
|---|---|
| Drive burned, blew up, fell out of the world or despawned | The items on it |
| You used the items | Nothing |
| Drive is in a chest or was stolen | Nothing, the items are still on it |

## Keep in mind
- A backup covers the drives of that one NAS. Drives in computers are not covered.
- Backups go with the last drive you take out of the target.
- After moving the target, choose it again under **To**.
- Put the target in another base, where no explosion reaches both.

## If it does not work

| The window says | What to do |
|---|---|
| The target has no room | Add a drive or a new tape there |
| A tape is still in progress | Wait until it is done |
| Some drives cannot be read | Repair the failed drive first |

{recipe:tape_library}
{recipe:backup_tape}
