package dev.siliconics.guide;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import dev.siliconics.Siliconics;
import dev.siliconics.cable.PartKind;
import dev.siliconics.core.CableType;
import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.End;
import dev.siliconics.core.cable.Route;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * A short demonstration: a few blocks and cables, and steps that change what is shown. Reading it checks that every step can be
 * played after the ones before it.
 *
 * @param title   translation key
 * @param items   the items it explains besides those of the page it is on
 * @param unknown ids the file names that the game does not have; blocks among them are drawn as grey concrete
 */
public record GuideScene(String title, View camera, List<Cube> cubes, List<Wire> wires, List<Step> steps, List<String> items, Set<String> unknown) {
    /** {@code yaw} and {@code pitch} are in degrees; {@code zoom} 1 fits the whole scene. */
    public record View(float yaw, float pitch, float zoom) {}
    public record Cube(String group, BlockPos at, BlockState state, @Nullable CompoundTag data, Map<Direction, String> parts, boolean hidden) {}
    public record Plug(BlockPos at, Direction side) {}
    public record Wire(String group, CableType type, int colour, int place, List<BlockPos> cells, List<Plug> plugs, boolean hidden) {
        /** The run as the cable rules see it. */
        public Route route() {
            return new Route(type, cells.stream().map(Wire::cell).toList(), plugs.stream().map(p -> new End(cell(p.at()), Side.ALL[p.side().ordinal()])).toList());
        }
        private static Cell cell(BlockPos p) { return new Cell(p.getX(), p.getY(), p.getZ()); }
    }
    /** An item carried along a path of points, over the length of its step. */
    public record Move(String item, List<double[]> path) {}
    public record Box(BlockPos from, BlockPos to) {}
    /** {@code ticks} is how long the step plays. {@code caption} is a translation key, drawn at {@code at}. */
    public record Step(int ticks, String caption, @Nullable BlockPos at, List<String> show, List<String> hide, Map<String, BlockState> change, View camera,
                       @Nullable Box highlight, @Nullable Move move) {}
    /** What is in view once a step has been reached. */
    public record Frame(List<Cube> cubes, List<Wire> wires) {}

    private static final View DEFAULT = new View(30, 30, 1);
    private static final int MAX = 32;

    public Frame frame(int step) {
        Set<String> shown = new HashSet<>(), hidden = new HashSet<>();
        Map<String, BlockState> changed = new HashMap<>();
        for (Step s : steps.subList(0, step + 1)) {
            for (String g : s.show()) { shown.add(g); hidden.remove(g); }
            for (String g : s.hide()) { hidden.add(g); shown.remove(g); }
            changed.putAll(s.change());
        }
        List<Cube> now = new ArrayList<>();
        for (Cube c : cubes) {
            if (hidden.contains(c.group()) || c.hidden() && !shown.contains(c.group())) continue;
            BlockState state = changed.getOrDefault(c.group(), c.state());
            now.add(state == c.state() ? c : new Cube(c.group(), c.at(), state, c.data(), c.parts(), c.hidden()));
        }
        return new Frame(now, wires.stream().filter(w -> !hidden.contains(w.group()) && (!w.hidden() || shown.contains(w.group()))).toList());
    }

    /** The width, height and depth that hold every block and cable. */
    public BlockPos size() {
        int x = 1, y = 1, z = 1;
        List<BlockPos> all = new ArrayList<>(cubes.stream().map(Cube::at).toList());
        wires.forEach(w -> all.addAll(w.cells()));
        for (BlockPos p : all) {
            x = Math.max(x, p.getX() + 1);
            y = Math.max(y, p.getY() + 1);
            z = Math.max(z, p.getZ() + 1);
        }
        return new BlockPos(x, y, z);
    }

    /** @throws IllegalArgumentException with a message that starts with the file name */
    public static GuideScene parse(String file, String json) {
        try {
            return new Reader().scene(JsonParser.parseString(json).getAsJsonObject());
        } catch (IllegalArgumentException | IllegalStateException | ClassCastException | JsonParseException | UnsupportedOperationException | IndexOutOfBoundsException e) {
            throw new IllegalArgumentException(file + ": " + e.getMessage(), e);
        }
    }

