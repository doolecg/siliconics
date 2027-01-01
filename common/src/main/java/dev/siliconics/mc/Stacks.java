package dev.siliconics.mc;

import net.minecraft.world.Container;
import java.util.function.Predicate;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** What newer versions can do with stacks as a whole. */
public final class Stacks {
    private Stacks() {}

    public static boolean any(Container in, Predicate<ItemStack> wanted) {
        for (int i = 0; i < in.getContainerSize(); i++) if (wanted.test(in.getItem(i))) return true;
        return false;
    }
    public static boolean listMatches(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }
    public static int hashStackList(List<ItemStack> all) {
        int hash = 0;
        for (ItemStack s : all) hash = hash * 31 + (s.isEmpty() ? 0 : 31 * (31 * System.identityHashCode(s.getItem()) + s.getCount()) + (s.getTag() == null ? 0 : s.getTag().hashCode()));
        return hash;
    }
}
