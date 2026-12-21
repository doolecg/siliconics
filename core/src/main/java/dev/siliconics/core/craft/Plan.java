package dev.siliconics.core.craft;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.List;
import java.util.Map;

/**
 * What it takes to make {@code want}. {@code used} comes out of storage, {@code steps} are in an order that can run,
 * {@code missing} is what the player has to get first and {@code crafted} counts recipe results, not returned
 * containers. {@code stepCount} is the total number of recipe runs. {@code ramMb} is 64 plus 1 for each different
 * recipe, however often it runs. A plan that {@code gaveUp} hit the search bound and is otherwise empty.
 */
public record Plan(ResAmount want, Map<ResKey, Long> used, List<Step> steps, Map<ResKey, Long> missing,
        Map<ResKey, Long> crafted, long stepCount, double ramMb, boolean gaveUp) {

    public boolean canStart() { return !gaveUp && missing.isEmpty(); }
}
