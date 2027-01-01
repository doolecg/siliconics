package dev.siliconics.world;

import net.minecraft.util.GsonHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.CriterionTrigger;
import com.google.gson.JsonObject;
import dev.siliconics.Siliconics;
import java.util.UUID;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import org.jspecify.annotations.Nullable;

/**
 * The steps of the advancement tree that no vanilla trigger can see. Whoever notices one calls {@link #reached}; an
 * advancement listens with the trigger {@code siliconics:event} and the same id.
 */
public final class Milestones {
    /** A drive of a RAID array failed and the array kept every item. */
    public static final String RAID_SURVIVED = "raid_survived";
    /** Two relay computers joined their networks by radio. */
    public static final String RELAY = "relay";
    /** An entangled link was bound to a block or to another link. */
    public static final String ENTANGLED_LINK = "entangled_link";
    /** A clean room reached 90% cleanliness. */
    public static final String CLEAN_ROOM = "clean_room";

    private static final Trigger EVENT = new Trigger();

    private Milestones() {}

    public static void register() {}

    /** For the loader, which alone may add to the game's triggers. */
    public static CriterionTrigger<?> trigger() { return EVENT; }

    /** Safe to call as often as the thing happens: a finished advancement no longer listens. */
    public static void reached(ServerPlayer player, String id) { EVENT.fire(player, id); }

    /** For things that happen while nobody does them: the owner of the machine gets it, if they are online. */
    public static void reached(MinecraftServer server, @Nullable UUID owner, String id) {
        ServerPlayer player = owner == null ? null : server.getPlayerList().getPlayer(owner);
        if (player != null) reached(player, id);
    }

    public static final class Trigger extends SimpleCriterionTrigger<Trigger.Wanted> {
        private static final ResourceLocation ID = Siliconics.id("event");

        public static final class Wanted extends AbstractCriterionTriggerInstance {
            private final String id;
            Wanted(ContextAwarePredicate player, String id) {
                super(ID, player);
                this.id = id;
            }
            @Override public JsonObject serializeToJson(SerializationContext context) {
                JsonObject out = super.serializeToJson(context);
                out.addProperty("id", id);
                return out;
            }
        }

        @Override public ResourceLocation getId() { return ID; }
        @Override protected Wanted createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
            return new Wanted(player, GsonHelper.getAsString(json, "id"));
        }

        private void fire(ServerPlayer player, String id) { trigger(player, wanted -> wanted.id.equals(id)); }
    }
}
