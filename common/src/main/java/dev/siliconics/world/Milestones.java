package dev.siliconics.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Reg;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.advancements.predicates.ContextAwarePredicate;
import net.minecraft.advancements.predicates.entity.EntityPredicate;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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

    private static final Reg.Entry<Trigger> EVENT = Reg.add(Registries.TRIGGER_TYPE, "event", Trigger::new);

    private Milestones() {}

    public static void register() {}

    /** Safe to call as often as the thing happens: a finished advancement no longer listens. */
    public static void reached(ServerPlayer player, String id) { EVENT.get().fire(player, id); }

    /** For things that happen while nobody does them: the owner of the machine gets it, if they are online. */
    public static void reached(MinecraftServer server, @Nullable UUID owner, String id) {
        ServerPlayer player = owner == null ? null : server.getPlayerList().getPlayer(owner);
        if (player != null) reached(player, id);
    }

    public static final class Trigger extends SimpleCriterionTrigger<Trigger.Wanted> {
        public record Wanted(Optional<ContextAwarePredicate> player, String id) implements SimpleCriterionTrigger.SimpleInstance {
            private static final Codec<Wanted> CODEC = RecordCodecBuilder.create(i -> i.group(
                    EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Wanted::player),
                    Codec.STRING.fieldOf("id").forGetter(Wanted::id)).apply(i, Wanted::new));
        }

        @Override public Codec<Wanted> codec() { return Wanted.CODEC; }

        private void fire(ServerPlayer player, String id) { trigger(player, wanted -> wanted.id().equals(id)); }
    }
}
