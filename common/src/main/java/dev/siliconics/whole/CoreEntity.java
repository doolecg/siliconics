package dev.siliconics.whole;

import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Ticks;
import dev.siliconics.far.Bridges;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.ParticleTypes;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.States;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.overlay.Look;
import dev.siliconics.overlay.Overlay;
import dev.siliconics.quantum.QuantumPort;
import dev.siliconics.quantum.ShellBlocks;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jspecify.annotations.Nullable;

/** Watches over the structure round it, turns that into one model while every block is in its place, and then does its work. */
public abstract class CoreEntity extends MachineEntity implements Overlay, MenuProvider, Audible, Ticks {
    /** Ticks between two looks. While blocks are still missing it looks more often, because it is not told when a frame is placed. */
    private static final int WHOLE_EVERY = 100, OPEN_EVERY = 20;
    /** After loading, a structure that was whole before makes no sound. */
    private static final int GRACE = 40;

    /** The side the front faced when the model was put up, or null while the structure is not whole. */
    private @Nullable EnumFacing shown;
    private Structure.@Nullable Fault fault;
    private @Nullable QuantumPort plug;
    /** The id of the join to the port. */
    private int bridge;
    private final Sweep sweep = new Sweep();
    private boolean look = true, known;
    private int age;

    CoreEntity(BlockEntityType<?> type, BlockPos pos, @Nullable IBlockState state) { super(type, pos, state); }

    /** What the structure has on the network. Its cables plug into the port, which is joined to this. */
    protected abstract class Core extends NetDevice {
        Core() { super(CoreEntity.this, 0); }
        @Override public String kind() { return getBlockState().getBlock().getTranslationKey(); }
        @Override public int ports() { return 0; }
        @Override public List<NetDevice> powerLinks() { return plug() == null ? List.of() : List.of(plug.device()); }
        @Override public boolean open(EntityPlayerMP player) { return whole() && CoreEntity.this.open(player); }
    }

    @Override public abstract NetDevice device();
    /** Runs every tick once it is known whether the structure is whole. */
    protected abstract void work(WorldServer level);
    /** What is heard when it comes on and goes out. */
    protected record Voice(Sounds.Cue start, Sounds.Cue stop) {}
    protected abstract Voice voice();
    /** What it is doing, for the overlay. Only asked while it is whole. */
    protected abstract Component state();
    /** Takes something that a player clicked it with. False if it has no use for it. */
    protected boolean take(EntityPlayerMP player, ItemStack held) { return false; }
    /** The structure has just come apart. */
    protected void apart(WorldServer level) {}

    public Structure structure() { return ((CoreBlock) getBlockState().getBlock()).structure; }
    public boolean whole() { return shown != null; }
    /** What is wrong first, or null while it is whole or has not been read yet. */
    public Structure.@Nullable Fault fault() { return fault; }
    protected final EnumFacing facing() { return shown == null ? getBlockState().getValue(MachineBlock.FACING) : shown; }
    /** The port that the cables plug into. */
    protected final @Nullable QuantumPort plug() { return whole() && plug != null && !plug.isInvalid() ? plug : null; }
    void look() { look = true; }

    // The core can be out of sight while the ring round it is not.
    @SideOnly(Side.CLIENT) @Override public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(getPos()).grow(5.5); }

    @Override public Component title() { return device().name(); }

    @Override public final void serverTick(WorldServer level) {
        if (age <= GRACE) age++;
        if (look || level.getTotalWorldTime() % (whole() ? WHOLE_EVERY : OPEN_EVERY) == 0) {
            look = false;
            inspect(level);
        }
        if (!known) return;
        work(level);
        if (whole()) sweep.tick(step -> structure().light(level, getPos(), shown, step, Glow.of(getBlockState())));
    }

    private void inspect(WorldServer level) {
        EnumFacing facing = getBlockState().getValue(MachineBlock.FACING);
        List<Structure.Fault> wrong = structure().faults(level, getPos(), facing, 1);
        // Until all of it is loaded nothing is known about it, so everything stays as it is.
        if (wrong == null || device().id() == 0) { look |= wrong != null; return; }
        fault = wrong.isEmpty() ? null : wrong.getFirst();
        EnumFacing next = wrong.isEmpty() ? facing : null;
        if (!known || next != shown) {
            // The world may have been saved while it was whole, so the first look clears up as well.
            if (next == null || shown != null) structure().show(level, this, facing(), false);
            if (next == null) Bridges.cut(device().networks(), bridge);
            boolean fell = known && shown != null && next == null;
            known = true;
            shown = next;
            plug = next == null ? null : structure().port(level, getPos(), next);
            IBlockState now = getBlockState().withProperty(ShellBlocks.FORMED, next != null);
            States.set(level, getPos(), next == null ? Glow.OFF.on(now) : now, 3);
            if (next != null) {
                structure().show(level, this, next, true);
                if (age > GRACE) Sounds.play(level, getPos(), Sounds.QUANTUM_LINK);
            }
            if (fell) apart(level);
            device().changed();
        }
        if (plug() == null) return;
        if (plug.device().id() == 0) { look = true; return; }
        if (bridge == 0) { bridge = device().networks().newRunId(); markDirty(); }
        Bridges.join(device().networks(), bridge, device(), plug.device(), Wholes.TUNNEL_GB.get());
    }

    /** Shows how it is. The core changes at once, and the rest of the model follows lamp by lamp. */
    protected final void glow(WorldServer level, Glow next) {
        Glow now = Glow.of(getBlockState());
        if (!whole() || next == now) return;
        States.set(level, getPos(), next.on(getBlockState()), 3);
        if (age > GRACE) {
            sweep.start(next);
            if (next.runs != now.runs) Sounds.play(level, getPos(), next.runs ? voice().start : voice().stop);
            // One beep. After that the lamps alone say that something is wrong.
            if (next.warns) Sounds.play(level, getPos(), Sounds.ALERT);
        } else structure().show(level, this, shown, true);
    }

    /** Opens the screen of a whole structure, and says what is missing from one that is not. */
    public final void use(EntityPlayerMP player) {
        if (whole()) open(player);
        else say(player);
    }

    /** Tells a player what is missing, and shows them every place where something is. */
    public void say(EntityPlayerMP player) {
        WorldServer level = player.getServerWorld();
        List<Structure.Fault> wrong = structure().faults(level, getPos(), getBlockState().getValue(MachineBlock.FACING), Integer.MAX_VALUE);
        if (wrong == null) return;
        Players.displayClientMessage(player, wrong.isEmpty() ? Text.of("whole." + structure().name().toLowerCase(Locale.ROOT)) : wrong.getFirst().text(), true);
        // 1.12.2 has no particle that shows a block, so a missing place gets a mote of light and a blocked one the barrier sign.
        for (Structure.Fault f : wrong) {
            Levels.sendParticles(level, player, f.why().equals("missing") ? ParticleTypes.END_ROD : ParticleTypes.BARRIER, true,
                    f.at().getX() + 0.5, f.at().getY() + 0.5, f.at().getZ() + 0.5, 1, 0, 0, 0, 0);
        }
    }

    @Override public void lines(Look look, Consumer<Component> out) { if (known) out.accept(fault == null ? state() : fault.text()); }

    @Override protected void breaking(WorldServer level) {
        structure().show(level, this, facing(), false);
        Bridges.cut(device().networks(), bridge);
        shown = null;
        apart(level);
    }
    @Override protected void save(ValueOutput out) { out.putInt("bridge", bridge); }
    @Override protected void load(ValueInput in) { bridge = in.getIntOr("bridge", 0); }
}
