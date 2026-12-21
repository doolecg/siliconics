package dev.siliconics.block;

import dev.siliconics.Saves;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Owned;
import dev.siliconics.platform.Platform;
import dev.siliconics.rack.Rack;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import dev.siliconics.mc.ProblemReporter;
import net.minecraft.world.item.component.CustomData;
import dev.siliconics.mc.TagValueInput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Base of every machine block entity. It joins its devices to the network, remembers its owner, and sends its look to clients.
 * A machine with a screen also implements {@link MenuProvider}.
 */
public abstract class MachineEntity extends BlockEntity implements DeviceHost, Owned {
    private @Nullable UUID owner;

    protected MachineEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    /** Most machines hold one device, or none if they take no cable. */
    protected @Nullable NetDevice device() { return null; }
    @Override public void devices(Consumer<NetDevice> seen) { NetDevice d = device(); if (d != null) seen.accept(d); }
    @Override public @Nullable NetDevice deviceAt(Direction side, double y) { return device(); }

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

    public boolean allows(ServerPlayer player, Right right) {
        NetDevice d = device();
        return d == null || Networks.of(player.level().getServer()).allows(player, d.id(), right);
    }

    /** Opens the screen, if there is one and the player may see it. */
    public boolean open(ServerPlayer player) {
        if (!(this instanceof MenuProvider menu)) return false;
        if (!allows(player, Right.VIEW)) { player.displayClientMessage(Component.translatable("siliconics.refused.view"), true); return true; }
        Platform.GET.openMenu(player, menu, buf -> buf.writeBlockPos(getBlockPos()));
        return true;
    }

    /** Saves, and sends the look to nearby players. */
    public final void sync() {
        setChanged();
        if (level instanceof ServerLevel) level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 2);
    }

    /** A unit that was taken out of a rack and is placed as a block brings what was in it. */
    @Override protected void applyImplicitComponents(BlockEntity.DataComponentInput components) {
        super.applyImplicitComponents(components);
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
        breaking(server);
        devices(Networks.of(server.getServer())::remove);
        broken(server, pos);
    }

    @Override protected final void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        ValueOutput out = ValueOutput.of(tag, registries);
        beforeSave();
        super.saveAdditional(tag, registries);
        Saves.write(out);
        out.storeNullable("owner", UUIDUtil.CODEC, owner);
        devices(d -> d.save(d.slot == 0 ? out.child("device") : out.child("device" + d.slot)));
        saveLook(out);
        save(out);
    }
    @Override protected final void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        ValueInput in = ValueInput.of(tag, registries);
        super.loadAdditional(tag, registries);
        Saves.read(in, this, () -> {
            loadLook(in);
            // What a client gets has no owner and no devices, so it must not reset them.
            if (level != null && level.isClientSide()) return;
            owner = in.read("owner", UUIDUtil.CODEC).orElse(null);
            load(in);
            devices(d -> in.child(d.slot == 0 ? "device" : "device" + d.slot).ifPresent(d::load));
        });
    }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var out = dev.siliconics.mc.TagValueOutput.createWithContext(dev.siliconics.mc.ProblemReporter.DISCARDING, registries);
        saveLook(out);
        return out.buildResult();
    }
}
