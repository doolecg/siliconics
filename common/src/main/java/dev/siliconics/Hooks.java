package dev.siliconics;

import com.mojang.brigadier.CommandDispatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.item.crafting.RecipeType;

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
    public static final List<BiConsumer<ServerLevel, ChunkPos>> CHUNK_SAVED = new ArrayList<>();
    public static final List<Consumer<ServerPlayer>> PLAYER_JOINED = new ArrayList<>();
    public static final List<Consumer<ServerPlayer>> PLAYER_LEFT = new ArrayList<>();
    public static final List<Consumer<CommandDispatcher<CommandSourceStack>>> COMMANDS = new ArrayList<>();

    /** A player is crafting: once for each ingredient that is about to be used up. */
    public static final List<BiConsumer<ServerPlayer, ItemStack>> CRAFTED = new ArrayList<>();

    /** Recipe types whose recipes every client is sent. */
    public static final List<Supplier<? extends RecipeType<?>>> SYNCED_RECIPES = new ArrayList<>();

    private Hooks() {}

    public static <T> void run(List<Consumer<T>> hooks, T value) {
        for (Consumer<T> h : hooks) h.accept(value);
    }
}
