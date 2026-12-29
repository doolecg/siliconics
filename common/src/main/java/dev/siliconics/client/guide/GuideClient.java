package dev.siliconics.client.guide;

import dev.siliconics.Packets;
import dev.siliconics.Siliconics;
import dev.siliconics.client.ClientReg;
import dev.siliconics.guide.Guide;
import dev.siliconics.guide.GuideIndex;
import dev.siliconics.guide.GuideRecipes;
import dev.siliconics.mc.AbstractContainerScreen;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Clients;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.InputConstants;
import dev.siliconics.mc.KeyMapping;
import dev.siliconics.mc.Stacks;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import org.jspecify.annotations.Nullable;

/** Opens the book, from its item, a key or a tooltip, and keeps the recipes the server has sent. */
public final class GuideClient {
    /** The group of every key of the mod. A second one with the same name would crash the controls screen of 1.12.2, which sorts groups by name and counts them by id. */
    public static final String CATEGORY = "key.category.siliconics.guide";
    private static final KeyMapping OPEN = new KeyMapping("key.siliconics.guide", InputConstants.NONE, CATEGORY);
    /** Held while a tooltip is up, to see that item at work, or to read about it if it has no scene. */
    private static final KeyMapping ITEM = new KeyMapping("key.siliconics.guide_item", InputConstants.KEY_G, CATEGORY);
    private static final int HOLD = 10, BARS = 30;

    /** An answer that has not come yet is null. */
    private static final Map<String, List<GuideRecipes.Card>> CARDS = new HashMap<>();
    private static ItemStack pointed = ItemStack.EMPTY;
    private static int now, pointedAt, held;

    private GuideClient() {}

    public static void init() {
        ClientReg.KEYS.add(OPEN);
        ClientReg.KEYS.add(ITEM);
        Guide.open = GuideClient::open;
        Packets.onClient(Guide.RECIPES, buf -> {
            boolean byId = buf.readBoolean();
            ResourceLocation id = GameCodecs.ID_STREAM.decode(buf);
            CARDS.put(key(byId, id.toString()), GuideRecipes.read(buf));
        });
        ClientReg.TOOLTIPS.add((stack, lines) -> {
            if (GuideIndex.pageFor(stack.getItem()) == null) return;
            if (!Stacks.is(stack, pointed.getItem())) held = 0;
            pointed = stack;
            pointedAt = now;
            if (ITEM.isUnbound()) return;
            boolean shows = !GuideIndex.bundled().scenesFor(id(stack)).isEmpty();
            lines.add(held > 0 ? Component.literal("|".repeat(held * BARS / HOLD)).withStyle(TextFormatting.GOLD).append(Component.literal("|".repeat(BARS - held * BARS / HOLD)).withStyle(TextFormatting.DARK_GRAY))
                    : Component.translatable(shows ? "siliconics.guide.tooltip_scene" : "siliconics.guide.tooltip", ITEM.getTranslatedKeyMessage()).withStyle(TextFormatting.DARK_GRAY));
        });
        ClientReg.TICK.add(GuideClient::tick);
    }

    private static void tick() {
        now++;
        Minecraft mc = Minecraft.getMinecraft();
        while (OPEN.consumeClick()) if (mc.currentScreen == null) open(null);
        // With a screen open the game does not follow key mappings, so the keyboard is asked.
        boolean down = InputConstants.isKeyDown(ITEM.getKeyCode());
        if (!down || pointed.isEmpty() || now - pointedAt > 2 || mc.currentScreen == null) {
            held = 0;
        } else if (held < HOLD && ++held == HOLD) {
            show(pointed);
        }
    }

    private static String id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }

    /** Plays the scenes of an item, or opens its page if it has none. */
    public static void show(ItemStack stack) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) return;
        GuideIndex book = book();
        List<String> scenes = book.scenesFor(id(stack));
        if (scenes.isEmpty()) {
            open(book.page(id(stack)));
            return;
        }
        GuiScreen from = mc.currentScreen;
        if (from instanceof AbstractContainerScreen<?>) {
            if (mc.player != null) mc.player.closeScreen();
            from = null;
        }
        CARDS.clear();
        Clients.setScreen(mc, new SceneScreen(book, scenes, Stacks.copyWithCount(stack, 1), from));
    }

    /** Opens the book at a page, or where it was last closed. */
    public static void open(@Nullable String page) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) return;
        if (mc.currentScreen instanceof GuideScreen book) {
            if (page != null) book.go(page);
            return;
        }
        // Closes a chest or machine on the server too, which replacing its screen would not do.
        if (mc.player != null && mc.currentScreen instanceof AbstractContainerScreen<?>) mc.player.closeScreen();
        // Recipes may have changed with the data packs since the book was last open.
        CARDS.clear();
        Clients.setScreen(mc, new GuideScreen(book(), page));
    }

    /** The book in the reader's language, from the resource packs. */
    private static GuideIndex book() {
        Minecraft mc = Minecraft.getMinecraft();
        try {
            return GuideIndex.load(path -> {
                Optional<InputStream> found = Clients.resource(Siliconics.id("guide/" + path));
                if (found.isEmpty()) return Optional.empty();
                try (InputStream in = found.get()) {
                    return Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }, mc.getLanguageManager().getCurrentLanguage().getLanguageCode());
        } catch (IllegalArgumentException | IllegalStateException e) {
            // A resource pack with a broken page must not take the game down.
            Siliconics.LOG.error("The guide of a resource pack cannot be read, showing our own", e);
            return GuideIndex.bundled();
        }
    }

    private static String key(boolean byId, String id) { return byId + " " + id; }

    /** The cards of a recipe, or null while the server has not answered. */
    static @Nullable List<GuideRecipes.Card> cards(boolean byId, String id) {
        String key = key(byId, id);
        var player = Minecraft.getMinecraft().player;
        if (!CARDS.containsKey(key) && player != null) {
            CARDS.put(key, null);
            Packets.sendToServer(Entities.registryAccess(player), Guide.RECIPES, out -> {
                out.writeBoolean(byId);
                GameCodecs.ID_STREAM.encode(out, Ids.parse(id));
            });
        }
        return CARDS.get(key);
    }
}
