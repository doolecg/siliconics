package dev.siliconics.forge;

import dev.siliconics.ChemicalItem;
import dev.siliconics.client.ChemicalItemRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import com.mojang.authlib.GameProfile;
import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.forge.client.CoverView;
import dev.siliconics.forge.compat.CopycatCover;
import dev.siliconics.forge.compat.CuriosWorn;
import dev.siliconics.forge.compat.FramedCover;
import dev.siliconics.forge.compat.SiliconicsGregTech;
import dev.siliconics.forge.compat.SiliconicsMekanism;
import dev.siliconics.mc.CustomPacketPayload;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.platform.Chemicals;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import dev.siliconics.platform.MachineSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.network.NetworkHooks;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;
import org.jspecify.annotations.Nullable;

public final class ForgePlatform implements Platform {
    @Override public <M extends AbstractContainerMenu> MenuType<M> menuType(MenuFactory<M> factory) {
        return IForgeMenuType.create((id, inventory, data) -> factory.create(id, inventory, new RegistryFriendlyByteBuf(data, inventory.player.level().registryAccess())));
    }
    @Override public void openMenu(ServerPlayer player, MenuProvider menu, Consumer<RegistryFriendlyByteBuf> extra) {
        NetworkHooks.openScreen(player, menu, data -> extra.accept(new RegistryFriendlyByteBuf(data, player.level().registryAccess())));
    }
    @Override public void toClient(ServerPlayer player, CustomPacketPayload payload) { ForgeNetwork.send(player, payload); }
    @Override public void toServer(CustomPacketPayload payload) { ForgeNetwork.send(payload); }
    @Override public boolean holdsResources(Level level, BlockEntity entity) {
        if (hasResources(level, entity, null)) return true;
        for (Direction side : Direction.values()) if (hasResources(level, entity, side)) return true;
        return false;
    }

    private static boolean hasResources(Level level, BlockEntity entity, @Nullable Direction side) {
        return entity.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent() || entity.getCapability(ForgeCapabilities.FLUID_HANDLER, side).isPresent()
                || entity.getCapability(ForgeCapabilities.ENERGY, side).isPresent();
    }

    @Override public BlockState applyCoverItem(Level level, BlockEntity entity, ItemStack stack) {
        if (entity instanceof MachineEntity m) m.applyComponentsFromItemStack(stack);
        else {
            CompoundTag kept = BlockItem.getBlockEntityData(stack);
            if (kept != null) {
                CompoundTag whole = entity.saveWithoutMetadata();
                whole.merge(kept);
                entity.load(whole);
            }
        }
        return from(entity.getBlockState(), "framedblocks") ? FramedCover.dressed(level, entity) : entity.getBlockState();
    }
    /** The classes that name another mod are only loaded when it is there. */
    private static boolean from(BlockState state, String mod) { return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(mod) && ModList.get().isLoaded(mod); }

    @Override public @Nullable CompoundTag applyCopycatMaterial(ServerPlayer player, BlockPos pos, BlockState cover, CompoundTag saved, ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        if (!from(cover, "copycats") || !(cover.getBlock() instanceof EntityBlock block)) return null;
        BlockEntity entity = block.newBlockEntity(pos, cover);
        if (entity == null) return null;
        entity.load(saved);
        return CopycatCover.apply(player, entity, stack, hand, hit);
    }

    @Override public CoverModel coverModel(BlockEntity entity) { return CoverView.Render.of(entity); }

