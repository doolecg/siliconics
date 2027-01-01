package dev.siliconics.block;

import net.minecraft.world.item.ItemStack;
import dev.siliconics.mc.DataComponentMap;
import dev.siliconics.mc.DataComponentInput;
import dev.siliconics.mc.Lookups;
import dev.siliconics.mc.SlotList;
import dev.siliconics.Saves;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.ProblemReporter;
import dev.siliconics.mc.TagValueInput;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Owned;
import dev.siliconics.platform.Platform;
import dev.siliconics.rack.Rack;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import dev.siliconics.mc.CustomData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Base of every machine block entity. It joins its devices to the network, remembers its owner, and sends its look to clients.
 * A machine with a screen also implements {@link MenuProvider}.
 */
public abstract class MachineEntity extends BlockEntity implements DeviceHost, Owned {
    private @Nullable UUID owner;
    private boolean muted;

    protected MachineEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    /** Most machines hold one device, or none if they take no cable. */
    protected @Nullable NetDevice device() { return null; }
    @Override public void devices(Consumer<NetDevice> seen) { NetDevice d = device(); if (d != null) seen.accept(d); }
    @Override public @Nullable NetDevice deviceAt(Direction side, double y) { return device(); }

    /** Its module slots, or null for a machine without any. */
    public @Nullable Upgrades upgrades() { return null; }

    /** What it does with items at its sides, or null for a machine that does nothing there by itself. */
    public @Nullable Sides sides() { return null; }

    /** Runs each server tick, but only for blocks registered as ticking. Network devices should use {@link NetDevice#work} instead. */
    public void serverTick(ServerLevel level) {}
    /** Values a client needs to draw the block. They are also saved. */
    protected void saveLook(ValueOutput out) {}
    protected void loadLook(ValueInput in) {}
    /** Runs before anything is saved, to bring what is saved up to date. */
    protected void beforeSave() {}
    /** Everything else that is saved. */
    protected void save(ValueOutput out) {}
    protected void load(ValueInput in) {}
    /** The block is about to be removed. Its devices still have their ids. */
    protected void breaking(ServerLevel level) {}
    /** The block was removed from the world. Drop what it holds. */
    protected void broken(ServerLevel level, BlockPos pos) {}

    /** Whether a player has silenced this one block, with the speaker in its window. Clients know it too. */
    public final boolean muted() { return muted; }
    public final void mute(boolean muted) { this.muted = muted; sync(); }
    /** Whether the block at this place was silenced. */
    public static boolean muted(Level level, BlockPos pos) { return level.getBlockEntity(pos) instanceof MachineEntity m && m.muted; }

    public boolean allows(ServerPlayer player, Right right) {
        NetDevice d = device();
        return d == null || Networks.of(player.level().getServer()).allows(player, d.id(), right);
    }

    /** Opens the screen, if there is one and the player may see it. */
    public boolean open(ServerPlayer player) {
        if (!(this instanceof MenuProvider menu)) return false;
        if (!allows(player, Right.VIEW)) { player.displayClientMessage(Component.translatable("siliconics.refused.view"), true); return true; }
        Platform.GET.openMenu(player, menu, buf -> buf.writeBlockPos(getBlockPos()));
        SyncedMenu.opened(player, this);
        return true;
    }

    /**
     * Marks the chunk for saving. The game also asks the four blocks beside it for comparators every time, which only a block
     * with a comparator signal needs, and energy moves call this several times a tick for every machine.
     */
    public static void saved(BlockEntity be) {
        Level level = be.getLevel();
        if (level == null) return;
        level.blockEntityChanged(be.getBlockPos());
        if (be.getBlockState().hasAnalogOutputSignal()) level.updateNeighbourForOutputSignal(be.getBlockPos(), be.getBlockState().getBlock());
    }
    @Override public void setChanged() { saved(this); }

