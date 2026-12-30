package dev.siliconics.forge.client;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.client.ClientReg;
import dev.siliconics.mc.BaseBlock;
import dev.siliconics.mc.Clients;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.Stacks;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockPart;
import net.minecraft.client.renderer.block.model.BlockPartFace;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.block.model.ItemTransformVec3f;
import net.minecraft.client.renderer.block.model.ModelBlock;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.model.ModelRotation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.JsonUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.client.model.ICustomModelLoader;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.client.model.ItemLayerModel;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraftforge.common.model.IModelState;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

/**
 * Reads the mod's model files, which are written as newer versions have them: elements that give light, elements turned by any angle, a
 * layer to be drawn in, and the kinds named under {@code loader}. Other packs may replace them like any model.
 */
final class Models implements ICustomModelLoader {
    private final Map<ResourceLocation, JsonObject> files = new HashMap<>();
    /** Many states have the same model, which is then read and made once. */
    private final Map<String, Unbaked> states = new HashMap<>();

    @Override public void onResourceManagerReload(IResourceManager resources) { files.clear(); states.clear(); }
    @Override public boolean accepts(ResourceLocation id) { return id.getNamespace().equals(Siliconics.ID); }

    @Override public IModel loadModel(ResourceLocation id) throws IOException {
        if (id instanceof ModelResourceLocation at && !at.getVariant().equals("inventory")) return variant(at);
        String path = id.getPath();
        if (id instanceof ModelResourceLocation) path = "item/" + path;
        return new Unbaked(new Chain(new ResourceLocation(id.getNamespace(), path.startsWith("models/") ? path.substring(7) : path)), ModelRotation.X0_Y0);
    }

