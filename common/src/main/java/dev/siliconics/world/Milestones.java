package dev.siliconics.world;

import dev.siliconics.Siliconics;
import dev.siliconics.mc.EventTrigger;
import dev.siliconics.mc.Servers;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/**
 * The steps of the advancement tree that no vanilla trigger can see. Whoever notices one calls {@link #reached}; an
 * advancement listens with the trigger {@code siliconics:event} and the same id.
 */
public final class Milestones {
    /** A drive of a RAID array failed and the array kept every item. */
    public static final String RAID_SURVIVED = "raid_survived";
    /** Two relay computers joined their networks by radio. */
    public static final String RELAY = "relay";
    /** An entangled link was bound to a block or to another link. */
    public static final String ENTANGLED_LINK = "entangled_link";
    /** A clean room reached 90% cleanliness. */
    public static final String CLEAN_ROOM = "clean_room";

    /** A player walked into one of the ruins. */
    public static final String RUINS_FOUND = "ruins_found";

    /** The loader hands this to the game. */
    public static final EventTrigger EVENT = new EventTrigger(Siliconics.id("event"));

    private Milestones() {}

    public static void register() {}

    /** Safe to call as often as the thing happens: a finished advancement no longer listens. */
    public static void reached(EntityPlayerMP player, String id) { EVENT.fire(player, id); }

    /** For things that happen while nobody does them: the owner of the machine gets it, if they are online. */
    public static void reached(MinecraftServer server, @Nullable UUID owner, String id) {
        EntityPlayerMP player = owner == null ? null : Servers.player(server.getPlayerList(), owner);
        if (player != null) reached(player, id);
    }
}
