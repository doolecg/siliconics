package dev.siliconics.quantum;

import dev.siliconics.Text;
import dev.siliconics.core.quantum.Qpu;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A quantum processor. Its tooltip shows the qubits it has left. */
public final class QpuItem extends Item {
    QpuItem(Properties properties) { super(properties.stacksTo(1)); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        Qpu qpu = Qpus.of(context.registries(), stack);
        if (qpu == null) return;
        lines.accept(Text.of("qpu.qubits", Text.count(qpu.qubits()), Text.count(qpu.rated())).copy().withStyle(qpu.damaged() ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        if (qpu.damaged()) lines.accept(Text.of("qpu.damaged").copy().withStyle(ChatFormatting.GRAY));
    }
}
