package dev.siliconics.test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.gametest.framework.GameTestHelper;

/**
 * JEI and EMI are each used without the other. A page of one that borrows from a class of the other works while both are
 * installed, as they are in development, and fails for the player. So this reads what the classes name and loads none.
 */
public final class RecipeViewerTests {
    private static final String COMPAT = "dev/siliconics/neoforge/compat/", JEI = "mezz/jei/", EMI = "dev/emi/";
    private static final Pattern OURS = Pattern.compile(COMPAT + "[A-Za-z0-9$]+");

    private RecipeViewerTests() {}

    public static void register() { SharedGameTests.add("recipeViewersStandAlone", 20, RecipeViewerTests::standAlone); }

    private static void standAlone(GameTestHelper h) {
        names(h, List.of("SiliconicsEmi"), JEI);
        names(h, List.of("SiliconicsJei", "LithographyJei", "RecoveryJei"), EMI);
        h.succeed();
    }

    /** Fails if one of these classes, or one of ours that they lead to, names something of another mod. */
    private static void names(GameTestHelper h, List<String> from, String other) {
        Set<String> seen = new HashSet<>();
        Deque<String> next = new ArrayDeque<>();
        for (String name : from) next.add(COMPAT + name);
        while (!next.isEmpty()) {
            String name = next.remove();
            if (!seen.add(name)) continue;
            String text = read(h, name);
            h.assertTrue(!text.contains(other), name + ", which " + from + " leads to, needs " + other);
            for (Matcher m = OURS.matcher(text); m.find();) next.add(m.group());
        }
    }

    /** A class file as text. The names in it stand there as they are. */
    private static String read(GameTestHelper h, String name) {
        try (InputStream in = RecipeViewerTests.class.getResourceAsStream("/" + name + ".class")) {
            h.assertTrue(in != null, "no class " + name);
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new IllegalStateException(name, e);
        }
    }
}
