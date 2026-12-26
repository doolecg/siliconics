package dev.siliconics.client.guide;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.jspecify.annotations.Nullable;

/** A scene to draw into a rectangle of the screen. {@code time} is ticks since the step began, {@code scale} is pixels per block and {@code cx, cy, cz} lands in the middle. */
record SceneRenderState(SceneWorld world, float time, int x0, int y0, int x1, int y1, float scale, float yaw, float pitch, float cx, float cy, float cz,
                        @Nullable ScreenRectangle scissorArea) implements PictureInPictureRenderState {
    @Override public @Nullable ScreenRectangle bounds() { return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea); }
}
