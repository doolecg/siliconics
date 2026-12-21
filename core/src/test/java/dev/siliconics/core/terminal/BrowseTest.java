package dev.siliconics.core.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class BrowseTest {
    private record Thing(String name, String mod, List<String> tags, String tooltip, long count, boolean craftable) implements Browse.Item {}

    private static final Thing LOG = new Thing("Oak Log", "minecraft", List.of("minecraft:logs"), "Burns well", 40, false);
    private static final Thing PLANK = new Thing("Oak Planks", "minecraft", List.of("minecraft:planks"), "", 2, true);
    private static final Thing GEAR = new Thing("Brass Gear", "create", List.of("c:gears/brass"), "Turns things", 0, true);
    private static final List<Thing> ALL = List.of(LOG, PLANK, GEAR);

    private static List<Thing> search(String query) {
        return Browse.arrange(ALL, Browse.View.ALL, Browse.Order.NAME, false, Browse.search(query));
    }

    @Test
    void searchByNameModTagAndTooltip() {
        assertEquals(List.of(LOG, PLANK), search("oak"));
        assertEquals(List.of(GEAR), search("@cre"));
        assertEquals(List.of(LOG), search("#logs"));
        assertEquals(List.of(GEAR), search("$turns"));
        assertEquals(List.of(PLANK), search("@minecraft plank"));
        assertEquals(List.of(), search("@create oak"));
        assertEquals(List.of(GEAR, LOG), search("gear | log"));
        assertEquals(List.of(GEAR, LOG, PLANK), search("  "));
        assertEquals(List.of(GEAR, LOG, PLANK), search("@ # $"));
    }

    @Test
    void sortsByNameCountAndModBothWays() {
        assertEquals(List.of(GEAR, LOG, PLANK), arrange(Browse.Order.NAME, false));
        assertEquals(List.of(PLANK, LOG, GEAR), arrange(Browse.Order.NAME, true));
        assertEquals(List.of(GEAR, PLANK, LOG), arrange(Browse.Order.COUNT, false));
        assertEquals(List.of(LOG, PLANK, GEAR), arrange(Browse.Order.COUNT, true));
        assertEquals(List.of(GEAR, LOG, PLANK), arrange(Browse.Order.MOD, false));
        assertEquals(List.of(PLANK, LOG, GEAR), arrange(Browse.Order.MOD, true));
    }

    @Test
    void showsStoredCraftableOrBoth() {
        assertEquals(List.of(LOG, PLANK), view(Browse.View.STORED));
        assertEquals(List.of(GEAR, PLANK), view(Browse.View.CRAFTABLE));
        assertEquals(List.of(GEAR, LOG, PLANK), view(Browse.View.ALL));
    }

    private static List<Thing> arrange(Browse.Order order, boolean descending) {
        return Browse.arrange(ALL, Browse.View.ALL, order, descending, t -> true);
    }

    private static List<Thing> view(Browse.View view) {
        return Browse.arrange(ALL, view, Browse.Order.NAME, false, t -> true);
    }
}
