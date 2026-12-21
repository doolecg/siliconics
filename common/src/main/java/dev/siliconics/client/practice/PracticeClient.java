package dev.siliconics.client.practice;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Config;
import dev.siliconics.Packets;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.guide.GuideClient;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.practice.Course;
import dev.siliconics.practice.Practice;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** The practice world as its player sees it: the button on the title screen, the task in the corner and the outlines round the blocks it is about. */
public final class PracticeClient {
    private static final Config.Option<Boolean> BUTTON = Config.clientFlag("practice.titleButton", true, "Show the button for the tutorial world on the title screen.");
    private static final KeyMapping OPEN = new KeyMapping("key.siliconics.practice", InputConstants.KEY_H, GuideClient.CATEGORY);
    /** The name of its folder among the saves. */
    private static final String FOLDER = "siliconics_practice";
    private static final int WIDTH = 172, MARGIN = 6, PAD = 6, LINE = 10, BAR = 3, BACK = 0xE0212429, WIDEST_SCREEN = 256;

    record State(int chapter, int step, Practice.Phase phase, int finished, List<BlockPos> marks) {
        Course.Chapter course() { return Course.CHAPTERS.get(chapter); }
        boolean finished(int which) { return (finished & 1 << which) != 0; }
        boolean good() { return phase == Practice.Phase.DONE || phase == Practice.Phase.FINISHED; }
        /** Steps that are behind the player. */
        int done() {
            return switch (phase) { case BUILDING -> 0; case DOING -> step; case DONE -> step + 1; case FINISHED -> course().steps().size(); };
        }
    }
    private static @Nullable State state;

    private PracticeClient() {}

    static @Nullable State state() { return state; }

    public static void init() {
        ClientReg.KEYS.add(OPEN);
        ClientReg.TICK.add(PracticeClient::tick);
        ClientReg.HUD.add(PracticeClient::draw);
        ClientReg.OPENED.add(PracticeClient::opened);
        Packets.onClient(Practice.CHANNEL, PracticeClient::read);
    }

    private static void read(RegistryFriendlyByteBuf buf) {
        int chapter = buf.readVarInt(), step = buf.readVarInt();
        Practice.Phase phase = buf.readEnum(Practice.Phase.class);
        int finished = buf.readVarInt();
        List<BlockPos> marks = new ArrayList<>();
        for (int n = buf.readVarInt(); n > 0; n--) marks.add(buf.readBlockPos());
        state = new State(chapter, step, phase, finished, marks);
    }

    static void ask(int what, int which) {
        var player = Minecraft.getInstance().player;
        if (player != null) Packets.sendToServer(player.registryAccess(), Practice.CHANNEL, buf -> { buf.writeVarInt(what); buf.writeVarInt(which); });
    }

    static Component text(String key, Object... with) { return Component.translatable("siliconics.practice." + key, with); }
    static Component title(int chapter) { return text(Course.CHAPTERS.get(chapter).id() + ".title"); }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            state = null;
            return;
        }
        while (OPEN.consumeClick()) if (state != null && mc.gui.screen() == null) mc.gui.setScreen(new PracticeScreen());
        if (state == null || mc.gui.hud.isHidden()) return;
        for (BlockPos at : state.marks) Gizmos.cuboid(new AABB(at).inflate(0.02), GizmoStyle.stroke(Theme.WARN, 3)).setAlwaysOnTop();
    }

    // ------------------------------------------------------------------ the task
    private static void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        State s = state;
        if (s == null || mc.gui.hud.isHidden() || mc.getDebugOverlay().showDebugScreen()) return;
        // A screen this wide needs the room more than the task does.
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> && (g.guiWidth() - WIDEST_SCREEN) / 2 < WIDTH + MARGIN) return;
        Font font = mc.font;
        Course.Chapter course = s.course();
        Component key = OPEN.getTranslatedKeyMessage();
        Component words = switch (s.phase) {
            case BUILDING -> text("building");
            case FINISHED -> s.chapter + 1 < Course.CHAPTERS.size() ? text("finished", key, title(s.chapter + 1)) : text("finished_all");
            default -> text(course.id() + "." + course.steps().get(s.step).id());
        };
        List<FormattedCharSequence> lines = font.split(words, WIDTH - 2 * PAD), heading = font.split(title(s.chapter).copy().withStyle(ChatFormatting.BOLD), WIDTH - 2 * PAD);
        int steps = course.steps().size(), bar = steps > 1 ? BAR + 5 : 0;
        int x = MARGIN + PAD, y = MARGIN, w = WIDTH - 2 * PAD, h = 26 + bar + (heading.size() + lines.size()) * LINE;
        g.fill(MARGIN, y, MARGIN + WIDTH, y + h, BACK);
        g.outline(MARGIN, y, WIDTH, h, Theme.EDGE);
        y += PAD;
        for (FormattedCharSequence line : heading) {
            g.text(font, line, x, y, Theme.TEXT, false);
            y += LINE;
        }
        y += 3;
        if (bar > 0) {
            for (int i = 0; i < steps; i++) g.fill(x + w * i / steps, y, x + w * (i + 1) / steps - 1, y + BAR, i < s.done() ? Theme.OK : i == s.step && s.phase == Practice.Phase.DOING ? Theme.WARN : Theme.EDGE);
            y += bar;
        }
        for (FormattedCharSequence line : lines) {
            g.text(font, line, x, y, s.good() ? Theme.OK : Theme.TEXT, false);
            y += LINE;
        }
        Theme.text(g, font, s.phase == Practice.Phase.DONE ? text("done") : text("hint", key), x, y + 3, s.phase == Practice.Phase.DONE ? Theme.OK : Theme.DIM);
    }

    // ------------------------------------------------------------------ the title screen
    private static void opened(Screen screen, Consumer<AbstractWidget> add) {
        if (screen instanceof TitleScreen && BUTTON.get()) add.accept(Button.builder(text("button"), b -> enter(screen)).bounds(MARGIN, MARGIN, 120, 20).build());
    }

    /** Opens the practice world, and makes it the first time. */
    public static void enter(Screen back) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getLevelSource().levelExists(FOLDER)) {
            mc.createWorldOpenFlows().openWorld(FOLDER, () -> mc.gui.setScreen(back));
            return;
        }
        Practice.making = true;
        LevelSettings settings = new LevelSettings(text("world").getString(), GameType.SURVIVAL, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(FOLDER, settings, new WorldOptions(1, false, false),
                r -> r.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), back);
    }
}
