package dev.siliconics.api;

import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Plan;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What it would take to craft something, from {@link NetworkAccess#plan}. Pass it to {@link NetworkAccess#start} to
 * run it. A plan is read against the stock of the moment it was made; starting it later fails if something it uses has
 * gone. Stable; any thread may read it.
 */
public final class CraftPlan {
    final Plan plan;
    private final Resource resource;
    private final Map<Resource, Long> used, missing;

    CraftPlan(Plan plan) {
        this.plan = plan;
        resource = Resource.of(plan.want().key());
        used = convert(plan.used());
        missing = convert(plan.missing());
    }

    private static Map<Resource, Long> convert(Map<ResKey, Long> from) {
        Map<Resource, Long> out = new LinkedHashMap<>();
        from.forEach((k, n) -> out.put(Resource.of(k), n));
        return Collections.unmodifiableMap(out);
    }

    /** What the plan makes. */
    public Resource resource() { return resource; }

    /** How much of it the plan makes. */
    public long amount() { return plan.want().amount(); }

    /** What the job would take out of storage when it starts. */
    public Map<Resource, Long> used() { return used; }

    /** What storage lacks and no recipe makes. A plan with anything missing cannot start. */
    public Map<Resource, Long> missing() { return missing; }

    /** The total number of recipe runs. */
    public long steps() { return plan.stepCount(); }

    /** Whether the plan could start as it stands: nothing missing, and the planner did not give up on a tree too large to search. */
    public boolean canStart() { return plan.canStart(); }
}
