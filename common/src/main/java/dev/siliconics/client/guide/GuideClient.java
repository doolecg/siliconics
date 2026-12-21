package dev.siliconics.client.guide;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Packets;
import dev.siliconics.Siliconics;
import dev.siliconics.client.ClientReg;
import dev.siliconics.guide.Guide;
import dev.siliconics.guide.GuideIndex;
import dev.siliconics.guide.GuideRecipes;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Opens the book, from its item, a key or a tooltip, and keeps the recipes the server has sent. */
public final class GuideClient {
    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Siliconics.id("guide"));
    private static final KeyMapping OPEN = new KeyMapping("key.siliconics.guide", InputConstants.UNKNOWN.getValue(), CATEGORY);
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
        ClientReg.picture(SceneRenderState.class, SceneRenderer::new);
        Guide.open = GuideClient::open;
        Packets.onClient(Guide.RECIPES, buf -> {
            boolean byId = buf.readBoolean();
            Identifier id = Identifier.STREAM_CODEC.decode(buf);
            CARDS.put(key(byId, id.toString()), GuideRecipes.read(buf));
        });
        ClientReg.TOOLTIPS.add((stack, lines) -> {
            if (GuideIndex.pageFor(stack.getItem()) == null) return;
            if (!stack.is(pointed.getItem())) held = 0;
            pointed = stack;
            pointedAt = now;
            if (ITEM.isUnbound()) return;
            boolean shows = !GuideIndex.bundled().scenesFor(id(stack)).isEmpty();
            lines.add(held > 0 ? Component.literal("|".repeat(held * BARS / HOLD)).withStyle(ChatFormatting.GOLD).append(Component.literal("|".repeat(BARS - held * BARS / HOLD)).withStyle(ChatFormatting.DARK_GRAY))
                    : Component.translatable(shows ? "siliconics.guide.tooltip_scene" : "siliconics.guide.tooltip", ITEM.getTranslatedKeyMessage()).withStyle(ChatFormatting.DARK_GRAY));
        });
        ClientReg.TICK.add(GuideClient::tick);
    }

    private static void tick() {
        now++;
        Minecraft mc = Minecraft.getInstance();
        while (OPEN.consumeClick()) if (mc.gui.screen() == null) open(null);
        // With a screen open the game does not follow key mappings, so the keyboard is asked.
        InputConstants.Key key = InputConstants.getKey(ITEM.saveString().split(":")[0]);
        boolean down = !ITEM.isUnbound() && key.getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(mc.getWindow(), key.getValue());
        if (!down || pointed.isEmpty() || now - pointedAt > 2 || mc.gui.screen() == null) {
            held = 0;
        } else if (held < HOLD && ++held == HOLD) {
            show(pointed);
        }
    }

    private static String id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }

    /** Plays the scenes of an item, or opens its page if it has none. */
    public static void show(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        GuideIndex book = book();
        List<String> scenes = book.scenesFor(id(stack));
        if (scenes.isEmpty()) {
            open(book.page(id(stack)));
            return;
        }
        Screen from = mc.gui.screen();
        if (from instanceof AbstractContainerScreen<?>) {
            if (mc.player != null) mc.player.closeContainer();
            from = null;
        }
        CARDS.clear();
        mc.gui.setScreen(new SceneScreen(book, scenes, stack.copyWithCount(1), from));
    }

    /** Opens the book at a page, or where it was last closed. */
    public static void open(@Nullable String page) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (mc.gui.screen() instanceof GuideScreen book) {
            if (page != null) book.go(page);
            return;
        }
        // Closes a chest or machine on the server too, which replacing its screen would not do.
        if (mc.player != null && mc.gui.screen() instanceof AbstractContainerScreen<?>) mc.player.closeContainer();
        // Recipes may have changed with the data packs since the book was last open.
        CARDS.clear();
        mc.gui.setScreen(new GuideScreen(book(), page));
    }

    /** The book in the reader's language, from the resource packs. */
    private static GuideIndex book() {
        Minecraft mc = Minecraft.getInstance();
        try {
            return GuideIndex.load(path -> {
                Optional<InputStream> found = mc.getResourceManager().getResource(Siliconics.id("guide/" + path)).map(resource -> {
                    try {
                        return resource.open();
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
                if (found.isEmpty()) return Optional.empty();
                try (InputStream in = found.get()) {
                    return Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }, mc.getLanguageManager().getSelected());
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
        var player = Minecraft.getInstance().player;
        if (!CARDS.containsKey(key) && player != null) {
            CARDS.put(key, null);
            Packets.sendToServer(player.registryAccess(), Guide.RECIPES, out -> {
                out.writeBoolean(byId);
                Identifier.STREAM_CODEC.encode(out, Identifier.parse(id));
            });
        }
        return CARDS.get(key);
    }
}
