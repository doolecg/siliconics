package dev.siliconics.forge.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.client.model.IModelBuilder;
import net.minecraftforge.client.model.QuadTransformers;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.geometry.SimpleUnbakedGeometry;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

/**
 * Elements turned by any angle and about more than one axis, which the game's own model files cannot say on 1.21.1. The
 * elements are listed under "parts" so that the game does not reject them first. A turn is given as degrees about x, y and z,
 * applied in that order, as the later model format does.
 */
public final class TurnedModel extends SimpleUnbakedGeometry<TurnedModel> {
    public static final IGeometryLoader<TurnedModel> LOADER = (json, context) -> {
        List<Part> parts = new ArrayList<>();
        for (JsonElement e : GsonHelper.getAsJsonArray(json, "parts")) {
            JsonObject element = e.getAsJsonObject().deepCopy();
            Matrix4f turn = element.has("rotation") ? turn(element.remove("rotation").getAsJsonObject()) : null;
            parts.add(new Part(context.deserialize(element, BlockElement.class), turn));
        }
        return new TurnedModel(parts);
    };

    /** An element and how it is turned in the block, in block units, or null where it is not. */
    private record Part(BlockElement element, @Nullable Matrix4f turn) {}

    private static final FaceBakery FACES = new FaceBakery();
    private final List<Part> parts;

    private TurnedModel(List<Part> parts) { this.parts = parts; }

    private static Matrix4f turn(JsonObject r) {
        var origin = GsonHelper.getAsJsonArray(r, "origin");
        if (origin.size() != 3) throw new JsonParseException("origin needs three numbers");
        float ox = origin.get(0).getAsFloat() / 16, oy = origin.get(1).getAsFloat() / 16, oz = origin.get(2).getAsFloat() / 16;
        float x, y, z;
        if (r.has("axis")) {
            String axis = GsonHelper.getAsString(r, "axis");
            float angle = GsonHelper.getAsFloat(r, "angle");
            x = axis.equals("x") ? angle : 0;
            y = axis.equals("y") ? angle : 0;
            z = axis.equals("z") ? angle : 0;
        } else {
            x = GsonHelper.getAsFloat(r, "x", 0);
            y = GsonHelper.getAsFloat(r, "y", 0);
            z = GsonHelper.getAsFloat(r, "z", 0);
        }
        float degrees = (float) (Math.PI / 180);
        return new Matrix4f().translation(ox, oy, oz).rotateZYX(z * degrees, y * degrees, x * degrees).translate(-ox, -oy, -oz);
    }

    @Override protected void addQuads(IGeometryBakingContext context, IModelBuilder<?> builder, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ResourceLocation model) {
        // The block state turns the whole block about its middle, after each element has been turned in it.
        Matrix4f block = new Matrix4f().translation(0.5f, 0.5f, 0.5f).mul(state.getRotation().getMatrix()).translate(-0.5f, -0.5f, -0.5f);
        for (Part part : parts) {
            Transformation move = new Transformation(part.turn() == null ? block : new Matrix4f(block).mul(part.turn()));
            for (Direction side : part.element().faces.keySet()) {
                BlockElementFace face = part.element().faces.get(side);
                BakedQuad flat = FACES.bakeQuad(part.element().from, part.element().to, face, sprites.apply(context.getMaterial(face.texture)), side, BlockModelRotation.X0_Y0,
                        part.element().rotation, part.element().shade, model);
                BakedQuad moved = QuadTransformers.applying(move).process(flat);
                BakedQuad quad = new BakedQuad(moved.getVertices(), moved.getTintIndex(), FaceBakery.calculateFacing(moved.getVertices()), moved.getSprite(),
                        moved.isShade(), moved.hasAmbientOcclusion());
                if (part.turn() == null && face.cullForDirection != null) builder.addCulledFace(state.getRotation().rotateTransform(face.cullForDirection), quad);
                else builder.addUnculledFace(quad);
            }
        }
    }
}
