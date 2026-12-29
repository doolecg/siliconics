package dev.siliconics;

import com.mojang.brigadier.CommandDispatcher;
import dev.siliconics.mc.CommandSourceStack;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;

/** Game events the loader passes on. Features add themselves during registration. */
public final class Hooks {
    /** After every server tick. */
    public static final List<Consumer<MinecraftServer>> SERVER_TICK = new ArrayList<>();
    public static final List<Consumer<MinecraftServer>> SERVER_STARTED = new ArrayList<>();
    public static final List<Consumer<MinecraftServer>> SERVER_CONFIG_RELOADED = new ArrayList<>();
    /** The last chance to write state before the world saves and closes. */
    public static final List<Consumer<MinecraftServer>> SERVER_STOPPING = new ArrayList<>();
    /** After the world has saved and closed. */
    public static final List<Consumer<MinecraftServer>> SERVER_STOPPED = new ArrayList<>();
    /** A chunk has been made ready to save and is about to be written, on the server thread. */
    public static final List<BiConsumer<WorldServer, ChunkPos>> CHUNK_SAVED = new ArrayList<>();
    public static final List<Consumer<EntityPlayerMP>> PLAYER_JOINED = new ArrayList<>();
    public static final List<Consumer<EntityPlayerMP>> PLAYER_LEFT = new ArrayList<>();
    public static final List<Consumer<CommandDispatcher<CommandSourceStack>>> COMMANDS = new ArrayList<>();

    /** A player is crafting: once for each ingredient that is about to be used up. */
    public static final List<BiConsumer<EntityPlayerMP, ItemStack>> CRAFTED = new ArrayList<>();

    /** A player clicks an entity. Runs on both sides before the entity reacts, and it does not once somebody returns anything but PASS. */
    public interface EntityUse { EnumActionResult use(EntityPlayer player, Entity entity, EnumHand hand); }
    public static final List<EntityUse> ENTITY_USED = new ArrayList<>();
    public static EnumActionResult entityUsed(EntityPlayer player, Entity entity, EnumHand hand) {
        for (EntityUse h : ENTITY_USED) if (h.use(player, entity, hand) instanceof EnumActionResult r && r != EnumActionResult.PASS) return r;
        return EnumActionResult.PASS;
    }


    private Hooks() {}

    public static <T> void run(List<Consumer<T>> hooks, T value) {
        for (Consumer<T> h : hooks) h.accept(value);
    }
}