    private JsonObject file(ResourceLocation id) {
        return files.computeIfAbsent(id, i -> {
            try (Reader in = Clients.openAsReader(i)) {
                return new JsonParser().parse(in).getAsJsonObject();
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    // ------------------------------------------------------------------ which model a state has
    static void register() {
        for (Reg.Entry<?> entry : Reg.entries()) {
            if (entry.get() instanceof Block b) {
                ModelLoader.setCustomStateMapper(b, block -> {
                    Map<IBlockState, ModelResourceLocation> out = new LinkedHashMap<>();
                    for (IBlockState s : block.getBlockState().getValidStates()) out.put(s, new ModelResourceLocation(entry.id, name(s)));
                    return out;
                });
            }
            if (entry.get() instanceof Item i) ModelLoader.setCustomModelResourceLocation(i, 0, new ModelResourceLocation(entry.id, "inventory"));
        }
        BaseBlock.models = new BaseBlock.Models() {
            private @Nullable OwnModel of(IBlockState s) { return Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelShapes().getModelForState(s) instanceof OwnModel m ? m : null; }
            @Override public boolean draws(IBlockState state, BlockRenderLayer layer) { OwnModel m = of(state); return m == null ? layer == BlockRenderLayer.SOLID : m.draws(layer); }
            @Override public @Nullable Object look(IBlockState state, IBlockAccess level, BlockPos pos) { OwnModel m = of(state); return m == null ? null : m.look(state, level, pos); }
        };
    }
    private static String name(IBlockState s) {
        return s.getProperties().isEmpty() ? "normal" : s.getProperties().entrySet().stream().map(e -> e.getKey().getName() + "=" + value(e.getKey(), e.getValue())).sorted().collect(Collectors.joining(","));
    }
    @SuppressWarnings("unchecked") private static <T extends Comparable<T>> String value(IProperty<T> p, Comparable<?> v) { return p.getName((T) v); }

    /** The file may leave out properties that make no difference. */
    private IModel variant(ModelResourceLocation at) {
        Set<String> state = Set.of(at.getVariant().split(","));
        JsonObject variants = JsonUtils.getJsonObject(file(new ResourceLocation(at.getNamespace(), "blockstates/" + at.getPath() + ".json")), "variants");
        for (Map.Entry<String, JsonElement> e : variants.entrySet()) {
            if (!e.getKey().isEmpty() && !e.getKey().equals("normal") && !state.containsAll(List.of(e.getKey().split(",")))) continue;
            JsonObject v = e.getValue().getAsJsonObject();
            String model = JsonUtils.getString(v, "model");
            ModelRotation turn = ModelRotation.getModelRotation(JsonUtils.getInt(v, "x", 0), JsonUtils.getInt(v, "y", 0));
            return states.computeIfAbsent(model + turn, k -> new Unbaked(new Chain(new ResourceLocation(model)), turn));
        }
        throw new IllegalArgumentException("No variant for " + at);
    }

    /** The models that belong to no block, which the renderers of large machines draw. */
    static void loose() {
        for (ClientReg.Loose part : ClientReg.LOOSE) {
            IModel model = ModelLoaderRegistry.getModelOrLogError(part.id, "No model " + part.id);
            List<BakedQuad> quads = model.bake(model.getDefaultState(), DefaultVertexFormats.ITEM, ModelLoader.defaultTextureGetter()).getQuads(null, null, 0);
            part.baked = () -> quads;
        }
    }

    // ------------------------------------------------------------------ files
    /** Models of the game that newer versions name in another way. The open door is the same as a closed one hung on the other side. */
    private static final Map<String, String> RENAMED = Map.of("block/door_bottom_left", "block/door_bottom", "block/door_bottom_left_open", "block/door_bottom_rh", "block/door_bottom_right", "block/door_bottom_rh",
            "block/door_bottom_right_open", "block/door_bottom", "block/door_top_left", "block/door_top", "block/door_top_left_open", "block/door_top_rh", "block/door_top_right", "block/door_top_rh",
            "block/door_top_right_open", "block/door_top");

    /** A model file with those it is built on, from itself to the first. */
    private final class Chain {
        final List<JsonObject> all = new ArrayList<>();
        final boolean flat, drawnByCode;

        Chain(ResourceLocation id) {
            boolean flat = false, code = false;
            for (@Nullable ResourceLocation next = id; next != null; ) {
                if (next.getPath().startsWith("builtin/")) {
                    flat = next.getPath().equals("builtin/generated");
                    code = next.getPath().equals("builtin/entity");
                    break;
                }
                JsonObject one = file(new ResourceLocation(next.getNamespace(), "models/" + RENAMED.getOrDefault(next.getPath(), next.getPath()) + ".json"));
                all.add(one);
                next = one.has("parent") ? new ResourceLocation(one.get("parent").getAsString()) : null;
            }
            this.flat = flat;
            drawnByCode = code;
        }

        @Nullable JsonElement find(String key) {
            for (JsonObject o : all) if (o.has(key)) return o.get(key);
            return null;
        }
        String text(String key, String or) { JsonElement e = find(key); return e == null ? or : e.getAsString(); }
        /** The picture a name stands for, through any others it is said to be. */
        @Nullable ResourceLocation texture(String name) {
            for (int i = 0; i < 16; i++) {
                String key = name.startsWith("#") ? name.substring(1) : name;
                String found = null;
                for (JsonObject o : all) if (o.has("textures") && o.getAsJsonObject("textures").has(key)) { found = o.getAsJsonObject("textures").get(key).getAsString(); break; }
                if (found == null) return null;
                if (!found.startsWith("#")) return new ResourceLocation(found);
                name = found;
            }
            return null;
        }
        Set<ResourceLocation> textures() {
            Set<ResourceLocation> out = new LinkedHashSet<>();
            for (JsonObject o : all) if (o.has("textures")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("textures").entrySet()) if (texture(e.getKey()) instanceof ResourceLocation t) out.add(t);
            return out;
        }
        ItemCameraTransforms transforms() {
            Map<ItemCameraTransforms.TransformType, ItemTransformVec3f> found = new HashMap<>();
            for (JsonObject o : all) {
                if (!o.has("display")) continue;
                JsonObject only = new JsonObject();
                only.add("display", o.get("display"));
                ItemCameraTransforms own = ModelBlock.deserialize(only.toString()).getAllTransforms();
                for (ItemCameraTransforms.TransformType t : ItemCameraTransforms.TransformType.values()) if (own.hasCustomTransform(t)) found.putIfAbsent(t, own.getTransform(t));
            }
            Function<ItemCameraTransforms.TransformType, ItemTransformVec3f> of = t -> found.getOrDefault(t, ItemTransformVec3f.DEFAULT);
            return new ItemCameraTransforms(of.apply(ItemCameraTransforms.TransformType.THIRD_PERSON_LEFT_HAND), of.apply(ItemCameraTransforms.TransformType.THIRD_PERSON_RIGHT_HAND),
                    of.apply(ItemCameraTransforms.TransformType.FIRST_PERSON_LEFT_HAND), of.apply(ItemCameraTransforms.TransformType.FIRST_PERSON_RIGHT_HAND), of.apply(ItemCameraTransforms.TransformType.HEAD),
                    of.apply(ItemCameraTransforms.TransformType.GUI), of.apply(ItemCameraTransforms.TransformType.GROUND), of.apply(ItemCameraTransforms.TransformType.FIXED));
        }
        JsonObject itself() { for (JsonObject o : all) if (o.has("loader")) return o; return all.get(0); }
    }

    // ------------------------------------------------------------------ making them
    /** Another model that an item has while there is some piece of data on it. */
    private record Marked(DataComponentType<?> mark, Unbaked model) {}

    private final class Unbaked implements IModel {
        private final Chain chain;
        private final ModelRotation turn;
        private final String loader;
        private final List<Marked> marked = new ArrayList<>();
        private @Nullable IBakedModel baked;

        Unbaked(Chain chain, ModelRotation turn) {
            this.chain = chain;
            this.turn = turn;
            loader = chain.text("loader", "");
            if (chain.all.get(0).has("overrides")) for (JsonElement e : chain.all.get(0).getAsJsonArray("overrides")) {
                JsonObject o = e.getAsJsonObject();
                String mark = o.getAsJsonObject("predicate").entrySet().iterator().next().getKey();
                var type = ClientReg.MARKS.stream().filter(m -> m.id.toString().equals(mark)).findFirst().orElseThrow(() -> new IllegalArgumentException("Nobody marks items with " + mark));
                marked.add(new Marked(type.get(), new Unbaked(new Chain(new ResourceLocation(o.get("model").getAsString())), turn)));
            }
        }

        @Override public Collection<ResourceLocation> getTextures() {
            Set<ResourceLocation> out = chain.textures();
            JsonObject own = chain.itself();
            if (loader.equals("siliconics:connected")) out.addAll(ConnectedModel.Geometry.read(own).textures());
            if (loader.equals("siliconics:power_bank")) out.addAll(BankModel.Geometry.read(own).textures());
            if (loader.equals("siliconics:boxes")) out.add(BoxModel.PARTICLE);
            marked.forEach(m -> out.addAll(m.model.getTextures()));
            return out;
        }

        @Override public IBakedModel bake(IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> sprites) {
            if (baked == null) baked = made(state, format, sprites);
            return baked;
        }
        private IBakedModel made(IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> sprites) {
            BlockRenderLayer layer = OwnModel.layer(chain.text("render_type", "minecraft:solid"));
            ItemCameraTransforms transforms = chain.transforms();
            JsonObject own = chain.itself();
            switch (loader) {
                case "siliconics:connected": return new ConnectedModel(sprites, ConnectedModel.Geometry.read(own), layer, transforms);
                case "siliconics:power_bank": return new BankModel(sprites, BankModel.Geometry.read(own), layer, transforms);
                case "siliconics:boxes": return new BoxModel(sprites, layer, transforms);
                case "", "siliconics:turned", "neoforge:obj": break;
                default: throw new IllegalArgumentException("Unknown kind of model " + loader);
            }
            OwnModel.Quads quads = new OwnModel.Quads();
            @Nullable ResourceLocation particle = chain.texture("particle");
            if (chain.flat) {
                List<ResourceLocation> layers = new ArrayList<>();
                for (int i = 0; chain.texture("layer" + i) instanceof ResourceLocation t; i++) layers.add(t);
                if (particle == null && !layers.isEmpty()) particle = layers.get(0);
                for (BakedQuad q : new ItemLayerModel(ImmutableList.copyOf(layers)).bake(state, DefaultVertexFormats.ITEM, sprites).getQuads(null, null, 0)) quads.add(null, q);
            } else if (loader.equals("neoforge:obj")) {
                mesh(quads, own, sprites);
            } else if (!chain.drawnByCode) {
                JsonElement parts = chain.find(loader.isEmpty() ? "elements" : "parts");
                if (parts != null) elements(quads, parts.getAsJsonArray(), sprites);
            }
            ItemOverrideList overrides = ItemOverrideList.NONE;
            if (!marked.isEmpty()) {
                Map<DataComponentType<?>, IBakedModel> made = new LinkedHashMap<>();
                marked.forEach(m -> made.put(m.mark, m.model.bake(state, format, sprites)));
                overrides = new ItemOverrideList(List.of()) {
                    @Override public IBakedModel handleItemState(IBakedModel usual, ItemStack stack, @Nullable World world, @Nullable EntityLivingBase holder) {
                        for (var e : made.entrySet()) if (Stacks.has(stack, e.getKey())) return e.getValue();
                        return usual;
                    }
                };
            }
            TextureAtlasSprite dust = particle == null ? Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite() : sprites.apply(particle);
            boolean corners = chain.find("ambientocclusion") == null || chain.find("ambientocclusion").getAsBoolean();
            return new OwnModel.Fixed(layer, dust, transforms, quads, !chain.flat && !chain.drawnByCode, chain.drawnByCode, corners, overrides);
        }

        private void mesh(OwnModel.Quads quads, JsonObject own, Function<ResourceLocation, TextureAtlasSprite> sprites) {
            OwnModel.Quads unturned = new OwnModel.Quads();
            try {
                ObjQuads.read(new ResourceLocation(own.get("model").getAsString()), name -> name, name -> sprites.apply(chain.texture(name)), unturned);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            Matrix4f block = block();
            for (BakedQuad q : unturned.done().all(null)) quads.add(null, turn == ModelRotation.X0_Y0 ? q : QuadMaker.moved(q, block));
        }
        /** The turn of the whole block, about its middle. */
        private Matrix4f block() {
            return new Matrix4f().translation(0.5f, 0.5f, 0.5f).rotateY((float) Math.toRadians(-degrees(turn, 'y'))).rotateX((float) Math.toRadians(-degrees(turn, 'x'))).translate(-0.5f, -0.5f, -0.5f);
        }

        private void elements(OwnModel.Quads quads, JsonArray elements, Function<ResourceLocation, TextureAtlasSprite> sprites) {
            // A side that is turned freely is turned by its element first, and then with the whole block about its middle.
            Matrix4f block = block();
            for (JsonElement e : elements) {
                JsonObject one = new JsonObject();
                e.getAsJsonObject().entrySet().forEach(x -> one.add(x.getKey(), x.getValue()));
                Matrix4f free = loader.isEmpty() || !one.has("rotation") ? null : turn(one.remove("rotation").getAsJsonObject());
                boolean lit = one.has("neoforge_data") && JsonUtils.getInt(one.getAsJsonObject("neoforge_data"), "block_light", 0) > 0;
                BlockPart part = part(one);
                part.mapFaces.forEach((side, face) -> {
                    ResourceLocation texture = chain.texture(face.texture);
                    TextureAtlasSprite sprite = texture == null ? Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite() : sprites.apply(texture);
                    BakedQuad quad = QuadMaker.make(part.positionFrom, part.positionTo, face.blockFaceUV.uvs, face.blockFaceUV.rotation, face.tintIndex, sprite, side, free == null ? turn : ModelRotation.X0_Y0,
                            part.partRotation, part.shade, lit);
                    if (free != null) quad = QuadMaker.moved(quad, new Matrix4f(block).mul(free));
                    quads.add(culled(face, free), quad);
                });
            }
        }
        private @Nullable EnumFacing culled(BlockPartFace face, @Nullable Matrix4f free) { return free != null || face.cullFace == null ? null : turn.rotateFace(face.cullFace); }
    }

    /** The game reads an element only as a part of a whole file. */
    private static BlockPart part(JsonObject element) {
        JsonArray elements = new JsonArray();
        elements.add(element);
        JsonObject file = new JsonObject();
        file.add("elements", elements);
        return ModelBlock.deserialize(file.toString()).getElements().get(0);
    }
    private static int degrees(ModelRotation turn, char axis) {
        // They are named such as X90_Y180.
        String name = turn.name();
        return Integer.parseInt(axis == 'x' ? name.substring(1, name.indexOf('_')) : name.substring(name.indexOf('Y') + 1));
    }
    /** Degrees about x, y and z, applied in that order, or an angle about one axis. */
    private static Matrix4f turn(JsonObject r) {
        JsonArray origin = JsonUtils.getJsonArray(r, "origin");
        float ox = origin.get(0).getAsFloat() / 16, oy = origin.get(1).getAsFloat() / 16, oz = origin.get(2).getAsFloat() / 16;
        String axis = JsonUtils.getString(r, "axis", "");
        float angle = JsonUtils.getFloat(r, "angle", 0), degrees = (float) (Math.PI / 180);
        float x = axis.isEmpty() ? JsonUtils.getFloat(r, "x", 0) : axis.equals("x") ? angle : 0, y = axis.isEmpty() ? JsonUtils.getFloat(r, "y", 0) : axis.equals("y") ? angle : 0,
                z = axis.isEmpty() ? JsonUtils.getFloat(r, "z", 0) : axis.equals("z") ? angle : 0;
        return new Matrix4f().translation(ox, oy, oz).rotateZYX(z * degrees, y * degrees, x * degrees).translate(-ox, -oy, -oz);
    }
}
