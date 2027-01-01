package dev.siliconics.automation;

import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import java.util.List;
import java.util.function.BiConsumer;
import org.jspecify.annotations.Nullable;

/**
 * A plate as pipes see it. A pipe may keep this for as long as it likes, so each call asks again which card serves it.
 *
 * @param ours see {@link #own}
 * @param atOnce see {@link #whole}
 */
record PlateAccess(PortPlate plate, CardKind kind, boolean ours, boolean atOnce) implements Faces.Access {
    @Override public List<ResKey> offered() {
        CardRun card = plate.serving(kind);
        return card == null ? List.of() : card.offered(ours, atOnce);
    }
    @Override public long stored(ResKey key) {
        CardRun card = plate.serving(kind);
        return card == null ? 0 : card.stored(key, ours);
    }
    @Override public long can(ResKey key, long amount, boolean in) {
        CardRun card = plate.serving(kind);
        return card == null ? 0 : card.can(key, amount, in, ours, atOnce);
    }
    @Override public Faces.Access own() { return new PlateAccess(plate, kind, true, atOnce); }
    @Override public Faces.Access whole() { return new PlateAccess(plate, kind, ours, true); }
    @Override public void each(BiConsumer<ResKey, Long> seen) {
        CardRun card = plate.serving(kind);
        if (card != null) card.each(ours, seen);
    }
    @Override public @Nullable Object state() {
        CardRun card = plate.serving(kind);
        return card == null ? List.of() : card.state();
    }
    @Override public boolean asking() { return ForeignPort.asks(plate.device().network()); }
    @Override public void hold(ResKey key, long amount, boolean in) {
        CardRun card = plate.serving(kind);
        if (card != null) card.hold(key, amount, in);
    }
    @Override public void move(ResKey key, long amount, boolean in) {
        CardRun card = plate.serving(kind);
        if (card != null) card.move(key, amount, in, ours, atOnce);
        // The pipe has already let go of what it put in.
        else if (in) plate.keep(key, amount);
    }
}
