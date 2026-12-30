package dev.siliconics.block;

import dev.siliconics.Saves;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.BaseBlockEntity;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ContainerHelper;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.CustomData;
import dev.siliconics.mc.DataComponentInput;
import dev.siliconics.mc.HolderLookup;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.ProblemReporter;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TagValueInput;
import dev.siliconics.mc.Tiles;
import dev.siliconics.mc.UUIDUtil;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Owned;
import dev.siliconics.platform.Platform;
import dev.siliconics.rack.Rack;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * Base of every machine block entity. It joins its devices to the network, remembers its owner, and sends its look to clients.
 * A machine with a screen also implements {@link MenuProvider}.
 */
public abstract class MachineEntity extends BaseBlockEntity implements DeviceHost, Owned {
    private @Nullable UUID owner;
    private boolean muted;

    protected MachineEntity(BlockEntityType<?> type, BlockPos pos, IBlockState state) { super(type, pos, state); }

    /** Most machines hold one device, or none if they take no cable. */
    protected @Nullable NetDevice device() { return null; }
    @Override public void devices(Consumer<NetDevice> seen) { NetDevice d = device(); if (d != null) seen.accept(d); }
    @Override public @Nullable NetDevice deviceAt(EnumFacing side, double y) { return device(); }

    /** Its module slots, or null for a machine without any. */
    public @Nullable Upgrades upgrades() { return null; }

    /** What it does with items at its sides, or null for a machine that does nothing there by itself. */
    public @Nullable Sides sides() { return null; }

    /** For {@link Ticks}. Network devices should use {@link NetDevice#work} instead of ticking. */
    public final @Nullable WorldServer serverLevel() { return world instanceof WorldServer level ? level : null; }
    /** Values a client needs to draw the block. They are also saved. */
    protected void saveLook(ValueOutput out) {}
    protected void loadLook(ValueInput in) {}
    /** Runs before anything is saved, to bring what is saved up to date. */
    protected void beforeSave() {}
    /** Everything else that is saved. */
    protected void save(ValueOutput out) {}
    protected void load(ValueInput in) {}
    /** The block is about to be removed. Its devices still have their ids. */
    protected void breaking(WorldServer level) {}
    /** The block was removed from the world. Drop what it holds. */
    protected void broken(WorldServer level, BlockPos pos) {}

    /** Whether a player has silenced this one block, with the speaker in its window. Clients know it too. */
    public final boolean muted() { return muted; }
    public final void mute(boolean muted) { this.muted = muted; sync(); }
    /** Whether the block at this place was silenced. */
    public static boolean muted(World level, BlockPos pos) { return level.getTileEntity(pos) instanceof MachineEntity m && m.muted; }

    public boolean allows(EntityPlayerMP player, Right right) {
        NetDevice d = device();
        return d == null || Networks.of(player.world.getMinecraftServer()).allows(player, d.id(), right);
    }

    /** Opens the screen, if there is one and the player may see it. */
    public boolean open(EntityPlayerMP player) {
        if (!(this instanceof MenuProvider menu)) return false;
        if (!allows(player, Right.VIEW)) { Players.displayClientMessage(player, Component.translatable("siliconics.refused.view"), true); return true; }
        Platform.GET.openMenu(player, menu, buf -> buf.writeBlockPos(getPos()));
        SyncedMenu.opened(player, this);
        return true;
    }

    /**
     * Marks the chunk for saving. The game also asks the four blocks beside it for comparators every time, which only a block
     * with a comparator signal needs, and energy moves call this several times a tick for every machine.
     */
    public static void saved(TileEntity be) {
        World level = be.getWorld();
        if (level == null) return;
        Levels.blockEntityChanged(level, be.getPos());
        if (States.hasAnalogOutputSignal(Tiles.getBlockState(be))) Levels.updateNeighbourForOutputSignal(level, be.getPos(), Tiles.getBlockState(be).getBlock());
    }
    @Override public void markDirty() { saved(this); }

