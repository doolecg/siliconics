package dev.siliconics.quantum;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.platform.Buffer;
import java.util.function.LongSupplier;

/**
 * The cable side of a machine with its own store: it draws from a power cable into the store while there is room. The store
 * can also be filled through the faces of the block, and the machine only ever works from the store.
 */
public class PowerFeed extends NetDevice {
    private final String kind;
    private final Buffer buffer;
    private final LongSupplier rate;
    private double carry;

    /** @param rate FE per tick to draw while there is room */
    public PowerFeed(MachineEntity host, String kind, Buffer buffer, LongSupplier rate) {
        super(host, 0);
        this.kind = kind;
        this.buffer = buffer;
        this.rate = rate;
    }

    @Override public String kind() { return kind; }
    @Override public int ports() { return 0; }
    @Override public int powerPorts() { return POWER_SOCKETS; }

    @Override public double wants() {
        // The grid plans half a second ahead, so there has to be room for all of that or energy would be thrown away.
        long fe = Math.min(rate.getAsLong(), buffer.capacity() / 10);
        return buffer.capacity() - buffer.stored() >= fe * 10 ? fe * PowerGrid.WATTS_PER_FE.get() : 0;
    }

    @Override public void powered(double watts) {
        double fe = watts / PowerGrid.WATTS_PER_FE.get() + carry;
        long whole = (long) fe;
        carry = fe - whole;
        buffer.insert(whole, true);
    }

    /** Takes {@code fe} from the store, or what is there of it, and says whether that was all of it. */
    public static boolean use(Buffer buffer, long fe) { return buffer.extract(fe, true) == fe; }

    /** Takes {@code fe} if all of it is there, and nothing if not. */
    static boolean enough(Buffer buffer, long fe) { return buffer.stored() >= fe && use(buffer, fe); }

    /** FE per tick that make up this many watts. */
    public static long fe(double watts) { return (long) Math.ceil(watts / PowerGrid.WATTS_PER_FE.get()); }
}
