package dev.siliconics.guide;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Packets;
import dev.siliconics.Reg;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Stacks;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

/** The guidebook: its item, its setting and what the server tells the book about recipes. */
public final class Guide {
    public static final Config.Option<Boolean> GIVE_ON_JOIN = Config.flag("guide.giveOnJoin", false, "Give every new player a guidebook the first time they join.");
    public static final Reg.Entry<GuideItem> BOOK = Reg.item("guidebook", p -> new GuideItem(p.stacksTo(1)));
    /** Marks a player who has had their book. The game saves it with the player. */
    private static final String GIVEN = "siliconics:guidebook";
    public static final String RECIPES = "guide.recipes";

    /** Requests answered for one player in each window of ticks. No page of the book shows this many recipes. */
    public static final int MOST_ASKED = 100;
    private static final int WINDOW = 20;
    private static final class Asked {
        long since = Long.MIN_VALUE / 2;
        int times;
    }
    private static final Map<EntityPlayerMP, Asked> ASKED = new WeakHashMap<>();

    /** Opens the book on the client, at a page or, for null, where the reader left off. Set by the client. */
    public static Consumer<@Nullable String> open = page -> {};

    private Guide() {}

    public static void register() {
        Hooks.PLAYER_JOINED.add(Guide::joined);
        Packets.onServer(RECIPES, (player, buf) -> {
            if (!mayAsk(player)) return;
            boolean byId = buf.readBoolean();
            ResourceLocation id = GameCodecs.ID_STREAM.decode(buf);
            var cards = GuideRecipes.cards(player.world.getMinecraftServer(), byId, id);
            Packets.send(player, RECIPES, out -> {
                out.writeBoolean(byId);
                GameCodecs.ID_STREAM.encode(out, id);
                GuideRecipes.write(out, cards);
            });
        });
    }

    /** Whether this player may ask for recipes now. A page asks for a few at once, and the book never asks twice for the same one. */
    public static boolean mayAsk(EntityPlayerMP player) {
        long now = player.world.getMinecraftServer().getTickCounter();
        Asked asked = ASKED.computeIfAbsent(player, p -> new Asked());
        if (now - asked.since >= WINDOW) {
            asked.since = now;
            asked.times = 0;
        }
        return ++asked.times <= MOST_ASKED;
    }

    public static void joined(EntityPlayerMP player) {
        // Adding a tag that is there already is no failure in this version.
        if (!GIVE_ON_JOIN.get() || player.getTags().contains(GIVEN) || !player.addTag(GIVEN)) return;
        // Drops the book at their feet if there is no room.
        Players.giveBack(player.inventory, Stacks.of(BOOK.get()));
    }
}
