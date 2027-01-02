package dev.siliconics.platform;

import dev.siliconics.core.ResKey;
import java.util.ServiceLoader;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

/** Everything that differs between mod loaders. */
public interface Platform {
    Platform GET = ServiceLoader.load(Platform.class, Platform.class.getClassLoader()).findFirst()
            .orElseThrow(() -> new IllegalStateException("No loader support found for Siliconics"));

    @FunctionalInterface
    interface MenuFactory<M extends AbstractContainerMenu> { M create(int id, Inventory inventory, RegistryFriendlyByteBuf extra); }

    /** A lasting view of one side of one block. Each call is cheap: the lookup is repeated only after that block changes. */
    interface Neighbour {
        @Nullable ResourcePort items();
        @Nullable ResourcePort fluids();
        @Nullable EnergyPort energy();
    }

    <M extends AbstractContainerMenu> MenuType<M> menuType(MenuFactory<M> factory);
    void openMenu(ServerPlayer player, MenuProvider menu, Consumer<RegistryFriendlyByteBuf> extra);

    void toClient(ServerPlayer player, CustomPacketPayload payload);
    void toServer(CustomPacketPayload payload);

    /** @param side the side of the block at {@code pos} that is touched */
    Neighbour neighbour(ServerLevel level, BlockPos pos, Direction side);
    /** Tells other blocks to look again at what the block at {@code pos} offers. */
    void facesChanged(Level level, BlockPos pos);

    /** Keeps a chunk loaded and ticking on behalf of the block at {@code owner}, or stops doing so. */
    boolean loadChunk(ServerLevel level, BlockPos owner, ChunkPos chunk, boolean on);

    boolean modLoaded(String id);
    /** The version of a loaded mod, or of the game itself as {@code minecraft}. */
    String version(String id);

    /** Whether the game writes saved data to a new file and then swaps it for the old one. Where it writes over the old file, a crash can leave half of one. */
    default boolean swapsSavedData() { return true; }

    boolean holdsResources(Level level, BlockEntity entity);
    BlockState applyCoverItem(Level level, BlockEntity entity, ItemStack stack);

    interface CoverModel {}
    CoverModel coverModel(BlockEntity entity);

    /** Everything the player wears in the slots of another mod, such as Curios. The stacks are the live ones. */
    List<ItemStack> worn(Player player);

    /** What one fluid container holds, and the container once emptied. Amounts are thousandths of a bucket. */
    record Drained(Fluid fluid, DataComponentPatch patch, long amount, ItemStack left) {}
    /** A container after taking {@code amount} thousandths of a bucket. */
    record Filled(ItemStack result, long amount) {}
    /** What emptying one of these would give, or null. The stack is not changed. */
    @Nullable Drained drain(ItemStack container);
    /** What one of these becomes with up to {@code max} poured in, or null if it takes none. The stack is not changed. */
    @Nullable Filled fill(ItemStack container, Fluid fluid, DataComponentPatch patch, long max);

    /** Whether protection lets {@code player} place a block at {@code pos}. Nothing is placed. */
    boolean mayPlace(ServerPlayer player, BlockPos pos);
    /** Whether protection lets {@code owner} break the block at {@code pos}. */
    boolean mayBreak(ServerLevel level, BlockPos pos, UUID owner);
    /** Places the block in {@code stack} at {@code pos} as {@code owner} would, if protection lets them. Uses up what it places. */
    boolean place(ServerLevel level, BlockPos pos, Direction facing, ItemStack stack, UUID owner);
    /**
     * Uses the block at {@code pos} with {@code stack} on its side {@code face}, as {@code owner} would with a right click.
     * Returns what is in their hands after that, or null if nothing happened and the stack is as it was.
     */
    @Nullable List<ItemStack> use(ServerLevel level, BlockPos pos, Direction face, ItemStack stack, UUID owner);
    /** Runs something and returns the items it would have dropped in the world, which then never appear there. */
    List<ItemStack> catching(Runnable what);
    /** The fluid a bucket or tank item holds, or null. */
    @Nullable ResKey fluidIn(RegistryAccess registries, ItemStack stack);

    /** Keeps the game from asking whether this world is safe to open. It asks once for every world with a dimension from a mod. */
    void trust(MinecraftServer server);

    /** Who may use one of the commands under {@code /siliconics}, such as {@code comms.mute}: operators, unless the loader lets the owner of a server choose. */
    default Predicate<CommandSourceStack> mayRun(String command) { return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS); }
    /** Who sees the word {@code /siliconics} that those commands stand under. */
    default Predicate<CommandSourceStack> seesCommands() { return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS); }

    /** What a fluid is called. Not every one can lie in the world, so its block may say nothing. */
    default Component fluidName(Fluid fluid, DataComponentPatch data) {
        Block block = fluid.defaultFluidState().createLegacyBlock().getBlock();
        Identifier id = BuiltInRegistries.FLUID.getKey(fluid);
        return block == Blocks.AIR ? Component.translatableWithFallback(id.toLanguageKey("block"), id.toString()) : block.getName();
    }

    /** The game keeps the output of a creative tab to itself, so each loader has to build the tab. */
    CreativeModeTab tab(Component title, Supplier<ItemStack> icon, Consumer<Consumer<ItemStack>> items);
}
