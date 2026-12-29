package dev.siliconics.client.guide;

import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.guide.Playback;
import dev.siliconics.core.guide.Projection;
import dev.siliconics.guide.GuideScene;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fonts;
import dev.siliconics.mc.FormattedCharSequence;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.Levels;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** One scene being played: on a page of the book with its caption and buttons under it, or as the picture of a {@link SceneScreen}. */
final class ScenePlayer {
    private static final int VIEW = 110, BUTTON = 16, TURN_TICKS = 10;

    private final GuideScene scene;
    private final Playback play;
    private float yaw, pitch, zoom = 1;
    private SceneWorld world;
    private int worldStep = -1;
    /** Where the view was last drawn, for dragging. */
    private int viewLeft, viewTop, viewRight, viewBottom;

    ScenePlayer(GuideScene scene) {
        this.scene = scene;
        this.play = new Playback(scene.steps().stream().map(GuideScene.Step::ticks).toList());
    }

    GuideScene scene() { return scene; }
    Playback play() { return play; }
    void tick() { play.tick(); }
    void zoom(double steps) { zoom = (float) Math.clamp(zoom * Math.pow(1.1, steps), 0.5, 3); }

    boolean overView(double x, double y) { return x >= viewLeft && x < viewRight && y >= viewTop && y < viewBottom; }

    void drag(double dx, double dy) {
        yaw += (float) dx;
        pitch += (float) dy;
    }

    /** Draws at {@code x, y} and returns the height used. */
    int draw(GuiGraphicsExtractor g, FontRenderer font, int x, int y, int width, float partial, List<Hit> hits, int top, int bottom, Runnable enlarge) {
        GuideScene.Step step = scene.steps().get(play.step());
        Theme.text(g, font, Component.translatable(scene.title()).withStyle(s -> s.withBold(true)), x, y, Theme.TEXT);
        int viewY = y + 12;
        Theme.draw(g, "inset", x, viewY, width, VIEW);
        viewLeft = x;
        viewTop = Math.max(top, viewY);
        viewRight = x + width;
        viewBottom = Math.min(bottom, viewY + VIEW);
        if (viewBottom > viewTop) {
            double[] mark = view(g, font, x + 1, viewY + 1, width - 2, VIEW - 2, partial);
            if (mark != null) {
                g.enableScissor(x + 1, viewY + 1, x + width - 1, viewY + VIEW - 1);
                pointer(g, mark, x + width / 2.0, viewY + VIEW);
                g.disableScissor();
            }
        }

        int at = viewY + VIEW + 3;
        for (FormattedCharSequence line : Fonts.split(font, Component.translatable(step.caption()), width)) {
            g.text(font, line, x, at, Theme.WARN, true);
            at += 10;
        }
        at += 2;
        int left = button(g, font, "previous", x, at, hits, play::back);
        left = button(g, font, play.playing() ? "pause" : "play", left + 2, at, hits, play::toggle);
        left = button(g, font, "next", left + 2, at, hits, play::forward);
        left = button(g, font, "large", left + 2, at, hits, enlarge);
        Theme.text(g, font, Component.translatable("siliconics.guide.step", play.step() + 1, scene.steps().size()), left + 6, at + 4, Theme.DIM);
        return at + BUTTON - y;
    }

    /** A button as wide as its word. Returns its right edge. */
    private static int button(GuiGraphicsExtractor g, FontRenderer font, String name, int x, int y, List<Hit> hits, Runnable press) {
        Component label = Component.translatable("siliconics.guide." + name);
        int w = Fonts.width(font, label) + 10;
        Theme.draw(g, Hit.over(g, x, y, w, BUTTON) ? "button_hover" : "button_normal", x, y, w, BUTTON);
        Theme.text(g, font, label, x + 5, y + 4, Theme.TEXT);
        hits.add(new Hit(x, y, w, BUTTON, press, null));
        return x + w;
    }

    static void pointer(GuiGraphicsExtractor g, double[] mark, double toX, double toY) {
        Draw.line(g, mark[0], mark[1], toX, toY, Theme.WARN);
        g.fill((int) mark[0] - 1, (int) mark[1] - 1, (int) mark[0] + 2, (int) mark[1] + 2, Theme.WARN);
    }

