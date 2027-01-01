package dev.siliconics.test;

import dev.siliconics.platform.Platform;
import dev.siliconics.Packets;
import dev.siliconics.Siliconics;
import dev.siliconics.core.cron.Problem;
import dev.siliconics.core.cron.Task;
import dev.siliconics.core.guide.GuideBlock;
import dev.siliconics.core.guide.GuidePage;
import dev.siliconics.core.guide.GuideSearch;
import dev.siliconics.core.guide.Span;
import dev.siliconics.guide.Guide;
import dev.siliconics.guide.GuideIndex;
import dev.siliconics.guide.GuideRecipes;
import dev.siliconics.guide.GuideScene;
import java.io.File;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class GuideTests {
    private GuideTests() {}

    static void register() {
        SharedGameTests.add("everyLinkWorks", 20, GuideTests::everyLinkWorks);
        SharedGameTests.add("everyRecipeExists", 20, GuideTests::everyRecipeExists);
        SharedGameTests.add("everyBlockHasAPage", 20, GuideTests::everyBlockHasAPage);
        SharedGameTests.add("everySceneLoads", 20, GuideTests::everySceneLoads);
        SharedGameTests.add("badSceneRefused", 20, GuideTests::badSceneRefused);
        SharedGameTests.add("searchFindsByItemName", 20, GuideTests::searchFindsByItemName);
        SharedGameTests.add("guideRecipesReachTheClient", 20, GuideTests::guideRecipesReachTheClient);
        SharedGameTests.add("recipeRequestsAreLimited", 60, GuideTests::recipeRequestsAreLimited);
        SharedGameTests.add("guidebookGivenOnceWhenAsked", 20, GuideTests::guidebookGivenOnceWhenAsked);
    }

    private static boolean exists(String item) { return BuiltInRegistries.ITEM.containsKey(new ResourceLocation(item)); }

    private static void everyLinkWorks(GameTestHelper h) {
        GuideIndex book = GuideIndex.bundled();
        List<String> bad = new ArrayList<>();
        book.pages().forEach((id, page) -> {
            for (Span s : page.spans()) {
                if (s.kind() == Span.Kind.PAGE && !book.pages().containsKey(s.target())) bad.add(id + ": no page " + s.target());
            }
            for (String item : page.allItems()) if (!exists(item)) bad.add(id + ": no item " + item);
            if (!GuideIndex.CATEGORIES.contains(page.category())) bad.add(id + ": no category " + page.category());
            if (!Language.getInstance().has("siliconics.guide.category." + page.category())) bad.add(id + ": category without a name");
            for (GuideBlock block : page.blocks()) {
                if (block instanceof GuideBlock.Scene s && !book.scenes().containsKey(s.id())) bad.add(id + ": no scene " + s.id());
                if (block instanceof GuideBlock.Picture p && !picture(p.texture())) bad.add(id + ": no picture " + p.texture());
                if (block instanceof GuideBlock.Code c && !c.language().equals("lua") && !reads(c)) bad.add(id + ": a script the computer cannot read: " + c.lines().get(0));
            }
            if (longWithoutPicture(page)) bad.add(id + ": more than 250 words and nothing to look at");
        });
        Set<String> listed = new java.util.HashSet<>(book.pages().keySet());
        GuideIndex.NEEDS.keySet().forEach(listed::add);
        bad.addAll(unlisted("pages.txt", "en_gb", ".md", listed));
        bad.addAll(unlisted("scenes.txt", "scenes", ".json", book.scenes().keySet()));
        h.assertTrue(book.pages().size() >= 35, "only " + book.pages().size() + " pages");
        h.assertTrue(bad.isEmpty(), String.join("; ", bad));
        h.succeed();
    }

    /** Whole scripts are there to be copied. Parts of one are read as if they stood in a job. */
    private static boolean reads(GuideBlock.Code code) {
        String text = String.join("\n", code.lines());
        boolean whole = code.lines().stream().anyMatch(l -> l.startsWith("every") || l.startsWith("when"));
        try {
            return Task.parse(whole ? text : "every hour do\n" + text + "\nend").isPresent();
        } catch (Problem p) {
            return false;
        }
    }

    /** Vanilla pictures are only in the client's files, so only our own can be looked for here. */
    private static boolean picture(String texture) {
        ResourceLocation id = new ResourceLocation(texture);
        return !id.getNamespace().equals(Siliconics.ID) || GuideTests.class.getResource("/assets/" + id.getNamespace() + "/" + id.getPath()) != null;
    }

    private static boolean longWithoutPicture(GuidePage page) {
        boolean shows = page.blocks().stream().anyMatch(b -> b instanceof GuideBlock.Picture || b instanceof GuideBlock.Recipe || b instanceof GuideBlock.Scene);
        return !shows && page.plainText().split("\\s+").length > 250;
    }

    /** Files that are there but that the list forgets. Only possible while the files are not packed in a jar. */
    private static List<String> unlisted(String list, String folder, String ending, Set<String> known) {
        URL url = GuideTests.class.getResource("/assets/siliconics/guide/" + folder);
        if (url == null || !url.getProtocol().equals("file")) return List.of();
        String[] names = new File(java.net.URLDecoder.decode(url.getPath(), java.nio.charset.StandardCharsets.UTF_8)).list();
        List<String> out = new ArrayList<>();
        for (String n : names == null ? new String[0] : names) {
            if (n.endsWith(ending) && !known.contains(n.substring(0, n.length() - ending.length()))) out.add(n + " is not in " + list);
        }
        return out;
    }

    private static void everyRecipeExists(GameTestHelper h) {
        List<String> bad = new ArrayList<>();
        int[] found = {0};
        GuideIndex.bundled().pages().forEach((id, page) -> {
            for (GuideBlock block : page.blocks()) {
                if (!(block instanceof GuideBlock.Recipe r)) continue;
                if (!GuideRecipes.cards(h.getLevel().getServer(), r.byId(), new ResourceLocation(r.id())).isEmpty()) found[0]++;
                else bad.add(id + ": no recipe " + r.id());
            }
        });
        h.assertTrue(bad.isEmpty(), String.join("; ", bad));
        h.assertTrue(found[0] >= 8, "only " + found[0] + " recipes are shown");
        h.succeed();
    }

    private static void everyBlockHasAPage(GameTestHelper h) {
        List<String> bad = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            // The circuit module has a page only with GregTech, which its own tests check.
            if (id.getNamespace().equals(Siliconics.ID) && GuideIndex.pageFor(BuiltInRegistries.ITEM.get(id)) == null
                    && (Platform.GET.modLoaded("gtceu") || !id.getPath().equals("circuit_module"))) bad.add(id.getPath());
        }
        h.assertTrue(bad.isEmpty(), "no page for " + bad);
        h.assertTrue("cables".equals(GuideIndex.pageFor(item("siliconics:cat5e_cable"))), "the cable leads to " + GuideIndex.pageFor(item("siliconics:cat5e_cable")));
        h.assertTrue(GuideIndex.pageFor(net.minecraft.world.item.Items.DIRT) == null, "dirt has a page");
        h.succeed();
    }

    private static Item item(String id) { return BuiltInRegistries.ITEM.get(new ResourceLocation(id)); }

    private static void everySceneLoads(GameTestHelper h) {
        GuideIndex book = GuideIndex.bundled();
        for (String name : new String[] {"first_cable", "bundle", "port_plate", "first_computer", "raid_failure", "vlan", "relay", "clean_room", "quantum",
                "terminal_back", "recipe_files", "cards", "cable_tabs", "power", "switching", "rack", "wifi", "lithography", "warnings", "matter", "recovery", "stored_world"}) {
            h.assertTrue(book.scenes().containsKey(name), "no scene " + name);
        }
        List<String> bad = new ArrayList<>();
        Set<String> shown = book.pages().values().stream().flatMap(p -> p.blocks().stream()).filter(b -> b instanceof GuideBlock.Scene).map(b -> ((GuideBlock.Scene) b).id()).collect(Collectors.toSet());
        book.scenes().forEach((id, scene) -> {
            if (!shown.contains(id)) bad.add(id + " is on no page");
            for (String missing : scene.unknown()) bad.add(id + ": unknown " + missing);
            if (!Language.getInstance().has(scene.title())) bad.add(id + ": no title text " + scene.title());
            for (GuideScene.Step step : scene.steps()) {
                if (!Language.getInstance().has(step.caption())) bad.add(id + ": no caption text " + step.caption());
                if (step.ticks() < 20) bad.add(id + ": a step too short to read");
            }
            if (scene.frame(scene.steps().size() - 1).cubes().isEmpty()) bad.add(id + " ends on nothing");
        });
        for (String item : new String[] {"terminal", "crafting_terminal", "tower_case", "cat5e_cable", "item_card", "port_plate", "nas_4", "switch_8", "server_rack", "wifi_ap", "generator", "recipe_stick", "warning_monitor", "clean_controller", "cryostat"}) {
            if (book.scenesFor("siliconics:" + item).isEmpty()) bad.add("no scene for " + item);
        }
        h.assertTrue(bad.isEmpty(), String.join("; ", bad));
        h.succeed();
    }

    private static final String SCENE = """
            {"title":"t","blocks":[{"id":"a","at":[0,0,0],"state":"minecraft:stone"},{"id":"b","at":[1,0,0],"state":"minecraft:furnace[facing=east]","hidden":true}],
             "steps":[%s]}
            """;

    private static void badSceneRefused(GameTestHelper h) {
        GuideScene scene = GuideScene.parse("x.json", SCENE.formatted(
                "{\"ticks\":20,\"caption\":\"one\",\"show\":[\"b\"]},{\"ticks\":20,\"caption\":\"two\",\"hide\":[\"a\"],\"change\":[{\"id\":\"b\",\"state\":\"minecraft:stone\"}]}"));
        TestCalls.assertValueEqual(h, scene.frame(0).cubes().size(), 2, "blocks after the first step");
        TestCalls.assertValueEqual(h, scene.frame(1).cubes().size(), 1, "blocks after the second step");
        h.assertTrue(scene.frame(1).cubes().get(0).state().is(net.minecraft.world.level.block.Blocks.STONE), "the block did not change");
        h.assertTrue(scene.frame(0).cubes().get(1).state().is(net.minecraft.world.level.block.Blocks.FURNACE), "going back must undo the change");
        String[] wrong = {
            "{\"ticks\":20,\"caption\":\"one\",\"show\":[\"a\"]}",
            "{\"ticks\":20,\"caption\":\"one\",\"hide\":[\"b\"]}",
            "{\"ticks\":20,\"caption\":\"one\",\"show\":[\"c\"]}",
            "{\"ticks\":20,\"caption\":\"\"}",
            "{\"ticks\":0,\"caption\":\"one\"}",
            "{\"ticks\":20,\"caption\":\"one\",\"colour\":1}",
            ""};
        for (String step : wrong) {
            try {
                GuideScene.parse("x.json", SCENE.formatted(step));
                h.fail("accepted the step " + step);
            } catch (IllegalArgumentException e) {
                h.assertTrue(e.getMessage().startsWith("x.json"), e.getMessage());
            }
        }
        h.assertTrue(GuideScene.parse("x.json", "{\"title\":\"t\",\"blocks\":[{\"at\":[0,0,0],\"state\":\"siliconics:not_a_block\"}],\"steps\":[{\"ticks\":20,\"caption\":\"c\"}]}")
                .unknown().contains("siliconics:not_a_block"), "an unknown block is not reported");
        h.succeed();
    }

    private static void searchFindsByItemName(GameTestHelper h) {
        GuideIndex book = GuideIndex.bundled();
        java.util.function.Function<String, String> names = id -> exists(id) ? new ItemStack(item(id)).getHoverName().getString() : id;
        h.assertTrue(names.apply("siliconics:recipe_stick").equals("Recipe Stick"), "names are not translated here: " + names.apply("siliconics:recipe_stick"));
        h.assertTrue(GuideSearch.find(book.pages(), "Recipe Stick", names).contains("recipe_sticks"), "the recipe stick is not found");
        h.assertTrue(GuideSearch.find(book.pages(), "crimper", names).contains("laying_cable"), "the crimper is not found");
        h.assertTrue(GuideSearch.find(book.pages(), "no such thing anywhere", names).isEmpty(), "nonsense was found");
        h.succeed();
    }

    private static void guideRecipesReachTheClient(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var cable = GuideRecipes.cards(server, false, Siliconics.id("cat5e_cable"));
        TestCalls.assertValueEqual(h, cable.size(), 1, "recipes for the cable");
        TestCalls.assertValueEqual(h, cable.get(0).output().getCount(), 16, "cables made");
        TestCalls.assertValueEqual(h, cable.get(0).width(), 3, "grid width");
        TestCalls.assertValueEqual(h, cable.get(0).inputs().size(), 9, "grid slots");
        TestCalls.assertValueEqual(h, GuideRecipes.cards(server, false, Siliconics.id("insulation")).size(), 2, "both recipes for insulation");
        TestCalls.assertValueEqual(h, GuideRecipes.cards(server, true, Siliconics.id("insulation_from_wool")).get(0).output().getCount(), 8, "recipe by id");
        var smelted = GuideRecipes.cards(server, true, new ResourceLocation("stone"));
        h.assertTrue(!smelted.isEmpty() && smelted.get(0).type().getPath().equals("smelting") && smelted.get(0).inputs().size() == 1, "smelting is not shown");
        h.assertTrue(GuideRecipes.cards(server, false, Siliconics.id("nothing_of_the_kind")).isEmpty(), "a recipe out of nothing");

        GuideRecipes.register(new ResourceLocation("campfire_cooking"), recipe -> new GuideRecipes.Card(new ResourceLocation("campfire_cooking"),
                ItemStack.EMPTY, 1, List.of(), new ItemStack(net.minecraft.world.item.Items.COOKED_BEEF), List.of(Component.literal("own drawing"))));
        var own = GuideRecipes.cards(server, true, new ResourceLocation("cooked_beef_from_campfire_cooking"));
        h.assertTrue(own.size() == 1 && own.get(0).notes().get(0).getString().equals("own drawing"), "a registered drawer is not used");

        var buf = Packets.unpack(server.registryAccess(), Packets.pack(server.registryAccess(), out -> GuideRecipes.write(out, cable)));
        var back = GuideRecipes.read(buf);
        TestCalls.assertValueEqual(h, back.get(0).output().getCount(), 16, "cables made after the journey");
        TestCalls.assertValueEqual(h, back.get(0).inputs().size(), 9, "grid slots after the journey");
        h.succeed();
    }

    private static void recipeRequestsAreLimited(GameTestHelper h) {
        Bench b = new Bench(h);
        int answered = 0;
        for (int i = 0; i < 1_000; i++) if (Guide.mayAsk(b.player)) answered++;
        b.same(answered, Guide.MOST_ASKED, "requests answered at once");
        h.runAfterDelay(25, () -> {
            b.check(Guide.mayAsk(b.player), "the player stays locked out");
            h.succeed();
        });
    }

    private static void guidebookGivenOnceWhenAsked(GameTestHelper h) {
        Bench b = new Bench(h);
        b.player.getInventory().clearContent();
        ItemStack book = Bench.stack("guidebook", 1);
        try {
            Guide.joined(b.player);
            TestCalls.assertValueEqual(h, b.player.getInventory().countItem(book.getItem()), 0, "books with the setting off");
            Guide.GIVE_ON_JOIN.bind(() -> true);
            Guide.joined(b.player);
            Guide.joined(b.player);
            TestCalls.assertValueEqual(h, b.player.getInventory().countItem(book.getItem()), 1, "books after joining twice");
        } finally {
            Guide.GIVE_ON_JOIN.bind(() -> false);
        }
        h.succeed();
    }
}
