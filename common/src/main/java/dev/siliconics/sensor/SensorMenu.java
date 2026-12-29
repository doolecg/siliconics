package dev.siliconics.sensor;

import dev.siliconics.Packets;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.sensor.Survey;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** What a quantum sensor has found, and a map of one kind of it. The map goes over a channel of its own, because it is large and changes seldom. */
public final class SensorMenu extends SyncedMenu {
    public static final int SCAN = 0, STOP = 1, RANGE = 2, SHOW = 3;
    public static final String CHANNEL = "sensor.map";
    public static final int WIDTH = 256, MAP = 140, HEIGHT = Layout.TOP + MAP + Layout.GAP + Layout.BUTTON + Layout.GAP + Layout.STATUS + Layout.MARGIN;
    /** Least ticks between two maps of the same kind. */
    private static final int EVERY = 20;

    /** Something that was found: blocks, or structures. */
    public record Find(String kind, long total) {}

    private final @Nullable QuantumSensor sensor;
    private String shown = "", sentKind = "";
    private int sentRevision = -1, wait;

    public QuantumSensor.Status status = QuantumSensor.Status.IDLE;
    public boolean scanning;
    public int range = 1, most = 1, qubits, done, missing, chunks;
    public long stored, capacity;
    public List<Find> finds = List.of();

    /** Client side: where the sensor stands. */
    public BlockPos at = BlockPos.ORIGIN;
    /** Client side, the map as last received: its kind, squares along one side, what is in each of them, row by row, and the chunks that were not loaded. */
    public String kind = "";
    public int side;
    public Survey.@Nullable Spot[] squares = {};
    public BitSet gaps = new BitSet();

    public SensorMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, (QuantumSensor) null);
        at = extra.readBlockPos();
    }
    SensorMenu(int id, InventoryPlayer inventory, @Nullable QuantumSensor sensor) {
        super(Sensing.MENU.get(), id, inventory);
        this.sensor = sensor;
    }

    @Override public boolean canInteractWith(EntityPlayer player) { return sensor == null || Containers.stillValidBlockEntity(sensor, player); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Survey s = sensor.survey();
        buf.writeEnum(sensor.status());
        buf.writeBoolean(sensor.scanning());
        buf.writeVarInt(sensor.range());
        buf.writeVarInt(Sensing.MOST_CHUNKS.get());
        buf.writeVarInt(sensor.qubits());
        buf.writeVarLong(sensor.energy().stored());
        buf.writeVarLong(sensor.energy().capacity());
        buf.writeVarInt(s == null ? 0 : s.count(Survey.Read.DONE));
        buf.writeVarInt(s == null ? 0 : s.count(Survey.Read.MISSING));
        buf.writeVarInt(s == null ? 0 : s.chunks() * s.chunks());
        List<String> kinds = s == null ? List.of() : s.kinds();
        buf.writeVarInt(kinds.size());
        for (String k : kinds) {
            buf.writeUtf(k);
            buf.writeVarLong(s.total(k));
        }
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        status = buf.readEnum(QuantumSensor.Status.class);
        scanning = buf.readBoolean();
        range = buf.readVarInt();
        most = buf.readVarInt();
        qubits = buf.readVarInt();
        stored = buf.readVarLong();
        capacity = buf.readVarLong();
        done = buf.readVarInt();
        missing = buf.readVarInt();
        chunks = buf.readVarInt();
        List<Find> all = new ArrayList<>();
        for (int n = buf.readVarInt(); n > 0; n--) all.add(new Find(buf.readUtf(), buf.readVarLong()));
        finds = all;
    }

    // ------------------------------------------------------------------ the map
    /** The kind the player looks at, or empty. */
    public String shown() { return shown; }

    @Override public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (wait > 0) wait--;
        if (sensor == null || sensor.survey() == null || !(player instanceof EntityPlayerMP to)) return;
        // Until the player chooses, the first thing found is on the map.
        if (shown.isEmpty() && !sensor.survey().kinds().isEmpty()) shown = sensor.survey().kinds().getFirst();
        if (shown.equals(sentKind) && (sentRevision == sensor.revision() || wait > 0)) return;
        sentKind = shown;
        sentRevision = sensor.revision();
        wait = EVERY;
        Packets.send(to, CHANNEL, buf -> { buf.writeVarInt(windowId); writeMap(buf); });
    }

    /** Everything after the number of the menu. */
    public void writeMap(RegistryFriendlyByteBuf buf) {
        Survey s = sensor.survey();
        int side = s.side();
        buf.writeUtf(shown);
        buf.writeVarInt(side);
        BitSet gaps = new BitSet();
        int n = 0;
        for (int z = 0; z < s.chunks(); z++) for (int x = 0; x < s.chunks(); x++, n++) if (s.readAt(x, z) == Survey.Read.MISSING) gaps.set(n);
        buf.writeLongArray(gaps.toLongArray());
        for (int i = 0; i < side * side; i++) {
            Survey.Spot spot = s.at(shown, i % side, i / side);
            if (spot == null) continue;
            buf.writeVarInt(i + 1);
            buf.writeVarInt(spot.count());
            // A structure may reach far over the edge, so its middle does not fit in fewer bytes.
            buf.writeInt(spot.x());
            buf.writeShort(spot.y());
            buf.writeInt(spot.z());
        }
        buf.writeVarInt(0);
    }
    /** Client side: takes in what {@link #writeMap} wrote. */
    public void readMap(RegistryFriendlyByteBuf buf) {
        kind = buf.readUtf();
        side = buf.readVarInt();
        gaps = BitSet.valueOf(buf.readLongArray());
        squares = new Survey.Spot[side * side];
        for (int i = buf.readVarInt(); i > 0; i = buf.readVarInt()) squares[i - 1] = new Survey.Spot(buf.readVarInt(), buf.readInt(), buf.readShort(), buf.readInt());
    }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        if (sensor == null || !sensor.allows(player, Right.VIEW)) return;
        if (action == SHOW) {
            String wanted = buf.readUtf();
            if (sensor.survey() != null && sensor.survey().kinds().contains(wanted)) shown = wanted;
            return;
        }
        if (!sensor.allows(player, Right.MANAGE)) return;
        switch (action) {
            case SCAN -> sensor.scan();
            case STOP -> sensor.stop();
            case RANGE -> sensor.range(buf.readVarInt());
            default -> { return; }
        }
        syncSoon();
    }
}
