package dev.siliconics.core.quantum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class OreMixTest {
    @Test void favourRaisesTheShareAndNeverFillsThePad() {
        OreMix<String> m = new OreMix<>();
        m.add(List.of("iron", "deep_iron"), 24);
        m.add(List.of("diamond"), 8);
        assertEquals(.25, m.share("diamond"), 1e-9);
        m.favour("diamond", 3);
        assertEquals(.5, m.share("diamond"), 1e-9);
        m.favour("diamond", 1_000_000);
        assertTrue(m.share("diamond") < 1);
    }
    @Test void kindInTwoListsAddsUp() {
        OreMix<String> m = new OreMix<>();
        m.add(List.of("iron"), 10);
        m.add(List.of("iron", "zinc"), 20);
        assertEquals(20 / 30., m.share("iron"), 1e-9);
    }
    @Test void picksFollowTheShares() {
        OreMix<String> m = new OreMix<>();
        m.add(List.of("iron", "deep_iron"), 24);
        m.add(List.of("diamond"), 3);
        m.favour("diamond", 5);
        Random random = new Random(1);
        Map<String, Integer> seen = new HashMap<>();
        for (int i = 0; i < 10_000; i++) seen.merge(m.pick(random::nextDouble), 1, Integer::sum);
        for (String kind : List.of("iron", "deep_iron", "diamond")) assertEquals(m.share(kind), seen.get(kind) / 10_000., .02, kind);
    }
    @Test void emptyPicksNothing() {
        OreMix<String> m = new OreMix<>();
        assertNull(m.pick(() -> .5));
        assertEquals(0, m.share("iron"));
        assertFalse(m.has("iron"));
    }
}
