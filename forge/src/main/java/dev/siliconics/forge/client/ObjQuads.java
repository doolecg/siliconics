package dev.siliconics.forge.client;

import dev.siliconics.mc.Clients;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.ForgeHooksClient;

/**
 * The sides of a mesh file. Forge's own reader of these files drops the {@code vc} lines, which carry the shading of every
 * corner, so the pieces of the large models are read here. The pictures are named by the materials, and a material that ends
 * in {@code _glow} shines by itself.
 */
final class ObjQuads {
    private ObjQuads() {}
    private static final int STRIDE = 7;
    private static final String GLOW = "_glow";

    static void read(ResourceLocation file, UnaryOperator<String> picture, Function<String, TextureAtlasSprite> sprites, OwnModel.Quads out) throws IOException {
        List<float[]> at = new ArrayList<>(), uv = new ArrayList<>(), shade = new ArrayList<>();
        TextureAtlasSprite sprite = null;
        boolean glows = false;
        try (BufferedReader in = new BufferedReader(Clients.openAsReader(file))) {
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                String[] words = line.split(" ");
                switch (words[0]) {
                    case "v" -> at.add(numbers(words));
                    case "vt" -> uv.add(numbers(words));
                    case "vc" -> shade.add(numbers(words));
                    case "usemtl" -> {
                        glows = words[1].endsWith(GLOW);
                        sprite = sprites.apply(picture.apply(glows ? words[1].substring(0, words[1].length() - GLOW.length()) : words[1]));
                    }
                    case "f" -> out.add(null, side(words, at, uv, shade, sprite, glows));
                    default -> {}
                }
            }
        }
    }

    private static float[] numbers(String[] words) {
        float[] out = new float[words.length - 1];
        for (int i = 0; i < out.length; i++) out[i] = Float.parseFloat(words[i + 1]);
        return out;
    }

    /** A side of three or four corners, each given as place, picture coordinates, normal and shade. */
    private static BakedQuad side(String[] words, List<float[]> at, List<float[]> uv, List<float[]> shade, TextureAtlasSprite sprite, boolean glows) {
        int[] data = new int[4 * STRIDE];
        for (int i = 0; i < 4; i++) {
            // The game knows only sides of four corners, so the last of three counts twice.
            String[] corner = words[Math.min(i, words.length - 2) + 1].split("/");
            float[] p = at.get(Integer.parseInt(corner[0]) - 1), t = uv.get(Integer.parseInt(corner[1]) - 1), c = shade.get(Integer.parseInt(corner[3]) - 1);
            int from = i * STRIDE, grey = Math.round(c[0] * 255);
            for (int j = 0; j < 3; j++) data[from + j] = Float.floatToRawIntBits(p[j]);
            data[from + 3] = 0xFF000000 | grey * 0x010101;
            data[from + 4] = Float.floatToRawIntBits(sprite.getInterpolatedU(t[0] * 16));
            data[from + 5] = Float.floatToRawIntBits(sprite.getInterpolatedV((1 - t[1]) * 16));
        }
        EnumFacing facing = FaceBakery.getFacingFromVertexData(data);
        ForgeHooksClient.fillNormal(data, facing);
        BakedQuad quad = new BakedQuad(data, -1, facing, sprite, !glows, DefaultVertexFormats.ITEM);
        return glows ? QuadMaker.lit(quad) : quad;
    }
}
