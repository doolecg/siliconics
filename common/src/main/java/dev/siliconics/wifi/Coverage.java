package dev.siliconics.wifi;

import dev.siliconics.security.Hacks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** The access points that are loaded, and who is in range of them. */
final class Coverage {
    private static final Set<AccessPoint.Radio> POINTS = new LinkedHashSet<>();

    private Coverage() {}

    static void add(AccessPoint.Radio radio) { POINTS.add(radio); }
    static void clear() { POINTS.clear(); }
    static boolean isEmpty() { return POINTS.isEmpty(); }

    /** The powered access points whose range takes in this player, the nearest first. */
    static List<AccessPoint.Radio> around(Player player) {
        // There is no notice when a device unloads, so those that have gone are dropped as they are met.
        POINTS.removeIf(p -> p.networks().device(p.id()) != p);
        List<AccessPoint.Radio> out = new ArrayList<>();
        for (AccessPoint.Radio p : POINTS) if (p.network() != null && p.covers(player)) out.add(p);
        out.sort(Comparator.comparingDouble(p -> player.position().distanceToSqr(Vec3.atCenterOf(p.pos()))));
        return out;
    }

    /**
     * Starts a break-in through an access point in range, for a kit used in the air.
     *
     * @return false if no access point is in range, so that the click does nothing
     */
    static boolean breakIn(ServerPlayer player) {
        String problem = null;
        for (AccessPoint.Radio radio : around(player)) {
            String why = Hacks.startRemote(player, radio);
            if (why == null) return true;
            // Their own network is the least useful thing to be told about when another is in range too.
            if (problem == null || !why.equals("siliconics.hack.own")) problem = why;
        }
        if (problem == null) return false;
        player.displayClientMessage(Component.translatable(problem), true);
        return true;
    }
}
