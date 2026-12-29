package dev.siliconics.wifi;

import dev.siliconics.mc.Component;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Positions;
import dev.siliconics.security.Hacks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

/** The access points that are loaded, and who is in range of them. */
final class Coverage {
    private static final Set<AccessPoint.Radio> POINTS = new LinkedHashSet<>();

    private Coverage() {}

    static void add(AccessPoint.Radio radio) { POINTS.add(radio); }
    static void clear() { POINTS.clear(); }
    static boolean isEmpty() { return POINTS.isEmpty(); }

    /** The powered access points whose range takes in this player, the nearest first. */
    static List<AccessPoint.Radio> around(EntityPlayer player) {
        // There is no notice when a device unloads, so those that have gone are dropped as they are met.
        POINTS.removeIf(p -> p.networks().device(p.id()) != p);
        List<AccessPoint.Radio> out = new ArrayList<>();
        for (AccessPoint.Radio p : POINTS) if (p.network() != null && p.covers(player)) out.add(p);
        out.sort(Comparator.comparingDouble(p -> Entities.position(player).squareDistanceTo(Positions.atCenterOf(p.pos()))));
        return out;
    }

    /**
     * Starts a break-in through an access point in range, for a kit used in the air.
     *
     * @return false if no access point is in range, so that the click does nothing
     */
    static boolean breakIn(EntityPlayerMP player) {
        String problem = null;
        for (AccessPoint.Radio radio : around(player)) {
            String why = Hacks.startRemote(player, radio);
            if (why == null) return true;
            // Their own network is the least useful thing to be told about when another is in range too.
            if (problem == null || !why.equals("siliconics.hack.own")) problem = why;
        }
        if (problem == null) return false;
        Players.displayClientMessage(player, Component.translatable(problem), true);
        return true;
    }
}