    @Override public void facesChanged(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return;
        BlockEntity entity = level.getBlockEntity(pos);
        // A block of another mod may not get over this: some never hand out anything again.
        if (entity == null || !Siliconics.ID.equals(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()).getNamespace())) return;
        // Forge has no other word for "ask again": the handlers go, and the block entity may then hand out new ones.
        entity.invalidateCaps();
        entity.reviveCaps();
    }
    @Override public CreativeModeTab tab(Component title, Supplier<ItemStack> icon, Consumer<Consumer<ItemStack>> items) {
        return CreativeModeTab.builder().title(title).icon(icon).displayItems((parameters, output) -> items.accept(output::accept)).build();
    }
    @Override public void trust(MinecraftServer server) { if (server.getWorldData() instanceof PrimaryLevelData data) data.withConfirmedWarning(true); }
    @Override public boolean modLoaded(String id) { return id.equals("gtceu") ? gregTech() : ModList.get().isLoaded(id); }
    @Override public String version(String id) { return ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString(); }
    @Override public List<ItemStack> worn(Player player) { return modLoaded("curios") ? CuriosWorn.by(player) : List.of(); }

    /** The class that names Mekanism is only loaded when Mekanism is there. */
    private static final class Mod { static final @Nullable ChemicalMod CHEMICALS = ModList.get().isLoaded("mekanism") ? new SiliconicsMekanism() : null; }
    public static @Nullable ChemicalMod chemicalMod() { return Mod.CHEMICALS; }
    /**
     * Whether GregTech is there in a version whose classes we know. Star Technology has one of its own, and version 8 makes its machines in another way.
     * With any other version the game runs as if GregTech were not there, for a pack must never stop because of it.
     */
    public static boolean gregTech() {
        return ModList.get().getModContainerById("gtceu").map(m -> m.getModInfo().getVersion()).filter(Gt::known).isPresent();
    }
    /** The class behind this is only loaded when GregTech is there. */
    private static final class Gt {
        static boolean known(ArtifactVersion v) {
            try {
                return VersionRange.createFromVersionSpec("[1.7,1.7.2-alpha),[7.4,8.0.0-alpha)").containsVersion(v);
            } catch (InvalidVersionSpecificationException e) {
                throw new IllegalStateException(e);
            }
        }
        static final MachineSettings SETTINGS = gregTech() ? new SiliconicsGregTech() : MachineSettings.NONE;
    }
    @Override public MachineSettings settings() { return Gt.SETTINGS; }
    @Override public Chemicals chemicals() { return Mod.CHEMICALS == null ? Chemicals.NONE : Mod.CHEMICALS; }

    /** Works on a copy of one of them, so the stack itself is never changed. */
    @Override public @Nullable Drained drain(ItemStack container) {
        IFluidHandlerItem fluids = single(container);
        if (fluids == null) return null;
        for (int i = 0; i < fluids.getTanks(); i++) {
            FluidStack held = fluids.getFluidInTank(i);
            if (held.isEmpty()) continue;
            FluidStack out = fluids.drain(new FluidStack(held, Integer.MAX_VALUE), IFluidHandler.FluidAction.EXECUTE);
            if (!out.isEmpty() && out.isFluidEqual(held)) return new Drained(out.getFluid(), DataComponentPatch.ofTag(out.getTag()), out.getAmount(), fluids.getContainer());
        }
        return null;
    }

    @Override public @Nullable Filled fill(ItemStack container, Fluid fluid, DataComponentPatch patch, long max) {
        IFluidHandlerItem fluids = max <= 0 ? null : single(container);
        if (fluids == null) return null;
        int in = fluids.fill(new FluidStack(fluid, (int) Math.min(Integer.MAX_VALUE, max), patch.tag()), IFluidHandler.FluidAction.EXECUTE);
        return in > 0 ? new Filled(fluids.getContainer(), in) : null;
    }

    private static @Nullable IFluidHandlerItem single(ItemStack stack) {
        return stack.isEmpty() ? null : FluidUtil.getFluidHandler(stack.copyWithCount(1)).orElse(null);
    }

    /** Protection mods judge the owner, who need not be online. */
    private static FakePlayer standIn(ServerLevel level, UUID owner) { return FakePlayerFactory.get(level, new GameProfile(owner, "[Siliconics]")); }

    @Override public boolean mayPlace(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        return player.mayInteract(level, pos) && !ForgeEventFactory.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos), Direction.UP);
    }

    @Override public boolean mayBreak(ServerLevel level, BlockPos pos, UUID owner) {
        FakePlayer player = standIn(level, owner);
        return player.mayInteract(level, pos) && ForgeHooks.onBlockBreakEvent(level, GameType.SURVIVAL, player, pos) >= 0;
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
        if (!held.isEmpty()) return Keys.in(registries).of(held.getFluid(), DataComponentPatch.ofTag(held.getTag()));
        ResAmount chemical = chemicals().in(stack);
        return chemical == null ? null : chemical.key();
    }

    @Override public boolean loadChunk(ServerLevel level, BlockPos owner, ChunkPos chunk, boolean on) {
        return ForgeChunkManager.forceChunk(level, Siliconics.ID, owner, chunk.x, chunk.z, on, true);
    }

    @Override public Neighbour neighbour(ServerLevel level, BlockPos pos, Direction side) {
        var items = new Caps.Watch<>(level, pos, ForgeCapabilities.ITEM_HANDLER, side);
        var fluids = new Caps.Watch<>(level, pos, ForgeCapabilities.FLUID_HANDLER, side);
        var energy = new Caps.Watch<>(level, pos, ForgeCapabilities.ENERGY, side);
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
                for (StorageNetworks.Link l : links) { ResourcePort all = l.items(); if (all != null) return all; }
                var now = StandIn.through(items.get());
                if (now != lastItems) { lastItems = now; itemPort = now == null ? null : (Object) AccessHandler.port(now) instanceof ResourcePort own ? own : HandlerPort.items(now, level.registryAccess(), spill); }
                return itemPort;
            }
            @Override public @Nullable ResourcePort fluids() {
                if (gone()) return null;
                for (StorageNetworks.Link l : links) { ResourcePort all = l.fluids(); if (all != null) return all; }
                var now = StandIn.through(fluids.get());
                if (now != lastFluids) { lastFluids = now; both = null; fluidPort = now == null ? null : (Object) AccessHandler.port(now) instanceof ResourcePort own ? own : HandlerPort.fluids(now, level.registryAccess()); }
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
                var now = energy.get();
                if (now != lastEnergy) { lastEnergy = now; energyPort = now == null ? null : new HandlerEnergy(now); }
                return energyPort;
            }
        };
    }

    @Override public ItemStack remainder(ItemStack stack) { return stack.getCraftingRemainingItem(); }
    @Override public <E extends BlockEntity> BlockEntityType<E> blockEntityType(dev.siliconics.Reg.EntityFactory<E> make, Block... blocks) {
        return BlockEntityType.Builder.of(make::create, blocks).build(null);
    }
    @Override public int burnTime(ItemStack stack) { return ForgeHooks.getBurnTime(stack, RecipeType.SMELTING); }
    /** This version writes saved data on the server thread as it saves, so it is on disk by the time anybody asks. */
    @Override public void waitForSaves() {}
    @Override public void afterSaves(Runnable then) { then.run(); }

    @Override public @Nullable Entity travel(Entity entity, ServerLevel to, Vec3 pos, Vec3 motion, float yRot, float xRot) {
        // The game leaves riders behind when it moves what they ride on, and lets nothing with riders change dimension.
        List<Entity> riders = List.copyOf(entity.getPassengers());
        riders.forEach(Entity::stopRiding);
        Entity moved = !entity.canChangeDimensions() ? null : entity.level() == to ? here(entity, to, pos, yRot, xRot) : entity.changeDimension(to, new ITeleporter() {
            @Override public PortalInfo getPortalInfo(Entity who, ServerLevel level, Function<ServerLevel, PortalInfo> vanilla) { return new PortalInfo(pos, motion, yRot, xRot); }
            @Override public boolean playTeleportSound(ServerPlayer who, ServerLevel from, ServerLevel level) { return false; }
            @Override public Entity placeEntity(Entity who, ServerLevel from, ServerLevel level, float yaw, Function<Boolean, Entity> place) { return place.apply(false); }
        });
        if (moved == null) {
            riders.forEach(r -> r.startRiding(entity, true));
            return null;
        }
        moved.setDeltaMovement(motion);
        for (Entity rider : riders) {
            Entity there = travel(rider, to, pos, motion, rider.getYRot(), rider.getXRot());
            if (there != null) there.startRiding(moved, true);
        }
        return moved;
    }
    private static Entity here(Entity entity, ServerLevel level, Vec3 pos, float yRot, float xRot) {
        if (entity instanceof ServerPlayer p) p.teleportTo(level, pos.x, pos.y, pos.z, yRot, xRot);
        else {
            entity.moveTo(pos.x, pos.y, pos.z, yRot, xRot);
            entity.setYHeadRot(yRot);
        }
        return entity;
    }

    /** Forge asks an item how it is drawn while the item is being made, so the item itself has to say. */
    @Override public ChemicalItem chemicalItem(Item.Properties properties) {
        return new ChemicalItem(properties) {
            @Override public void initializeClient(Consumer<IClientItemExtensions> consumer) {
                consumer.accept(new IClientItemExtensions() {
                    private ChemicalItemRenderer renderer;
                    @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() { return renderer == null ? renderer = new ChemicalItemRenderer() : renderer; }
                });
            }
        };
    }
    @Override public Component fluidName(Fluid fluid, DataComponentPatch data) { return new FluidStack(fluid, 1, data.tag()).getDisplayName(); }
}
