package dev.siliconics.test;

import static dev.siliconics.test.CardsTests.card;
import static dev.siliconics.test.CardsTests.fit;
import static dev.siliconics.test.CardsTests.held;
import static dev.siliconics.test.CardsTests.line;
import static dev.siliconics.test.CardsTests.mode;

import dev.siliconics.Keys;
import dev.siliconics.UnknownItem;
import dev.siliconics.terminal.Ghost;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.ConfigStick;
import dev.siliconics.automation.Filter;
import dev.siliconics.automation.FilterMenu;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PlateMenu;
import dev.siliconics.core.ResKey;
import dev.siliconics.terminal.ViewFilterCard;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;

/** The list filter and the advanced filter: what they let through, in cards, terminals and their own windows. */
final class FilterTests {
    private FilterTests() {}

    static void register() {
        SharedGameTests.add("filterLinesNameThings", 20, FilterTests::filterLinesNameThings);
        SharedGameTests.add("filterReadsWhatIsTyped", 20, FilterTests::filterReadsWhatIsTyped);
        SharedGameTests.add("filterInACard", 20, FilterTests::filterInACard);
        SharedGameTests.add("filterCardImportsByTag", 200, FilterTests::filterCardImportsByTag);
        SharedGameTests.add("filterCardStocksEachLine", 300, FilterTests::filterCardStocksEachLine);
        SharedGameTests.add("filterLimitsATerminal", 20, FilterTests::filterLimitsATerminal);
        SharedGameTests.add("brokenItemIsDropped", 20, FilterTests::brokenItemIsDropped);
        SharedGameTests.add("filterListIsSetUpByHand", 20, FilterTests::filterListIsSetUpByHand);
        SharedGameTests.add("twoWindowsOnOneFilterKeepBoth", 20, FilterTests::twoWindowsOnOneFilterKeepBoth);
        SharedGameTests.add("filterLinesAreSetUpByHand", 20, FilterTests::filterLinesAreSetUpByHand);
        SharedGameTests.add("filterInAPlateIsSetUp", 60, FilterTests::filterInAPlateIsSetUp);
        SharedGameTests.add("filterTakesADroppedSample", 20, FilterTests::filterTakesADroppedSample);
        SharedGameTests.add("cardInHandTakesADroppedSample", 20, FilterTests::cardInHandTakesADroppedSample);
        SharedGameTests.add("plateRefusesAStrangersSample", 60, FilterTests::plateRefusesAStrangersSample);
        SharedGameTests.add("samplesTellABucketFromItsFluid", 20, FilterTests::samplesTellABucketFromItsFluid);
        SharedGameTests.add("fluidWithoutABucketCanBeASample", 20, FilterTests::fluidWithoutABucketCanBeASample);
        SharedGameTests.add("filterIsCopiedByAConfigStick", 60, FilterTests::filterIsCopiedByAConfigStick);
    }

    private static ItemStack filter(boolean advanced, Filter f) {
        ItemStack out = Bench.stack(advanced ? "advanced_filter" : "list_filter", 1);
        f.write(out);
        return out;
    }
    private static Filter lines(Filter.Line... lines) { return new Filter(List.of(lines), false, false); }
    /** A card with these modules, of which one may be a filter. */
    private static ItemStack with(String name, CardSettings settings, ItemStack... modules) {
        ItemStack out = card(name, settings);
        CardItem.setModules(out, List.of(modules));
        return out;
    }

