package dev.siliconics.voxelyn.client;

import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.client.ClientReg;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.GsonHelper;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * A piece of a large machine, out of an OBJ file. NeoForge has a reader for those and Voxelyn has none. The block states ask for
 * this model themselves, as they do for the other models made here, which is known to work beside Fabric API. It reads what our
 * own models hold and no more.
 */
record MeshModel(Identifier mesh, Variant.SimpleModelState turn) implements BlockStateModel.Unbaked {
    static final MapCodec<MeshModel> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("mesh").forGetter(MeshModel::mesh),
            Variant.SimpleModelState.MAP_CODEC.forGetter(MeshModel::turn)).apply(i, MeshModel::new));

    /** Every block with such a model. */
    static final List<String> BLOCKS = List.of("tunnel_frame", "tunnel_broadcaster", "tunnel_receiver", "reactor_frame", "reactor_core", "quantum_casing", "quantum_glass", "cryostat", "capacitor");

    /**
     * A quad of the game has no colour for each corner, as NeoForge's has, only one tint. A face whose corners differ is cut
     * into smaller ones with a shade each, so many that two beside each other are at most one part in {@link #STEPS} apart.
     */
    private static final int SHADES = 64, STEPS = 12;
    static int[] greys() { return IntStream.range(0, SHADES).map(i -> ARGB.colorFromFloat(1, i / (SHADES - 1f), i / (SHADES - 1f), i / (SHADES - 1f))).toArray(); }
    static List<BlockTintSource> tints() { return Arrays.stream(greys()).<BlockTintSource>mapToObj(grey -> state -> grey).toList(); }

    @Override public void resolveDependencies(ResolvableModel.Resolver resolver) {}
    @Override public BlockStateModel bake(ModelBaker baker) { return new SingleVariant(part(baker, mesh, turn.asModelState(), Loading.with(baker).files)); }

    /**
     * What is kept while models are loaded: each file, which many looks and directions share. The baker has a memory for such
     * things, but the game bakes block states from within it, and it cannot be asked again from there.
     */
    private static final class Loading {
        private static @Nullable Loading last;
        private final WeakReference<ModelBaker> baker;
        private final Map<Identifier, List<Face>> files = new ConcurrentHashMap<>();

        private Loading(ModelBaker baker) { this.baker = new WeakReference<>(baker); }

        /** The parts that turn are in no block state, so they are made along with the first one that is. */
        static synchronized Loading with(ModelBaker baker) {
            if (last == null || !last.baker.refersTo(baker)) {
                Loading now = new Loading(baker);
                for (ClientReg.Loose l : ClientReg.LOOSE) {
                    BlockStateModelPart part = part(baker, l.id, BlockModelRotation.IDENTITY, now.files);
                    l.baked = () -> part;
                }
                last = now;
            }
            return last;
        }
    }

    private static BlockStateModelPart part(ModelBaker baker, Identifier mesh, ModelState turn, Map<Identifier, List<Face>> files) {
        JsonObject json;
        try (BufferedReader in = open(mesh.withPath(path -> "models/" + path + ".json"))) {
            json = GsonHelper.parse(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        JsonObject textures = GsonHelper.getAsJsonObject(json, "textures");
        QuadCollection.Builder quads = new QuadCollection.Builder();
        for (Face f : files.computeIfAbsent(Identifier.parse(GsonHelper.getAsString(json, "model")), MeshModel::read)) quads.addUnculledFace(f.bake(baker, material(baker, textures, f.texture), turn));
        return new SimpleModelWrapper(quads.build(), false, material(baker, textures, "particle"));
    }
    private static Material.Baked material(ModelBaker baker, JsonObject textures, String name) {
        return baker.materials().get(new Material(Identifier.parse(GsonHelper.getAsString(textures, name))), () -> "siliconics mesh");
    }
    private static BufferedReader open(Identifier file) throws IOException { return Minecraft.getInstance().getResourceManager().openAsReader(file); }

    /** Four corners, of which the last two are the same in a triangle. */
    private record Face(String texture, boolean lit, int tint, Vector3f[] at, float[] u, float[] v) {
        BakedQuad bake(ModelBaker baker, Material.Baked material, ModelState turn) {
            Vector3fc[] p = new Vector3fc[4];
            long[] uv = new long[4];
            float u0 = 1, v0 = 1, u1 = 0, v1 = 0;
            for (int i = 0; i < 4; i++) {
                p[i] = baker.interner().vector(turn.transformation().getMatrix().transformPosition(new Vector3f(at[i]).sub(0.5f, 0.5f, 0.5f)).add(0.5f, 0.5f, 0.5f));
                uv[i] = UVPair.pack(material.sprite().getU(u[i]), material.sprite().getV(v[i]));
                u0 = Math.min(u0, u[i]);
                v0 = Math.min(v0, v[i]);
                u1 = Math.max(u1, u[i]);
                v1 = Math.max(v1, v[i]);
            }
            Vector3f normal = new Vector3f(p[1]).sub(p[0]).cross(new Vector3f(p[2]).sub(p[0]));
            var transparency = material.sprite().contents().computeTransparency(Math.clamp(u0, 0f, 1f), Math.clamp(v0, 0f, 1f), Math.clamp(u1, 0f, 1f), Math.clamp(v1, 0f, 1f));
            var info = baker.interner().materialInfo(BakedQuad.MaterialInfo.of(material, transparency, tint, lit ? Direction.UP : null, lit ? 15 : 0));
            return new BakedQuad(p[0], p[1], p[2], p[3], uv[0], uv[1], uv[2], uv[3], Direction.getApproximateNearest(normal.x, normal.y, normal.z), info);
        }
    }

    /** The faces of an OBJ file. */
    private static List<Face> read(Identifier file) {
        List<float[]> places = new ArrayList<>(), pictures = new ArrayList<>(), colours = new ArrayList<>();
        List<Face> out = new ArrayList<>();
        String material = "";
        try (BufferedReader in = open(file)) {
            for (String line; (line = in.readLine()) != null; ) {
                String[] w = line.trim().split("\\s+");
                switch (w[0]) {
                    case "v" -> places.add(numbers(w));
                    case "vt" -> pictures.add(numbers(w));
                    case "vc" -> colours.add(numbers(w));
                    case "usemtl" -> material = w[1];
                    case "f" -> cut(material, w, places, pictures, colours, out);
                    default -> {}
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }
    private static float[] numbers(String[] w) {
        float[] n = new float[w.length - 1];
        for (int i = 0; i < n.length; i++) n[i] = Float.parseFloat(w[i + 1]);
        return n;
    }
    private static void cut(String material, String[] w, List<float[]> places, List<float[]> pictures, List<float[]> colours, List<Face> out) {
        Vector3f[] at = new Vector3f[4];
        float[] u = new float[4], v = new float[4];
        float[] shade = new float[4];
        for (int i = 0; i < 4; i++) {
            String[] corner = w[Math.min(i + 1, w.length - 1)].split("/");
            float[] place = places.get(Integer.parseInt(corner[0]) - 1), picture = pictures.get(Integer.parseInt(corner[1]) - 1);
            at[i] = new Vector3f(place[0], place[1], place[2]);
            u[i] = picture[0];
            v[i] = 1 - picture[1];
            shade[i] = corner.length > 3 ? colours.get(Integer.parseInt(corner[3]) - 1)[0] : 1;
        }
        // The material library says the same as these names: what ends like this gives light.
        boolean lit = material.endsWith("_glow");
        String texture = lit ? material.substring(0, material.length() - "_glow".length()) : material;
        int across = parts(shade[0] - shade[1], shade[3] - shade[2]), along = parts(shade[1] - shade[2], shade[0] - shade[3]);
        for (int x = 0; x < across; x++) for (int y = 0; y < along; y++) {
            Vector3f[] p = new Vector3f[4];
            float[] pu = new float[4], pv = new float[4];
            for (int i = 0; i < 4; i++) {
                float a = (x + (i == 1 || i == 2 ? 1f : 0)) / across, b = (y + (i >= 2 ? 1f : 0)) / along;
                p[i] = new Vector3f(between(a, b, at[0].x, at[1].x, at[2].x, at[3].x), between(a, b, at[0].y, at[1].y, at[2].y, at[3].y), between(a, b, at[0].z, at[1].z, at[2].z, at[3].z));
                pu[i] = between(a, b, u[0], u[1], u[2], u[3]);
                pv[i] = between(a, b, v[0], v[1], v[2], v[3]);
            }
            int tint = Math.round(between((x + 0.5f) / across, (y + 0.5f) / along, shade[0], shade[1], shade[2], shade[3]) * (SHADES - 1));
            out.add(new Face(texture, lit, tint >= SHADES - 1 ? -1 : tint, p, pu, pv));
        }
    }
    private static int parts(float one, float other) { return Math.max(1, (int) Math.ceil(Math.max(Math.abs(one), Math.abs(other)) * STEPS - 0.01f)); }
    /** The value inside a face, from those at its four corners. */
    private static float between(float a, float b, float n0, float n1, float n2, float n3) { return (n0 * (1 - a) + n1 * a) * (1 - b) + (n3 * (1 - a) + n2 * a) * b; }
}
