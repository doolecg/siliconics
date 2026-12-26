package dev.siliconics.far;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.net.Role;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Faces;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** An entangled link. What it is bound to is kept with the world, so it is known also while either end is unloaded. */
public final class LinkEntity extends MachineEntity implements Faces.Proxy, Audible {
    static final String KIND = "siliconics.device.link";
    private final NetDevice device = new NetDevice(this, 0) {
        @Override public String kind() { return KIND; }
        // A switch passes traffic on to the other link.
        @Override public Role role() { return Role.SWITCH; }
        @Override public void attached() { Links.arrived(LinkEntity.this); }
    };

    public LinkEntity(BlockPos pos, BlockState state) { super(Far.linkEntity.get(), pos, state); }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(LinkBlock.STATE).works()) out.add(Sounds.LINK_LOOP, Sounds.AS_MADE); }

    @Override public NetDevice device() { return device; }
    public GlobalPos at() { return GlobalPos.of(level.dimension(), getBlockPos()); }

    @Override public boolean wantsPlate(Direction side) { return getBlockState().getValue(LinkBlock.STATE).standsIn(); }
    @Override public Faces.@Nullable Target proxyAt(@Nullable Direction side) {
        return level instanceof ServerLevel here && !isRemoved() ? Links.reach(here.getServer(), at(), side) : null;
    }

    @Override protected void breaking(ServerLevel level) { Links.unbind(level.getServer(), at()); }
}
