package dev.siliconics.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.tileentity.TileEntity;

@FunctionalInterface
public interface BlockEntityRendererProvider<T extends TileEntity> {
    BlockEntityRenderer<T> create(Context context);
    final class Context {
        private final ItemRenderer items = new ItemRenderer();
        public ItemRenderer getItemRenderer() { return items; }
        public FontRenderer getFont() { return Minecraft.getMinecraft().fontRenderer; }
    }
}
