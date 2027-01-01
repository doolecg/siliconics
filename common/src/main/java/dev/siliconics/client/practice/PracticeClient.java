package dev.siliconics.client.practice;

import dev.siliconics.Shortcut;
import dev.siliconics.client.KeyBinds;
import dev.siliconics.Config;
import dev.siliconics.Packets;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.guide.GuideClient;
import dev.siliconics.client.ui.SyncedScreen;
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
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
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
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** The practice world as its player sees it: the button on the title screen, the task in the corner and the outlines round the blocks it is about. */
public final class PracticeClient {
    private static final Config.Option<Boolean> BUTTON = Config.clientFlag("practice.titleButton", true, "Show the button for the guide world on the title screen.");
    private static final KeyMapping OPEN = KeyBinds.of(Shortcut.PRACTICE);
    /** The name of its folder among the saves. */
    private static final String FOLDER = "siliconics_practice";
    private static final int WIDTH = 172, MARGIN = 6, PAD = 6, LINE = 10, BAR = 3, BACK = 0xE0232226, WIDEST_SCREEN = 256;
    /** The button on the title screen, and the gap and the half width of the menu it stands beside. */
    private static final int BUTTON_WIDTH = 104, BUTTON_HEIGHT = 20, GAP = 4, MENU = 100;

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
    /** Whether the list is to open as soon as no other screen is in the way. */
    private static boolean show;

    private PracticeClient() {}

    static @Nullable State state() { return state; }

    public static void init() {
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
        show |= buf.readBoolean();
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
            show = false;
            return;
        }
        if (show && mc.gui.screen() == null) {
            show = false;
            mc.gui.setScreen(new PracticeScreen());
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
        Font font = mc.font;
        Course.Chapter course = s.course();
        Component key = OPEN.getTranslatedKeyMessage();
        Component words = switch (s.phase) {
            case BUILDING -> text(s.chapter == Course.STREET ? "building_street" : "building");
            case FINISHED -> Course.after(s.chapter) >= 0 ? text("finished", key, title(Course.after(s.chapter))) : text("finished_all");
            default -> text(course.id() + "." + course.steps().get(s.step).id());
        };
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> open) {
            Rect2i window = open instanceof SyncedScreen<?> ours ? ours.window() : new Rect2i((g.guiWidth() - WIDEST_SCREEN) / 2, 0, WIDEST_SCREEN, g.guiHeight());
            // A screen this wide needs the room more than the task does.
            if (window.getX() < WIDTH + MARGIN) {
                if (s.chapter != Course.STREET) under(g, font, words, s.good(), window);
                return;
            }
        }
        List<FormattedCharSequence> lines = font.split(words, WIDTH - 2 * PAD), heading = font.split(title(s.chapter).copy().withStyle(ChatFormatting.BOLD), WIDTH - 2 * PAD);
        int steps = course.steps().size(), bar = steps > 1 ? BAR + 5 : 0;
        int x = MARGIN + PAD, y = MARGIN, w = WIDTH - 2 * PAD, h = 26 + bar + (heading.size() + lines.size()) * LINE;
        g.fill(MARGIN, y, MARGIN + WIDTH, y + h, BACK);
        g.outline(MARGIN, y, WIDTH, h, Theme.EDGE);
        y += PAD;
        for (FormattedCharSequence line : heading) {
            g.text(font, line, x, y, Theme.TEXT, true);
            y += LINE;
        }
        y += 3;
        if (bar > 0) {
            for (int i = 0; i < steps; i++) g.fill(x + w * i / steps, y, x + w * (i + 1) / steps - 1, y + BAR, i < s.done() ? Theme.OK : i == s.step && s.phase == Practice.Phase.DOING ? Theme.WARN : Theme.EDGE);
            y += bar;
        }
        for (FormattedCharSequence line : lines) {
            g.text(font, line, x, y, s.good() ? Theme.OK : Theme.TEXT, true);
            y += LINE;
        }
        Theme.text(g, font, s.phase == Practice.Phase.DONE ? text("done") : text("hint", key), x, y + 3, s.phase == Practice.Phase.DONE ? Theme.OK : Theme.DIM);
    }

    /** The task alone, below a window that leaves no room beside it. */
    private static void under(GuiGraphicsExtractor g, Font font, Component words, boolean good, Rect2i window) {
        // The longest of them take three lines, for which the window alone is not wide enough.
        int x = Math.max(MARGIN, window.getX() - 20), w = g.guiWidth() - 2 * x;
        List<FormattedCharSequence> lines = font.split(words, w - 2 * PAD);
        int foot = window.getY() + window.getHeight(), room = g.guiHeight() - foot, h = lines.size() * LINE + PAD - 1;
        if (h > room) return;
        int y = foot + (room - h) / 2;
        g.fill(x, y, x + w, y + h, BACK);
        g.outline(x, y, w, h, Theme.EDGE);
        for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x + PAD, y + PAD / 2 + 1 + i * LINE, good ? Theme.OK : Theme.TEXT, true);
    }

    // ------------------------------------------------------------------ the title screen
    private static void opened(Screen screen, Consumer<AbstractWidget> add) {
        if (!(screen instanceof TitleScreen) || !BUTTON.get()) return;
        // Beside the first row of the menu, where a new player looks. In a narrow window there is only room above it.
        int x = screen.width / 2 - MENU - GAP - BUTTON_WIDTH, y = screen.height / 4 + 32;
        boolean beside = x >= GAP;
        add.accept(Button.builder(text("button"), b -> enter(screen)).bounds(beside ? x : MARGIN, beside ? y : MARGIN, BUTTON_WIDTH, BUTTON_HEIGHT).build());
    }

    /** Opens the practice world, and makes it the first time. */
    private static void enter(Screen back) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getLevelSource().levelExists(FOLDER)) {
            mc.createWorldOpenFlows().openWorld(FOLDER, () -> mc.gui.setScreen(back));
            return;
        }
        Practice.making = true;
        LevelSettings settings = new LevelSettings(text("world").getString(), GameType.SURVIVAL, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(FOLDER, settings, new WorldOptions(1, false, false),
                r -> r.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions().replaceOverworldGenerator(r, forest(r)), back);
    }
    /** The ground of a flat world with a forest on it. */
    private static FlatLevelSource forest(HolderLookup.Provider r) {
        var biomes = r.lookupOrThrow(Registries.BIOME);
        FlatLevelGeneratorSettings flat = FlatLevelGeneratorSettings.getDefault(biomes, r.lookupOrThrow(Registries.STRUCTURE_SET), r.lookupOrThrow(Registries.PLACED_FEATURE));
        flat = flat.withBiomeAndLayers(List.copyOf(flat.getLayersInfo()), flat.structureOverrides(), biomes.getOrThrow(Biomes.FLOWER_FOREST));
        flat.setDecoration();
        return new FlatLevelSource(flat);
    }
}
