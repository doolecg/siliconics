package dev.siliconics.nas;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/** A device that keeps backups: a second NAS, or a tape library. */
public interface BackupTarget {
    /** Space left for backups in KB, by what would hold them. A backup is never split over two holders. */
    Map<UUID, Long> room();
    /** Whether writing and reading take time. */
    boolean slow();

    /** @param drop backup id to holder */
    record Placing(UUID holder, Map<UUID, UUID> drop) {}

    /** What has to go for a backup to fit, or null if it never will. */
    private @Nullable Placing place(Backups store, Set<UUID> source, long sizeKb, int limit, Predicate<Backup> spare) {
        Map<UUID, Long> free = new LinkedHashMap<>(room());
        Map<UUID, UUID> drop = new LinkedHashMap<>();
        List<Backup> same = new ArrayList<>(backups(store).stream().filter(b -> b.hosts().equals(source)).toList());
        int count = same.size();
        while (true) {
            if (count < limit) {
                for (var e : free.entrySet()) if (e.getValue() >= sizeKb) return new Placing(e.getKey(), drop);
            }
            Backup oldest = same.stream().filter(spare).findFirst().orElse(null);
            if (oldest == null) return null;
            same.remove(oldest);
            count--;
            for (UUID holder : free.keySet()) {
                if (store.on(holder).stream().anyMatch(b -> b.id().equals(oldest.id()))) {
                    drop.put(oldest.id(), holder);
                    free.merge(holder, oldest.sizeKb(), Long::sum);
                    break;
                }
            }
        }
    }

    /** Every backup on it, oldest first. */
    default List<Backup> backups(Backups store) {
        List<Backup> out = new ArrayList<>();
        for (UUID holder : room().keySet()) out.addAll(store.on(holder));
        out.sort(Comparator.comparingLong(Backup::taken));
        return out;
    }

    default boolean fits(Backups store, Backup backup, int limit, Predicate<Backup> spare) {
        return place(store, backup.hosts(), backup.sizeKb(), limit, spare) != null;
    }

    /**
     * Makes room and keeps a backup. The oldest backups of the same source go first, but only those that {@code spare}
     * allows, so that one which could still bring something back is never thrown away.
     *
     * @return false if it does not fit, and then nothing has changed
     */
    default boolean keep(Backups store, Backup backup, int limit, Predicate<Backup> spare) {
        Placing place = place(store, backup.hosts(), backup.sizeKb(), limit, spare);
        if (place == null) return false;
        place.drop.forEach((id, holder) -> store.remove(holder, id));
        store.add(place.holder, backup);
        return true;
    }
}
