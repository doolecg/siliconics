package dev.siliconics.forge;

import com.mojang.authlib.GameProfile;
import dev.siliconics.Keys;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.forge.compat.BaublesWorn;
import dev.siliconics.forge.compat.SiliconicsMekanism;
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
import dev.siliconics.mc.Stacks;
import dev.siliconics.platform.Chemicals;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketPlayerPosLook;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.ThreadedFileIOBase;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

public final class ForgePlatform implements Platform {
    @Override public <M extends Container> MenuType<M> menuType(MenuFactory<M> factory) { return new MenuType<>(factory); }
    @Override public void openMenu(EntityPlayerMP player, MenuProvider menu, Consumer<RegistryFriendlyByteBuf> extra) { ForgeNetwork.open(player, menu, extra); }
    @Override public void toClient(EntityPlayerMP player, CustomPacketPayload payload) { ForgeNetwork.toClient(player, payload); }
    @Override public void toServer(CustomPacketPayload payload) { ForgeNetwork.toServer(payload); }

    @Override public boolean holdsResources(World level, TileEntity entity) {
        if (hasResources(entity, null)) return true;
        for (EnumFacing side : EnumFacing.values()) if (hasResources(entity, side)) return true;
        return false;
    }
    private static boolean hasResources(TileEntity entity, @Nullable EnumFacing side) {
        return Far.items(entity, side) != null || Far.fluids(entity, side) != null || Far.energy(entity, side) != null;
    }

    /** Items keep what a block entity needs under one name here, and the game itself puts it there when a block is placed. */
    @Override public IBlockState applyCoverItem(World level, TileEntity entity, ItemStack stack) {
        NBTTagCompound kept = stack.getSubCompound("BlockEntityTag");
        if (kept != null) {
            NBTTagCompound all = entity.writeToNBT(new NBTTagCompound());
            all.merge(kept);
            all.setInteger("x", entity.getPos().getX());
            all.setInteger("y", entity.getPos().getY());
            all.setInteger("z", entity.getPos().getZ());
            entity.readFromNBT(all);
        }
        return level.getBlockState(entity.getPos());
    }

    /** Copycat blocks came with later versions. */
    @Override public @Nullable NBTTagCompound applyCopycatMaterial(EntityPlayerMP player, BlockPos pos, IBlockState cover, NBTTagCompound saved, ItemStack stack, EnumHand hand, BlockHitResult hit) { return null; }

    /** What a covered cable looks like. The model asks the block entity itself, through the world it is shown in. */
    public record Cover(TileEntity entity) implements CoverModel {}
    @Override public CoverModel coverModel(TileEntity entity) { return new Cover(entity); }

    @Override public void facesChanged(World level, BlockPos pos) { if (level instanceof WorldServer server) FaceChanges.add(server, pos); }

    @Override public CreativeModeTab tab(Component title, Supplier<ItemStack> icon, Consumer<Consumer<ItemStack>> items) { return new CreativeModeTab(Siliconics.ID, title, icon, items); }
    /** 1.12.2 never asks. */
    @Override public void trust(MinecraftServer server) {}
    @Override public boolean modLoaded(String id) { return Loader.isModLoaded(id); }
    @Override public String version(String id) { return id.equals("minecraft") ? Loader.MC_VERSION : Loader.instance().getIndexedModList().get(id).getVersion(); }
    static final boolean BAUBLES = Loader.isModLoaded("baubles");
    @Override public List<ItemStack> worn(EntityPlayer player) { return BAUBLES ? BaublesWorn.by(player) : List.of(); }

    /** Mekanism's class is touched only if the mod is there. */
    private static final class Mod { static final @Nullable ChemicalMod CHEMICALS = Loader.isModLoaded("mekanism") ? new SiliconicsMekanism() : null; }
    public static @Nullable ChemicalMod chemicalMod() { return Mod.CHEMICALS; }
    @Override public Chemicals chemicals() { return Mod.CHEMICALS == null ? Chemicals.NONE : Mod.CHEMICALS; }

    /** Works on a copy of one of them, so the stack itself is never changed. */
    @Override public @Nullable Drained drain(ItemStack container) {
        IFluidHandlerItem fluids = single(container);
        if (fluids == null) return null;
        for (IFluidTankProperties tank : fluids.getTankProperties()) {
            FluidStack held = tank.getContents();
            if (held == null || held.amount <= 0) continue;
            FluidStack out = fluids.drain(new FluidStack(held, Integer.MAX_VALUE), true);
            if (out != null && out.amount > 0 && out.isFluidEqual(held)) return new Drained(Fluid.of(out.getFluid()), FluidStacks.patch(out), out.amount, fluids.getContainer());
        }
        return null;
    }

