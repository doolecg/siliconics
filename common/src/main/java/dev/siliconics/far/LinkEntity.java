package dev.siliconics.far;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.net.Role;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.Levels;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Faces;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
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

    /** For the game, which makes one this way when it reads a chunk. */
    public LinkEntity() { this(BlockPos.ORIGIN, null); }
    public LinkEntity(BlockPos pos, @Nullable IBlockState state) { super(Far.linkEntity.get(), pos, state); }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(LinkBlock.STATE).works()) out.add(Sounds.LINK_LOOP, Sounds.AS_MADE); }

    @Override public NetDevice device() { return device; }
    public GlobalPos at() { return GlobalPos.of(Levels.dimension(world), getPos()); }

    @Override public boolean wantsPlate(EnumFacing side) { return getBlockState().getValue(LinkBlock.STATE).standsIn(); }
    @Override public Faces.@Nullable Target proxyAt(@Nullable EnumFacing side) {
        return world instanceof WorldServer here && !isInvalid() ? Links.reach(here.getMinecraftServer(), at(), side) : null;
    }

    @Override protected void breaking(WorldServer level) { Links.unbind(level.getMinecraftServer(), at()); }
}
