package dev.siliconics.rack;

import dev.siliconics.block.BoxCache;
import dev.siliconics.block.BoxSource;
import dev.siliconics.block.ModelBox;
import dev.siliconics.core.CableType;
import dev.siliconics.mc.BaseBlockEntity;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.HolderLookup;
import dev.siliconics.mc.ProblemReporter;
import dev.siliconics.mc.TagValueOutput;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * The upper half of a rack. It holds no device: a cable that plugs in here reaches a unit of the lower half. It keeps a copy of
 * the look so that its own half can be drawn.
 */
public final class RackTopEntity extends BaseBlockEntity implements DeviceHost, BoxSource, Faces.Energy {
    private List<RackLook> looks = List.of();
    private List<RackLook.Lead> leads = List.of();
    private final BoxCache boxes = new BoxCache();

    /** For the game, which makes one this way when it reads a chunk. */
    public RackTopEntity() { this(BlockPos.ORIGIN, null); }
    RackTopEntity(BlockPos pos, @Nullable IBlockState state) { super(Rack.TOP_ENTITY.get(), pos, state); }

    private @Nullable RackEntity below() { return world != null && world.getTileEntity(getPos().down()) instanceof RackEntity rack ? rack : null; }

    @Override public void devices(Consumer<NetDevice> seen) {}
    @Override public @Nullable NetDevice deviceAt(EnumFacing side, double y) { RackEntity rack = below(); return rack == null ? null : rack.deviceAt(side, y + 1); }
    @Override public @Nullable NetDevice deviceAt(EnumFacing side, double y, CableType type) { RackEntity rack = below(); return rack == null ? null : rack.deviceAt(side, y + 1, type); }
    @Override public @Nullable BlockPos portBlock(EnumFacing side, CableType type) { RackEntity rack = below(); return rack == null ? null : rack.portBlock(side, type); }
    @Override public @Nullable String refuses(EnumFacing side, double y, CableType type) { RackEntity rack = below(); return rack == null ? null : rack.refuses(side, y + 1, type); }
    @Override public boolean crimp(EntityPlayer player, EnumFacing side, double y) { return below() instanceof RackEntity rack && rack.crimp(player, side, y + 1); }
    @Override public @Nullable Component portName(EnumFacing side, double y) { RackEntity rack = below(); return rack == null ? null : rack.portName(side, y + 1); }
    @Override public @Nullable AxisAlignedBB portBox(EnumFacing side, double y) {
        AxisAlignedBB box = below() instanceof RackEntity rack ? rack.portBox(side, y + 1) : null;
        return box == null ? null : box.offset(0, -1, 0);
    }
    @Override public @Nullable EnergyPort energyAt(@Nullable EnumFacing side) { RackEntity rack = below(); return rack == null ? null : rack.energyAt(side); }

    @Override public List<ModelBox> boxes() { return boxes.get(() -> RackLook.boxes(looks, leads, getBlockState().getValue(RackBlock.FACING), true)); }

    @Override protected void loadAdditional(NBTTagCompound tag, HolderLookup.Provider registries) {
        ValueInput in = ValueInput.of(tag, registries);
        super.loadAdditional(tag, registries);
        looks = in.read("units", RackLook.CODEC.listOf()).orElse(List.of());
        leads = in.read("leads", RackLook.Lead.CODEC.listOf()).orElse(List.of());
        boxes.changed();
        if (world != null && world.isRemote) world.notifyBlockUpdate(getPos(), getBlockState(), getBlockState(), 8);
    }

    @Override public NBTTagCompound getUpdateTag(HolderLookup.Provider registries) {
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        RackEntity rack = below();
        out.store("units", RackLook.CODEC.listOf(), rack == null ? List.of() : rack.looks());
        out.store("leads", RackLook.Lead.CODEC.listOf(), rack == null ? List.of() : rack.leads());
        return out.buildResult();
    }
}