    private static final class Reader {
        private final Set<String> unknown = new LinkedHashSet<>();
        /** Whether each named group is in view after the steps read so far. */
        private final Map<String, Boolean> visible = new HashMap<>();
        private final List<Cube> cubes = new ArrayList<>();

        private static void only(JsonObject o, String... keys) {
            for (String k : o.keySet()) if (!List.of(keys).contains(k)) throw new IllegalArgumentException("unknown key \"" + k + "\"");
        }
        private static JsonElement need(JsonObject o, String key) {
            JsonElement e = o.get(key);
            if (e == null) throw new IllegalArgumentException("\"" + key + "\" is missing");
            return e;
        }
        private static JsonArray array(JsonObject o, String key) { return o.has(key) ? o.getAsJsonArray(key) : new JsonArray(); }
        private static boolean flag(JsonObject o, String key) { return o.has(key) && o.get(key).getAsBoolean(); }

        private static BlockPos pos(JsonElement e) {
            JsonArray a = e.getAsJsonArray();
            if (a.size() != 3) throw new IllegalArgumentException("a place is [x, y, z]");
            for (JsonElement n : a) if (n.getAsInt() < 0 || n.getAsInt() >= MAX) throw new IllegalArgumentException("a place is between 0 and " + (MAX - 1));
            return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
        }

        private static View view(JsonObject o, View before) {
            if (!o.has("camera")) return before;
            JsonObject c = o.getAsJsonObject("camera");
            only(c, "yaw", "pitch", "zoom");
            return new View(c.has("yaw") ? c.get("yaw").getAsFloat() : before.yaw(), c.has("pitch") ? c.get("pitch").getAsFloat() : before.pitch(),
                    c.has("zoom") ? c.get("zoom").getAsFloat() : before.zoom());
        }

