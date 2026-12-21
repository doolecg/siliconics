package dev.siliconics.nas;

import com.mojang.serialization.Codec;
import dev.siliconics.block.ModelBox;
import dev.siliconics.block.ReliefBox;
import dev.siliconics.cable.PartLook;
import dev.siliconics.core.Side;
import dev.siliconics.core.look.Relief;
import dev.siliconics.nas.Nas.Light;
import dev.siliconics.network.GraphCodecs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * The boxes a NAS block is drawn from: a case with an open front, and a tray with a lamp for each bay that holds a drive.
 * Every tray is cut from the picture of the full front, so the block matches its item.
 */
public final class NasLook {
    public static final Codec<List<Light>> LIGHTS = GraphCodecs.names(Light.class, Light.EMPTY).listOf();
    /** Left edge of each column of trays in the picture, in pixels. */
    private static final int[] COLUMNS = {2, 5, 9, 12};

    /** How far the opening goes in. */
    private static final double DEEP = 1.5;

    private NasLook() {}

    /**
     * The texture of a drive's lamp. The flashing ones are animated pictures, so they cost nothing while nothing changes.
     *
     * @param place any number that tells neighbours apart, so that they do not flash as one
     */
    public static String lamp(Light light, boolean on, int place) {
        return "block/part/" + (!on || light == Light.EMPTY ? "led_off" : switch (light) {
            case WORN -> "led_amber";
            case FAILED -> "led_red_blink";
            case REBUILDING -> "led_amber_blink";
            case FOREIGN -> "led_red";
            default -> "led_busy_" + Math.floorMod(place * 7 + place / 4, 4);
        });
    }

    static List<ModelBox> boxes(List<Light> lights, boolean on, Direction facing) {
        int bays = lights.size(), rows = bays / 4;
        String front = bays <= 4 ? "block/nas_front" : bays <= 8 ? "block/nas_front_8" : "block/nas_front_12";
        // The opening, the first tray, the step from one row to the next and the height of a tray, as tools/blocks.py draws them.
        int open = rows == 3 ? 2 : 3, sill = 11, first = rows == 3 ? 3 : 4, step = rows == 3 ? 3 : 4, tall = rows == 1 ? 7 : rows == 2 ? 3 : 2;
        List<ModelBox> out = new ArrayList<>();
        Relief.Depth depth = (u, v) -> ReliefBox.in(u, v, 2, open, 12, sill - open) ? DEEP : ReliefBox.panel(u, v);
        // The picture shows every drive, so the floor of the opening is drawn without it.
        ReliefBox.add(out, Side.NORTH, depth, p -> p.edge() == Relief.Edge.FRONT && p.near() == DEEP ? "block/part/dark" : front);
        for (Side s : new Side[] {Side.SOUTH, Side.WEST, Side.EAST}) ReliefBox.add(out, s, ReliefBox.LOUVRES, p -> "block/machine_side");
        for (Side s : new Side[] {Side.UP, Side.DOWN}) ReliefBox.add(out, s, ReliefBox.HATCH, p -> "block/machine_top");
        for (int i = 0; i < bays; i++) {
            if (lights.get(i) == Light.EMPTY) continue;
            int x = COLUMNS[i % 4], y = first + i / 4 * step;
            out.add(new ModelBox(14 - x, 16 - y - tall, 0.3, 16 - x, 16 - y, DEEP, null, ModelBox.all(new ModelBox.Face(front))));
            out.add(ModelBox.lamp(14 - x, 16 - y - tall, 16 - x, 17 - y - tall, 0.3, Side.NORTH, lamp(lights.get(i), on, i), on));
        }
        out.add(ModelBox.lamp(6, 3, 10, 4, 0.5, Side.NORTH, on ? "block/part/led_green" : "block/part/led_off", on));
        Side to = Side.ALL[facing.ordinal()];
        return out.stream().map(b -> PartLook.turn(b, to)).toList();
    }
}