    /** Keeps the chunk of a block and the eight around it loaded while nobody is near, or lets go of them. */
    public static void loadAround(WorldServer level, BlockPos pos, boolean on) {
        ChunkPos at = new ChunkPos(pos);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) Platform.GET.loadChunk(level, pos, new ChunkPos(at.x + x, at.z + z), on);
    }

    /** Saves, and sends the look to nearby players. */
    public final void sync() {
        markDirty();
        if (world instanceof WorldServer) world.notifyBlockUpdate(getPos(), getBlockState(), getBlockState(), 2);
    }

    /** A unit that was taken out of a rack and is placed as a block brings what was in it. */
    @Override protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        CustomData unit = components.get(Rack.UNIT.get());
        if (unit == null || world == null || device() == null) return;
        device().load(TagValueInput.create(ProblemReporter.DISCARDING, Levels.registryAccess(world), unit.copyTag()));
        markDirty();
    }

    @Override public @Nullable UUID owner() { return owner; }
    @Override public void owner(UUID owner) { this.owner = owner; markDirty(); }

    @Override public void invalidate() { Networks.leave(this); super.invalidate(); }
    @Override public void validate() { super.validate(); if (world != null) Networks.arrive(this); }
    /** Call from the block's {@code onRemove} when it is replaced by another block, before the block entity goes. */
    public void preRemoveSideEffects(BlockPos pos, IBlockState state) {
        if (!(world instanceof WorldServer server)) return;
        // Newer versions drop what a container holds before this; here the block does it.
        if (this instanceof IInventory container) Containers.dropContents(server, pos, container);
        breaking(server);
        devices(Networks.of(server.getMinecraftServer())::remove);
        if (upgrades() != null) Containers.dropContents(world, pos, upgrades());
        broken(server, pos);
    }

    @Override protected final void saveAdditional(NBTTagCompound tag, HolderLookup.Provider registries) {
        ValueOutput out = ValueOutput.of(tag, registries);
        beforeSave();
        super.saveAdditional(tag, registries);
        Saves.write(out);
        out.storeNullable("owner", UUIDUtil.CODEC, owner);
        devices(d -> d.save(d.slot == 0 ? out.child("device") : out.child("device" + d.slot)));
        saveMuted(out);
        saveLook(out);
        save(out);
        if (upgrades() != null) ContainerHelper.saveAllItems(out.child("modules").tag(), upgrades().getItems(), true, out.child("modules").registries());
        if (sides() != null) sides().save(out);
    }
    @Override protected final void loadAdditional(NBTTagCompound tag, HolderLookup.Provider registries) {
        ValueInput in = ValueInput.of(tag, registries);
        super.loadAdditional(tag, registries);
        Saves.read(in, this, () -> {
            muted = in.getBooleanOr("muted", false);
            loadLook(in);
            // What a client gets has no owner and no devices, so it must not reset them.
            if (world != null && world.isRemote) return;
            owner = in.read("owner", UUIDUtil.CODEC).orElse(null);
            load(in);
            if (sides() != null) sides().load(in);
            if (upgrades() != null) {
                upgrades().getItems().clear();
                in.child("modules").ifPresent(i -> ContainerHelper.loadAllItems(i.tag(), upgrades().getItems(), i.registries()));
            }
            devices(d -> in.child(d.slot == 0 ? "device" : "device" + d.slot).ifPresent(d::load));
        });
    }

    @Override public NBTTagCompound getUpdateTag(HolderLookup.Provider registries) {
        var out = dev.siliconics.mc.TagValueOutput.createWithContext(dev.siliconics.mc.ProblemReporter.DISCARDING, registries);
        saveMuted(out);
        saveLook(out);
        return out.buildResult();
    }
    private void saveMuted(ValueOutput out) { if (muted) out.putBoolean("muted", true); }
}
