package dev.siliconics.client.guide;

import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Small things that both the book and its scenes draw. */
final class Draw {
    private Draw() {}

    /** The stack of an item id, empty for an id the game does not have. */
    static ItemStack stack(String item) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(item)).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    /** An item's picture, or a marked box for one that is not there. */
    static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) {
            g.outline(x + 1, y + 1, 14, 14, 0xFFE0605A);
            g.text(net.minecraft.client.Minecraft.getInstance().font, "?", x + 5, y + 4, 0xFFE0605A, false);
        } else {
            g.item(stack, x, y);
        }
    }

    static void line(GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, int colour) {
        g.pose().pushMatrix();
        g.pose().translate((float) x0, (float) y0);
        g.pose().rotate((float) Math.atan2(y1 - y0, x1 - x0));
        g.fill(0, 0, (int) Math.round(Math.hypot(x1 - x0, y1 - y0)), 1, colour);
        g.pose().popMatrix();
    }
}
