package dev.siliconics.forge.compat.gregtech;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Owned;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** The block entity of a stocking part. A machine of GregTech is not one itself, and our cables look for one. */
public final class PartEntity extends MetaMachineBlockEntity implements DeviceHost, Owned {
    public PartEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    private Stock stock() { return ((Stock.Part) getMetaMachine()).stock(); }

    @Override public void devices(Consumer<NetDevice> seen) { seen.accept(stock()); }
    @Override public @Nullable NetDevice deviceAt(Direction side, double y) { return side == port() ? stock() : null; }
    @Override public Direction port() { return getMetaMachine().getFrontFacing(); }
    @Override public @Nullable UUID owner() { return getMetaMachine().getOwnerUUID(); }
    @Override public void owner(UUID owner) { getMetaMachine().setOwnerUUID(owner); }
}
