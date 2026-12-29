package dev.siliconics.mc;

import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.renderer.GlStateManager;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Where and how what follows is drawn: a stack of matrices. */
public class PoseStack {
    public record Pose(Matrix4f pose) {}
    private final Deque<Matrix4f> all = new ArrayDeque<>(List.of(new Matrix4f()));
    private static final FloatBuffer FLOATS = BufferUtils.createFloatBuffer(16);

    public Pose last() { return new Pose(all.getLast()); }
    public void pushPose() { all.addLast(new Matrix4f(all.getLast())); }
    public void popPose() { all.removeLast(); }
    public void translate(float x, float y, float z) { all.getLast().translate(x, y, z); }
    public void scale(float x, float y, float z) { all.getLast().scale(x, y, z); }
    public void mulPose(Quaternionf turn) { all.getLast().rotate(turn); }

    /** Lets the game's own drawing follow this matrix. */
    public static void multiply(Matrix4f by) {
        FLOATS.clear();
        by.get(FLOATS);
        GlStateManager.multMatrix(FLOATS);
    }

    /** The stack of a window. The game's own matrix goes with it, since text and items are drawn with that. */
    static final class Window extends PoseStack {
        Window() {
            FLOATS.clear();
            GlStateManager.getFloat(GL11.GL_MODELVIEW_MATRIX, FLOATS);
            last().pose().set(FLOATS);
        }
        @Override public void pushPose() { super.pushPose(); GlStateManager.pushMatrix(); }
        @Override public void popPose() { super.popPose(); GlStateManager.popMatrix(); }
        @Override public void translate(float x, float y, float z) { super.translate(x, y, z); GlStateManager.translate(x, y, z); }
        @Override public void scale(float x, float y, float z) { super.scale(x, y, z); GlStateManager.scale(x, y, z); }
        @Override public void mulPose(Quaternionf turn) { super.mulPose(turn); multiply(new Matrix4f().rotation(turn)); }
    }
}
