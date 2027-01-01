package dev.siliconics.whole;

import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.far.Bridges;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** Watches over the structure round it, turns that into one model while every block is in its place, and then does its work. */
public abstract class CoreEntity extends MachineEntity implements Overlay, MenuProvider, Audible {
    /** Ticks between two looks. While blocks are still missing it looks more often, because it is not told when a frame is placed. */
    private static final int WHOLE_EVERY = 100, OPEN_EVERY = 20;
    /** After loading, a structure that was whole before makes no sound. */
    private static final int GRACE = 40;

    /** The side the front faced when the model was put up, or null while the structure is not whole. */
    private @Nullable Direction shown;
    private Structure.@Nullable Fault fault;
    private @Nullable QuantumPort plug;
    /** The id of the join to the port. */
    private int bridge;
    private final Sweep sweep = new Sweep();
    private boolean look = true, known;
    private int age;

    CoreEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    /** Forge calls this by its name, to leave out what is out of sight. The model reaches far past the core. */
    public AABB getRenderBoundingBox() { return new AABB(getBlockPos()).inflate(5.5); }

    /** What the structure has on the network. Its cables plug into the port, which is joined to this. */
    protected abstract class Core extends NetDevice {
        Core() { super(CoreEntity.this, 0); }
        @Override public String kind() { return getBlockState().getBlock().getDescriptionId(); }
        @Override public int ports() { return 0; }
        @Override public List<NetDevice> powerLinks() { return plug() == null ? List.of() : List.of(plug.device()); }
        @Override public boolean open(ServerPlayer player) { return whole() && CoreEntity.this.open(player); }
    }

    @Override public abstract NetDevice device();
    /** Runs every tick once it is known whether the structure is whole. */
    protected abstract void work(ServerLevel level);
    /** What is heard when it comes on and goes out. */
    protected record Voice(Sounds.Cue start, Sounds.Cue stop) {}
    protected abstract Voice voice();
    /** What it is doing, for the overlay. Only asked while it is whole. */
    protected abstract Component state();
    /** Takes something that a player clicked it with. False if it has no use for it. */
    protected boolean take(ServerPlayer player, ItemStack held) { return false; }
    /** The structure has just come apart. */
    protected void apart(ServerLevel level) {}

    public Structure structure() { return ((CoreBlock) getBlockState().getBlock()).structure; }
    public boolean whole() { return shown != null; }
    /** What is wrong first, or null while it is whole or has not been read yet. */
    public Structure.@Nullable Fault fault() { return fault; }
    protected final Direction facing() { return shown == null ? getBlockState().getValue(MachineBlock.FACING) : shown; }
    /** The port that the cables plug into. */
    protected final @Nullable QuantumPort plug() { return whole() && plug != null && !plug.isRemoved() ? plug : null; }
    void look() { look = true; }

    @Override public Component getDisplayName() { return device().name(); }

    @Override public final void serverTick(ServerLevel level) {
        if (age <= GRACE) age++;
        if (look || level.getGameTime() % (whole() ? WHOLE_EVERY : OPEN_EVERY) == 0) {
            look = false;
            inspect(level);
        }
        if (!known) return;
        work(level);
        if (whole()) sweep.tick(step -> structure().light(level, getBlockPos(), shown, step, Glow.of(getBlockState())));
    }

    private void inspect(ServerLevel level) {
        Direction facing = getBlockState().getValue(MachineBlock.FACING);
        List<Structure.Fault> wrong = structure().faults(level, getBlockPos(), facing, 1);
        // Until all of it is loaded nothing is known about it, so everything stays as it is.
        if (wrong == null || device().id() == 0) { look |= wrong != null; return; }
        fault = wrong.isEmpty() ? null : wrong.get(0);
        Direction next = wrong.isEmpty() ? facing : null;
        if (!known || next != shown) {
            // The world may have been saved while it was whole, so the first look clears up as well.
            if (next == null || shown != null) structure().show(level, this, facing(), false);
            if (next == null) Bridges.cut(device().networks(), bridge);
            boolean fell = known && shown != null && next == null;
            known = true;
            shown = next;
            plug = next == null ? null : structure().port(level, getBlockPos(), next);
            BlockState now = getBlockState().setValue(ShellBlocks.FORMED, next != null);
            level.setBlock(getBlockPos(), next == null ? Glow.OFF.on(now) : now, 3);
            if (next != null) {
                structure().show(level, this, next, true);
                if (age > GRACE) Sounds.play(level, getBlockPos(), Sounds.QUANTUM_LINK);
            }
            if (fell) apart(level);
            device().changed();
        }
        if (plug() == null) return;
        if (plug.device().id() == 0) { look = true; return; }
        if (bridge == 0) { bridge = device().networks().newRunId(); setChanged(); }
        Bridges.join(device().networks(), bridge, device(), plug.device(), Wholes.TUNNEL_GB.get());
    }

    /** Shows how it is. The core changes at once, and the rest of the model follows lamp by lamp. */
    protected final void glow(ServerLevel level, Glow next) {
        Glow now = Glow.of(getBlockState());
        if (!whole() || next == now) return;
        level.setBlock(getBlockPos(), next.on(getBlockState()), 3);
        if (age > GRACE) {
            sweep.start(next);
            if (next.runs != now.runs) Sounds.play(level, getBlockPos(), next.runs ? voice().start : voice().stop);
            // One beep. After that the lamps alone say that something is wrong.
            if (next.warns) Sounds.play(level, getBlockPos(), Sounds.ALERT);
        } else structure().show(level, this, shown, true);
    }

    /** Opens the screen of a whole structure, and says what is missing from one that is not. */
    public final void use(ServerPlayer player) {
        if (whole()) open(player);
        else say(player);
    }

    /** Tells a player what is missing, and shows them every place where something is. */
    public void say(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        List<Structure.Fault> wrong = structure().faults(level, getBlockPos(), getBlockState().getValue(MachineBlock.FACING), Integer.MAX_VALUE);
        if (wrong == null) return;
        player.displayClientMessage(wrong.isEmpty() ? Text.of("whole." + structure().name().toLowerCase(Locale.ROOT)) : wrong.get(0).text(), true);
        for (Structure.Fault f : wrong) {
            Block mark = f.why().equals("missing") ? f.wanted() : Blocks.BARRIER;
            level.sendParticles(player, new BlockParticleOption(ParticleTypes.BLOCK_MARKER, mark.defaultBlockState()), true,
                    f.at().getX() + 0.5, f.at().getY() + 0.5, f.at().getZ() + 0.5, 1, 0, 0, 0, 0);
        }
    }

    @Override public void lines(Look look, Consumer<Component> out) { if (known) out.accept(fault == null ? state() : fault.text()); }

    @Override protected void breaking(ServerLevel level) {
        structure().show(level, this, facing(), false);
        Bridges.cut(device().networks(), bridge);
        shown = null;
        apart(level);
    }
    @Override protected void save(ValueOutput out) { out.putInt("bridge", bridge); }
    @Override protected void load(ValueInput in) { bridge = in.getIntOr("bridge", 0); }
}
