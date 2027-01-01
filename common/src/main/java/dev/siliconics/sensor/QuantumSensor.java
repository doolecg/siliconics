package dev.siliconics.sensor;

import dev.siliconics.core.Maths;
import com.mojang.serialization.Codec;
import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.CableType;
import dev.siliconics.core.sensor.Survey;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.overlay.Look;
import dev.siliconics.overlay.Overlay;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.quantum.Lending;
import dev.siliconics.quantum.PowerFeed;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

/**
 * Maps the ground round it, one slice of a chunk after another, with qubits of a quantum computer on its network. It reads only
 * land that is loaded, so it never makes the server load or create any.
 */
public final class QuantumSensor extends MachineEntity implements MenuProvider, Faces.Energy, Overlay, Audible {
    private static final long STORE = 2_000_000, RATE = 40_000;

    /** What it does or waits for. The name is part of a translation key. */
    public enum Status { IDLE, WORKING, DONE, SWITCHED_OFF, NO_COMPUTER, NO_QUBITS, NO_POWER, LOST }

    private final Buffer energy = new Buffer(STORE, this::setChanged);
    private final PowerFeed feed = new PowerFeed(this, "block.siliconics.quantum_sensor", energy, () -> RATE) {
        @Override public int ports() { return 1; }
        @Override public boolean accepts(CableType type) { return true; }
        @Override public boolean open(ServerPlayer player) { return QuantumSensor.this.open(player); }
    };
    private int range = 1;
    private boolean scanning;
    private Status status = Status.IDLE;
    private @Nullable Survey survey;
    private int revision;

    /** The chunks of the survey, the one that is read now, and how far it has come with that. */
    private List<int[]> order = List.of();
    private int at, slice;
    private boolean[] ground = new boolean[GroundReader.COLUMNS];
    /** After loading, the land round it gets this many ticks to appear before it counts as missing. */
    private static final int GRACE = 100;
    private int grace;

