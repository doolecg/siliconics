package dev.siliconics.automation;

import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import java.util.List;

/** A plate as pipes see it. A pipe may keep this for as long as it likes, so each call asks again which card serves it. */
record PlateAccess(PortPlate plate, CardKind kind) implements Faces.Access {
    @Override public List<ResKey> offered() {
        CardRun card = plate.serving(kind);
        return card == null ? List.of() : card.offered();
    }
    @Override public long stored(ResKey key) {
        CardRun card = plate.serving(kind);
        return card == null ? 0 : card.stored(key);
    }
    @Override public long can(ResKey key, long amount, boolean in) {
        CardRun card = plate.serving(kind);
        return card == null ? 0 : card.can(key, amount, in);
    }
    @Override public void hold(ResKey key, long amount, boolean in) {
        CardRun card = plate.serving(kind);
        if (card != null) card.hold(key, amount, in);
    }
    @Override public void move(ResKey key, long amount, boolean in) {
        CardRun card = plate.serving(kind);
        if (card != null) card.move(key, amount, in);
        // The pipe has already let go of what it put in.
        else if (in) plate.keep(key, amount);
    }
}
