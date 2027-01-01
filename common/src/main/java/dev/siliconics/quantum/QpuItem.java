package dev.siliconics.quantum;

import dev.siliconics.mc.Lookups;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import java.util.List;
import dev.siliconics.Text;
import dev.siliconics.core.quantum.Qpu;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A quantum processor. Its tooltip shows the qubits it has left. */
public final class QpuItem extends Item {
    QpuItem(Properties properties) { super(properties.stacksTo(1)); }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        Qpu qpu = Qpus.of(Lookups.of(context), stack);
        if (qpu == null) return;
        lines.accept(Text.of("qpu.qubits", Text.count(qpu.qubits()), Text.count(qpu.rated())).copy().withStyle(qpu.damaged() ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        if (qpu.damaged()) lines.accept(Text.of("qpu.damaged").copy().withStyle(ChatFormatting.GRAY));
    }
}
