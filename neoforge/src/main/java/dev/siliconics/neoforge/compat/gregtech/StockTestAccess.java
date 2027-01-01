package dev.siliconics.neoforge.compat.gregtech;

import dev.siliconics.core.ResKey;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import org.jspecify.annotations.Nullable;

/** What the tests set and read of a stocking part, in place of a player at its window. */
public final class StockTestAccess {
    private StockTestAccess() {}

    public static boolean active(com.gregtechceu.gtceu.client.model.machine.MachineRenderState look) { return look.getValue(Stock.ACTIVE); }
    private static Stock of(MetaMachine part) { return ((Stock.Part) part).stock(); }
    public static void want(MetaMachine part, int slot, @Nullable ResKey key) { of(part).want(slot, key); }
    public static void keep(MetaMachine part, long amount) { of(part).keep(amount); }
    public static void auto(MetaMachine part, boolean on) { of(part).auto(on); }
    public static boolean auto(MetaMachine part) { return of(part).auto(); }
    /** What the switch in the window does for this player. */
    public static void press(MetaMachine part, net.minecraft.world.entity.player.Player player, boolean on) { StockWindow.press(of(part), player, on); }
    /** What a click on a place does. */
    public static boolean byHand(MetaMachine part, net.minecraft.world.entity.player.Player player) { return StockWindow.byHand(of(part), player); }
    public static int searches(MetaMachine part) { return of(part).searches(); }
    public static @Nullable ResKey wanted(MetaMachine part, int slot) { return of(part).wanted(slot); }
    public static void look(MetaMachine part) { of(part).look(); }
    public static boolean refused(MetaMachine part) { return of(part).state() == Stock.State.NO_RIGHT; }
    public static boolean same(MetaMachine a, MetaMachine b) {
        for (int i = 0; i < Stock.SLOTS; i++) if (!java.util.Objects.equals(of(a).wanted(i), of(b).wanted(i))) return false;
        return of(a).keep() == of(b).keep() && of(a).auto() == of(b).auto() && of(a).id() == of(b).id();
    }
}