    public QuantumSensor(BlockPos pos, BlockState state) { super(Sensing.SENSOR.entity().get(), pos, state); }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.SENSOR_LOOP, Sounds.AS_MADE); }

    public Buffer energy() { return energy; }
    public Status status() { return Sensing.MOST_CHUNKS.get() == 0 ? Status.SWITCHED_OFF : status; }
    public boolean scanning() { return scanning; }
    public int range() { return Maths.clamp(range, 1, Math.max(1, Sensing.MOST_CHUNKS.get())); }
    /** Chunks it reaches in every direction with the next scan. */
    public void range(int chunks) {
        if (scanning) return;
        range = Maths.clamp(chunks, 1, Math.max(1, Sensing.MOST_CHUNKS.get()));
        setChanged();
    }
    int qubits() { return range() * Sensing.QUBITS_PER_CHUNK.get(); }
    /** What it has read so far or read last, or null. */
    public @Nullable Survey survey() { return survey; }
    /** Grows whenever the survey does. */
    int revision() { return revision; }

    /** Starts a new scan, which takes the place of the last one. */
    public boolean scan() {
        if (Sensing.MOST_CHUNKS.get() == 0 || scanning) return false;
        begin(new Survey(SectionPos.blockToSectionCoord(getBlockPos().getX()), SectionPos.blockToSectionCoord(getBlockPos().getZ()), range()));
        scanning = true;
        status = Status.WORKING;
        revision++;
        setChanged();
        return true;
    }
    public void stop() {
        if (!scanning) return;
        scanning = false;
        status = Status.IDLE;
        setChanged();
    }
    private void begin(@Nullable Survey with) {
        survey = with;
        order = with == null ? List.of() : with.order();
        at = 0;
        next();
        slice = 0;
        ground = new boolean[GroundReader.COLUMNS];
    }
    private void next() { while (at < order.size() && survey.read(order.get(at)[0], order.get(at)[1]) != Survey.Read.WAITING) at++; }

    @Override public void serverTick(ServerLevel level) {
        if (scanning) status = Sensing.MOST_CHUNKS.get() == 0 ? Status.WORKING : work(level);
        MachineBlock.lit(this, scanning && status() == Status.WORKING);
    }

    private Status work(ServerLevel level) {
        Network n = feed.network();
        if (n == null || Lending.seats(n).stream().noneMatch(s -> s.keeper().started())) return Status.NO_COMPUTER;
        if (Lending.lend(n, feed.id(), feed.name(), survey.range() * Sensing.QUBITS_PER_CHUNK.get()) == null) return Status.NO_QUBITS;
        if (grace > 0) { grace--; return Status.WORKING; }
        for (int i = Sensing.SLICES.get(); i > 0 && at < order.size(); i--) {
            int x = order.get(at)[0], z = order.get(at)[1];
            LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
            Survey.Read how = Survey.Read.MISSING;
            if (chunk != null) {
                if (slice == 0 && !pay()) return Status.NO_POWER;
                how = GroundReader.read(chunk, slice++, ground, survey) ? Survey.Read.DONE : Survey.Read.WAITING;
            }
            survey.read(x, z, how);
            if (how == Survey.Read.WAITING) continue;
            next();
            slice = 0;
            ground = new boolean[GroundReader.COLUMNS];
        }
        revision++;
        setChanged();
        if (at < order.size()) return Status.WORKING;
        scanning = false;
        Sounds.play(level, getBlockPos(), Sounds.QUANTUM_LINK);
        return Status.DONE;
    }
    private boolean pay() {
        long fe = Sensing.CHUNK_FE.get();
        return energy.stored() >= fe && PowerFeed.use(energy, fe);
    }

    // ------------------------------------------------------------------ block entity
    @Override protected NetDevice device() { return feed; }
    @Override public EnergyPort energyAt(@Nullable Direction side) { return energy.intake(); }

    @Override protected void save(ValueOutput out) {
        energy.save(out);
        out.putInt("range", range);
        out.putBoolean("scanning", scanning);
        byte[] bytes = survey == null ? null : survey.save();
        // Too large to keep. After loading it says so, and has to scan again.
        out.putBoolean("lost", status == Status.LOST || survey != null && bytes == null);
        if (bytes == null) return;
        out.store("survey", Codec.BYTE_BUFFER, ByteBuffer.wrap(bytes));
        // The chunk it is reading goes on where it was, or what it had read there would count twice.
        out.putInt("slice", slice);
        byte[] solid = new byte[GroundReader.COLUMNS];
        for (int i = 0; i < solid.length; i++) solid[i] = (byte) (ground[i] ? 1 : 0);
        if (slice > 0) out.store("ground", Codec.BYTE_BUFFER, ByteBuffer.wrap(solid));
    }
    @Override protected void load(ValueInput in) {
        energy.load(in);
        range = in.getIntOr("range", 1);
        begin(in.read("survey", Codec.BYTE_BUFFER).map(b -> Survey.load(bytes(b))).orElse(null));
        revision++;
        scanning = in.getBooleanOr("scanning", false) && survey != null;
        status = in.getBooleanOr("lost", false) ? Status.LOST : scanning ? Status.WORKING : survey != null && at >= order.size() ? Status.DONE : Status.IDLE;
        if (!scanning) return;
        grace = GRACE;
        byte[] solid = in.read("ground", Codec.BYTE_BUFFER).map(QuantumSensor::bytes).orElse(new byte[0]);
        if (solid.length != GroundReader.COLUMNS) return;
        slice = in.getIntOr("slice", 0);
        for (int i = 0; i < solid.length; i++) ground[i] = solid[i] != 0;
    }
    private static byte[] bytes(ByteBuffer from) {
        byte[] out = new byte[from.remaining()];
        from.duplicate().get(out);
        return out;
    }

    @Override public void lines(Look look, Consumer<Component> out) {
        out.accept(Text.of("sensor.status." + status().name().toLowerCase(Locale.ROOT)));
        out.accept(Text.of("machine.energy", Text.count(energy.stored()), Text.count(energy.capacity())));
    }

    @Override public Component getDisplayName() { return feed.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new SensorMenu(id, inventory, this); }
}
