package dev.siliconics.forge.client;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockPartFace;
import net.minecraft.client.renderer.block.model.BlockPartRotation;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ModelRotation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.ForgeHooksClient;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Makes the sides of models. Each corner of one takes seven whole numbers, of which the first three are its place. */
final class QuadMaker {
    private QuadMaker() {}
    /** Sides in this form bring their own light along. */
    static final VertexFormat LIT = DefaultVertexFormats.BLOCK;
    private static final int STRIDE = 7, LIGHT_AT = 6, FULL_LIGHT = 0x00F000F0;
    private static final FaceBakery BAKERY = new FaceBakery();

    static org.lwjgl.util.vector.Vector3f vector(double x, double y, double z) { return new org.lwjgl.util.vector.Vector3f((float) x, (float) y, (float) z); }

    /** @param uv the part of the picture in sixteenths: left, top, right, bottom */
    static BakedQuad make(org.lwjgl.util.vector.Vector3f from, org.lwjgl.util.vector.Vector3f to, float[] uv, int rotation, int tint, TextureAtlasSprite sprite, EnumFacing side, ModelRotation block,
            @Nullable BlockPartRotation turn, boolean shade, boolean lit) {
        BakedQuad quad = BAKERY.makeBakedQuad(from, to, new BlockPartFace(null, tint, "", new BlockFaceUV(uv, rotation)), sprite, side, block, turn, false, shade && !lit);
        return lit ? lit(quad) : quad;
    }
    static BakedQuad lit(BakedQuad q) {
        int[] data = q.getVertexData().clone();
        for (int i = 0; i < 4; i++) data[i * STRIDE + LIGHT_AT] = FULL_LIGHT;
        return new BakedQuad(data, q.getTintIndex(), q.getFace(), q.getSprite(), false, LIT);
    }

    interface Move { void apply(Vector3f corner); }
    static BakedQuad moved(BakedQuad q, Matrix4f by) { return moved(q, v -> by.transformPosition(v), true); }
    /** @param facing whether the side may look another way after this */
    static BakedQuad moved(BakedQuad q, Move by, boolean facing) {
        int[] data = q.getVertexData().clone();
        Vector3f corner = new Vector3f();
        for (int i = 0; i < 4; i++) {
            int at = i * STRIDE;
            corner.set(Float.intBitsToFloat(data[at]), Float.intBitsToFloat(data[at + 1]), Float.intBitsToFloat(data[at + 2]));
            by.apply(corner);
            data[at] = Float.floatToRawIntBits(corner.x);
            data[at + 1] = Float.floatToRawIntBits(corner.y);
            data[at + 2] = Float.floatToRawIntBits(corner.z);
        }
        EnumFacing face = facing ? FaceBakery.getFacingFromVertexData(data) : q.getFace();
        if (q.getFormat() != LIT) ForgeHooksClient.fillNormal(data, face);
        return new BakedQuad(data, q.getTintIndex(), face, q.getSprite(), q.shouldApplyDiffuseLighting(), q.getFormat());
    }
}
