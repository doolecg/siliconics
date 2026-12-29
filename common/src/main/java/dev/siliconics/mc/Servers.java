package dev.siliconics.mc;

import com.mojang.authlib.GameProfile;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerList;
import net.minecraft.server.management.PlayerProfileCache;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import org.jspecify.annotations.Nullable;

/** What newer versions can do with a server. */
public final class Servers {
    private Servers() {}
    public static WorldServer overworld(MinecraftServer s) { return s.getWorld(0); }
    /** The world of that name if it is open. The game puts a world away while nobody is in it and nothing keeps its chunks. */
    public static @Nullable WorldServer openLevel(MinecraftServer s, ResourceKey<World> key) { Integer n = Levels.number(key); return n == null ? null : DimensionManager.getWorld(n); }
    public static boolean hasLevel(ResourceKey<World> key) { Integer n = Levels.number(key); return n != null && DimensionManager.isDimensionRegistered(n); }
    /** The world of that name, opened if it was put away, or null if there is none. */
    public static @Nullable WorldServer getLevel(MinecraftServer s, ResourceKey<World> key) {
        Integer n = Levels.number(key);
        if (n == null || !DimensionManager.isDimensionRegistered(n)) return null;
        WorldServer open = DimensionManager.getWorld(n);
        if (open == null) { DimensionManager.initDimension(n); open = DimensionManager.getWorld(n); }
        return open;
    }
    public static RegistryAccess registryAccess(MinecraftServer s) { return RegistryAccess.GAME; }
    public static RecipeManager getRecipeManager(MinecraftServer s) { return RecipeManager.INSTANCE; }
    public static Scoreboard getScoreboard(MinecraftServer s) { return overworld(s).getScoreboard(); }
    public static Path getServerDirectory(MinecraftServer s) { return s.getDataDirectory().toPath(); }
    public static Path getWorldPath(MinecraftServer s, LevelResource what) { return overworld(s).getSaveHandler().getWorldDirectory().toPath().resolve(what.path()); }
    public static CommandSourceStack createCommandSourceStack(MinecraftServer s) { return new CommandSourceStack(s, 4, false); }
    public static Commands getCommands(MinecraftServer s) { return new Commands(s); }
    public static @Nullable EntityPlayerMP player(PlayerList l, UUID id) { return l.getPlayerByUUID(id); }
    public static boolean isOp(PlayerList l, GameProfile p) { return l.canSendCommands(p); }
    public static Optional<GameProfile> profile(PlayerProfileCache c, UUID id) { return Optional.ofNullable(c.getProfileByUUID(id)); }
}
