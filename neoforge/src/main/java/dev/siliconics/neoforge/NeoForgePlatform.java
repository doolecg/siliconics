package dev.siliconics.neoforge;

import com.mojang.authlib.GameProfile;
import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.neoforge.client.CoverView;
import dev.siliconics.neoforge.compat.CopycatCover;
import dev.siliconics.neoforge.compat.CuriosWorn;
import dev.siliconics.neoforge.compat.EnderIOCover;
import dev.siliconics.neoforge.compat.FramedCover;
import dev.siliconics.neoforge.compat.SiliconicsMekanism;
import dev.siliconics.platform.Chemicals;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.PrimaryLevelData;
import dev.siliconics.neoforge.compat.SiliconicsGregTech;
import dev.siliconics.platform.MachineSettings;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.items.IItemHandler;
import net.minecraft.world.Containers;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jspecify.annotations.Nullable;

public final class NeoForgePlatform implements Platform {
    static final TicketController CHUNKS = new TicketController(Siliconics.id("relays"));

    @Override public <M extends AbstractContainerMenu> MenuType<M> menuType(MenuFactory<M> factory) { return IMenuTypeExtension.create(factory::create); }
    @Override public void openMenu(ServerPlayer player, MenuProvider menu, Consumer<RegistryFriendlyByteBuf> extra) {
        player.openMenu(new MenuProvider() {
            @Override public Component getDisplayName() { return menu.getDisplayName(); }
            @Override public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player who) { return menu.createMenu(id, inventory, who); }
            @Override public void writeClientSideData(AbstractContainerMenu opened, RegistryFriendlyByteBuf buf) { extra.accept(buf); }
        });
    }
    @Override public void toClient(ServerPlayer player, CustomPacketPayload payload) {
        // A player without the mod's channel, such as one another mod fakes, cannot be sent to.
        if (player.connection.hasChannel(payload)) PacketDistributor.sendToPlayer(player, payload);
    }
    @Override public void toServer(CustomPacketPayload payload) { PacketDistributor.sendToServer(payload); }
    @Override public boolean holdsResources(Level level, BlockEntity entity) {
        if (hasResources(level, entity, null)) return true;
        for (Direction side : Direction.values()) if (hasResources(level, entity, side)) return true;
        return false;
    }

    private static boolean hasResources(Level level, BlockEntity entity, @Nullable Direction side) {
        BlockPos pos = entity.getBlockPos();
        BlockState state = entity.getBlockState();
        return Capabilities.ItemHandler.BLOCK.getCapability(level, pos, state, entity, side) != null
                || Capabilities.FluidHandler.BLOCK.getCapability(level, pos, state, entity, side) != null
                || Capabilities.EnergyStorage.BLOCK.getCapability(level, pos, state, entity, side) != null;
    }

    @Override public BlockState applyCoverItem(Level level, BlockEntity entity, ItemStack stack) {
        BlockState state = entity.getBlockState();
        String namespace = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace();
        if (namespace.equals("framedblocks") && modLoaded("framedblocks")) return FramedCover.apply(level, entity, stack);
        if (namespace.equals("enderio") && modLoaded("enderio")) EnderIOCover.apply(entity, stack);
        else entity.applyComponentsFromItemStack(stack);
        return state;
    }

    @Override public @Nullable CompoundTag applyCopycatMaterial(ServerPlayer player, BlockPos pos, BlockState cover, CompoundTag saved, ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        String namespace = BuiltInRegistries.BLOCK.getKey(cover.getBlock()).getNamespace();
        if (!namespace.equals("copycats") || !modLoaded("copycats") || !(cover.getBlock() instanceof EntityBlock block)) return null;
        BlockEntity entity = block.newBlockEntity(pos, cover);
        if (entity == null) return null;
        entity.loadWithComponents(saved, player.registryAccess());
        return CopycatCover.apply(player, entity, stack, hand, hit);
    }

    @Override public CoverModel coverModel(BlockEntity entity) { return CoverView.Render.of(entity); }

    @Override public void facesChanged(Level level, BlockPos pos) { level.invalidateCapabilities(pos); }
    @Override public CreativeModeTab tab(Component title, Supplier<ItemStack> icon, Consumer<Consumer<ItemStack>> items) {
        return CreativeModeTab.builder().title(title).icon(icon).displayItems((parameters, output) -> items.accept(output::accept)).build();
    }
    @Override public void trust(MinecraftServer server) { if (server.getWorldData() instanceof PrimaryLevelData data) data.withConfirmedWarning(true); }
    @Override public boolean modLoaded(String id) { return id.equals("gtceu") ? gregTech() : ModList.get().isLoaded(id); }
    @Override public String version(String id) { return ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString(); }
    /** The class that names Curios is only loaded when Curios is there. */
    @Override public List<ItemStack> worn(Player player) { return modLoaded("curios") ? CuriosWorn.by(player) : List.of(); }

    /** The class that names Mekanism is only loaded when Mekanism is there. */
    private static final class Mod { static final @Nullable ChemicalMod CHEMICALS = ModList.get().isLoaded("mekanism") ? new SiliconicsMekanism() : null; }
    public static @Nullable ChemicalMod chemicalMod() { return Mod.CHEMICALS; }
    /**
     * Whether GregTech is there in a version whose classes we know. Version 8 makes its machines in another way and has no release yet.
     * With any other version the game runs as if GregTech were not there, for a pack must never stop because of it.
     */
    public static boolean gregTech() {
        return ModList.get().getModContainerById("gtceu").map(m -> m.getModInfo().getVersion())
                .filter(v -> v.getMajorVersion() == 7).isPresent();
    }
    /** The class behind this is only loaded when GregTech is there. */
    private static final class Gt { static final MachineSettings SETTINGS = gregTech() ? new SiliconicsGregTech() : MachineSettings.NONE; }
    @Override public MachineSettings settings() { return Gt.SETTINGS; }
    @Override public Chemicals chemicals() { return Mod.CHEMICALS == null ? Chemicals.NONE : Mod.CHEMICALS; }

    /** Works on a copy of one of them, so the stack itself is never changed. */
    @Override public @Nullable Drained drain(ItemStack container) {
        IFluidHandlerItem fluids = single(container);
        if (fluids == null) return null;
        for (int i = 0; i < fluids.getTanks(); i++) {
            FluidStack held = fluids.getFluidInTank(i);
            if (held.isEmpty()) continue;
            FluidStack out = fluids.drain(held.copyWithAmount(Integer.MAX_VALUE), IFluidHandler.FluidAction.EXECUTE);
            if (!out.isEmpty() && FluidStack.isSameFluidSameComponents(out, held)) return new Drained(out.getFluid(), out.getComponentsPatch(), out.getAmount(), fluids.getContainer());
        }
        return null;
    }

    @Override public @Nullable Filled fill(ItemStack container, Fluid fluid, DataComponentPatch patch, long max) {
        IFluidHandlerItem fluids = max <= 0 ? null : single(container);
        if (fluids == null) return null;
        int in = fluids.fill(new FluidStack(fluid.builtInRegistryHolder(), (int) Math.min(Integer.MAX_VALUE, max), patch), IFluidHandler.FluidAction.EXECUTE);
        return in > 0 ? new Filled(fluids.getContainer(), in) : null;
    }

    private static @Nullable IFluidHandlerItem single(ItemStack stack) {
        return stack.isEmpty() ? null : FluidUtil.getFluidHandler(stack.copyWithCount(1)).orElse(null);
    }

    /** Protection mods judge the owner, who need not be online. */
    private static FakePlayer standIn(ServerLevel level, UUID owner) { return FakePlayerFactory.get(level, new GameProfile(owner, "[Siliconics]")); }

    @Override public boolean mayPlace(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        return player.mayInteract(level, pos) && !EventHooks.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos), Direction.UP);
    }

    @Override public boolean mayBreak(ServerLevel level, BlockPos pos, UUID owner) {
        FakePlayer player = standIn(level, owner);
        return player.mayInteract(level, pos) && !CommonHooks.fireBlockBreak(level, GameType.SURVIVAL, player, pos, level.getBlockState(pos)).isCanceled();
    }

    @Override public boolean place(ServerLevel level, BlockPos pos, Direction facing, ItemStack stack, UUID owner) {
        FakePlayer player = standIn(level, owner);
        if (!player.mayInteract(level, pos)) return false;
        ItemStack before = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        try {
            Vec3 hit = Vec3.atCenterOf(pos);
            return stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, facing.getOpposite(), pos, false))).consumesAction();
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, before);
        }
    }

    @Override public @Nullable List<ItemStack> use(ServerLevel level, BlockPos pos, Direction face, ItemStack stack, UUID owner) {
        FakePlayer player = standIn(level, owner);
        if (!player.mayInteract(level, pos)) return null;
        Vec3 at = Vec3.atCenterOf(pos);
        player.setPos(at.add(face.getStepX(), face.getStepY() - player.getEyeHeight(), face.getStepZ()));
        player.setYRot(face.getAxis().isVertical() ? 0 : face.getOpposite().toYRot());
        player.setXRot(face == Direction.UP ? 90 : face == Direction.DOWN ? -90 : 0);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        try {
            BlockHitResult hit = new BlockHitResult(at.relative(face, 0.5), face, pos, false);
            boolean done = player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, hit).consumesAction();
            if (!done) return null;
            List<ItemStack> held = new ArrayList<>();
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (!player.getInventory().getItem(i).isEmpty()) held.add(player.getInventory().getItem(i));
            return held;
        } finally {
            player.getInventory().clearContent();
        }
    }

    private static @Nullable List<ItemStack> caught;
    static void joining(EntityJoinLevelEvent event) {
        if (caught == null || event.loadedFromDisk() || event.getEntity().getClass() != ItemEntity.class) return;
        caught.add(((ItemEntity) event.getEntity()).getItem().copy());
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
        FluidStack held = FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY);
        if (!held.isEmpty()) return Keys.in(registries).of(held.getFluid(), held.getComponentsPatch());
        ResAmount chemical = chemicals().in(stack);
        return chemical == null ? null : chemical.key();
    }

    @Override public boolean loadChunk(ServerLevel level, BlockPos owner, ChunkPos chunk, boolean on) {
        return CHUNKS.forceChunk(level, owner, chunk.x, chunk.z, on, true);
    }

    @Override public Neighbour neighbour(ServerLevel level, BlockPos pos, Direction side) {
        var items = BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK, level, pos, side);
        var fluids = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, level, pos, side);
        var energy = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, pos, side);
        var chemicals = chemicalMod() == null ? null : chemicalMod().beside(level, pos, side);
        // What a block hands out and will not take back is dropped where it stands, rather than lost.
        Consumer<ItemStack> spill = stack -> {
            Siliconics.LOG.warn("Dropped {} at {}: the block there would not take it back", stack, pos);
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
        };
        List<StorageNetworks.Link> links = StorageNetworks.ALL.stream().map(n -> n.link(level, pos, side)).toList();
        return new Neighbour() {
            private @Nullable IItemHandler lastItems;
            private @Nullable IFluidHandler lastFluids;
            private @Nullable IEnergyStorage lastEnergy;
            private @Nullable ResourcePort itemPort, fluidPort;
            private @Nullable EnergyPort energyPort;
            private @Nullable ChemicalStore lastChemicals;
            private @Nullable ResourcePort chemicalPort, both;

            /** The next block may lie in a chunk that is on its way out, where changes are no longer saved. */
            private boolean gone() { return !level.isLoaded(pos); }

            // A whole network comes before the few slots that the same block may show as well.
            @Override public @Nullable ResourcePort items() {
                if (gone()) return null;
                for (StorageNetworks.Link l : links) if (l.items() instanceof ResourcePort all) return all;
                var now = StandIn.through(items.getCapability());
                if (now != lastItems) { lastItems = now; itemPort = now == null ? null : AccessHandler.port(now) instanceof ResourcePort own ? own : HandlerPort.items(now, level.registryAccess(), spill); }
                return itemPort;
            }
            @Override public @Nullable ResourcePort fluids() {
                if (gone()) return null;
                for (StorageNetworks.Link l : links) if (l.fluids() instanceof ResourcePort all) return all;
                var now = StandIn.through(fluids.getCapability());
                if (now != lastFluids) { lastFluids = now; both = null; fluidPort = now == null ? null : AccessHandler.port(now) instanceof ResourcePort own ? own : HandlerPort.fluids(now, level.registryAccess()); }
                // One that is a whole network has the chemicals in it.
                return chemicals == null || fluidPort != null && fluidPort.foreign() ? fluidPort : withChemicals();
            }
            private @Nullable ResourcePort withChemicals() {
                var now = chemicals.get();
                if (now != lastChemicals) { lastChemicals = now; both = null; chemicalPort = now == null ? null : HandlerPort.chemicals(now, level.registryAccess()); }
                if (fluidPort == null || chemicalPort == null) return fluidPort == null ? chemicalPort : fluidPort;
                if (both == null) both = new HandlerPort.Both(fluidPort, chemicalPort);
                return both;
            }
            @Override public @Nullable EnergyPort energy() {
                if (gone()) return null;
                var now = energy.getCapability();
                if (now != lastEnergy) { lastEnergy = now; energyPort = now == null ? null : new HandlerEnergy(now); }
                return energyPort;
            }
        };
    }

    @Override public ItemStack remainder(ItemStack stack) { return stack.getCraftingRemainingItem(); }
    @Override public <E extends BlockEntity> BlockEntityType<E> blockEntityType(dev.siliconics.Reg.EntityFactory<E> make, Block... blocks) {
        return BlockEntityType.Builder.of(make::create, blocks).build(null);
    }
    @Override public int burnTime(ItemStack stack) { return stack.getBurnTime(RecipeType.SMELTING); }
    @Override public void waitForSaves() { IOUtilities.waitUntilIOWorkerComplete(); }
    @Override public void writeLater(java.nio.file.Path file, java.util.function.Supplier<net.minecraft.nbt.CompoundTag> tag) {
        IOUtilities.withIOWorker(() -> {
            try {
                IOUtilities.writeNbtCompressed(tag.get(), file);
            } catch (java.io.IOException | RuntimeException e) {
                Siliconics.LOG.error("Could not save {}", file, e);
            }
        });
    }
    @Override public void afterSaves(Runnable then) { IOUtilities.withIOWorker(then); }
    @Override public Component fluidName(Fluid fluid, DataComponentPatch data) { return new FluidStack(fluid.builtInRegistryHolder(), 1, data).getHoverName(); }
}
