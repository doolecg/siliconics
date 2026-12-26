package dev.siliconics.client.wifi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.siliconics.Text;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.core.Side;
import dev.siliconics.wifi.DisplayPart;
import dev.siliconics.wifi.Wifi;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws what the item displays of a cable block show. It is the only thing in the mod drawn each frame, so it does nothing for
 * a cable without a lit display, or beyond the configured distance.
 */
final class DisplayRenderer implements BlockEntityRenderer<CableEntity> {
    private static final int FULL_BRIGHT = 0xF000F0, WHITE = 0xFFFFFFFF;
    /** Blocks from the middle of the cable block to the front of a screen, and a hair more so that nothing flickers. */
    private static final float FRONT = 0.504f;
    private static final float ICON = 0.42f, FLAT = 0.004f, LETTERS = 0.013f;

    /** One screen: an icon, or a letter for a fluid that has no bucket, and the number under it. */
    private record Shown(Direction side, ItemStack icon, @Nullable FormattedCharSequence letter, FormattedCharSequence count) {}

    /** Cached per display part so unchanged screens do not rebuild their icon or formatted text every frame. */
    private static final class Cached {
        ItemStack item = ItemStack.EMPTY;
        @Nullable Fluid fluid;
        long count = Long.MIN_VALUE;
        @Nullable ItemStack icon;
        @Nullable FormattedCharSequence letter;
        @Nullable Shown shown;
    }

    private final ItemRenderer items;
    private final Font font;
    private final Map<DisplayPart, Cached> cache = new WeakHashMap<>();
    private final List<Shown> screens = new ArrayList<>();

    DisplayRenderer(BlockEntityRendererProvider.Context context) {
        items = context.getItemRenderer();
        font = context.getFont();
    }

    @Override public int getViewDistance() { return Wifi.DISPLAY_DISTANCE.get().intValue(); }
    @Override public boolean shouldRender(CableEntity cable, Vec3 camera) {
        for (CablePart part : cable.parts()) {
            if (part instanceof DisplayPart display && shows(display)) return BlockEntityRenderer.super.shouldRender(cable, camera);
        }
        return false;
    }

    private static boolean shows(DisplayPart display) { return display.lit() && (!display.item().isEmpty() || display.fluid() != null); }

    @Override public void render(CableEntity cable, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        read(cable);
        for (Shown shown : screens) draw(cable, shown, pose, buffers);
    }

    private void read(CableEntity cable) {
        screens.clear();
        for (Side side : Side.ALL) {
            if (!(cable.part(side) instanceof DisplayPart display) || !shows(display)) continue;
            Cached c = cache.computeIfAbsent(display, d -> new Cached());
            Fluid fluid = display.fluid();
            ItemStack item = display.item();
            if (c.icon == null || c.fluid != fluid || !ItemStack.matches(c.item, item)) {
                ItemStack stack = fluid == null ? item
                        : java.util.Optional.of(fluid.getBucket()).filter(i -> i != net.minecraft.world.item.Items.AIR).map(ItemStack::new).orElse(ItemStack.EMPTY);
                c.item = item.copy();
                c.fluid = fluid;
                c.icon = stack;
                c.letter = fluid != null && stack.isEmpty()
                        ? text(BuiltInRegistries.FLUID.getKey(fluid).getPath().substring(0, 1).toUpperCase(Locale.ROOT)) : null;
                c.shown = null;
            }
            if (c.shown == null || c.count != display.count()) {
                c.count = display.count();
                String count = fluid == null ? Text.brief(c.count) : buckets(c.count);
                c.shown = new Shown(Direction.values()[side.ordinal()], c.icon, c.letter, text(count));
            }
            screens.add(c.shown);
        }
    }

    private static FormattedCharSequence text(String s) { return Component.literal(s).getVisualOrderText(); }

    private static String buckets(long millibuckets) {
        long whole = millibuckets / 1000;
        return (whole < 10 ? Text.number(millibuckets / 1000.0) : Text.brief(whole)) + " B";
    }

    private void draw(CableEntity cable, Shown shown, PoseStack pose, MultiBufferSource buffers) {
        pose.pushPose();
        pose.translate(0.5f, 0.5f, 0.5f);
        // Turned so that towards the player is +z and up is +y.
        switch (shown.side()) {
            case NORTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
            case EAST -> pose.mulPose(Axis.YP.rotationDegrees(90));
            case WEST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
            case UP -> pose.mulPose(Axis.XP.rotationDegrees(-90));
            case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(90));
            case SOUTH -> {}
        }
        pose.translate(0, 0, FRONT);
        if (shown.letter() == null) {
            pose.pushPose();
            pose.translate(0, 0.07f, 0);
            pose.scale(ICON, ICON, FLAT);
            items.renderStatic(shown.icon(), ItemDisplayContext.GUI, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, cable.getLevel(), (int) cable.getBlockPos().asLong());
            pose.popPose();
        } else line(pose, buffers, shown.letter(), 0.14f, LETTERS * 2);
        line(pose, buffers, shown.count(), -0.16f, LETTERS);
        pose.popPose();
    }

    /** One line of text, centred, with its top at this height above the middle of the screen. */
    private void line(PoseStack pose, MultiBufferSource buffers, FormattedCharSequence line, float top, float scale) {
        pose.pushPose();
        pose.translate(0, top, 0.002f);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(line, -font.width(line) / 2f, 0, WHITE, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, FULL_BRIGHT);
        pose.popPose();
    }
}