    @Override public @Nullable Filled fill(ItemStack container, Fluid fluid, DataComponentPatch patch, long max) {
        IFluidHandlerItem fluids = max <= 0 ? null : single(container);
        FluidStack offered = FluidStacks.of(fluid, patch, max);
        if (fluids == null || offered == null) return null;
        int in = fluids.fill(offered, true);
        return in > 0 ? new Filled(fluids.getContainer(), in) : null;
    }

    private static @Nullable IFluidHandlerItem single(ItemStack stack) { return stack.isEmpty() ? null : FluidUtil.getFluidHandler(Stacks.copyWithCount(stack, 1)); }

    // ------------------------------------------------------------------ acting as somebody
    /** Swallows what is sent to a player who is not there. Without one the game and other mods stumble over a missing connection. */
    private static final class Nowhere extends NetHandlerPlayServer {
        Nowhere(MinecraftServer server, EntityPlayerMP player) { super(server, new NetworkManager(EnumPacketDirection.SERVERBOUND), player); }
        @Override public void sendPacket(Packet<?> packet) {}
        @Override public void disconnect(ITextComponent why) {}
        @Override public void update() {}
        @Override public void setPlayerLocation(double x, double y, double z, float yaw, float pitch, java.util.Set<SPacketPlayerPosLook.EnumFlags> relative) {
            player.setPositionAndRotation(x, y, z, yaw, pitch);
        }
    }

    /** Protection mods judge the owner, who need not be online. */
    private static FakePlayer standIn(WorldServer level, UUID owner) {
        FakePlayer player = FakePlayerFactory.get(level, new GameProfile(owner, "[Siliconics]"));
        if (player.connection == null) new Nowhere(level.getMinecraftServer(), player);
        return player;
    }

    @Override public boolean mayPlace(EntityPlayerMP player, BlockPos pos) {
        WorldServer level = player.getServerWorld();
        return level.isBlockModifiable(player, pos)
                && !ForgeEventFactory.onPlayerBlockPlace(player, BlockSnapshot.getBlockSnapshot(level, pos), EnumFacing.UP, EnumHand.MAIN_HAND).isCanceled();
    }

