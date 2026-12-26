package dev.siliconics.security;

import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import org.jspecify.annotations.Nullable;

/** The owner of a network and the members of the owner's scoreboard team, who defend it. */
public final class Defence {
    private Defence() {}

    /** The player's name, or the start of the id for one the server no longer knows. */
    public static String name(MinecraftServer server, UUID id) {
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null) return online.getScoreboardName();
        var cache = server.getProfileCache();
        return (cache == null ? java.util.Optional.<com.mojang.authlib.GameProfile>empty() : cache.get(id)).map(com.mojang.authlib.GameProfile::getName).orElseGet(() -> id.toString().substring(0, 8));
    }

    static boolean defends(MinecraftServer server, UUID owner, ServerPlayer player) {
        if (player.getUUID().equals(owner)) return true;
        @Nullable PlayerTeam team = server.getScoreboard().getPlayersTeam(name(server, owner));
        return team != null && team == player.getTeam();
    }

    /** The defenders who are on the server now. */
    static List<ServerPlayer> online(MinecraftServer server, UUID owner) {
        return server.getPlayerList().getPlayers().stream().filter(p -> defends(server, owner, p)).toList();
    }
}