        private BlockState state(String text) {
            int bracket = text.indexOf('[');
            ResourceLocation id = ResourceLocation.parse(bracket < 0 ? text : text.substring(0, bracket));
            if (!BuiltInRegistries.BLOCK.containsKey(id)) {
                unknown.add(id.toString());
                return Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
            }
            try {
                return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), text, false).blockState();
            } catch (CommandSyntaxException e) {
                throw new IllegalArgumentException("bad block state " + text + ": " + e.getMessage());
            }
        }

        private void block(JsonObject o) {
            only(o, "id", "at", "to", "state", "data", "parts", "hidden");
            BlockPos from = pos(need(o, "at")), to = o.has("to") ? pos(o.get("to")) : from;
            String group = o.has("id") ? o.get("id").getAsString() : "";
            boolean hidden = flag(o, "hidden");
            BlockState state = state(need(o, "state").getAsString());
            CompoundTag data = o.has("data") ? (CompoundTag) JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, o.getAsJsonObject("data")) : null;
            Map<Direction, String> parts = new LinkedHashMap<>();
            if (o.has("parts")) for (var p : o.getAsJsonObject("parts").entrySet()) {
                String kind = p.getValue().getAsString();
                if (PartKind.byId(kind) == null) unknown.add(Siliconics.ID + ":" + kind);
                parts.put(Direction.valueOf(p.getKey().toUpperCase(Locale.ROOT)), kind);
            }
            for (BlockPos p : BlockPos.betweenClosed(from, to)) cubes.add(new Cube(group, p.immutable(), state, data, parts, hidden));
            if (!group.isEmpty()) visible.put(group, !hidden);
        }

        private Wire wire(JsonObject o) {
            only(o, "id", "type", "colour", "place", "cells", "plugs", "hidden");
            List<BlockPos> cells = new ArrayList<>();
            for (JsonElement c : need(o, "cells").getAsJsonArray()) cells.add(pos(c));
            List<Plug> plugs = new ArrayList<>();
            for (JsonElement c : array(o, "plugs")) {
                JsonObject p = c.getAsJsonObject();
                only(p, "at", "side");
                Plug plug = new Plug(pos(need(p, "at")), Direction.valueOf(need(p, "side").getAsString().toUpperCase(Locale.ROOT)));
                if (!cells.contains(plug.at())) throw new IllegalArgumentException("a plug is not on its cable");
                plugs.add(plug);
            }
            int colour = -1, place = o.has("place") ? o.get("place").getAsInt() : 4;
            if (o.has("colour")) {
                DyeColor dye = DyeColor.byName(o.get("colour").getAsString(), null);
                if (dye == null) throw new IllegalArgumentException("unknown colour " + o.get("colour").getAsString());
                colour = dye.getId();
            }
            if (place < 0 || place > 8) throw new IllegalArgumentException("a place in the bundle is 0 to 8");
            boolean hidden = flag(o, "hidden");
            String group = o.has("id") ? o.get("id").getAsString() : "";
            Wire wire = new Wire(group, CableType.byId(need(o, "type").getAsString()), colour, place, List.copyOf(cells), List.copyOf(plugs), hidden);
            // Refuses a path with gaps in it.
            wire.route();
            if (!group.isEmpty()) visible.put(group, !hidden);
            return wire;
        }

        private List<String> turn(JsonObject o, String key, boolean to, int step) {
            List<String> out = new ArrayList<>();
            for (JsonElement g : array(o, key)) {
                if (visible.get(g.getAsString()) != Boolean.valueOf(!to)) {
                    throw new IllegalArgumentException("step " + step + " cannot " + key + " " + g.getAsString() + ", which is " + (to ? "not hidden" : "not in view"));
                }
                visible.put(g.getAsString(), to);
                out.add(g.getAsString());
            }
            return List.copyOf(out);
        }

        private Step step(JsonObject o, View before, int number) {
            only(o, "ticks", "caption", "at", "show", "hide", "change", "camera", "highlight", "move");
            int ticks = need(o, "ticks").getAsInt();
            if (ticks <= 0) throw new IllegalArgumentException("a step lasts some ticks");
            String caption = need(o, "caption").getAsString();
            if (caption.isBlank()) throw new IllegalArgumentException("a caption has words");
            List<String> show = turn(o, "show", true, number), hide = turn(o, "hide", false, number);
            Map<String, BlockState> change = new LinkedHashMap<>();
            for (JsonElement c : array(o, "change")) {
                JsonObject p = c.getAsJsonObject();
                only(p, "id", "state");
                String group = need(p, "id").getAsString();
                if (cubes.stream().noneMatch(q -> q.group().equals(group))) throw new IllegalArgumentException("there is no block " + group + " to change");
                change.put(group, state(need(p, "state").getAsString()));
            }
            Box highlight = null;
            if (o.has("highlight")) {
                JsonObject p = o.getAsJsonObject("highlight");
                only(p, "from", "to");
                highlight = new Box(pos(need(p, "from")), pos(need(p, "to")));
            }
            Move move = null;
            if (o.has("move")) {
                JsonObject p = o.getAsJsonObject("move");
                only(p, "item", "path");
                String item = need(p, "item").getAsString();
                if (!BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(item))) unknown.add(item);
                List<double[]> path = new ArrayList<>();
                for (JsonElement c : need(p, "path").getAsJsonArray()) {
                    JsonArray a = c.getAsJsonArray();
                    path.add(new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()});
                }
                if (path.size() < 2) throw new IllegalArgumentException("a path has two points or more");
                move = new Move(item, List.copyOf(path));
            }
            return new Step(ticks, caption, o.has("at") ? pos(o.get("at")) : null, show, hide, Map.copyOf(change), view(o, before), highlight, move);
        }

        GuideScene scene(JsonObject root) {
            only(root, "title", "items", "camera", "blocks", "cables", "steps");
            String title = need(root, "title").getAsString();
            View camera = view(root, DEFAULT), now = camera;
            for (JsonElement e : array(root, "blocks")) block(e.getAsJsonObject());
            List<Wire> wires = new ArrayList<>();
            for (JsonElement e : array(root, "cables")) wires.add(wire(e.getAsJsonObject()));
            List<Step> steps = new ArrayList<>();
            for (JsonElement e : need(root, "steps").getAsJsonArray()) {
                Step step = step(e.getAsJsonObject(), now, steps.size() + 1);
                now = step.camera();
                steps.add(step);
            }
            if (steps.isEmpty()) throw new IllegalArgumentException("a scene has steps");
            List<String> items = new ArrayList<>();
            for (JsonElement e : array(root, "items")) {
                if (!BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(e.getAsString()))) unknown.add(e.getAsString());
                items.add(e.getAsString());
            }
            return new GuideScene(title, camera, List.copyOf(cubes), List.copyOf(wires), List.copyOf(steps), List.copyOf(items), Set.copyOf(unknown));
        }
    }
}
