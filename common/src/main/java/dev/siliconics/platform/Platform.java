package dev.siliconics.platform;

import dev.siliconics.core.ResKey;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.CreativeModeTab;
import dev.siliconics.mc.CustomPacketPayload;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import java.util.Collection;
import java.util.List;
import java.util.ServiceLoader;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Everything that differs between mod loaders. */
public interface Platform {
    Platform GET = ServiceLoader.load(Platform.class, Platform.class.getClassLoader()).findFirst()
            .orElseThrow(() -> new IllegalStateException("No loader support found for Siliconics"));

    @FunctionalInterface
    interface MenuFactory<M extends Container> { M create(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra); }

    /** A lasting view of one side of one block. Each call is cheap: the lookup is repeated only after that block changes. */
    interface Neighbour {
        @Nullable ResourcePort items();
        /** Its fluids and its chemicals. */
        @Nullable ResourcePort fluids();
        @Nullable EnergyPort energy();
    }

    <M extends Container> MenuType<M> menuType(MenuFactory<M> factory);
    void openMenu(EntityPlayerMP player, MenuProvider menu, Consumer<RegistryFriendlyByteBuf> extra);

    void toClient(EntityPlayerMP player, CustomPacketPayload payload);
    void toServer(CustomPacketPayload payload);

    /** @param side the side of the block at {@code pos} that is touched */
    Neighbour neighbour(WorldServer level, BlockPos pos, EnumFacing side);
    /** Tells other blocks to look again at what the block at {@code pos} offers. */
    void facesChanged(World level, BlockPos pos);

    /** Keeps a chunk loaded and ticking on behalf of the block at {@code owner}, or stops doing so. */
    boolean loadChunk(WorldServer level, BlockPos owner, ChunkPos chunk, boolean on);
    /** Holds this land round a place for a few seconds, for somebody who is about to arrive there. Not remembered when the world is saved. */
    void visit(WorldServer level, BlockPos at, Collection<ChunkPos> land);

    boolean modLoaded(String id);
    /** The version of a loaded mod, or of the game itself as {@code minecraft}. */
    String version(String id);

    boolean holdsResources(World level, TileEntity entity);
    IBlockState applyCoverItem(World level, TileEntity entity, ItemStack stack);

    @Nullable NBTTagCompound applyCopycatMaterial(EntityPlayerMP player, BlockPos pos, IBlockState cover, NBTTagCompound saved, ItemStack stack, EnumHand hand, BlockHitResult hit);

    interface CoverModel {}
    CoverModel coverModel(TileEntity entity);

    /** Everything the player wears in the slots of another mod, such as Curios. The stacks are the live ones. */
    List<ItemStack> worn(EntityPlayer player);

    /** What one fluid container holds, and the container once emptied. Amounts are thousandths of a bucket. */
    record Drained(Fluid fluid, DataComponentPatch patch, long amount, ItemStack left) {}
    /** A container after taking {@code amount} thousandths of a bucket. */
    record Filled(ItemStack result, long amount) {}
    /** What emptying one of these would give, or null. The stack is not changed. */
    @Nullable Drained drain(ItemStack container);
    /** What one of these becomes with up to {@code max} poured in, or null if it takes none. The stack is not changed. */
    @Nullable Filled fill(ItemStack container, Fluid fluid, DataComponentPatch patch, long max);

    /** Whether protection lets {@code player} place a block at {@code pos}. Nothing is placed. */
    boolean mayPlace(EntityPlayerMP player, BlockPos pos);
    /** Whether protection lets {@code owner} break the block at {@code pos}. */
    boolean mayBreak(WorldServer level, BlockPos pos, UUID owner);
    /** Places the block in {@code stack} at {@code pos} as {@code owner} would, if protection lets them. Uses up what it places. */
    boolean place(WorldServer level, BlockPos pos, EnumFacing facing, ItemStack stack, UUID owner);
    /**
     * Uses the block at {@code pos} with {@code stack} on its side {@code face}, as {@code owner} would with a right click.
     * Returns what is in their hands after that, or null if nothing happened and the stack is as it was.
     */
    @Nullable List<ItemStack> use(WorldServer level, BlockPos pos, EnumFacing face, ItemStack stack, UUID owner);
    /** Runs something and returns the items it would have dropped in the world, which then never appear there. */
    List<ItemStack> catching(Runnable what);
    /** The chemicals of another mod, or {@link Chemicals#NONE}. */
    Chemicals chemicals();
    /** The fluid or chemical a bucket or tank item holds, or null. */
    @Nullable ResKey fluidIn(RegistryAccess registries, ItemStack stack);

    /** What stays behind when one of these is used up in crafting or burnt, such as an empty bucket. */
    ItemStack remainder(ItemStack stack);
    /** A block entity type. The loader registers its class with the game. */
    <E extends TileEntity> BlockEntityType<E> blockEntityType(
            dev.siliconics.Reg.EntityFactory<E> make, Block... blocks);

    /** How many ticks one of these burns for in a furnace, or 0 if it is no fuel. Mods add fuels through the loader. */
    int burnTime(ItemStack stack);
    /** Waits until saved data handed to the game has reached its files. The loader writes them on another thread. */
    void waitForSaves();
    /** Runs this on that other thread, once all saved data handed over until now has reached its files. */
    void afterSaves(Runnable then);

    /** Keeps the game from asking whether this world is safe to open. It asks once for every world with a dimension from a mod. */
    void trust(MinecraftServer server);

    /** The game keeps the output of a creative tab to itself, so each loader has to build the tab. */
    CreativeModeTab tab(Component title, Supplier<ItemStack> icon, Consumer<Consumer<ItemStack>> items);
}
