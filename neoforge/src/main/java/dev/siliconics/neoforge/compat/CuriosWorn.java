package dev.siliconics.neoforge.compat;

import java.util.List;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

/** What a player wears in Curios slots. Nothing may touch this class unless Curios is loaded. */
public final class CuriosWorn {
    private CuriosWorn() {}

    public static List<ItemStack> by(Player player) {
        return CuriosApi.getCuriosInventory(player).map(worn -> worn.findCurios(stack -> !stack.isEmpty()).stream().map(SlotResult::stack).toList()).orElse(List.of());
    }
}