    /** Draws the blocks, marks and moving items. Returns where on the screen the caption belongs to, or null. */
    double @Nullable [] view(GuiGraphicsExtractor g, FontRenderer font, int x, int y, int width, int height, float partial) {
        GuideScene.Step step = scene.steps().get(play.step());
        var level = Minecraft.getMinecraft().world;
        if (level == null) return null;
        if (worldStep != play.step()) {
            worldStep = play.step();
            world = new SceneWorld(scene.frame(worldStep), worldStep == 0 ? null : scene.frame(worldStep - 1), Levels.registryAccess(level));
        }
        GuideScene.View from = play.step() == 0 ? scene.camera() : scene.steps().get(play.step() - 1).camera(), to = step.camera();
        float time = play.playing() ? play.time() + partial : play.time(), turn = Math.min(1, time / TURN_TICKS);
        float nowYaw = from.yaw() + (to.yaw() - from.yaw()) * turn + yaw;
        float nowPitch = Math.clamp(from.pitch() + (to.pitch() - from.pitch()) * turn + pitch, 0, 85);
        BlockPos size = scene.size();
        float cx = size.getX() / 2f, cy = size.getY() / 2f, cz = size.getZ() / 2f;
        double scale = Projection.fit(zoom * (from.zoom() + (to.zoom() - from.zoom()) * turn), width, height, size.getX(), size.getY(), size.getZ());
        Projection p = new Projection(nowYaw, nowPitch, scale, cx, cy, cz);
        SceneWorld drawn = world;
        SceneRenderer.draw(g, new SceneRenderState(drawn, time, x, y, x + width, y + height, (float) scale, nowYaw, nowPitch, cx, cy, cz));
        // Marks go over the picture.
        g.nextStratum();
        g.enableScissor(x, y, x + width, y + height);
        double midX = x + width / 2.0, midY = y + height / 2.0;
        if (step.highlight() != null) box(g, p, step.highlight(), midX, midY);
        double[] mark = null;
        if (step.at() != null) {
            BlockPos at = step.at();
            mark = new double[] {midX + p.x(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5), midY + p.y(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5)};
        }
        if (step.move() != null) {
            double[] point = along(step.move().path(), Math.min(1, time / step.ticks()));
            Draw.item(g, Draw.stack(step.move().item()), (int) Math.round(midX + p.x(point[0], point[1], point[2])) - 8, (int) Math.round(midY + p.y(point[0], point[1], point[2])) - 8);
        }
        if (!scene.unknown().isEmpty()) {
            int line = y + 2;
            for (String id : scene.unknown().stream().sorted().limit(3).toList()) {
                Theme.text(g, font, Component.translatable("siliconics.guide.missing", id), x + 3, line, Theme.BAD);
                line += 10;
            }
        }
        g.disableScissor();
        return mark;
    }

    private static void box(GuiGraphicsExtractor g, Projection p, GuideScene.Box box, double midX, double midY) {
        double[][] ends = {
            {Math.min(box.from().getX(), box.to().getX()), Math.max(box.from().getX(), box.to().getX()) + 1},
            {Math.min(box.from().getY(), box.to().getY()), Math.max(box.from().getY(), box.to().getY()) + 1},
            {Math.min(box.from().getZ(), box.to().getZ()), Math.max(box.from().getZ(), box.to().getZ()) + 1}};
        // Each edge joins two corners that differ along one axis only.
        for (int corner = 0; corner < 8; corner++) {
            for (int axis = 0; axis < 3; axis++) {
                if ((corner >> axis & 1) != 0) continue;
                double[] a = corner(ends, corner), b = corner(ends, corner | 1 << axis);
                Draw.line(g, midX + p.x(a[0], a[1], a[2]), midY + p.y(a[0], a[1], a[2]), midX + p.x(b[0], b[1], b[2]), midY + p.y(b[0], b[1], b[2]), Theme.OK);
            }
        }
    }

    private static double[] corner(double[][] ends, int n) { return new double[] {ends[0][n & 1], ends[1][n >> 1 & 1], ends[2][n >> 2 & 1]}; }

    /** The point a share of the way along a path, by distance. */
    private static double[] along(List<double[]> path, float share) {
        double total = 0;
        for (int i = 1; i < path.size(); i++) total += distance(path.get(i - 1), path.get(i));
        double left = total * share;
        for (int i = 1; i < path.size(); i++) {
            double[] a = path.get(i - 1), b = path.get(i);
            double length = distance(a, b);
            if (left <= length && length > 0) {
                double t = left / length;
                return new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
            }
            left -= length;
        }
        return path.getLast();
    }

    private static double distance(double[] a, double[] b) { return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2])); }
}
