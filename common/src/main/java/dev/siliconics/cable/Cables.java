package dev.siliconics.cable;

import dev.siliconics.Reg;
import dev.siliconics.core.CableType;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.States;
import dev.siliconics.network.Networks;
import dev.siliconics.network.RunInfo;
import dev.siliconics.rack.Rack;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

/** Registers cables and the tools that work on them. */
public final class Cables {
    public static final Reg.Entry<CableBlock> BLOCK = Reg.bareBlock("cable", CableBlock::new,
            () -> BlockProperties.of().strength(0.3f, 1).sound(SoundType.CLOTH).noOcclusion().dynamicShape().noLootTable());
    public static final Reg.Entry<BlockEntityType<CableEntity>> ENTITY = Reg.entity("cable", CableEntity::new, BLOCK);
    /** Colour of the jacket. A plain cable has none. */
    public static final Reg.Entry<DataComponentType<EnumDyeColor>> JACKET = Reg.component("jacket", GameCodecs.DYE, GameCodecs.DYE_STREAM);
    /** What a cable in hand has been plugged into so far. */
    public static final Reg.Entry<DataComponentType<LayState>> LAYING = Reg.component("laying", LayState.CODEC, LayState.STREAM);

    private static final Map<CableType, Reg.Entry<CableItem>> ITEMS = new EnumMap<>(CableType.class);
    static {
        for (CableType t : CableType.values()) ITEMS.put(t, Reg.item(t.id + "_cable", p -> new CableItem(p, t)));
    }
    public static final Reg.Entry<Crimper> CRIMPER = Reg.item("crimper", p -> new Crimper(p.stacksTo(1)));
    public static final Reg.Entry<Conduit> CONDUIT = Reg.item("conduit", Conduit::new);
    public static final Reg.Entry<Item> COPPER_WIRE = Reg.item("copper_wire"), INSULATION = Reg.item("insulation"), RJ45_PLUG = Reg.item("rj45_plug"), GLASS_FIBRE = Reg.item("glass_fibre");

    /** A socket that is part of a block, which a plug goes into without a collar of its own. */
    public interface OwnSocket {
        /** How deep a plug at this point of a side goes in, in sixteenths of a block, or 0 if the block has no socket there. */
        double depth(IBlockState state, EnumFacing side, double[] point);
    }
    /** Set by the feature that has such a block. */
    public static OwnSocket ownSocket = (state, side, point) -> 0;

    private Cables() {}

    public static CableItem item(CableType type) { return ITEMS.get(type).get(); }

    public static void register() {
        Networks.blocks = new Networks.BlockSide() {
            @Override public void refresh(Networks networks, RunInfo run) {
                WorldServer level = Servers.openLevel(networks.server(), run.level());
                RunInfo now = networks.run(run.id());
                if (level == null) return;
                for (var cell : run.cells()) {
                    BlockPos pos = RunInfo.pos(cell);
                    // A block that is not loaded looks the run up again when it loads.
                    if (level.isBlockLoaded(pos) && level.getTileEntity(pos) instanceof CableEntity c) c.refresh(networks, run.id(), now);
                }
            }
            @Override public void drop(WorldServer level, BlockPos at, RunInfo run) {
                if (run.lead()) { States.popResource(level, at, Rack.lead(run.type())); return; }
                int left = run.used();
                while (left > 0) {
                    int n = Math.min(64, left);
                    States.popResource(level, at, CableItem.stack(run.type(), run.colour(), n));
                    left -= n;
                }
            }
            @Override public void arriving(Networks networks, java.util.List<TileEntity> in) { Moved.arriving(networks, in); }
            @Override public void moved(Networks networks, java.util.List<TileEntity> in, java.util.Map<Long, BlockPos> devices) { Moved.settle(networks, in, devices); }
            @Override public void arrived(Networks networks, TileEntity host) { if (host instanceof CableEntity c) c.check(networks); }
        };
    }
}