    /** Keeps the chunk of a block and the eight around it loaded while nobody is near, or lets go of them. */
    public static void loadAround(ServerLevel level, BlockPos pos, boolean on) {
        ChunkPos at = new ChunkPos(pos);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) Platform.GET.loadChunk(level, pos, new ChunkPos(at.x + x, at.z + z), on);
    }

    /** Saves, and sends the look to nearby players. */
    public final void sync() {
        setChanged();
        if (level instanceof ServerLevel) level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 2);
    }

    /** A unit that was taken out of a rack and is placed as a block brings what was in it. */
    /** This version copies nothing between a block entity and its item by itself, so the block calls these two. */
    public final void applyComponentsFromItemStack(ItemStack stack) { applyImplicitComponents(new DataComponentInput(stack)); }
    public final void collectInto(ItemStack stack) { collectImplicitComponents(new DataComponentMap.Builder(stack)); }
    protected void collectImplicitComponents(DataComponentMap.Builder components) {}

    protected void applyImplicitComponents(DataComponentInput components) {
        CustomData unit = components.get(Rack.UNIT.get());
        if (unit == null || level == null || device() == null) return;
        device().load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), unit.copyTag()));
        setChanged();
    }

    @Override public @Nullable UUID owner() { return owner; }
    @Override public void owner(UUID owner) { this.owner = owner; setChanged(); }

    @Override public void setLevel(Level level) { super.setLevel(level); Networks.arrive(this); }
    @Override public void setRemoved() { Networks.leave(this); super.setRemoved(); }
    @Override public void clearRemoved() { super.clearRemoved(); if (level != null) Networks.arrive(this); }
    /** Call from the block's {@code onRemove} when it is replaced by another block, before the block entity goes. */
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server)) return;
        // Later versions drop what a container holds before this; 1.21.1 leaves it to the block.
        if (this instanceof Container container) Containers.dropContents(server, pos, container);
        Networks n = Networks.of(server.getServer());
        List<NetDevice> going = new ArrayList<>();
        devices(going::add);
        n.leaving(going);
        breaking(server);
        devices(n::remove);
        if (upgrades() != null) Containers.dropContents(level, pos, upgrades());
        broken(server, pos);
    }

    @Override protected final void saveAdditional(CompoundTag tag) {

        HolderLookup.Provider registries = Lookups.of(level);
        ValueOutput out = ValueOutput.of(tag, registries);
        beforeSave();
        super.saveAdditional(tag);
        Saves.write(out);
        out.storeNullable("owner", UUIDUtil.CODEC, owner);
        devices(d -> d.save(d.slot == 0 ? out.child("device") : out.child("device" + d.slot)));
        saveMuted(out);
        saveLook(out);
        save(out);
        if (upgrades() != null) ContainerHelper.saveAllItems(out.child("modules").tag(), SlotList.items(upgrades()), true);
        if (sides() != null) sides().save(out);
    }
    @Override public final void load(CompoundTag tag) {
        HolderLookup.Provider registries = Lookups.of(level);
        ValueInput in = ValueInput.of(tag, registries);
        super.load(tag);
        Saves.read(in, this, () -> {
            muted = in.getBooleanOr("muted", false);
            loadLook(in);
            // What a client gets has no owner and no devices, so it must not reset them.
            if (level != null && level.isClientSide()) return;
            owner = in.read("owner", UUIDUtil.CODEC).orElse(null);
            load(in);
            if (sides() != null) sides().load(in);
            if (upgrades() != null) {
                SlotList.items(upgrades()).clear();
                in.child("modules").ifPresent(i -> ContainerHelper.loadAllItems(i.tag(), SlotList.items(upgrades())));
            }
            devices(d -> in.child(d.slot == 0 ? "device" : "device" + d.slot).ifPresent(d::load));
        });
    }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public CompoundTag getUpdateTag() {
        HolderLookup.Provider registries = Lookups.of(level);
        var out = dev.siliconics.mc.TagValueOutput.createWithContext(dev.siliconics.mc.ProblemReporter.DISCARDING, registries);
        // Always there, since a client drops an empty tag and would keep the old look for ever.
        out.putBoolean("muted", muted);
        saveLook(out);
        return out.buildResult();
    }
    private void saveMuted(ValueOutput out) { if (muted) out.putBoolean("muted", true); }
}
