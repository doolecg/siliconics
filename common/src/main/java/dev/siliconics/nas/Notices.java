package dev.siliconics.nas;

import com.mojang.serialization.Codec;
import dev.siliconics.Hooks;
import dev.siliconics.Saves;
import dev.siliconics.Text;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.DimensionDataStorage;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.UUIDUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/** What failed while its owner was away, saved with the world until they join, and then said once. */
public final class Notices extends Saves.Data {
    /** A base that falls apart for weeks must not fill the chat or the file. */
    private static final int KEPT = 20;

    private final Map<UUID, List<Component>> waiting = new HashMap<>();

    private static final Codec<Notices> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, ComponentSerialization.CODEC.listOf()).fieldOf("waiting").codec()
            .xmap(read -> {
                Notices n = new Notices();
                read.forEach((owner, lines) -> n.waiting.put(owner, new ArrayList<>(lines)));
                return n;
            }, n -> n.waiting);
    private static final Saves.File<Notices> FILE = Saves.file("notices", Notices::new, CODEC).aside();

    public static void register() { Hooks.PLAYER_JOINED.add(Notices::joined); }

    public static Notices of(MinecraftServer server) { return FILE.of(server); }
    public static Notices of(DimensionDataStorage files) { return FILE.of(files, null); }

    /** Where a thing is, in the words of a notice. */
    public static Component drive(Component where, World level, BlockPos pos) {
        return Text.of("notice.drive", where, pos.getX(), pos.getY(), pos.getZ(), Levels.dimension(level).location().toString());
    }
    public static Component bay(Component where, int bay, World level, BlockPos pos) {
        return Text.of("notice.bay", bay, where, pos.getX(), pos.getY(), pos.getZ(), Levels.dimension(level).location().toString());
    }
    public static Component array(Component where, World level, BlockPos pos) {
        return Text.of("notice.array", where, pos.getX(), pos.getY(), pos.getZ(), Levels.dimension(level).location().toString());
    }

    /** Says the line now if the owner is here, or keeps it for when they join. Nothing is done without an owner. */
    public static void tell(MinecraftServer server, @Nullable UUID owner, Component line) {
        if (owner == null) return;
        EntityPlayerMP player = Servers.player(server.getPlayerList(), owner);
        if (player != null) Players.sendSystemMessage(player, line);
        else of(server).keep(owner, line);
    }

    public void keep(UUID owner, Component line) {
        List<Component> lines = waiting.computeIfAbsent(owner, k -> new ArrayList<>());
        lines.add(line);
        if (lines.size() > KEPT) lines.removeFirst();
        setDirty();
    }

    public List<Component> waiting(UUID owner) { return List.copyOf(waiting.getOrDefault(owner, List.of())); }

    public static void joined(EntityPlayerMP player) {
        Notices notices = of(player.world.getMinecraftServer());
        List<Component> lines = notices.waiting.remove(player.getUniqueID());
        if (lines == null) return;
        lines.forEach((p0) -> Players.sendSystemMessage(player, p0));
        notices.setDirty();
    }
}
