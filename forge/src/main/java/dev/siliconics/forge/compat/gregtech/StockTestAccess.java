package dev.siliconics.forge.compat.gregtech;

import dev.siliconics.core.ResKey;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import org.jspecify.annotations.Nullable;

/** What the tests set and read of a stocking part, in place of a player at its window. */
public final class StockTestAccess {
    private StockTestAccess() {}

    private static Stock of(MetaMachine part) { return ((Stock.Part) part).stock(); }
    public static void want(MetaMachine part, int slot, @Nullable ResKey key) { of(part).want(slot, key); }
    public static void keep(MetaMachine part, long amount) { of(part).keep(amount); }
    public static void look(MetaMachine part) { of(part).look(); }
    public static boolean refused(MetaMachine part) { return of(part).state() == Stock.State.NO_RIGHT; }
    public static boolean same(MetaMachine a, MetaMachine b) {
        for (int i = 0; i < Stock.SLOTS; i++) if (!java.util.Objects.equals(of(a).wanted(i), of(b).wanted(i))) return false;
        return of(a).keep() == of(b).keep() && of(a).id() == of(b).id();
    }
}