    private static void filterLinesNameThings(GameTestHelper h) {
        Bench b = new Bench(h);
        ResKey stone = b.key("minecraft:stone"), oak = b.key("minecraft:oak_log"), birch = b.key("minecraft:birch_log"), ssd = b.key("ssd");
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY), lava = Keys.in(h.getLevel().registryAccess()).of(Fluids.LAVA, DataComponentPatch.EMPTY);
        Filter one = lines(Filter.Line.of(stone));
        b.check(one.passes(stone) && !one.passes(oak) && !one.passes(water), "an item");
        Filter tag = lines(Filter.Line.of("#minecraft:logs"));
        b.check(tag.passes(oak) && tag.passes(birch) && !tag.passes(stone) && !tag.passes(water), "a tag of items");
        Filter wet = lines(Filter.Line.of("#minecraft:water"));
        b.check(wet.passes(water) && !wet.passes(lava) && !wet.passes(stone), "a tag of fluids");
        Filter mod = lines(Filter.Line.of("@siliconics"));
        b.check(mod.passes(ssd) && !mod.passes(stone) && !mod.passes(water), "a mod");
        // A line with Not wins over any other, wherever it stands.
        Filter but = lines(Filter.Line.of(oak).turned(), Filter.Line.of("#minecraft:logs"));
        b.check(!but.passes(oak) && but.passes(birch) && !but.passes(stone), "all logs but oak");
        Filter not = lines(Filter.Line.of("@minecraft").turned());
        b.check(!not.passes(stone) && !not.passes(water) && not.passes(ssd), "only lines with Not");
        b.check(Filter.EMPTY.passes(stone), "an empty filter holds something back");
        b.check(!one.withDeny(true).passes(stone) && one.withDeny(true).passes(oak), "all but these");

        ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
        worn.setDamageValue(9);
        Filter pick = lines(Filter.Line.of(b.key("minecraft:iron_pickaxe")));
        b.check(!pick.passes(b.key(worn)) && pick.withKindOnly(true).passes(b.key(worn)), "damage counts, unless only the kind does");
        List<Filter.Line> many = new ArrayList<>();
        BuiltInRegistries.ITEM.stream().skip(1).limit(80).forEach(i -> many.add(Filter.Line.of(ResKey.item(BuiltInRegistries.ITEM.getKey(i).toString()))));
        b.same(new Filter(many, false, false).lines().size(), Filter.LINES, "lines kept of 80");
        h.succeed();
    }

    private static void filterReadsWhatIsTyped(GameTestHelper h) {
        Bench b = new Bench(h);
        for (String good : List.of("#minecraft:logs", "#logs", " @minecraft ", "@siliconics", "stone", "minecraft:stone", "siliconics:ssd", "water", "#minecraft:water")) b.check(FilterMenu.read(good) != null, good + " was not understood");
        for (String bad : List.of("", "#", "@", "@nobody", "#minecraft:no_such_tag", "no_such_item", "Not An Id", "air", "##", "minecraft:")) b.check(FilterMenu.read(bad) == null, bad + " was taken for " + FilterMenu.read(bad));
        b.check(FilterMenu.read("water").keys().getFirst().kind() == ResKey.Kind.FLUID, "water is no fluid");
        b.check(FilterMenu.read("#logs").text().equals("#minecraft:logs"), "a short tag name was not filled in");
        h.succeed();
    }

    private static void filterInACard(GameTestHelper h) {
        Bench b = new Bench(h);
        ResKey stone = b.key("minecraft:stone"), dirt = b.key("minecraft:dirt"), oak = b.key("minecraft:oak_log");
        ItemStack logs = filter(true, lines(Filter.Line.of("#minecraft:logs")));
        ItemStack only = with("item_card", mode(Mode.IMPORT), logs);
        b.check(CardItem.passes(only, oak) && !CardItem.passes(only, stone), "a card with a filter and no samples");
        ItemStack both = with("item_card", mode(Mode.IMPORT).withFilter(List.of(stone)), logs);
        b.check(CardItem.passes(both, oak) && CardItem.passes(both, stone) && !CardItem.passes(both, dirt), "a filter adds to the samples");
        ItemStack deny = with("item_card", mode(Mode.IMPORT).withFilter(List.of(stone)).withDeny(true), logs);
        b.check(!CardItem.passes(deny, oak) && !CardItem.passes(deny, stone) && CardItem.passes(deny, dirt), "a card on All but these");
        ItemStack blank = with("item_card", mode(Mode.IMPORT), Bench.stack("advanced_filter", 1));
        b.check(CardItem.passes(blank, dirt), "a filter nobody has written on holds something back");
        h.succeed();
    }

    private static void filterCardImportsByTag(GameTestHelper h) {
        Bench b = new Bench(h);
        var l = line(b);
        l.chest().setItem(0, new ItemStack(Items.OAK_LOG, 20));
        l.chest().setItem(1, new ItemStack(Items.BIRCH_LOG, 20));
        l.chest().setItem(2, new ItemStack(Items.STONE, 20));
        fit(b, l.plate(), with("item_card", mode(Mode.IMPORT), filter(true, lines(Filter.Line.of("#minecraft:logs"), Filter.Line.of(b.key("minecraft:birch_log")).turned())), Bench.stack("stack_module", 1), Bench.stack("stack_module", 1)));
        h.runAfterDelay(150, () -> {
            b.same(b.network(l.computer()).count(b.key("minecraft:oak_log")), 20, "oak logs stored");
            b.same(held(l.chest(), Items.BIRCH_LOG), 20, "birch logs left");
            b.same(held(l.chest(), Items.STONE), 20, "stone left");
            h.succeed();
        });
    }

    /** Each line has an amount of its own, and what several items of a tag add up to counts as one. */
    private static void filterCardStocksEachLine(GameTestHelper h) {
        Bench b = new Bench(h);
        var l = line(b);
        h.onEachTick(() -> b.energy(new net.minecraft.core.BlockPos(5, 1, 10)));
        fit(b, l.plate(), with("item_card", mode(Mode.STOCK).withAmount(10), filter(true, lines(Filter.Line.of("#minecraft:logs"), Filter.Line.of(b.key("minecraft:stone")))), Bench.stack("stack_module", 1)));
        h.runAfterDelay(5, () -> {
            for (String item : List.of("oak_log", "birch_log", "stone", "dirt")) b.network(l.computer()).insert(null, 0, b.key("minecraft:" + item), 6, true);
            b.network(l.computer()).insert(null, 0, b.key("minecraft:stone"), 60, true);
        });
        h.runAfterDelay(150, () -> {
            b.same(held(l.chest(), Items.OAK_LOG) + held(l.chest(), Items.BIRCH_LOG), 10, "logs of both kinds");
            b.same(held(l.chest(), Items.STONE), 10, "stone");
            b.same(held(l.chest(), Items.DIRT), 0, "dirt");
            l.chest().setItem(20, new ItemStack(Items.SPRUCE_LOG, 7));
        });
        h.runAfterDelay(280, () -> {
            b.same(held(l.chest(), Items.OAK_LOG) + held(l.chest(), Items.BIRCH_LOG) + held(l.chest(), Items.SPRUCE_LOG), 10, "logs after seven more were put in");
            h.succeed();
        });
    }

    private static void filterLimitsATerminal(GameTestHelper h) {
        Bench b = new Bench(h);
        ResKey stone = b.key("minecraft:stone"), oak = b.key("minecraft:oak_log");
        var shown = ViewFilterCard.filter(List.of(filter(true, lines(Filter.Line.of("#minecraft:logs"))), ItemStack.EMPTY));
        b.check(shown.test(oak) && !shown.test(stone), "an advanced filter does not limit what is shown");
        b.check(ViewFilterCard.filter(List.of(Bench.stack("list_filter", 1))).test(stone), "a blank filter hides things");
        h.succeed();
    }

    /** Opens the filter in the main hand, as a right-click does. */
    private static FilterMenu open(Bench b, ItemStack filter) {
        b.player.setItemInHand(InteractionHand.MAIN_HAND, filter);
        filter.use(b.h.getLevel(), b.player, InteractionHand.MAIN_HAND);
        b.check(b.player.containerMenu instanceof FilterMenu, "no window opened");
        return (FilterMenu) b.player.containerMenu;
    }

    /** An item whose data ends too soon, as a broken client may send. */
    private static void brokenItemIsDropped(GameTestHelper h) {
        Bench b = new Bench(h);
        open(b, Bench.stack("list_filter", 1));
        byte[] broken = {4, 54, 5, 7, 109, 0, 7, 74, 7};
        Bench.press(b.player, FilterMenu.SAMPLE, buf -> buf.writeBytes(broken));
        b.player.setItemInHand(InteractionHand.MAIN_HAND, Bench.stack("item_card", 1));
        b.player.containerMenu = new PlateMenu(1, b.player.getInventory(), InteractionHand.MAIN_HAND);
        Bench.press(b.player, PlateMenu.SAMPLE, buf -> buf.writeBytes(broken));
        h.succeed();
    }

    private static void filterListIsSetUpByHand(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack filter = Bench.stack("list_filter", 1);
        FilterMenu m = open(b, filter);
        m.setCarried(new ItemStack(Items.STONE, 5));
        m.clicked(0, 0, ContainerInput.PICKUP, b.player);
        m.clicked(9, 0, ContainerInput.PICKUP, b.player);
        b.same(m.getCarried().getCount(), 5, "stone in the hand, since a sample is a copy");
        b.same(Filter.of(filter).lines().size(), 1, "lines after the same sample was given twice");
        m.setCarried(new ItemStack(Items.WATER_BUCKET));
        m.clicked(5, 0, ContainerInput.PICKUP, b.player);
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY);
        b.check(Filter.of(filter).passes(water) && Filter.of(filter).passes(b.key("minecraft:water_bucket")), "a bucket does not stand for its water");
        Bench.press(b.player, FilterMenu.DENY, buf -> {});
        b.check(Filter.of(filter).deny(), "All but these was not set");
        m.setCarried(ItemStack.EMPTY);
        m.clicked(0, 0, ContainerInput.PICKUP, b.player);
        b.check(Filter.of(filter).lines().size() == 1 && !Filter.of(filter).passes(water), "an empty hand did not take the first sample out");
        // Neither lines nor names of tags belong in a plain list.
        Bench.press(b.player, FilterMenu.ADD, buf -> buf.writeUtf("#minecraft:logs"));
        b.same(Filter.of(filter).lines().size(), 1, "lines after a tag was sent to a list filter");
        b.player.containerMenu = b.player.inventoryMenu;
        h.succeed();
    }

    /** Two players set up the same filter, each in a window of their own. */
    private static void twoWindowsOnOneFilterKeepBoth(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        ItemStack filter = Bench.stack("list_filter", 1);
        FilterMenu first = open(b, filter), second = open(other, filter);
        first.setCarried(new ItemStack(Items.STONE));
        first.clicked(0, 0, ContainerInput.PICKUP, b.player);
        second.setCarried(new ItemStack(Items.DIRT));
        second.clicked(1, 0, ContainerInput.PICKUP, other.player);
        b.same(Filter.of(filter).lines().size(), 2, "lines after each player gave one");
        first.broadcastChanges();
        b.same(first.filter.lines().size(), 2, "lines that the first player sees");
        b.player.containerMenu = b.player.inventoryMenu;
        other.player.containerMenu = other.player.inventoryMenu;
        h.succeed();
    }

    private static void filterLinesAreSetUpByHand(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack filter = Bench.stack("advanced_filter", 1);
        FilterMenu m = open(b, filter);
        for (String text : List.of("#minecraft:logs", "@siliconics", "#minecraft:logs", "nonsense", "water")) Bench.press(b.player, FilterMenu.ADD, buf -> buf.writeUtf(text));
        b.same(Filter.of(filter).lines().size(), 3, "lines");
        m.setCarried(new ItemStack(Items.OAK_LOG));
        m.clicked(0, 0, ContainerInput.PICKUP, b.player);
        Bench.press(b.player, FilterMenu.ADD_EXAMPLE, buf -> {});
        Bench.press(b.player, FilterMenu.NOT, buf -> buf.writeVarInt(3));
        Bench.press(b.player, FilterMenu.REMOVE, buf -> buf.writeVarInt(1));
        for (int wrong : new int[] {-1, 3, 1_000}) for (int action : new int[] {FilterMenu.NOT, FilterMenu.REMOVE}) Bench.press(b.player, action, buf -> buf.writeVarInt(wrong));
        Filter f = Filter.of(filter);
        b.same(f.lines().size(), 3, "lines after one was removed");
        b.check(f.passes(b.key("minecraft:birch_log")) && !f.passes(b.key("minecraft:oak_log")) && !f.passes(b.key("ssd")), "logs but no oak: " + f.lines());
        // Out of the hand it is out of reach.
        b.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        b.check(!m.stillValid(b.player), "a filter that is gone can still be set up");
        b.player.containerMenu = b.player.inventoryMenu;
        h.succeed();
    }

    /** Sends what a recipe viewer's drag onto a sample slot sends. */
    private static void drop(Bench who, int action, int slot, ItemStack stack) {
        Bench.press(who.player, action, buf -> {
            buf.writeVarInt(slot);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack);
        });
    }

    private static void filterTakesADroppedSample(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack list = Bench.stack("list_filter", 1);
        FilterMenu m = open(b, list);
        drop(b, FilterMenu.SAMPLE, 4, new ItemStack(Items.STONE));
        b.check(Filter.of(list).lines().size() == 1 && Filter.of(list).passes(b.key("minecraft:stone")), "a dropped item did not become a sample");
        for (int wrong : new int[] {-1, Filter.SAMPLES, 1_000}) drop(b, FilterMenu.SAMPLE, wrong, new ItemStack(Items.DIRT));
        drop(b, FilterMenu.SAMPLE, 0, ItemStack.EMPTY);
        b.check(Filter.of(list).lines().size() == 1 && Filter.of(list).passes(b.key("minecraft:stone")), "a wrong slot or nothing changed the samples: " + Filter.of(list).lines());

        ItemStack advanced = Bench.stack("advanced_filter", 1);
        m = open(b, advanced);
        drop(b, FilterMenu.SAMPLE, 1, new ItemStack(Items.DIRT));
        b.check(m.example().isEmpty(), "a slot beside the example took a drop");
        drop(b, FilterMenu.SAMPLE, 0, new ItemStack(Items.OAK_LOG, 3));
        drop(b, FilterMenu.SAMPLE, 0, ItemStack.EMPTY);
        b.check(m.example().is(Items.OAK_LOG) && m.example().getCount() == 1, "the example is " + m.example());
        b.player.containerMenu = b.player.inventoryMenu;
        h.succeed();
    }

    private static void samplesTellABucketFromItsFluid(GameTestHelper h) {
        Bench b = new Bench(h);
        Keys keys = Keys.in(h.getLevel().registryAccess());
        ResKey water = keys.of(Fluids.WATER, DataComponentPatch.EMPTY), bucket = b.key("minecraft:water_bucket");
        b.check(water.equals(Keys.marked(keys.shown(water))), "water is shown as " + keys.shown(water));
        b.check(keys.shown(water).is(Items.WATER_BUCKET), "water does not sit in its bucket");
        b.check(Keys.marked(keys.shown(bucket)) == null, "a bucket is drawn as water");
        b.check(Keys.marked(new ItemStack(Items.WATER_BUCKET)) == null, "a real bucket is drawn as water");

        ItemStack list = Bench.stack("list_filter", 1);
        FilterMenu m = open(b, list);
        drop(b, FilterMenu.SAMPLE, 0, new ItemStack(Items.WATER_BUCKET));
        b.check(Filter.of(list).lines().getFirst().keys().equals(List.of(bucket, water)), "a bucket samples " + Filter.of(list).lines());
        b.check(Keys.marked(m.getSlot(0).getItem()) == null, "the bucket in the filter is drawn as water");
        b.player.containerMenu = b.player.inventoryMenu;
        h.succeed();
    }

    /** No fluid of the game comes without a bucket, so one is given here as a mod's would be: in the item that stands for it. */
    private static void fluidWithoutABucketCanBeASample(GameTestHelper h) {
        Bench b = new Bench(h);
        Keys keys = Keys.in(h.getLevel().registryAccess());
        ResKey water = keys.of(Fluids.WATER, DataComponentPatch.EMPTY), nothing = ResKey.fluid("minecraft:empty");
        ItemStack held = keys.shown(nothing);
        b.check(held.is(UnknownItem.ITEM.get()) && nothing.equals(Keys.marked(held)), "a fluid without a bucket is shown as " + held);
        ItemStack bare = new ItemStack(UnknownItem.ITEM.get());
        Ghost.set(bare, new Ghost(water.id(), 1_000, false, List.of(), ""));
        ItemStack list = Bench.stack("list_filter", 1);
        open(b, list);
        drop(b, FilterMenu.SAMPLE, 0, bare);
        b.check(Filter.of(list).lines().getFirst().keys().equals(List.of(water)), "the filter samples " + Filter.of(list).lines());
        for (String name : List.of("item_card", "fluid_card")) {
            ItemStack card = Bench.stack(name, 1);
            b.player.setItemInHand(InteractionHand.MAIN_HAND, card);
            b.player.containerMenu = new PlateMenu(1, b.player.getInventory(), InteractionHand.MAIN_HAND);
            drop(b, PlateMenu.SAMPLE, 0, bare);
            List<ResKey> want = name.equals("item_card") ? List.of() : List.of(water);
            b.check(CardItem.settings(card).filter().equals(want), name + " samples " + CardItem.settings(card).filter());
        }
        b.player.containerMenu = b.player.inventoryMenu;
        h.succeed();
    }

    private static void cardInHandTakesADroppedSample(GameTestHelper h) {
        Bench b = new Bench(h);
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY);
        for (String name : List.of("item_card", "fluid_card")) {
            ItemStack card = Bench.stack(name, 1);
            b.player.setItemInHand(InteractionHand.MAIN_HAND, card);
            b.player.containerMenu = new PlateMenu(1, b.player.getInventory(), InteractionHand.MAIN_HAND);
            drop(b, PlateMenu.SAMPLE, 0, new ItemStack(Items.WATER_BUCKET));
            drop(b, PlateMenu.SAMPLE, 0, ItemStack.EMPTY);
            drop(b, PlateMenu.SAMPLE, -1, new ItemStack(Items.STONE));
            drop(b, PlateMenu.SAMPLE, 1_000, new ItemStack(Items.STONE));
            List<ResKey> want = List.of(name.equals("item_card") ? b.key("minecraft:water_bucket") : water);
            b.check(CardItem.settings(card).filter().equals(want), name + " samples " + CardItem.settings(card).filter());
        }
        b.player.containerMenu = b.player.inventoryMenu;
        h.succeed();
    }

    private static void plateRefusesAStrangersSample(GameTestHelper h) {
        Bench b = new Bench(h);
        var l = line(b);
        fit(b, l.plate(), card("item_card", mode(Mode.IMPORT)));
        h.runAfterDelay(5, () -> {
            b.player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(l.plate().cable.getBlockPos()));
            Bench stranger = new Bench(h);
            stranger.player.setGameMode(GameType.SURVIVAL);
            stranger.player.setPos(b.player.position());
            for (Bench who : List.of(stranger, b)) {
                who.player.containerMenu = new PlateMenu(1, who.player.getInventory(), l.plate());
                drop(who, PlateMenu.SAMPLE, 0, new ItemStack(Items.STONE));
                b.same(CardItem.settings(l.plate().card(0)).filter().size(), who == b ? 1 : 0, "samples set by " + (who == b ? "the owner" : "a stranger"));
                who.player.containerMenu = who.player.inventoryMenu;
            }
            h.succeed();
        });
    }

    private static void filterInAPlateIsSetUp(GameTestHelper h) {
        Bench b = new Bench(h);
        var l = line(b);
        fit(b, l.plate(), with("item_card", mode(Mode.IMPORT), Bench.stack("stack_module", 1), Bench.stack("advanced_filter", 1)));
        h.runAfterDelay(5, () -> {
            b.player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(l.plate().cable.getBlockPos()));
            Bench stranger = new Bench(h);
            stranger.player.setGameMode(GameType.SURVIVAL);
            stranger.player.setPos(b.player.position());
            for (Bench who : List.of(stranger, b)) {
                who.player.containerMenu = new PlateMenu(1, who.player.getInventory(), l.plate());
                Bench.press(who.player, PlateMenu.SET_FILTER, buf -> buf.writeVarInt(0));
                b.check(!(who.player.containerMenu instanceof FilterMenu), "a stack module was opened as a filter");
                Bench.press(who.player, PlateMenu.SET_FILTER, buf -> buf.writeVarInt(1));
                if (who == b) b.check(who.player.containerMenu instanceof FilterMenu, "the owner could not open the filter");
                if (!(who.player.containerMenu instanceof FilterMenu)) continue;
                Bench.press(who.player, FilterMenu.ADD, buf -> buf.writeUtf("#minecraft:logs"));
                Filter now = Filter.of(CardItem.modules(l.plate().card(0)).get(1));
                b.same(now.lines().size(), who == b ? 1 : 0, "lines written by " + (who == b ? "the owner" : "a stranger"));
            }
            Bench.press(b.player, FilterMenu.BACK, buf -> {});
            b.check(b.player.containerMenu instanceof PlateMenu, "there is no way back to the plate");
            b.check(CardItem.passes(l.plate().card(0), b.key("minecraft:oak_log")) && !CardItem.passes(l.plate().card(0), b.key("minecraft:stone")), "the card does not use its filter");
            for (Bench who : List.of(stranger, b)) who.player.containerMenu = who.player.inventoryMenu;
            h.succeed();
        });
    }

    private static void filterIsCopiedByAConfigStick(GameTestHelper h) {
        Bench b = new Bench(h);
        var p = CardsTests.pair(b);
        Filter logs = lines(Filter.Line.of("#minecraft:logs"));
        fit(b, p.out(), with("item_card", mode(Mode.IMPORT), filter(true, logs)));
        b.player.setGameMode(GameType.SURVIVAL);
        ItemStack stick = Bench.stack("config_stick", 1);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, stick);
        ConfigStick.copy(b.player, stick, p.out());
        b.player.getInventory().add(Bench.stack("item_card", 1));
        ConfigStick.paste(b.player, stick, p.in());
        b.check(CardItem.modules(p.in().card(0)).isEmpty(), "a filter was made from nothing");
        b.player.getInventory().add(Bench.stack("advanced_filter", 1));
        ConfigStick.paste(b.player, stick, p.in());
        List<ItemStack> modules = CardItem.modules(p.in().card(0));
        b.check(modules.size() == 1 && Filter.of(modules.getFirst()).equals(logs), "the filter was not copied: " + modules);
        b.same(b.player.getInventory().countItem(Bench.stack("advanced_filter", 1).getItem()), 0, "filters left");
        h.succeed();
    }
}
