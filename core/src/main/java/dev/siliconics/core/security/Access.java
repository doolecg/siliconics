package dev.siliconics.core.security;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Who may do what on a network, saved as plain data. Teams are known by name. Grants add up, the owner
 * always holds every right, and checking that a change is allowed (the MANAGE right) is the caller's job.
 */
public record Access(UUID owner, Map<UUID, Set<Right>> players, Map<String, Set<Right>> teams, Set<Right> everyone) {

    /** Owner of things no player placed. */
    public static final UUID NOBODY = new UUID(0, 0);

    public Access {
        players = frozen(players);
        teams = frozen(teams);
        everyone = Set.copyOf(everyone);
    }

    public static Access ownedBy(UUID owner) { return new Access(owner, Map.of(), Map.of(), Set.of()); }

    /** {@code team} is the player's team, or null when they have none. */
    public boolean allows(UUID player, String team, Right right) {
        if (owner.equals(player) || everyone.contains(right)) return true;
        if (players.getOrDefault(player, Set.of()).contains(right)) return true;
        return team != null && teams.getOrDefault(team, Set.of()).contains(right);
    }

    /** Replaces the player's grant; an empty set removes it. */
    public Access withPlayer(UUID player, Set<Right> rights) {
        Map<UUID, Set<Right>> next = new HashMap<>(players);
        next.put(player, rights);
        return new Access(owner, next, teams, everyone);
    }

    /** Replaces the team's grant; an empty set removes it. */
    public Access withTeam(String team, Set<Right> rights) {
        Map<String, Set<Right>> next = new HashMap<>(teams);
        next.put(team, rights);
        return new Access(owner, players, next, everyone);
    }

    public Access withEveryone(Set<Right> rights) { return new Access(owner, players, teams, rights); }

    private static <K> Map<K, Set<Right>> frozen(Map<K, Set<Right>> grants) {
        Map<K, Set<Right>> copy = new HashMap<>();
        grants.forEach((who, rights) -> {
            if (!rights.isEmpty()) copy.put(who, Set.copyOf(rights));
        });
        return Map.copyOf(copy);
    }
}
