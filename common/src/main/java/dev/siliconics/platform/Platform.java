package dev.siliconics.platform;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Entity;
import dev.siliconics.core.ResKey;
import java.util.ServiceLoader;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import dev.siliconics.mc.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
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
        /** Its fluids and its chemicals. */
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

    /** The item that shows a chemical, which a loader may have to tell how it is drawn as it is made. */
    default dev.siliconics.ChemicalItem chemicalItem(net.minecraft.world.item.Item.Properties properties) { return new dev.siliconics.ChemicalItem(properties); }

    /**
     * Moves an entity, to another dimension if need be. Returns it as it is there, which is a new object for anything but a
      * player, or null if another mod refused. What rides on it goes along.
     */
    @Nullable Entity travel(Entity entity, ServerLevel to, Vec3 pos, Vec3 motion, float yRot, float xRot);

    boolean modLoaded(String id);
    /** The version of a loaded mod, or of the game itself as {@code minecraft}. */
    String version(String id);

    boolean holdsResources(Level level, BlockEntity entity);
    BlockState applyCoverItem(Level level, BlockEntity entity, ItemStack stack);

    @Nullable CompoundTag applyCopycatMaterial(ServerPlayer player, BlockPos pos, BlockState cover, CompoundTag saved, ItemStack stack, InteractionHand hand, BlockHitResult hit);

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
    /** The chemicals of another mod, or {@link Chemicals#NONE}. */
    Chemicals chemicals();
    /** The machine settings of another mod, or {@link MachineSettings#NONE}. */
    MachineSettings settings();
    /** The fluid or chemical a bucket or tank item holds, or null. */
    @Nullable ResKey fluidIn(RegistryAccess registries, ItemStack stack);

    /** What stays behind when one of these is used up in crafting or burnt, such as an empty bucket. */
    ItemStack remainder(ItemStack stack);
    /** A block entity type. The game's interface for making one is public only to loaders on 1.21.1. */
    <E extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityType<E> blockEntityType(
            dev.siliconics.Reg.EntityFactory<E> make, net.minecraft.world.level.block.Block... blocks);

    /** How many ticks one of these burns for in a furnace, or 0 if it is no fuel. Fuel lives in loader data on 1.21.1. */
    int burnTime(ItemStack stack);
    /** Waits until saved data handed to the game has reached its files. The loader writes them on another thread. */
    void waitForSaves();
    /** Runs this on that other thread, once all saved data handed over until now has reached its files. */
    void afterSaves(Runnable then);

    /** Keeps the game from asking whether this world is safe to open. It asks once for every world with a dimension from a mod. */
    void trust(MinecraftServer server);

    /** What a fluid is called. Not every one can lie in the world, so its block may say nothing. */
    default Component fluidName(Fluid fluid, DataComponentPatch data) {
        Block block = fluid.defaultFluidState().createLegacyBlock().getBlock();
        ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid);
        return block == Blocks.AIR ? Component.translatableWithFallback(id.toLanguageKey("block"), id.toString()) : block.getName();
    }

    /** The game keeps the output of a creative tab to itself, so each loader has to build the tab. */
    CreativeModeTab tab(Component title, Supplier<ItemStack> icon, Consumer<Consumer<ItemStack>> items);
}
