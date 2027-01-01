package dev.siliconics.rack;

import dev.siliconics.mc.Lookups;
import net.minecraft.core.HolderLookup;
import dev.siliconics.block.BoxCache;
import dev.siliconics.block.BoxSource;
import dev.siliconics.block.ModelBox;
import dev.siliconics.core.CableType;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import dev.siliconics.mc.ProblemReporter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import dev.siliconics.mc.TagValueOutput;
import dev.siliconics.mc.ValueInput;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * The upper half of a rack. It holds no device: a cable that plugs in here reaches a unit of the lower half. It keeps a copy of
 * the look so that its own half can be drawn.
 */
public final class RackTopEntity extends BlockEntity implements DeviceHost, BoxSource, Faces.Energy {
    private List<RackLook> looks = List.of();
    private List<RackLook.Lead> leads = List.of();
    private final BoxCache boxes = new BoxCache();

    RackTopEntity(BlockPos pos, BlockState state) { super(Rack.TOP_ENTITY.get(), pos, state); }

    private @Nullable RackEntity below() { return level != null && level.getBlockEntity(getBlockPos().below()) instanceof RackEntity rack ? rack : null; }

    @Override public void devices(Consumer<NetDevice> seen) {}
    @Override public @Nullable NetDevice deviceAt(Direction side, double y) { RackEntity rack = below(); return rack == null ? null : rack.deviceAt(side, y + 1); }
    @Override public @Nullable NetDevice deviceAt(Direction side, double y, CableType type) { RackEntity rack = below(); return rack == null ? null : rack.deviceAt(side, y + 1, type); }
    @Override public @Nullable BlockPos portBlock(Direction side, CableType type) { RackEntity rack = below(); return rack == null ? null : rack.portBlock(side, type); }
    @Override public @Nullable String refuses(Direction side, double y, CableType type) { RackEntity rack = below(); return rack == null ? null : rack.refuses(side, y + 1, type); }
    @Override public boolean crimp(Player player, Direction side, double y) { return (Object) below() instanceof RackEntity rack && rack.crimp(player, side, y + 1); }
    @Override public @Nullable Component portName(Direction side, double y) { RackEntity rack = below(); return rack == null ? null : rack.portName(side, y + 1); }
    @Override public @Nullable AABB portBox(Direction side, double y) {
        AABB box = (Object) below() instanceof RackEntity rack ? rack.portBox(side, y + 1) : null;
        return box == null ? null : box.move(0, -1, 0);
    }
    @Override public @Nullable EnergyPort energyAt(@Nullable Direction side) { RackEntity rack = below(); return rack == null ? null : rack.energyAt(side); }

    @Override public List<ModelBox> boxes() { return boxes.get(() -> RackLook.boxes(looks, leads, getBlockState().getValue(RackBlock.FACING), true)); }

    @Override public void load(CompoundTag tag) {

        HolderLookup.Provider registries = Lookups.of(level);
        ValueInput in = ValueInput.of(tag, registries);
        super.load(tag);
        looks = in.read("units", RackLook.CODEC.listOf()).orElse(List.of());
        leads = in.read("leads", RackLook.Lead.CODEC.listOf()).orElse(List.of());
        boxes.changed();
        if (level != null && level.isClientSide()) level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 8);
    }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public CompoundTag getUpdateTag() {
        HolderLookup.Provider registries = Lookups.of(level);
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        RackEntity rack = below();
        out.store("units", RackLook.CODEC.listOf(), rack == null ? List.of() : rack.looks());
        out.store("leads", RackLook.Lead.CODEC.listOf(), rack == null ? List.of() : rack.leads());
        return out.buildResult();
    }
}