    @Override public boolean mayBreak(WorldServer level, BlockPos pos, UUID owner) {
        FakePlayer player = standIn(level, owner);
        return level.isBlockModifiable(player, pos) && !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player));
    }

    @Override public boolean place(WorldServer level, BlockPos pos, EnumFacing facing, ItemStack stack, UUID owner) {
        FakePlayer player = standIn(level, owner);
        if (!level.isBlockModifiable(player, pos)) return false;
        ItemStack before = player.getHeldItemMainhand();
        player.setHeldItem(EnumHand.MAIN_HAND, stack);
        try {
            return ForgeHooks.onPlaceItemIntoWorld(stack, player, level, pos, facing.getOpposite(), 0.5f, 0.5f, 0.5f, EnumHand.MAIN_HAND) == EnumActionResult.SUCCESS;
        } finally {
            player.setHeldItem(EnumHand.MAIN_HAND, before);
        }
    }

    @Override public @Nullable List<ItemStack> use(WorldServer level, BlockPos pos, EnumFacing face, ItemStack stack, UUID owner) {
        FakePlayer player = standIn(level, owner);
        if (!level.isBlockModifiable(player, pos)) return null;
        player.setPositionAndRotation(pos.getX() + 0.5 + face.getXOffset(), pos.getY() + 0.5 + face.getYOffset() - player.getEyeHeight(), pos.getZ() + 0.5 + face.getZOffset(),
                face.getAxis().isVertical() ? 0 : face.getOpposite().getHorizontalAngle(), face == EnumFacing.UP ? 90 : face == EnumFacing.DOWN ? -90 : 0);
        player.inventory.clear();
        player.setHeldItem(EnumHand.MAIN_HAND, stack);
        try {
            float x = 0.5f + face.getXOffset() * 0.5f, y = 0.5f + face.getYOffset() * 0.5f, z = 0.5f + face.getZOffset() * 0.5f;
            boolean done = player.interactionManager.processRightClickBlock(player, level, stack, EnumHand.MAIN_HAND, pos, face, x, y, z) == EnumActionResult.SUCCESS;
            // A chest counts who has it open.
            if (player.openContainer != player.inventoryContainer) player.closeContainer();
            if (!done) return null;
            List<ItemStack> held = new ArrayList<>();
            for (int i = 0; i < player.inventory.getSizeInventory(); i++) if (!player.inventory.getStackInSlot(i).isEmpty()) held.add(player.inventory.getStackInSlot(i));
            return held;
        } finally {
            player.inventory.clear();
        }
    }

    private static @Nullable List<ItemStack> caught;
    static void joining(EntityJoinWorldEvent event) {
        // One that is read with its chunk has been given to that chunk already.
        if (caught == null || event.getEntity().getClass() != EntityItem.class || event.getEntity().addedToChunk) return;
        caught.add(((EntityItem) event.getEntity()).getItem().copy());
        event.setCanceled(true);
    }
    @Override public List<ItemStack> catching(Runnable what) {
        List<ItemStack> out = new ArrayList<>(), before = caught;
        caught = out;
        try {
            what.run();
        } finally {
            caught = before;
        }
        return out;
    }

    @Override public @Nullable ResKey fluidIn(RegistryAccess registries, ItemStack stack) {
        FluidStack held = stack.isEmpty() ? null : FluidUtil.getFluidContained(stack);
        if (held != null && held.amount > 0) return FluidStacks.key(Keys.in(registries), held);
        ResAmount chemical = chemicals().in(stack);
        return chemical == null ? null : chemical.key();
    }

    @Override public boolean loadChunk(WorldServer level, BlockPos owner, ChunkPos chunk, boolean on) { return LoadedChunks.set(level, owner, chunk, on); }
    @Override public void visit(WorldServer level, BlockPos at, Collection<ChunkPos> land) { LoadedChunks.visit(level, at, land); }

    @Override public Neighbour neighbour(WorldServer level, BlockPos pos, EnumFacing side) {
        // What a block hands out and will not take back is dropped where it stands, rather than lost.
        Consumer<ItemStack> spill = stack -> {
            Siliconics.LOG.warn("Dropped {} at {}: the block there would not take it back", stack, pos);
            InventoryHelper.spawnItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
        };
        Supplier<@Nullable ChemicalStore> chemicals = chemicalMod() == null ? null : chemicalMod().beside(level, pos, side);
        List<StorageNetworks.Link> links = StorageNetworks.ALL.stream().map(n -> n.link(level, pos, side)).toList();
        return new Neighbour() {
            private @Nullable IItemHandler lastItems;
            private @Nullable IFluidHandler lastFluids;
            private @Nullable IEnergyStorage lastEnergy;
            private @Nullable ResourcePort itemPort, fluidPort;
            private @Nullable EnergyPort energyPort;
            private @Nullable ChemicalStore lastChemicals;
            private @Nullable ResourcePort chemicalPort, both;

            /** Nothing says when a block changes what it offers on 1.12.2, so it is asked each time. */
            private @Nullable TileEntity there() { return level.isBlockLoaded(pos) ? level.getTileEntity(pos) : null; }

            // A whole network comes before the few slots that the same block may show as well.
            @Override public @Nullable ResourcePort items() {
                for (StorageNetworks.Link l : links) if (l.items() instanceof ResourcePort all) return all;
                IItemHandler now = Far.items(there(), side);
                if (now != lastItems) { lastItems = now; itemPort = now == null ? null : HandlerPort.items(now, RegistryAccess.GAME, spill); }
                return itemPort;
            }
            @Override public @Nullable ResourcePort fluids() {
                for (StorageNetworks.Link l : links) if (l.fluids() instanceof ResourcePort all) return all;
                IFluidHandler now = Far.fluids(there(), side);
                if (now != lastFluids) { lastFluids = now; fluidPort = now == null ? null : HandlerPort.fluids(now, RegistryAccess.GAME); both = null; }
                return chemicals == null ? fluidPort : withChemicals();
            }
            private @Nullable ResourcePort withChemicals() {
                ChemicalStore now = chemicals.get();
                if (now != lastChemicals) { lastChemicals = now; both = null; chemicalPort = now == null ? null : HandlerPort.chemicals(now, RegistryAccess.GAME); }
                if (fluidPort == null || chemicalPort == null) return fluidPort == null ? chemicalPort : fluidPort;
                if (both == null) both = new HandlerPort.Both(fluidPort, chemicalPort);
                return both;
            }
            @Override public @Nullable EnergyPort energy() {
                IEnergyStorage now = Far.energy(there(), side);
                if (now != lastEnergy) { lastEnergy = now; energyPort = now == null ? null : new HandlerEnergy(now); }
                return energyPort;
            }
        };
    }

    @Override public ItemStack remainder(ItemStack stack) { return ForgeHooks.getContainerItem(stack); }
    @Override public <E extends TileEntity> BlockEntityType<E> blockEntityType(Reg.EntityFactory<E> make, Block... blocks) { return new BlockEntityType<>(make::create, blocks); }
    @Override public int burnTime(ItemStack stack) { return TileEntityFurnace.getItemBurnTime(stack); }
    @Override public void waitForSaves() {
        try {
            ThreadedFileIOBase.getThreadedIOInstance().waitForFinish();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
    @Override public void afterSaves(Runnable then) {
        ThreadedFileIOBase.getThreadedIOInstance().queueIO(() -> {
            try {
                then.run();
            } catch (RuntimeException e) {
                // This thread writes every chunk of the game, so nothing may stop it.
                Siliconics.LOG.error("A task after saving failed", e);
            }
            return false;
        });
    }
}
