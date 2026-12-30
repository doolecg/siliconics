---
title: Backups
icon: backup_tape
category: storage
order: 3
items: tape_library, backup_tape
---
A backup is a list of what you had. If your drives are destroyed, **Restore** brings those items back.

## Make a backup

1. Connect a second NAS with drives, or a [Tape Library](item:tape_library) with a [Backup Tape](item:backup_tape).
2. Open **Snaps** on your main NAS and choose it under **To**.
3. Press **Back Up Now**, or set **Schedule** to hourly or daily.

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

- Backups take up room on the target's drives, and go with the last drive you take out.
- After moving the target, choose it again under **To**.
- An [OS drive](page:os_drive) is not backed up.
- Put the target in another base, where no explosion reaches both.

{recipe:tape_library}
{recipe:backup_tape}
