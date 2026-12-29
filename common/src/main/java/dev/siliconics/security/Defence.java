package dev.siliconics.security;

import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Servers;
import java.util.List;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** The owner of a network and the members of the owner's scoreboard team, who defend it. */
public final class Defence {
    private Defence() {}

    /** The player's name, or the start of the id for one the server no longer knows. */
    public static String name(MinecraftServer server, UUID id) {
        EntityPlayerMP online = Servers.player(server.getPlayerList(), id);
        if (online != null) return online.getName();
        var cache = server.getPlayerProfileCache();
        return (cache == null ? java.util.Optional.<com.mojang.authlib.GameProfile>empty() : Servers.profile(cache, id)).map(com.mojang.authlib.GameProfile::getName).orElseGet(() -> id.toString().substring(0, 8));
    }

    static boolean defends(MinecraftServer server, UUID owner, EntityPlayerMP player) {
        if (player.getUniqueID().equals(owner)) return true;
        @Nullable ScorePlayerTeam team = Servers.getScoreboard(server).getPlayersTeam(name(server, owner));
        return team != null && team == Entities.getTeam(player);
    }

    /** The defenders who are on the server now. */
    static List<EntityPlayerMP> online(MinecraftServer server, UUID owner) {
        return server.getPlayerList().getPlayers().stream().filter(p -> defends(server, owner, p)).toList();
    }
}
