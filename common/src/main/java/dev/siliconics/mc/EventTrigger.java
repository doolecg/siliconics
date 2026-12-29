package dev.siliconics.mc;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.advancements.ICriterionTrigger;
import net.minecraft.advancements.PlayerAdvancements;
import net.minecraft.advancements.critereon.AbstractCriterionInstance;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;

/** An advancement trigger that waits for a named thing to happen to a player. */
public final class EventTrigger implements ICriterionTrigger<EventTrigger.Wanted> {
    public static final class Wanted extends AbstractCriterionInstance {
        private final String id;
        Wanted(ResourceLocation trigger, String id) { super(trigger); this.id = id; }
    }
    private final ResourceLocation id;
    private final Map<PlayerAdvancements, Set<Listener<Wanted>>> waiting = new HashMap<>();
    public EventTrigger(ResourceLocation id) { this.id = id; }

    @Override public ResourceLocation getId() { return id; }
    @Override public void addListener(PlayerAdvancements of, Listener<Wanted> l) { waiting.computeIfAbsent(of, k -> new HashSet<>()).add(l); }
    @Override public void removeListener(PlayerAdvancements of, Listener<Wanted> l) {
        Set<Listener<Wanted>> all = waiting.get(of);
        if (all != null && all.remove(l) && all.isEmpty()) waiting.remove(of);
    }
    @Override public void removeAllListeners(PlayerAdvancements of) { waiting.remove(of); }
    @Override public Wanted deserializeInstance(JsonObject json, com.google.gson.JsonDeserializationContext context) { return new Wanted(id, net.minecraft.util.JsonUtils.getString(json, "id")); }

    public void fire(EntityPlayerMP player, String what) {
        Set<Listener<Wanted>> all = waiting.get(player.getAdvancements());
        // Granting one takes its listener out of the set.
        if (all != null) for (Listener<Wanted> l : List.copyOf(all)) if (l.getCriterionInstance().id.equals(what)) l.grantCriterion(player.getAdvancements());
    }
}
