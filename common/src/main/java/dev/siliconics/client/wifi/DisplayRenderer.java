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
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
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
final class DisplayRenderer implements BlockEntityRenderer<CableEntity, DisplayRenderer.State> {
    private static final int FULL_BRIGHT = 0xF000F0, WHITE = 0xFFFFFFFF;
    /** Blocks from the middle of the cable block to the front of a screen, and a hair more so that nothing flickers. */
    private static final float FRONT = 0.504f;
    private static final float ICON = 0.42f, FLAT = 0.004f, LETTERS = 0.013f;

    static final class State extends BlockEntityRenderState {
        final List<Shown> screens = new ArrayList<>();
    }

    /** One screen: an icon, or a letter for a fluid that has no bucket, and the number under it. */
    private record Shown(Direction side, ItemStackRenderState icon, @Nullable FormattedCharSequence letter, FormattedCharSequence count) {}

    /** Cached per display part so unchanged screens do not rebuild render states or formatted text every frame. */
    private static final class Cached {
        ItemStack item = ItemStack.EMPTY;
        @Nullable Fluid fluid;
        long count = Long.MIN_VALUE;
        @Nullable ItemStackRenderState icon;
        @Nullable FormattedCharSequence letter;
        @Nullable Shown shown;
    }

    private final ItemModelResolver items;
    private final Font font;
    private final Map<DisplayPart, Cached> cache = new WeakHashMap<>();

    DisplayRenderer(BlockEntityRendererProvider.Context context) {
        items = context.itemModelResolver();
        font = context.font();
    }

    @Override public State createRenderState() { return new State(); }
    @Override public int getViewDistance() { return Wifi.DISPLAY_DISTANCE.get().intValue(); }
    @Override public boolean shouldRender(CableEntity cable, Vec3 camera) {
        for (CablePart part : cable.parts()) {
            if (part instanceof DisplayPart display && shows(display)) return BlockEntityRenderer.super.shouldRender(cable, camera);
        }
        return false;
    }

    private static boolean shows(DisplayPart display) { return display.lit() && (!display.item().isEmpty() || display.fluid() != null); }

    @Override public void extractRenderState(CableEntity cable, State state, float partialTicks, Vec3 camera,
                                             ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(cable, state, partialTicks, camera, breaking);
        state.screens.clear();
        for (Side side : Side.ALL) {
            if (!(cable.part(side) instanceof DisplayPart display) || !shows(display)) continue;
            Cached c = cache.computeIfAbsent(display, d -> new Cached());
            Fluid fluid = display.fluid();
            ItemStack item = display.item();
            if (c.icon == null || c.fluid != fluid || !ItemStack.matches(c.item, item)) {
                ItemStack stack = fluid == null ? item
                        : BuiltInRegistries.ITEM.getOptional(fluid.getBucket()).map(ItemStack::new).orElse(ItemStack.EMPTY);
                ItemStackRenderState icon = new ItemStackRenderState();
                items.updateForTopItem(icon, stack, ItemDisplayContext.GUI, cable.getLevel(), null, (int) cable.getBlockPos().asLong());
                c.item = item.copy();
                c.fluid = fluid;
                c.icon = icon;
                c.letter = fluid != null && stack.isEmpty()
                        ? text(BuiltInRegistries.FLUID.getKey(fluid).getPath().substring(0, 1).toUpperCase(Locale.ROOT)) : null;
                c.shown = null;
            }
            if (c.shown == null || c.count != display.count()) {
                c.count = display.count();
                String count = fluid == null ? Text.brief(c.count) : buckets(c.count);
                c.shown = new Shown(Direction.values()[side.ordinal()], c.icon, c.letter, text(count));
            }
            state.screens.add(c.shown);
        }
    }

    private static FormattedCharSequence text(String s) { return Component.literal(s).getVisualOrderText(); }

    private static String buckets(long millibuckets) {
        long whole = millibuckets / 1000;
        return (whole < 10 ? Text.number(millibuckets / 1000.0) : Text.brief(whole)) + " B";
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        for (Shown shown : state.screens) {
            pose.pushPose();
            pose.translate(0.5f, 0.5f, 0.5f);
            // Turned so that towards the player is +z and up is +y.
            switch (shown.side()) {
                case NORTH -> pose.rotateDegrees(Axis.YP, 180);
                case EAST -> pose.rotateDegrees(Axis.YP, 90);
                case WEST -> pose.rotateDegrees(Axis.YP, -90);
                case UP -> pose.rotateDegrees(Axis.XP, -90);
                case DOWN -> pose.rotateDegrees(Axis.XP, 90);
                case SOUTH -> {}
            }
            pose.translate(0, 0, FRONT);
            if (shown.letter() == null) {
                pose.pushPose();
                pose.translate(0, 0.07f, 0);
                pose.scale(ICON, ICON, FLAT);
                shown.icon().submit(pose, out, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
                pose.popPose();
            } else line(pose, out, shown.letter(), 0.14f, LETTERS * 2);
            line(pose, out, shown.count(), -0.16f, LETTERS);
            pose.popPose();
        }
    }

    /** One line of text, centred, with its top at this height above the middle of the screen. */
    private void line(PoseStack pose, SubmitNodeCollector out, FormattedCharSequence line, float top, float scale) {
        pose.pushPose();
        pose.translate(0, top, 0.002f);
        pose.scale(scale, -scale, scale);
        out.submitText(pose, -font.width(line) / 2f, 0, line, false, Font.DisplayMode.POLYGON_OFFSET, FULL_BRIGHT, WHITE, 0, 0);
        pose.popPose();
    }
}
