package dev.siliconics.test;

import dev.siliconics.Keys;
import dev.siliconics.Packets;
import dev.siliconics.UnknownItem;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.ConfigStick;
import dev.siliconics.automation.MachineSetup;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PlateMenu;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.automation.Why;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.Plan;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.energy.EnergyStore;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.platform.Platform;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Port plates, cards, the fabricator and the config stick. */
final class CardsTests {
    private CardsTests() {}

    static void register() {
        SharedGameTests.add("exportGoesRoundItsSamples", 300, CardsTests::exportGoesRoundItsSamples);
        SharedGameTests.add("importGoesRoundItsBlocks", 400, CardsTests::importGoesRoundItsBlocks);
        SharedGameTests.add("storeIsEmptiedByItsOwnNumber", 60, CardsTests::storeIsEmptiedByItsOwnNumber);
        SharedGameTests.add("machinesOfAGroupTakeTurns", 200, CardsTests::machinesOfAGroupTakeTurns);
        SharedGameTests.add("spareCpuSpeedsUpJobs", 100, CardsTests::spareCpuSpeedsUpJobs);
        SharedGameTests.add("modulesMakeRoomForSticks", 20, CardsTests::modulesMakeRoomForSticks);
        SharedGameTests.add("plateLoadsNoChunkForRedstone", 20, CardsTests::plateLoadsNoChunkForRedstone);
        SharedGameTests.add("cardInHandLosesNoCards", 20, CardsTests::cardInHandLosesNoCards);
        SharedGameTests.add("cardHolderServesPlate", 60, CardsTests::cardHolderServesPlate);
        SharedGameTests.add("sixPlatesPerBlock", 40, CardsTests::sixPlatesPerBlock);
        SharedGameTests.add("cardInCreativeIsNotCopied", 40, CardsTests::cardInCreativeIsNotCopied);
        SharedGameTests.add("cardInHandIsSetUp", 40, CardsTests::cardInHandIsSetUp);
        SharedGameTests.add("wireCardKeepsToItsWire", 160, CardsTests::wireCardKeepsToItsWire);
        SharedGameTests.add("channelsKeepApart", 300, CardsTests::channelsKeepApart);
        SharedGameTests.add("filesOnDrivesAreCrafted", 300, CardsTests::filesOnDrivesAreCrafted);
        SharedGameTests.add("machineReadsFilesOfItsGroup", 60, CardsTests::machineReadsFilesOfItsGroup);
        SharedGameTests.add("crimperKeepsCards", 40, CardsTests::crimperKeepsCards);
        SharedGameTests.add("hoverListsCards", 40, CardsTests::hoverListsCards);
        SharedGameTests.add("twoCablesOnePlate", 60, CardsTests::twoCablesOnePlate);
        SharedGameTests.add("importEmptiesChest", 200, CardsTests::importEmptiesChest);
        SharedGameTests.add("exportFillsChest", 200, CardsTests::exportFillsChest);
        SharedGameTests.add("fullTargetKeepsItems", 160, CardsTests::fullTargetKeepsItems);
        SharedGameTests.add("stockKeepsAmount", 300, CardsTests::stockKeepsAmount);
        SharedGameTests.add("storeCardShowsChestInTerminal", 300, CardsTests::storeCardShowsChestInTerminal);
        SharedGameTests.add("storeMountFedAndEmptiedLosesNothing", 500, CardsTests::storeMountFedAndEmptiedLosesNothing);
        SharedGameTests.add("removedModItemsStayInTray", 100, CardsTests::removedModItemsStayInTray);
        SharedGameTests.add("cardsSayWhyTheyMovedNothing", 700, CardsTests::cardsSayWhyTheyMovedNothing);
        SharedGameTests.add("accessCardServesPipes", 200, CardsTests::accessCardServesPipes);
        SharedGameTests.add("senseGivesRedstone", 200, CardsTests::senseGivesRedstone);
        SharedGameTests.add("redstoneStopsCard", 300, CardsTests::redstoneStopsCard);
        SharedGameTests.add("redstoneChannelSettles", 300, CardsTests::redstoneChannelSettles);
        SharedGameTests.add("directMoveSkipsStorage", 300, CardsTests::directMoveSkipsStorage);
        SharedGameTests.add("fluidCardMovesWater", 300, CardsTests::fluidCardMovesWater);
        SharedGameTests.add("fabricatorKeepsBuckets", 200, CardsTests::fabricatorKeepsBuckets);
        SharedGameTests.add("machineCardSmelts", 500, CardsTests::machineCardSmelts);
        SharedGameTests.add("machineCardUsesColouredSides", 120, CardsTests::machineCardUsesColouredSides);
        SharedGameTests.add("machineCardTakesWhatIsPushed", 200, CardsTests::machineCardTakesWhatIsPushed);
        SharedGameTests.add("machineCardWaitsForResults", 200, CardsTests::machineCardWaitsForResults);
        SharedGameTests.add("machineCardSendsOnPulse", 200, CardsTests::machineCardSendsOnPulse);
        SharedGameTests.add("machineCardEmptiesMachine", 200, CardsTests::machineCardEmptiesMachine);
        SharedGameTests.add("oldBlockingCardStillBlocks", 20, CardsTests::oldBlockingCardStillBlocks);
        SharedGameTests.add("fullMachineWaits", 200, CardsTests::fullMachineWaits);
        SharedGameTests.add("jobSurvivesRestart", 100, CardsTests::jobSurvivesRestart);
        SharedGameTests.add("cancelReturnsItems", 100, CardsTests::cancelReturnsItems);
        SharedGameTests.add("powerCardsKeepTheirLimit", 60, CardsTests::powerCardsKeepTheirLimit);
        SharedGameTests.add("itemCardsMoveAsFastAsAe2", 100, CardsTests::itemCardsMoveAsFastAsAe2);
        SharedGameTests.add("slowDriveTakesALargeRunInParts", 100, CardsTests::slowDriveTakesALargeRunInParts);
        SharedGameTests.add("bestPowerCardMovesTwoMillion", 60, CardsTests::bestPowerCardMovesTwoMillion);
        SharedGameTests.add("importStoresUnknownItems", 200, CardsTests::importStoresUnknownItems);
        SharedGameTests.add("configStickNeedsCards", 60, CardsTests::configStickNeedsCards);
        SharedGameTests.add("configStickRefusesStacks", 20, CardsTests::configStickRefusesStacks);
        SharedGameTests.add("slowLinkCountsOnce", 100, CardsTests::slowLinkCountsOnce);
        SharedGameTests.add("doubleChestCountsOnce", 100, CardsTests::doubleChestCountsOnce);
        SharedGameTests.add("forgedPlateActionRefused", 60, CardsTests::forgedPlateActionRefused);
        SharedGameTests.add("brokenPlateBlockDropsCards", 60, CardsTests::brokenPlateBlockDropsCards);
        SharedGameTests.add("brokenTargetLosesNothing", 100, CardsTests::brokenTargetLosesNothing);
        SharedGameTests.add("unpoweredStorageKeepsChest", 200, CardsTests::unpoweredStorageKeepsChest);
        SharedGameTests.add("cardThatOnlyTakesHoldsUpNoWork", 300, CardsTests::cardThatOnlyTakesHoldsUpNoWork);
        SharedGameTests.add("unloadedPlatePausesSafely", 200, CardsTests::unloadedPlatePausesSafely);
        for (Mode mode : List.of(Mode.IMPORT, Mode.EXPORT, Mode.STORE)) SharedGameTests.add("cardNeedsRightsOfItsOwner_" + mode.name().toLowerCase(java.util.Locale.ROOT), 160, h -> cardNeedsRightsOfItsOwner(h, mode));
        SharedGameTests.add("filterModulesWidenAndLoosen", 20, CardsTests::filterModulesWidenAndLoosen);
        SharedGameTests.add("cardsClickIntoPlates", 120, CardsTests::cardsClickIntoPlates);
    }

    /** The computer, or the first of two chests, and the block seven south of it that a cable reaches. */
    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17);

    // ------------------------------------------------------------------ helpers
    static Container chest(GameTestHelper h, BlockPos pos) { return (Container) h.getLevel().getBlockEntity(h.absolutePos(pos)); }
    private static void put(GameTestHelper h, BlockPos pos, Block block) { h.setBlock(pos, block.defaultBlockState()); }

    static int held(Container c, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        return n;
    }

    /** The plate a cable made where it met this side of a block. */
    static PortPlate plate(Bench b, BlockPos block, Direction side) {
        CableEntity c = b.bundle(block.relative(side));
        b.check(c != null && c.part(side.getOpposite()) instanceof PortPlate, "no plate on " + block);
        return (PortPlate) c.part(side.getOpposite());
    }

    static ItemStack card(String name, CardSettings settings, String... modules) {
        ItemStack out = Bench.stack(name, 1);
        CardItem.set(out, settings);
        List<ItemStack> in = new ArrayList<>();
        for (String m : modules) in.add(Bench.stack(m, 1));
        if (!in.isEmpty()) CardItem.setModules(out, in);
        return out;
    }
    static CardSettings mode(Mode mode) { return CardSettings.DEFAULT.withMode(mode); }

    static void fit(Bench b, PortPlate plate, ItemStack card) { b.check(plate.fit(card), "the card did not go in"); }

    /** A computer at A, a chest at B, a cable between them and the plate on the chest. */
    record Line(Computer computer, PortPlate plate, Container chest) {}
    static Line line(Bench b) {
        Computer c = b.computer(A, "ssd");
        put(b.h, B, Blocks.CHEST);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        return new Line(c, plate(b, B, Direction.NORTH), chest(b.h, B));
    }

    /** Two chests, a cable between them, and the plate on each. */
    record Pair(Container from, PortPlate out, Container to, PortPlate in) {}
    static Pair pair(Bench b) {
        put(b.h, A, Blocks.CHEST);
        put(b.h, B, Blocks.CHEST);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        return new Pair(chest(b.h, A), plate(b, A, Direction.SOUTH), chest(b.h, B), plate(b, B, Direction.NORTH));
    }

    // ------------------------------------------------------------------ plates
    private static void sixPlatesPerBlock(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos middle = new BlockPos(10, 3, 10);
        for (Direction d : Direction.values()) put(h, middle.relative(d), Blocks.CHEST);
        for (Direction d : List.of(Direction.EAST, Direction.SOUTH, Direction.UP)) {
            b.fine(b.cable(middle.relative(d), d.getOpposite(), middle.relative(d.getOpposite()), d));
        }
        CableEntity c = b.bundle(middle);
        b.same(c.parts().size(), 6, "plates in one block");
        for (Direction d : Direction.values()) b.check(c.part(d) instanceof PortPlate, "no plate towards " + d);
        h.succeed();
    }

    private static void crimperKeepsCards(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        CardSettings settings = mode(Mode.EXPORT).withFilter(List.of(b.key("minecraft:stone"))).withVlan(3);
        fit(b, l.plate, card("item_card", settings, "stack_module"));
        b.player.setGameMode(GameType.SURVIVAL);
        CableEntity c = l.plate.cable;
        CableBlock.breakPiece(h.getLevel(), c, new CableEntity.Target(null, l.plate, 0, c.shape()), b.player, true);
        List<ItemStack> dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(c.getBlockPos()).inflate(2)).stream().map(ItemEntity::getItem).toList();
        // Cables that lose their end drop too, so only plates and loose cards are counted.
        List<ItemStack> plates = dropped.stream().filter(s -> s.is(Bench.stack("port_plate", 1).getItem())).toList();
        b.same(plates.size(), 1, "plate items dropped");
        b.check(dropped.stream().noneMatch(s -> s.getItem() instanceof CardItem), "a card fell out: " + dropped);
        BlockPos free = new BlockPos(20, 1, 10);
        b.fine(Laying.place(b.player, h.absolutePos(free), Direction.DOWN, PartKind.byId("port_plate"), plates.getFirst(), 0));
        PortPlate again = (PortPlate) b.bundle(free).part(Direction.DOWN);
        ItemStack card = again.card(0);
        b.check(card.is(Bench.stack("item_card", 1).getItem()), "the card is gone");
        b.check(CardItem.settings(card).equals(settings), "the settings changed: " + CardItem.settings(card));
        b.same(CardItem.modules(card).size(), 1, "modules");
        h.succeed();
    }

    private static void hoverListsCards(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        b.same(l.plate.summary().size(), 0, "lines for an empty plate");
        fit(b, l.plate, card("item_card", mode(Mode.IMPORT)));
        fit(b, l.plate, card("redstone_card", mode(Mode.EXPORT)));
        List<String> lines = l.plate.summary().stream().map(Component::getString).toList();
        b.same(lines.size(), 2, "lines");
        String all = l.plate.summary().toString();
        b.check(all.contains("item.siliconics.item_card") && all.contains("siliconics.mode.import"), "item card missing: " + all);
        b.check(all.contains("item.siliconics.redstone_card"), "redstone card missing: " + all);
        h.succeed();
    }

    private static void twoCablesOnePlate(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos chest = new BlockPos(10, 1, 14);
        put(h, chest, Blocks.CHEST);
        Computer one = b.computer(new BlockPos(10, 1, 8), "ssd");
        Computer two = b.computer(new BlockPos(15, 1, 8));
        b.fine(b.cable(new BlockPos(10, 1, 8), Direction.SOUTH, chest, Direction.NORTH));
        b.fine(b.cable(new BlockPos(15, 1, 8), Direction.SOUTH, chest, Direction.NORTH));
        PortPlate plate = plate(b, chest, Direction.NORTH);
        b.same(plate.cable.parts().size(), 1, "plates on that face");
        b.same(b.networks().graph().runsOf(plate.device().id()).size(), 2, "cables in the plate");
        h.runAfterDelay(5, () -> {
            b.check(b.network(one) == b.network(two) && b.network(one) == b.network(plate.device()), "not one network");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ modes
    private static void importEmptiesChest(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        l.chest.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        l.chest.setItem(7, new ItemStack(Items.DIRT, 5));
        fit(b, l.plate, card("item_card", mode(Mode.IMPORT), "stack_module", "stack_module", "stack_module"));
        h.succeedWhen(() -> {
            b.check(l.chest.isEmpty(), "the chest still holds things");
            b.same(b.network(l.computer).count(b.key("minecraft:cobblestone")), 64, "cobblestone stored");
            b.same(b.network(l.computer).count(b.key("minecraft:dirt")), 5, "dirt stored");
        });
    }

    private static void importStoresUnknownItems(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        ResKey gone = new ResKey(ResKey.Kind.ITEM, "removedmod:ghost", "");
        l.chest.setItem(3, UnknownItem.of(gone).copyWithCount(12));
        fit(b, l.plate, card("item_card", mode(Mode.IMPORT), "stack_module", "stack_module", "stack_module"));
        h.succeedWhen(() -> {
            b.check(l.chest.isEmpty(), "the chest still holds things");
            b.same(b.network(l.computer).count(gone), 12, "unknown items stored");
        });
    }

    private static void exportFillsChest(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        ResKey stone = b.key("minecraft:stone");
        fit(b, l.plate, card("item_card", mode(Mode.EXPORT).withFilter(List.of(stone)), "stack_module", "stack_module", "stack_module"));
        h.runAfterDelay(5, () -> {
            b.network(l.computer).insert(null, 0, stone, 100, true);
            b.network(l.computer).insert(null, 0, b.key("minecraft:dirt"), 10, true);
        });
        h.succeedWhen(() -> {
            b.same(held(l.chest, Items.STONE), 100, "stone in the chest");
            b.same(held(l.chest, Items.DIRT), 0, "dirt in the chest");
        });
    }

    /** A card is heard to go into its slot and out of it. */
    private static void cardsClickIntoPlates(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        ResKey stone = b.key("minecraft:stone");
        List<Long> seats = new ArrayList<>();
        var seat = b.listen(Sounds.SEAT, b.player.blockPosition(), seats);
        PlateMenu menu = new PlateMenu(1, b.player.getInventory(), l.plate);
        menu.setCarried(card("item_card", mode(Mode.EXPORT).withFilter(List.of(stone))));
        menu.clicked(0, 0, ClickType.PICKUP, b.player);
        b.check(!l.plate.card(0).isEmpty() && seats.size() == 1, "no click as the card went in");
        menu.clicked(0, 0, ClickType.PICKUP, b.player);
        b.check(l.plate.card(0).isEmpty() && seats.size() == 2, "no click as the card came out");
        menu.clicked(0, 0, ClickType.PICKUP, b.player);
        h.runAfterDelay(5, () -> b.network(l.computer).insert(null, 0, stone, 1_000, true));
        h.runAfterDelay(100, () -> {
            Sounds.HEARD.remove(seat);
            b.check(held(l.chest, Items.STONE) > 0, "nothing moved");
            h.succeed();
        });
    }

    private static void fullTargetKeepsItems(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        for (int i = 0; i < l.chest.getContainerSize(); i++) l.chest.setItem(i, new ItemStack(Items.DIRT, 64));
        fit(b, l.plate, card("item_card", mode(Mode.EXPORT)));
        h.runAfterDelay(5, () -> b.network(l.computer).insert(null, 0, b.key("minecraft:stone"), 40, true));
        h.runAfterDelay(100, () -> {
            b.same(b.network(l.computer).count(b.key("minecraft:stone")), 40, "stone left");
            b.same(held(l.chest, Items.DIRT), 64 * 27, "dirt");
            h.succeed();
        });
    }

    private static void stockKeepsAmount(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        ResKey stone = b.key("minecraft:stone");
        fit(b, l.plate, card("item_card", mode(Mode.STOCK).withFilter(List.of(stone)).withAmount(10), "stack_module", "stack_module"));
        h.runAfterDelay(5, () -> b.network(l.computer).insert(null, 0, stone, 100, true));
        h.runAfterDelay(60, () -> {
            b.same(held(l.chest, Items.STONE), 10, "stocked");
            b.same(b.network(l.computer).count(stone), 90, "left in storage");
            l.chest.setItem(5, new ItemStack(Items.STONE, 30));
        });
        h.runAfterDelay(180, () -> {
            b.same(held(l.chest, Items.STONE), 10, "after too much was added");
            b.same(b.network(l.computer).count(stone), 120, "taken back");
            h.succeed();
        });
    }

    private static void storeCardShowsChestInTerminal(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        ResKey stone = b.key("minecraft:stone"), gold = b.key("minecraft:gold_ingot");
        l.chest.setItem(0, new ItemStack(Items.STONE, 12));
        fit(b, l.plate, card("item_card", mode(Mode.STORE)));
        h.runAfterDelay(20, () -> {
            b.same(b.network(l.computer).count(stone), 12, "stone shown");
            // A change from outside has to show up too.
            l.chest.setItem(1, new ItemStack(Items.GOLD_INGOT, 3));
        });
        h.runAfterDelay(90, () -> {
            Network n = b.network(l.computer);
            b.same(n.count(gold), 3, "gold shown after it was added by hand");
            b.same(n.extract(l.computer, 0, stone, 5, true), 5, "taken out of the chest");
            b.same(held(l.chest, Items.STONE), 7, "stone left in the chest");
            b.same(n.count(stone), 7, "stone shown afterwards");
            put(h, B, Blocks.AIR);
        });
        h.runAfterDelay(110, () -> {
            b.same(b.network(l.computer).count(gold), 0, "gold shown after the chest was broken");
            h.succeed();
        });
    }

    /** A chest that a Store card mounts, fed by an Export card and emptied by an Import card, must neither lose nor invent items. */
    private static void storeMountFedAndEmptiedLosesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        ResKey stone = b.key("minecraft:stone");
        List<ResKey> only = List.of(stone);
        fit(b, l.plate, card("item_card", mode(Mode.STORE)));
        fit(b, l.plate, card("item_card", mode(Mode.EXPORT).withFilter(only).withAmount(64)));
        fit(b, l.plate, card("item_card", mode(Mode.IMPORT).withFilter(only)));
        // The test runs longer than one full buffer keeps the computer going.
        h.onEachTick(() -> b.energy(A));
        h.runAfterDelay(5, () -> b.same(b.network(l.computer).insert(null, 0, stone, 500, true), 500, "stone stored"));
        h.runAfterDelay(250, () -> {
            // Stop the churn, then give the Store card time to report what the chest holds.
            l.plate.cards().setItem(1, ItemStack.EMPTY);
            l.plate.cards().setItem(2, ItemStack.EMPTY);
        });
        h.runAfterDelay(450, () -> {
            Network n = b.network(l.computer);
            b.same(n.count(stone), 500, "stone the network counts");
            b.same(n.extract(null, 0, stone, 1_000, true), 500, "stone taken out of the network");
            b.same(held(l.chest, Items.STONE), 0, "stone left in the chest");
            b.same(n.count(stone), 0, "stone counted afterwards");
            h.succeed();
        });
    }

    /** What a removed mod left in a tray is not dropped as empty stacks, and goes on to storage as the key that it is. */
    private static void removedModItemsStayInTray(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        ResKey ghost = new ResKey(ResKey.Kind.ITEM, "removedmod:ghost", ""), stone = b.key("minecraft:stone");
        h.onEachTick(() -> b.energy(A));
        fit(b, l.plate, card("machine_card", mode(Mode.IMPORT).withMaker("Smelters")));
        h.runAfterDelay(5, () -> {
            var intake = l.plate.intake();
            b.check(intake != null, "no intake");
            b.same(intake.insert(ghost, 5, true), 5, "unknown items taken");
            b.same(intake.insert(stone, 3, true), 3, "stone taken");
            List<ItemStack> dropped = l.plate.drops(true);
            b.check(dropped.stream().noneMatch(ItemStack::isEmpty), "an empty stack was dropped: " + dropped);
            b.same(dropped.stream().filter(s -> s.is(Items.STONE)).mapToInt(ItemStack::getCount).sum(), 3, "stone dropped");
        });
        h.runAfterDelay(60, () -> {
            b.same(b.network(l.computer).count(ghost), 5, "unknown items kept");
            h.succeed();
        });
    }

    /** A card keeps the reason for its last run that moved nothing, and the hover text of the plate says it. */
    private static void cardsSayWhyTheyMovedNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        h.onEachTick(() -> b.energy(A));
        ResKey stone = b.key("minecraft:stone");
        for (int i = 0; i < l.chest.getContainerSize(); i++) l.chest.setItem(i, new ItemStack(Items.DIRT, 64));
        fit(b, l.plate, card("item_card", mode(Mode.EXPORT).withFilter(List.of(stone))));
        h.runAfterDelay(5, () -> b.same(b.network(l.computer).insert(null, 0, stone, 10, true), 10, "stone stored"));
        h.runAfterDelay(60, () -> {
            b.check(l.plate.why(0) == Why.TARGET_FULL, "a full chest was put down as " + l.plate.why(0));
            b.check(l.plate.summary().toString().contains(Why.TARGET_FULL.key()), "the hover text does not say it: " + l.plate.summary());
            l.chest.clearContent();
        });
        h.runAfterDelay(300, () -> {
            b.same(held(l.chest, Items.STONE), 10, "stone given");
            b.check(l.plate.why(0) == Why.NOTHING, "an empty store was put down as " + l.plate.why(0));
            l.plate.cards().setItem(0, ItemStack.EMPTY);
            l.chest.setItem(0, new ItemStack(Items.STONE, 4));
            fit(b, l.plate, card("item_card", mode(Mode.IMPORT).withFilter(List.of(b.key("minecraft:gold_ingot")))));
        });
        h.runAfterDelay(500, () -> {
            b.check(l.plate.why(0) == Why.FILTER, "a filter that matched nothing was put down as " + l.plate.why(0));
            h.succeed();
        });
    }

    /** A pipe at the face of an access card takes and puts through the network, within the filter, and nothing is lost. */
    private static void accessCardServesPipes(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        h.onEachTick(() -> b.energy(A));
        ResKey stone = b.key("minecraft:stone"), dirt = b.key("minecraft:dirt");
        fit(b, l.plate, card("item_card", mode(Mode.ACCESS).withFilter(List.of(stone)), "stack_module", "stack_module"));
        h.runAfterDelay(5, () -> {
            b.same(b.network(l.computer).insert(null, 0, stone, 100, true), 100, "stone stored");
            b.same(b.network(l.computer).insert(null, 0, dirt, 50, true), 50, "dirt stored");
        });
        h.runAfterDelay(20, () -> {
            var pipe = Platform.GET.neighbour(h.getLevel(), l.plate.cable.getBlockPos(), l.plate.direction()).items();
            b.check(pipe != null, "no inventory at the face of the plate");
            // An item handler on this line shows no more than a stack in a slot, since other mods take a slot to fit in one.
            b.same(pipe.count(stone), 64, "stone on offer");
            b.same(pipe.count(dirt), 0, "dirt on offer past the filter");
            b.same(pipe.extract(stone, 3, false), 3, "stone that could be taken");
            b.same(b.network(l.computer).count(stone), 100, "stone after only asking");
            b.same(pipe.extract(stone, 3, true), 3, "stone taken");
            b.same(b.network(l.computer).count(stone), 97, "stone left");
            b.same(pipe.extract(dirt, 1, true), 0, "dirt taken past the filter");
            b.same(pipe.insert(stone, 2, true), 2, "stone put back");
            b.same(pipe.insert(dirt, 2, true), 0, "dirt put in past the filter");
            b.same(b.network(l.computer).count(stone), 99, "stone at the end");
            b.same(b.network(l.computer).count(dirt), 50, "dirt at the end");
            l.plate.cards().setItem(0, ItemStack.EMPTY);
            b.same(pipe.extract(stone, 1, true), 0, "stone taken after the card left");
            h.succeed();
        });
    }

    private static void senseGivesRedstone(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        fit(b, l.plate, card("item_card", mode(Mode.SENSE).withFilter(List.of(b.key("minecraft:stone"))).withAmount(5)));
        l.chest.setItem(0, new ItemStack(Items.STONE, 2));
        h.runAfterDelay(20, () -> {
            b.check(!h.getLevel().hasNeighborSignal(h.absolutePos(B)), "a signal with only 2 items");
            l.chest.setItem(1, new ItemStack(Items.STONE, 10));
        });
        h.runAfterDelay(80, () -> {
            b.check(h.getLevel().hasNeighborSignal(h.absolutePos(B)), "no signal with 12 items");
            l.chest.clearContent();
        });
        h.runAfterDelay(150, () -> {
            b.check(!h.getLevel().hasNeighborSignal(h.absolutePos(B)), "the signal stayed");
            h.succeed();
        });
    }

    private static void redstoneStopsCard(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        put(h, B.east(), Blocks.REDSTONE_BLOCK);
        fit(b, l.plate, card("item_card", mode(Mode.IMPORT).withRedstone(CardSettings.Redstone.STOPS), "stack_module", "stack_module", "stack_module"));
        l.chest.setItem(0, new ItemStack(Items.STONE, 64));
        h.runAfterDelay(100, () -> {
            b.same(held(l.chest, Items.STONE), 64, "it moved while the signal was on");
            put(h, B.east(), Blocks.AIR);
        });
        h.runAfterDelay(200, () -> {
            b.same(held(l.chest, Items.STONE), 0, "it did not start when the signal went off");
            h.succeed();
        });
    }

    private static void redstoneChannelSettles(GameTestHelper h) {
        Bench b = new Bench(h);
        Pair p = pair(b);
        fit(b, p.out, card("redstone_card", mode(Mode.IMPORT).withAmount(7)));
        fit(b, p.in, card("redstone_card", mode(Mode.EXPORT).withAmount(7)));
        // The same plate also listens to the channel it sends on, which must not hold itself on.
        fit(b, p.out, card("redstone_card", mode(Mode.EXPORT).withAmount(7)));
        h.runAfterDelay(20, () -> {
            b.check(!h.getLevel().hasNeighborSignal(h.absolutePos(B)), "a signal from nothing");
            put(h, A.east(), Blocks.REDSTONE_BLOCK);
            put(h, A.relative(Direction.SOUTH).east(), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(80, () -> {
            b.check(h.getLevel().hasNeighborSignal(h.absolutePos(B)), "the signal did not arrive");
            put(h, A.east(), Blocks.AIR);
            put(h, A.relative(Direction.SOUTH).east(), Blocks.AIR);
        });
        h.runAfterDelay(200, () -> {
            b.check(!h.getLevel().hasNeighborSignal(h.absolutePos(B)), "the signal stayed on");
            b.same(p.out.signal(), 0, "the sender holds itself on");
            h.succeed();
        });
    }

    private static void directMoveSkipsStorage(GameTestHelper h) {
        Bench b = new Bench(h);
        Pair p = pair(b);
        p.from.setItem(0, new ItemStack(Items.STONE, 20));
        p.from.setItem(1, new ItemStack(Items.DIRT, 8));
        fit(b, p.out, card("item_card", mode(Mode.IMPORT).withVlan(2), "stack_module", "stack_module", "stack_module"));
        fit(b, p.in, card("item_card", mode(Mode.EXPORT).withVlan(2).withFilter(List.of(b.key("minecraft:stone"))), "stack_module", "stack_module", "stack_module"));
        h.runAfterDelay(200, () -> {
            b.same(held(p.to, Items.STONE), 20, "stone arrived");
            b.same(held(p.from, Items.STONE), 0, "stone left behind");
            b.same(held(p.from, Items.DIRT), 8, "dirt has nowhere to go");
            h.succeed();
        });
    }

    private static void fluidCardMovesWater(GameTestHelper h) {
        Bench b = new Bench(h);
        h.setBlock(A, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        put(h, B, Blocks.CAULDRON);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY);
        fit(b, plate(b, A, Direction.SOUTH), card("fluid_card", mode(Mode.IMPORT).withFilter(List.of(water)), "stack_module"));
        fit(b, plate(b, B, Direction.NORTH), card("fluid_card", mode(Mode.EXPORT)));
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.WATER_CAULDRON, B);
            h.assertBlockPresent(Blocks.CAULDRON, A);
        });
    }

    // ------------------------------------------------------------------ crafting
    static ItemStack stick(Bench b, String result, int count, boolean fabricated, String maker, List<ResAmount> extras, Object... in) {
        List<Ingredient> inputs = new ArrayList<>();
        for (int i = 0; i < in.length; i += 2) inputs.add(new Ingredient(List.of(b.key((String) in[i])), (int) in[i + 1]));
        return RecipeStick.write(new Recipe(result, new ResAmount(b.key(result), count), inputs, extras, maker, fabricated));
    }

    static Job start(Bench b, Network n, ResKey want, long amount) {
        Plan plan = b.networks().craft().plan(n, want, amount).join();
        Job job = b.networks().craft().start(n, plan);
        b.check(job != null, "the job did not start, missing " + plan.missing());
        return job;
    }

    private static void cardInCreativeIsNotCopied(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, Bench.stack("item_card", 1));
        BlockPos at = l.plate.cable.getBlockPos();
        b.player.setPos(Vec3.atCenterOf(at));
        // The plate covers the side of the cable block that meets the chest.
        l.plate.use(b.player, b.player.getMainHandItem(), new BlockHitResult(Vec3.atCenterOf(at), l.plate.direction(), at, false));
        b.check(!l.plate.card(0).isEmpty(), "the card did not go in");
        b.check(b.player.getMainHandItem().isEmpty(), "the card is in the hand and in the plate");
        h.succeed();
    }

    /** What a client sends to the screen of a card. */
    private static void act(Bench b, int action, java.util.function.Consumer<net.minecraft.network.RegistryFriendlyByteBuf> extra) {
        Packets.receive(new Packets.ToServer("menu", Packets.pack(b.h.getLevel().registryAccess(), buf -> {
            buf.writeVarInt(b.player.containerMenu.containerId);
            buf.writeVarInt(action);
            extra.accept(buf);
        })), b.player);
    }

    private static void cardInHandIsSetUp(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack held = Bench.stack("item_card", 3);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, held);
        b.player.containerMenu = new PlateMenu(1, b.player.getInventory(), InteractionHand.MAIN_HAND);
        act(b, PlateMenu.MODE, buf -> buf.writeVarInt(Mode.EXPORT.ordinal()));
        act(b, PlateMenu.PRIORITY, buf -> buf.writeInt(7));
        act(b, PlateMenu.VLAN, buf -> buf.writeVarInt(5));
        CardSettings s = CardItem.settings(held);
        b.check(s.mode() == Mode.EXPORT && s.priority() == 7 && s.vlan() == 5, "the settings are " + s);
        b.same(held.getCount(), 3, "cards");
        // With another thing in the hand the screen must not write to it, or to the card that was put away.
        b.player.setItemInHand(InteractionHand.MAIN_HAND, Bench.stack("fluid_card", 1));
        b.check(!b.player.containerMenu.stillValid(b.player), "the screen stays open without its card");
        b.player.containerMenu = b.player.inventoryMenu;
        h.succeed();
    }

    private static void wireCardKeepsToItsWire(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos chest = new BlockPos(10, 1, 14), left = new BlockPos(10, 1, 8), right = new BlockPos(15, 1, 8);
        put(h, chest, Blocks.CHEST);
        Computer one = b.computer(left, "ssd"), two = b.computer(right, "ssd");
        h.runAfterDelay(5, () -> {
            b.network(one).insert(null, 0, b.key("minecraft:stone"), 30, true);
            b.network(two).insert(null, 0, b.key("minecraft:dirt"), 30, true);
            b.fine(b.cable(left, Direction.SOUTH, chest, Direction.NORTH));
            b.fine(b.cable(right, Direction.SOUTH, chest, Direction.NORTH));
            PortPlate plate = plate(b, chest, Direction.NORTH);
            int port = b.networks().graph().runAt(plate.device().id(), 0) == b.networks().graph().runsOf(one.id()).iterator().next().id() ? 0 : 1;
            plate.cards().setItem((1 + port) * PortPlate.CARDS, card("item_card", mode(Mode.EXPORT), "stack_module", "stack_module"));
        });
        h.runAfterDelay(80, () -> {
            b.same(held(chest(h, chest), Items.STONE), 30, "stone from the first cable");
            b.same(held(chest(h, chest), Items.DIRT), 0, "dirt from the other cable");
            // A card of the whole plate uses both.
            fit(b, plate(b, chest, Direction.NORTH), card("item_card", mode(Mode.EXPORT), "stack_module", "stack_module"));
        });
        h.runAfterDelay(150, () -> {
            b.same(held(chest(h, chest), Items.DIRT), 30, "dirt once a card uses every cable");
            h.succeed();
        });
    }

    private static void channelsKeepApart(GameTestHelper h) {
        Bench b = new Bench(h);
        Pair p = pair(b);
        p.from.setItem(0, new ItemStack(Items.STONE, 20));
        fit(b, p.out, card("item_card", mode(Mode.IMPORT).withVlan(2), "stack_module", "stack_module", "stack_module"));
        fit(b, p.in, card("item_card", mode(Mode.EXPORT).withVlan(3), "stack_module", "stack_module", "stack_module"));
        h.runAfterDelay(80, () -> {
            b.same(held(p.to, Items.STONE), 0, "stone that crossed to another channel");
            CardItem.set(p.in.card(0), mode(Mode.EXPORT).withVlan(2));
            p.in.cards().setChanged();
        });
        h.succeedWhen(() -> b.same(held(p.to, Items.STONE), 20, "stone on the same channel"));
    }

    private static void filesOnDrivesAreCrafted(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        BlockPos at = new BlockPos(9, 1, 10);
        l.computer.setItem(Computer.PCIE, Bench.stack("nic", 1));
        b.machine("fabricator", at, Direction.NORTH);
        b.fine(b.cable(A, Direction.EAST, at, Direction.WEST));
        // With no filter it moves everything the network has.
        fit(b, l.plate, card("item_card", mode(Mode.EXPORT).withFilter(List.of(b.key("minecraft:stick"))).withDeny(true), "stack_module"));
        h.runAfterDelay(5, () -> {
            Network n = b.network(l.computer);
            var registries = h.getLevel().registryAccess();
            b.check(RecipeFiles.save(n, registries, stick(b, "minecraft:stick", 1, true, "", List.of(), "minecraft:oak_planks", 2)), "the file was not saved");
            b.check(RecipeFiles.save(n, registries, stick(b, "minecraft:stick", 4, true, "", List.of(), "minecraft:oak_planks", 2)), "the second file was not saved");
            b.same(RecipeFiles.of(n).size(), 1, "files after saving the same name twice");
            b.same(RecipeFiles.of(n).getFirst().recipe().result().amount(), 4, "sticks made by the file that is left");
        });
        h.runAfterDelay(60, () -> {
            Network n = b.network(l.computer);
            b.check(l.chest.isEmpty(), "a card moved the recipe file");
            b.same(RecipeFiles.of(n).size(), 1, "files on the drives");
            l.plate.takeLast();
            n.insert(null, 0, b.key("minecraft:oak_planks"), 2, true);
            start(b, n, b.key("minecraft:stick"), 4);
        });
        h.succeedWhen(() -> {
            b.check(h.getTick() > 62, "too early");
            b.same(b.network(l.computer).count(b.key("minecraft:stick")), 4, "sticks");
        });
    }

    private static void machineReadsFilesOfItsGroup(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        put(h, B, Blocks.FURNACE);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        fit(b, plate(b, B, Direction.NORTH), card("machine_card", mode(Mode.IMPORT).withMaker("Smelters")));
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            var registries = h.getLevel().registryAccess();
            RecipeFiles.save(n, registries, stick(b, "minecraft:iron_ingot", 1, false, "smelters", List.of(), "minecraft:raw_iron", 1));
            RecipeFiles.save(n, registries, stick(b, "minecraft:gravel", 1, false, "crushers", List.of(), "minecraft:cobblestone", 1));
            n.insert(null, 0, b.key("minecraft:raw_iron"), 2, true);
            n.insert(null, 0, b.key("minecraft:cobblestone"), 2, true);
        });
        h.runAfterDelay(30, () -> {
            Network n = b.network(c);
            start(b, n, b.key("minecraft:iron_ingot"), 2);
            b.check(!b.networks().craft().plan(n, b.key("minecraft:gravel"), 1).join().missing().isEmpty(), "it takes the files of another group");
        });
        h.runAfterDelay(50, () -> {
            b.same(held(chest(h, B), Items.RAW_IRON), 2, "iron in the furnace");
            h.succeed();
        });
    }

    private static void fabricatorKeepsBuckets(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        b.machine("fabricator", B, Direction.NORTH);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            var registries = h.getLevel().registryAccess();
            RecipeFiles.install(n, registries, stick(b, "minecraft:cake", 1, true, "", List.of(), "minecraft:milk_bucket", 3, "minecraft:sugar", 2, "minecraft:egg", 1, "minecraft:wheat", 3));
            RecipeFiles.install(n, registries, stick(b, "minecraft:sugar", 3, true, "", List.of(new ResAmount(b.key("minecraft:glass_bottle"), 1)), "minecraft:honey_bottle", 1));
            for (String[] s : new String[][] {{"milk_bucket", "3"}, {"egg", "1"}, {"wheat", "3"}, {"honey_bottle", "1"}}) {
                n.insert(null, 0, b.key("minecraft:" + s[0]), Integer.parseInt(s[1]), true);
            }
            start(b, n, b.key("minecraft:cake"), 1);
        });
        h.succeedWhen(() -> {
            Network n = b.network(c);
            b.same(n.count(b.key("minecraft:cake")), 1, "cakes");
            b.same(n.count(b.key("minecraft:bucket")), 3, "buckets");
            b.same(n.count(b.key("minecraft:glass_bottle")), 1, "bottles");
            b.same(n.count(b.key("minecraft:sugar")), 1, "sugar left over");
        });
    }

    /** A computer and a furnace with a machine card that smelts raw iron. */
    private static Line furnace(Bench b) {
        Computer c = b.computer(A, "ssd");
        put(b.h, B, Blocks.FURNACE);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        PortPlate plate = plate(b, B, Direction.NORTH);
        ItemStack card = card("machine_card", mode(Mode.IMPORT));
        CardItem.setSticks(card, List.of(stick(b, "minecraft:iron_ingot", 1, false, "Furnace", List.of(), "minecraft:raw_iron", 1)));
        fit(b, plate, card);
        return new Line(c, plate, chest(b.h, B));
    }

    private static void machineCardSmelts(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = furnace(b);
        l.chest.setItem(1, new ItemStack(Items.COAL, 2));
        // Two ingots take longer to smelt than one full buffer runs the computer.
        h.onEachTick(() -> b.energy(A));
        h.runAfterDelay(5, () -> {
            Network n = b.network(l.computer);
            n.insert(null, 0, b.key("minecraft:raw_iron"), 2, true);
            start(b, n, b.key("minecraft:iron_ingot"), 2);
        });
        h.succeedWhen(() -> {
            Network n = b.network(l.computer);
            b.same(n.count(b.key("minecraft:iron_ingot")), 2, "ingots");
            b.check(n.jobs().jobs().isEmpty(), "the job is still running");
        });
    }

    private static void setUp(Line l, java.util.function.UnaryOperator<MachineSetup> change) {
        CardSettings s = CardItem.settings(l.plate.card(0));
        CardItem.set(l.plate.card(0), s.withMachine(change.apply(s.machine())));
        l.plate.cards().setChanged();
    }
    private static MachineSetup sides(MachineSetup m, java.util.Map<Direction, MachineSetup.Use> uses) {
        return new MachineSetup(java.util.Arrays.stream(Direction.values()).map(d -> uses.getOrDefault(d, MachineSetup.Use.OFF)).toList(), m.push(), m.pull(), m.blocking());
    }
    private static void order(Bench b, Line l, int count) {
        Network n = b.network(l.computer);
        n.insert(null, 0, b.key("minecraft:raw_iron"), count, true);
        start(b, n, b.key("minecraft:iron_ingot"), count);
    }

    /** A furnace takes ore at the top and only fuel at its sides. */
    private static void machineCardUsesColouredSides(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = furnace(b);
        h.onEachTick(() -> b.energy(A));
        setUp(l, m -> sides(m, java.util.Map.of(Direction.EAST, MachineSetup.Use.IN, Direction.DOWN, MachineSetup.Use.OUT)));
        h.runAfterDelay(5, () -> order(b, l, 2));
        h.runAfterDelay(40, () -> {
            b.same(held(l.chest, Items.RAW_IRON), 0, "iron that went in at a side for fuel");
            setUp(l, m -> sides(m, java.util.Map.of(Direction.EAST, MachineSetup.Use.IN, Direction.UP, MachineSetup.Use.IN)));
        });
        h.runAfterDelay(80, () -> {
            b.same(held(l.chest, Items.RAW_IRON), 2, "iron after the top was made blue");
            l.chest.setItem(2, new ItemStack(Items.IRON_INGOT, 2));
        });
        h.runAfterDelay(110, () -> {
            b.same(held(l.chest, Items.IRON_INGOT), 2, "ingots left in a machine without an orange side");
            h.succeed();
        });
    }

    /** A hopper that points at the plate stands for a machine that pushes its results out. */
    private static void machineCardTakesWhatIsPushed(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.setBlock(B, Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING, Direction.NORTH));
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        PortPlate plate = plate(b, B, Direction.NORTH);
        h.onEachTick(() -> b.energy(A));
        chest(h, B).setItem(0, new ItemStack(Items.IRON_INGOT, 2));
        h.runAfterDelay(30, () -> {
            b.same(held(chest(h, B), Items.IRON_INGOT), 2, "ingots pushed into a plate without a machine card");
            ItemStack card = card("machine_card", CardSettings.DEFAULT.withMachine(MachineSetup.DEFAULT.withPull(MachineSetup.Pull.NEVER)));
            CardItem.setSticks(card, List.of(stick(b, "minecraft:iron_ingot", 1, false, "Furnace", List.of(), "minecraft:raw_iron", 1)));
            fit(b, plate, card);
            chest(h, B).setItem(1, new ItemStack(Items.STICK, 1));
        });
        h.succeedWhen(() -> {
            Network n = b.network(c);
            b.same(n.count(b.key("minecraft:iron_ingot")), 2, "ingots in storage");
            b.same(n.count(b.key("minecraft:stick")), 1, "by-products in storage");
            b.check(chest(h, B).isEmpty(), "the machine still holds something");
        });
    }

    /** An 8-core computer with one job has far more CPU than the job needs, and the job gets the rest of it. */
    private static void spareCpuSpeedsUpJobs(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = furnace(b);
        h.onEachTick(() -> b.energy(A));
        h.runAfterDelay(5, () -> order(b, l, 64));
        h.runAfterDelay(30, () -> {
            Network n = b.network(l.computer);
            b.check(!n.jobs().jobs().isEmpty(), "the job is over already");
            b.check(n.craftOperations() > 100, "a job with spare CPU gets only " + n.craftOperations() + " operations a tick");
            h.succeed();
        });
    }

    private static void machineCardWaitsForResults(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = furnace(b);
        h.onEachTick(() -> b.energy(A));
        setUp(l, m -> m.withBlocking(MachineSetup.Blocking.RESULTS));
        h.runAfterDelay(5, () -> order(b, l, 3));
        h.runAfterDelay(50, () -> {
            b.same(held(l.chest, Items.RAW_IRON), 1, "iron in the furnace");
            // As if the set had gone into the works of the machine, where an empty slot says nothing.
            l.chest.setItem(0, ItemStack.EMPTY);
        });
        h.runAfterDelay(90, () -> {
            b.same(held(l.chest, Items.RAW_IRON), 0, "iron sent before the results came back");
            l.chest.setItem(2, new ItemStack(Items.IRON_INGOT));
        });
        h.runAfterDelay(130, () -> {
            b.same(held(l.chest, Items.RAW_IRON), 1, "iron sent after the results came back");
            h.succeed();
        });
    }

    private static void machineCardSendsOnPulse(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = furnace(b);
        h.onEachTick(() -> b.energy(A));
        setUp(l, m -> m.withBlocking(MachineSetup.Blocking.PULSE));
        BlockPos lever = B.south();
        h.runAfterDelay(5, () -> order(b, l, 3));
        h.runAfterDelay(40, () -> {
            b.same(held(l.chest, Items.RAW_IRON), 0, "iron sent without a pulse");
            put(h, lever.east(), Blocks.REDSTONE_BLOCK);
            put(h, B.east(), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(80, () -> {
            b.same(held(l.chest, Items.RAW_IRON), 1, "iron after one pulse");
            put(h, B.east(), Blocks.AIR);
        });
        h.runAfterDelay(100, () -> put(h, B.east(), Blocks.REDSTONE_BLOCK));
        h.runAfterDelay(140, () -> {
            b.same(held(l.chest, Items.RAW_IRON), 2, "iron after two pulses");
            h.succeed();
        });
    }

    private static void machineCardEmptiesMachine(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = furnace(b);
        h.onEachTick(() -> b.energy(A));
        l.chest.setItem(2, new ItemStack(Items.IRON_INGOT, 5));
        h.runAfterDelay(60, () -> {
            b.same(held(l.chest, Items.IRON_INGOT), 5, "ingots a card left alone without a job");
            setUp(l, m -> m.withPull(MachineSetup.Pull.ALWAYS));
        });
        h.succeedWhen(() -> {
            b.check(h.getTick() > 60, "too soon");
            b.same(b.network(l.computer).count(b.key("minecraft:iron_ingot")), 5, "ingots in storage");
        });
    }

    private static void oldBlockingCardStillBlocks(GameTestHelper h) {
        Bench b = new Bench(h);
        var old = new net.minecraft.nbt.CompoundTag();
        old.putString("mode", "IMPORT");
        old.putBoolean("blocking", true);
        CardSettings read = CardSettings.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, old).getOrThrow();
        b.check(read.machine().blocking() == MachineSetup.Blocking.INGREDIENTS, "an old card reads as " + read);
        var saved = CardSettings.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, read).getOrThrow();
        b.check(CardSettings.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow().equals(read), "it changes when saved: " + saved);
        h.succeed();
    }

    private static void fullMachineWaits(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = furnace(b);
        l.chest.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        h.runAfterDelay(5, () -> {
            Network n = b.network(l.computer);
            n.insert(null, 0, b.key("minecraft:raw_iron"), 2, true);
            start(b, n, b.key("minecraft:iron_ingot"), 2);
        });
        h.runAfterDelay(60, () -> {
            Job job = b.network(l.computer).jobs().jobs().getFirst();
            b.check(job.status(Job.Shortage.NONE).reason() == Job.Reason.WAITING_FOR_MACHINE, "status " + job.status(Job.Shortage.NONE));
            b.same(job.held().get(b.key("minecraft:raw_iron")), 2, "iron kept by the job");
            b.same(held(l.chest, Items.RAW_IRON), 0, "iron in the furnace");
            l.chest.setItem(0, ItemStack.EMPTY);
        });
        h.runAfterDelay(100, () -> {
            b.same(held(l.chest, Items.RAW_IRON), 2, "iron went in once there was room");
            h.succeed();
        });
    }

    private static void jobSurvivesRestart(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = furnace(b);
        l.chest.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        h.runAfterDelay(5, () -> {
            Network n = b.network(l.computer);
            n.insert(null, 0, b.key("minecraft:raw_iron"), 2, true);
            start(b, n, b.key("minecraft:iron_ingot"), 2);
        });
        h.runAfterDelay(20, () -> {
            var server = h.getLevel().getServer();
            var overworld = server.overworld();
            Job.Saved before = b.network(l.computer).jobs().jobs().getFirst().save();
            overworld.getDataStorage().save();
            dev.siliconics.platform.Platform.GET.waitForSaves();
            var folder = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(overworld.dimension(), server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).resolve("data");
            var files = new net.minecraft.world.level.storage.DimensionDataStorage(folder.toFile(), server.getFixerUpper(), h.getLevel().registryAccess());
            var jobs = Networks.saved(files).jobs(l.computer.id()).jobs();
            b.same(jobs.size(), 1, "jobs after a restart");
            b.check(jobs.getFirst().save().equals(before), "the job changed: " + jobs.getFirst().save());
            h.succeed();
        });
    }

    private static void cancelReturnsItems(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = furnace(b);
        l.chest.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        ResKey raw = b.key("minecraft:raw_iron");
        h.runAfterDelay(5, () -> {
            Network n = b.network(l.computer);
            n.insert(null, 0, raw, 3, true);
            Job job = start(b, n, b.key("minecraft:iron_ingot"), 3);
            b.same(n.count(raw), 0, "iron held by the job");
            b.networks().craft().cancel(n, job);
        });
        h.runAfterDelay(20, () -> {
            Network n = b.network(l.computer);
            b.same(n.count(raw), 3, "iron returned");
            b.check(n.jobs().jobs().isEmpty(), "the job is still there");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ tools
    private static int inInventory(Player p, net.minecraft.world.item.Item item) { return held(p.getInventory(), item); }

    private static void configStickRefusesStacks(GameTestHelper h) {
        Bench b = new Bench(h);
        b.player.setGameMode(GameType.SURVIVAL);
        ItemStack stick = Bench.stack("config_stick", 1);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, stick);
        b.player.setItemInHand(InteractionHand.OFF_HAND, card("item_card", mode(Mode.EXPORT), "stack_module"));
        b.player.setShiftKeyDown(true);
        stick.use(h.getLevel(), b.player, InteractionHand.MAIN_HAND);
        b.player.setShiftKeyDown(false);
        b.player.getInventory().add(Bench.stack("stack_module", 1));
        b.player.setItemInHand(InteractionHand.OFF_HAND, Bench.stack("item_card", 8));
        stick.use(h.getLevel(), b.player, InteractionHand.MAIN_HAND);
        b.check(CardItem.modules(b.player.getOffhandItem()).isEmpty(), "one module is in eight cards");
        b.same(inInventory(b.player, Bench.stack("stack_module", 1).getItem()), 1, "modules left");
        b.player.setItemInHand(InteractionHand.OFF_HAND, Bench.stack("item_card", 1));
        stick.use(h.getLevel(), b.player, InteractionHand.MAIN_HAND);
        b.same(CardItem.modules(b.player.getOffhandItem()).size(), 1, "modules in a single card");
        h.succeed();
    }

    /** Two drives behind one link share what the link can still carry, also when the network is only asked. */
    private static void slowLinkCountsOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        ResKey stone = b.key("minecraft:stone"), dirt = b.key("minecraft:dirt");
        ItemStack[] first = {ItemStack.EMPTY};
        h.runAfterDelay(5, () -> {
            b.same(b.network(l.computer).insert(null, 0, stone, 3, true), 3, "stone stored");
            first[0] = l.computer.getItem(Computer.SATA).copy();
            l.computer.setItem(Computer.SATA, Bench.stack("ssd", 1));
        });
        h.runAfterDelay(15, () -> {
            b.same(b.network(l.computer).insert(null, 0, stone, 500, true), 500, "stone stored on the second drive");
            l.computer.setItem(Computer.SATA + 1, first[0]);
        });
        h.runAfterDelay(25, () -> {
            Network n = b.network(l.computer);
            b.same(n.count(stone), 503, "stone on both drives");
            dev.siliconics.network.NetDevice from = l.plate.device(), to = l.computer;
            n.use(from, dev.siliconics.core.net.NetGraph.ANY, to, dev.siliconics.core.net.NetGraph.ANY, 0, n.allow(from, dev.siliconics.core.net.NetGraph.ANY, to, dev.siliconics.core.net.NetGraph.ANY, 0, 1_000_000) - 5);
            b.same(n.allow(from, dev.siliconics.core.net.NetGraph.ANY, to, dev.siliconics.core.net.NetGraph.ANY, 0, 1_000_000), 5, "items the link can still carry");
            b.same(n.extract(from, 0, stone, 100, false), 5, "items promised");
            b.same(n.extract(from, 0, stone, 100, false), 5, "items promised when asked again");
            b.same(n.extract(from, 0, stone, 100, true), 5, "items taken");
            b.same(n.extract(from, 0, stone, 100, false), 0, "items promised by a full link");
            h.succeed();
        });
    }

    private static void doubleChestCountsOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        c.setItem(8, Bench.stack("nic_10g", 1));
        BlockPos other = B.east();
        h.setBlock(B, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH).setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.RIGHT));
        h.setBlock(other, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH).setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT));
        b.check(net.minecraft.world.level.block.ChestBlock.getConnectedDirection(h.getBlockState(B)) == Direction.EAST, "the halves do not meet");
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.fine(b.cable(A, Direction.WEST, other, Direction.NORTH));
        chest(h, B).setItem(0, new ItemStack(Items.STONE, 10));
        fit(b, plate(b, B, Direction.NORTH), card("item_card", mode(Mode.STORE)));
        fit(b, plate(b, other, Direction.NORTH), card("item_card", mode(Mode.STORE)));
        h.runAfterDelay(60, () -> {
            b.same(b.network(c).count(b.key("minecraft:stone")), 10, "stone counted");
            h.succeed();
        });
    }

    private static void configStickNeedsCards(GameTestHelper h) {
        Bench b = new Bench(h);
        Pair p = pair(b);
        CardSettings settings = mode(Mode.EXPORT).withFilter(List.of(b.key("minecraft:stone"))).withPriority(4);
        fit(b, p.out, card("item_card", settings, "stack_module"));
        fit(b, p.out, card("fluid_card", mode(Mode.IMPORT)));
        b.player.setGameMode(GameType.SURVIVAL);
        ItemStack stick = Bench.stack("config_stick", 1);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, stick);
        ConfigStick.copy(b.player, stick, p.out);
        ConfigStick.paste(b.player, stick, p.in);
        b.check(p.in.card(0).isEmpty() && p.in.card(1).isEmpty(), "cards were made from nothing");
        b.player.getInventory().add(Bench.stack("item_card", 1));
        ConfigStick.paste(b.player, stick, p.in);
        b.check(CardItem.settings(p.in.card(0)).equals(settings), "settings not pasted");
        b.check(CardItem.modules(p.in.card(0)).isEmpty(), "a module was made from nothing");
        b.check(p.in.card(1).isEmpty(), "a fluid card was made from nothing");
        b.same(inInventory(b.player, Bench.stack("item_card", 1).getItem()), 0, "cards left");
        b.player.getInventory().add(Bench.stack("stack_module", 2));
        ConfigStick.paste(b.player, stick, p.in);
        b.same(CardItem.modules(p.in.card(0)).size(), 1, "modules fitted");
        b.same(inInventory(b.player, Bench.stack("stack_module", 1).getItem()), 1, "modules left");
        h.succeed();
    }

    private static void forgedPlateActionRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        fit(b, l.plate, card("item_card", mode(Mode.IMPORT)));
        h.runAfterDelay(5, () -> {
            Bench stranger = new Bench(h);
            stranger.player.setGameMode(GameType.SURVIVAL);
            // Both stand next to the plate, so only rights can refuse them.
            b.player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(l.plate.cable.getBlockPos()));
            stranger.player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(l.plate.cable.getBlockPos()));
            PlateMenu menu = new PlateMenu(1, stranger.player.getInventory(), l.plate);
            stranger.player.containerMenu = menu;
            Packets.receive(new Packets.ToServer("menu", Packets.pack(h.getLevel().registryAccess(), buf -> {
                buf.writeVarInt(1);
                buf.writeVarInt(PlateMenu.MODE);
                buf.writeVarInt(Mode.EXPORT.ordinal());
            })), stranger.player);
            menu.quickMoveStack(stranger.player, 0);
            b.check(CardItem.settings(l.plate.card(0)).mode() == Mode.IMPORT, "a stranger changed the mode");
            b.check(!l.plate.card(0).isEmpty(), "a stranger took the card");
            PlateMenu own = new PlateMenu(2, b.player.getInventory(), l.plate);
            b.player.containerMenu = own;
            Packets.receive(new Packets.ToServer("menu", Packets.pack(h.getLevel().registryAccess(), buf -> {
                buf.writeVarInt(2);
                buf.writeVarInt(PlateMenu.MODE);
                buf.writeVarInt(Mode.EXPORT.ordinal());
            })), b.player);
            b.check(CardItem.settings(l.plate.card(0)).mode() == Mode.EXPORT, "the owner could not change the mode");
            // Test players have no real connection, so an open menu must not try to send to them.
            stranger.player.containerMenu = stranger.player.inventoryMenu;
            b.player.containerMenu = b.player.inventoryMenu;
            h.succeed();
        });
    }

    private static void brokenPlateBlockDropsCards(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        fit(b, l.plate, card("item_card", mode(Mode.STORE)));
        BlockPos at = l.plate.cable.getBlockPos();
        h.runAfterDelay(5, () -> {
            h.getLevel().destroyBlock(at, false);
            var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2)).stream().map(ItemEntity::getItem).toList();
            b.same(dropped.stream().filter(s -> s.getItem() instanceof CardItem).count(), 1, "cards dropped");
            b.same(dropped.stream().filter(s -> s.is(Bench.stack("port_plate", 1).getItem())).count(), 0, "plates that a cable made");
            h.succeed();
        });
    }

    private static void brokenTargetLosesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        fit(b, l.plate, card("item_card", mode(Mode.EXPORT)));
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(5, () -> b.network(l.computer).insert(null, 0, stone, 100, true));
        h.runAfterDelay(30, () -> {
            int moved = held(l.chest, Items.STONE);
            b.check(moved > 0 && moved < 100, "stone moved before the chest broke: " + moved);
            h.setBlock(B, Blocks.AIR);
            h.runAfterDelay(30, () -> {
                b.same(b.network(l.computer).count(stone), 100 - moved, "stone still stored");
                h.succeed();
            });
        });
    }

    private static void unpoweredStorageKeepsChest(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        b.drain(l.computer);
        l.chest.setItem(0, new ItemStack(Items.COBBLESTONE, 8));
        fit(b, l.plate, card("item_card", mode(Mode.IMPORT), "stack_module"));
        h.runAfterDelay(100, () -> {
            b.same(held(l.chest, Items.COBBLESTONE), 8, "moved into storage without power");
            b.energy(A);
            h.runAfterDelay(80, () -> {
                b.same(held(l.chest, Items.COBBLESTONE), 0, "left in the chest with power back");
                b.same(b.network(l.computer).count(b.key("minecraft:cobblestone")), 8, "stored");
                h.succeed();
            });
        });
    }

    /** Another player gets the network, with a computer and a drive of their own on it. Not behind a computer, as that passes nothing on. */
    static void join(Bench owner, NetDevice in, BlockPos at) {
        Computer c = owner.computer(at, "ssd");
        owner.networks().bridge(owner.networks().newRunId(), in, c, 10);
        owner.networks().setAccess(in.id(), Access.ownedBy(owner.player.getUUID()));
    }
    /** Gives the player who placed the rest these rights on that network. */
    static void lock(Bench b, NetDevice in, Right... rights) {
        b.networks().setAccess(in.id(), b.networks().access(in.id()).withPlayer(b.player.getUUID(), java.util.Set.of(rights)));
    }

    /** Whoever may only rewire can connect a plate, but nothing goes through it. */
    private static void cardNeedsRightsOfItsOwner(GameTestHelper h, Mode mode) {
        Bench b = new Bench(h);
        Line l = line(b);
        ResKey stone = b.key("minecraft:cobblestone"), dirt = b.key("minecraft:dirt");
        join(new Bench(h), l.plate.device(), A.east(8));
        h.runAfterDelay(5, () -> {
            b.same(b.network(l.computer).insert(null, 0, stone, 8, true), 8, "cobblestone put in");
            l.chest.setItem(0, new ItemStack(Items.DIRT, 8));
            lock(b, l.computer, Right.VIEW, Right.REWIRE);
            fit(b, l.plate, card("item_card", mode(mode), "stack_module"));
            h.runAfterDelay(60, () -> {
                b.check(l.plate.device().network() == b.network(l.computer), "the plate is not connected");
                b.same(b.network(l.computer).count(stone), 8, "cobblestone stored without the rights");
                b.same(b.network(l.computer).count(dirt), 0, "dirt stored without the rights");
                b.same(held(l.chest, Items.DIRT), 8, "dirt in the chest without the rights");
                if (mode == Mode.STORE) lock(b, l.computer, Right.REWIRE, Right.INSERT, Right.TAKE);
                else lock(b, l.computer, Right.REWIRE, mode == Mode.IMPORT ? Right.INSERT : Right.TAKE);
                h.runAfterDelay(80, () -> {
                    b.same(b.network(l.computer).count(dirt), mode == Mode.EXPORT ? 0 : 8, "dirt stored with the rights");
                    b.same(held(l.chest, Items.COBBLESTONE), mode == Mode.EXPORT ? 8 : 0, "cobblestone in the chest with the rights");
                    h.succeed();
                });
            });
        });
    }

    private static void unloadedPlatePausesSafely(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        h.runAfterDelay(5, () -> {
            b.networks().detach(l.plate.device());
            l.chest.setItem(0, new ItemStack(Items.COBBLESTONE, 8));
            fit(b, l.plate, card("item_card", mode(Mode.IMPORT), "stack_module"));
            h.runAfterDelay(50, () -> {
                b.same(held(l.chest, Items.COBBLESTONE), 8, "moved while the plate was away");
                b.networks().attach(l.plate.cable);
                h.runAfterDelay(80, () -> {
                    b.same(held(l.chest, Items.COBBLESTONE), 0, "left in the chest once loaded");
                    b.same(b.network(l.computer).count(b.key("minecraft:cobblestone")), 8, "stored");
                    h.succeed();
                });
            });
        });
    }

    private static void filterModulesWidenAndLoosen(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
        worn.setDamageValue(7);
        ResKey pickaxe = b.key("minecraft:iron_pickaxe"), used = b.key(worn), stone = b.key("minecraft:stone");
        CardSettings loose = mode(Mode.EXPORT).withFilter(List.of(pickaxe)).withKindOnly(true);
        b.check(!CardItem.passes(card("item_card", loose), used), "damage was ignored without a fuzzy module");
        b.check(CardItem.passes(card("item_card", loose, "fuzzy_module"), used), "a fuzzy module did not ignore damage");

        List<ResKey> ten = new ArrayList<>();
        for (String name : List.of("dirt", "sand", "gravel", "clay", "oak_log", "coal", "flint", "bone", "egg")) ten.add(b.key("minecraft:" + name));
        ten.add(stone);
        CardSettings many = mode(Mode.EXPORT).withFilter(ten);
        b.check(!CardItem.passes(card("item_card", many), stone), "a tenth sample was read without a module");
        b.check(CardItem.passes(card("item_card", many, "extra_filter_module"), stone), "an extra filter module did not add samples");
        h.succeed();
    }

    // ------------------------------------------------------------------ power
    /** AE2's buses move 1, 8, 32, 64 or 96 things in a run, by how many acceleration cards they have, and run every 5 ticks at best. */
    private static void itemCardsMoveAsFastAsAe2(GameTestHelper h) {
        Bench b = new Bench(h);
        long[] steps = {1, 8, 32, 64, 96};
        for (String module : List.of("speed_module", "stack_module")) for (int i = 0; i < steps.length; i++) {
            String[] in = java.util.Collections.nCopies(i, module).toArray(String[]::new);
            b.same(CardItem.perRun(card("item_card", CardSettings.DEFAULT, in)), steps[i], "items a run with " + i + " of " + module);
            b.same(CardItem.perRun(card("fluid_card", CardSettings.DEFAULT, in)), 125 * steps[i], "mB a run with " + i + " of " + module);
        }
        b.same(CardItem.perRun(card("world_card", CardSettings.DEFAULT, "speed_module", "stack_module")), 8, "buckets a run of a world card, which speed modules make run more often");
        // Ten runs of 96. The drive takes 64 in one tick, so each run needs two.
        fiftyTicks(b, "ssd", 960);
    }
    /** A 4 GB hard drive takes 8 items a tick, so it gets those in every tick and not only in the one in which a run begins. */
    private static void slowDriveTakesALargeRunInParts(GameTestHelper h) { fiftyTicks(new Bench(h), "hdd", 400); }

    /** A chest full of stone and an import card with four speed modules, which has to move this much in fifty ticks. */
    private static void fiftyTicks(Bench b, String drive, int most) {
        GameTestHelper h = b.h;
        b.computer(A, drive);
        put(h, B, Blocks.CHEST);
        b.fine(b.cable(CableType.CAT6A, -1, A, Direction.SOUTH, B, Direction.NORTH));
        for (int i = 0; i < 27; i++) chest(h, B).setItem(i, new ItemStack(Items.STONE, 64));
        fit(b, plate(b, B, Direction.NORTH), card("item_card", mode(Mode.IMPORT), "speed_module", "speed_module", "speed_module", "speed_module"));
        h.onEachTick(() -> b.energy(A));
        int[] at = {0};
        h.runAfterDelay(20, () -> at[0] = held(chest(h, B), Items.STONE));
        h.runAfterDelay(70, () -> {
            // On a busy server the network may wait for its turn, so a few ticks may bring nothing.
            int gone = at[0] - held(chest(h, B), Items.STONE);
            b.check(gone <= most && gone >= most * 3 / 4, gone + " items left the chest in 50 ticks");
            h.succeed();
        });
    }

    private static void powerCardsKeepTheirLimit(GameTestHelper h) {
        Bench b = new Bench(h);
        String[] fast = {"speed_module", "stack_module", "speed_module", "stack_module"};
        long[] plain = {1_600, 12_800, 51_200, 102_400, 153_600}, best = {20_833, 166_666, 666_666, 1_333_333, 2_000_000};
        for (int i = 0; i <= fast.length; i++) {
            String[] in = java.util.Arrays.copyOf(fast, i);
            b.same(CardItem.fePerTick(card("power_card", CardSettings.DEFAULT, in)), plain[i], "FE of a power card with " + i + " modules");
            b.same(CardItem.fePerTick(card("advanced_power_card", CardSettings.DEFAULT, in)), best[i], "FE of an advanced one with " + i + " modules");
        }
        EnergyStore[] stores = feed(b, CableType.CAT5E, "power_card", new String[0], fast);
        long[] at = {0};
        h.runAfterDelay(10, () -> at[0] = stores[1].energy().stored());
        h.runAfterDelay(30, () -> {
            // The slower card of the two sets the pace, although its partner could take a hundred times as much.
            // A network waits for its turn on a busy server, so a few ticks may bring nothing.
            long came = stores[1].energy().stored() - at[0];
            b.check(came <= 20 * 1_600 && came >= 10 * 1_600, came + " FE arrived in 20 ticks");
            b.same(stores[0].energy().stored() + stores[1].energy().stored(), 4_000_000, "energy altogether");
            h.succeed();
        });
    }

    /** Two capacitors, the first of them full, and a card at each that moves the energy to the second. */
    private static EnergyStore[] feed(Bench b, CableType cable, String card, String[] from, String[] to) {
        EnergyStore one = (EnergyStore) b.machine("capacitor", A, Direction.NORTH), two = (EnergyStore) b.machine("capacitor", B, Direction.NORTH);
        one.energy().insert(4_000_000, true);
        // The sockets of a capacitor take heavy cable, and a cable for data only finds a plate that is there already.
        for (var side : java.util.Map.of(A.south(), Direction.NORTH, B.north(), Direction.SOUTH).entrySet())
            b.fine(Laying.place(b.player, b.h.absolutePos(side.getKey()), side.getValue(), PartKind.byId("port_plate"), Bench.stack("port_plate", 1), 0));
        b.fine(b.cable(cable, -1, A, Direction.SOUTH, B, Direction.NORTH));
        // Without a computer all cards work at a tenth of their speed.
        BlockPos computer = new BlockPos(12, 1, 10);
        b.computer(computer);
        b.fine(b.cable(computer, Direction.SOUTH, A, Direction.SOUTH));
        fit(b, plate(b, A, Direction.SOUTH), card(card, mode(Mode.IMPORT), from));
        fit(b, plate(b, B, Direction.NORTH), card(card, mode(Mode.EXPORT), to));
        return new EnergyStore[] {one, two};
    }

    private static void bestPowerCardMovesTwoMillion(GameTestHelper h) {
        Bench b = new Bench(h);
        String[] four = {"stack_module", "stack_module", "stack_module", "stack_module"};
        EnergyStore[] stores = feed(b, CableType.CAT6A, "advanced_power_card", four, four);
        long[] last = {-1};
        h.onEachTick(() -> {
            long now = stores[1].energy().stored();
            if (last[0] >= 0) b.check(now - last[0] <= 2_000_000, "it moved " + (now - last[0]) + " FE in one tick");
            last[0] = now;
        });
        h.runAfterDelay(20, () -> {
            b.same(stores[1].energy().stored(), 4_000_000, "FE that arrived");
            b.same(stores[0].energy().stored(), 0, "FE left");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ taking turns
    private static void exportGoesRoundItsSamples(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        h.onEachTick(() -> b.energy(A));
        h.runAfterDelay(5, () -> {
            for (String item : new String[] {"stone", "dirt", "gravel"}) b.network(l.computer).insert(null, 0, b.key("minecraft:" + item), 64, true);
            fit(b, l.plate, card("item_card", mode(Mode.EXPORT).withOrder(CardSettings.Order.ROUND)
                    .withFilter(List.of(b.key("minecraft:stone"), b.key("minecraft:dirt"), b.key("minecraft:gravel")))));
        });
        h.runAfterDelay(150, () -> {
            int stone = held(l.chest, Items.STONE), dirt = held(l.chest, Items.DIRT), gravel = held(l.chest, Items.GRAVEL);
            b.check(stone > 2 && Math.abs(stone - dirt) <= 1 && Math.abs(dirt - gravel) <= 1, "it moved " + stone + " stone, " + dirt + " dirt and " + gravel + " gravel");
            h.succeed();
        });
    }

    private static void importGoesRoundItsBlocks(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos from = new BlockPos(10, 1, 14), left = new BlockPos(10, 1, 8), right = new BlockPos(15, 1, 8);
        for (BlockPos at : List.of(from, left, right)) put(h, at, Blocks.CHEST);
        for (BlockPos at : List.of(left, right)) {
            b.fine(b.cable(at, Direction.SOUTH, from, Direction.NORTH));
            fit(b, plate(b, at, Direction.SOUTH), card("item_card", mode(Mode.EXPORT)));
        }
        chest(h, from).setItem(0, new ItemStack(Items.STONE, 64));
        PortPlate plate = plate(b, from, Direction.NORTH);
        fit(b, plate, card("item_card", mode(Mode.IMPORT).withOrder(CardSettings.Order.ROUND), "stack_module"));
        // Without a computer a card runs about every 50 ticks, and on a busy server a turn may be left out.
        h.runAfterDelay(200, () -> {
            int one = held(chest(h, left), Items.STONE), two = held(chest(h, right), Items.STONE);
            // One of them may be a run ahead, and a run with one module is 8.
            b.check(one > 0 && two > 0 && Math.abs(one - two) <= 8, "the blocks got " + one + " and " + two);
            // A higher priority still comes before taking turns.
            CardItem.set(plate(b, right, Direction.SOUTH).card(0), mode(Mode.EXPORT).withPriority(1));
            plate(b, right, Direction.SOUTH).cards().setChanged();
        });
        int[] before = new int[2];
        h.runAfterDelay(202, () -> {
            before[0] = held(chest(h, left), Items.STONE);
            before[1] = held(chest(h, right), Items.STONE);
        });
        h.runAfterDelay(340, () -> {
            b.same(held(chest(h, left), Items.STONE), before[0], "stone in the block of lower priority");
            b.check(held(chest(h, right), Items.STONE) > before[1], "nothing reached the block of higher priority");
            h.succeed();
        });
    }

    private static void storeIsEmptiedByItsOwnNumber(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(5, () -> {
            b.network(l.computer).insert(null, 0, stone, 20, true);
            l.chest.setItem(0, new ItemStack(Items.STONE, 20));
            fit(b, l.plate, card("item_card", mode(Mode.STORE).withPriority(9).withTake(5)));
        });
        h.runAfterDelay(15, () -> {
            b.same(b.network(l.computer).count(stone), 40, "stone in all");
            b.network(l.computer).extract(null, 0, stone, 5, true);
            b.same(held(l.chest, Items.STONE), 15, "stone in the chest that is emptied first though it is filled first");
            l.computer.take(6);
        });
        h.runAfterDelay(25, () -> {
            b.network(l.computer).extract(null, 0, stone, 5, true);
            b.same(held(l.chest, Items.STONE), 15, "stone in the chest once the computer has the higher number");
            h.succeed();
        });
    }

    /** Only the first of two furnaces has the stick. Both belong to one group, so both do the work. */
    private static void machinesOfAGroupTakeTurns(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos other = new BlockPos(9, 1, 10);
        Computer c = b.computer(A, "ssd");
        c.setItem(Computer.PCIE, Bench.stack("nic", 1));
        put(h, B, Blocks.FURNACE);
        put(h, other, Blocks.FURNACE);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.fine(b.cable(A, Direction.EAST, other, Direction.WEST));
        h.onEachTick(() -> b.energy(A));
        ItemStack with = card("machine_card", mode(Mode.IMPORT).withMaker("Smelters")), without = card("machine_card", mode(Mode.IMPORT).withMaker("smelters"));
        CardItem.setSticks(with, List.of(stick(b, "minecraft:iron_ingot", 1, false, "Furnace", List.of(), "minecraft:raw_iron", 1)));
        fit(b, plate(b, B, Direction.NORTH), with);
        fit(b, plate(b, other, Direction.WEST), without);
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            n.insert(null, 0, b.key("minecraft:raw_iron"), 12, true);
            start(b, n, b.key("minecraft:iron_ingot"), 6);
        });
        h.runAfterDelay(60, () -> {
            b.same(held(chest(h, B), Items.RAW_IRON), 3, "iron in the first furnace");
            b.same(held(chest(h, other), Items.RAW_IRON), 3, "iron in the second furnace");
            CardItem.set(plate(b, other, Direction.WEST).card(0), mode(Mode.IMPORT).withMaker("smelters").withPriority(2));
            plate(b, other, Direction.WEST).cards().setChanged();
        });
        h.runAfterDelay(65, () -> start(b, b.network(c), b.key("minecraft:iron_ingot"), 4));
        h.runAfterDelay(120, () -> {
            b.same(held(chest(h, B), Items.RAW_IRON), 3, "iron in the first furnace once the other has priority");
            b.same(held(chest(h, other), Items.RAW_IRON), 7, "iron in the furnace with priority");
            h.succeed();
        });
    }

    /** One card of a group sends and another only takes results. An order for a single run must find the one that sends, whichever is asked first. */
    private static void cardThatOnlyTakesHoldsUpNoWork(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos other = new BlockPos(9, 1, 10);
        Computer c = b.computer(A, "ssd");
        c.setItem(Computer.PCIE, Bench.stack("nic", 1));
        put(h, B, Blocks.FURNACE);
        put(h, other, Blocks.FURNACE);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.fine(b.cable(A, Direction.EAST, other, Direction.WEST));
        h.onEachTick(() -> b.energy(A));
        ItemStack stick = stick(b, "minecraft:iron_ingot", 1, false, "Furnace", List.of(), "minecraft:raw_iron", 1);
        PortPlate[] plates = {plate(b, B, Direction.NORTH), plate(b, other, Direction.WEST)};
        for (PortPlate p : plates) {
            ItemStack card = card("machine_card", mode(Mode.IMPORT).withMaker("Smelters"));
            CardItem.setSticks(card, List.of(stick.copy()));
            fit(b, p, card);
        }
        BlockPos[] furnaces = {B, other};
        for (int i = 0; i < 2; i++) {
            int sends = i;
            h.runAfterDelay(5 + 40 * i, () -> {
                for (int k = 0; k < 2; k++) {
                    MachineSetup m = MachineSetup.DEFAULT;
                    CardItem.set(plates[k].card(0), mode(Mode.IMPORT).withMaker("Smelters").withMachine(new MachineSetup(m.sides(), k == sends, m.pull(), m.blocking())));
                    plates[k].cards().setChanged();
                }
            });
            h.runAfterDelay(10 + 40 * i, () -> {
                Network n = b.network(c);
                n.insert(null, 0, b.key("minecraft:raw_iron"), 1, true);
                start(b, n, b.key("minecraft:iron_ingot"), 1);
            });
            h.runAfterDelay(40 + 40 * i, () -> b.same(held(chest(h, furnaces[sends]), Items.RAW_IRON), 1, "iron in furnace " + sends + ", which is the one that gets it"));
        }
        h.runAfterDelay(85, h::succeed);
    }

    private static final int MODULE_SLOT = PortPlate.CARDS, STICK_SLOT = MODULE_SLOT + CardItem.MODULES, HOLDER_SLOT = STICK_SLOT + CardItem.MOST_STICKS;

    private static void modulesMakeRoomForSticks(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack card = Bench.stack("machine_card", 1), stick = stick(b, "minecraft:iron_ingot", 1, false, "Furnace", List.of(), "minecraft:raw_iron", 1);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, card);
        PlateMenu menu = new PlateMenu(1, b.player.getInventory(), InteractionHand.MAIN_HAND);
        b.check(menu.getSlot(STICK_SLOT + 8).mayPlace(stick) && !menu.getSlot(STICK_SLOT + 9).mayPlace(stick), "a card without modules does not hold nine sticks");
        for (int i = 0; i < 3; i++) menu.getSlot(MODULE_SLOT + i).set(Bench.stack("extra_filter_module", 1));
        b.check(menu.getSlot(STICK_SLOT + 35).mayPlace(stick) && !menu.getSlot(STICK_SLOT + 36).mayPlace(stick), "a card with three modules does not hold 36 sticks");
        menu.getSlot(STICK_SLOT + 30).set(stick.copy());
        b.same(CardItem.sticks(card).size(), 1, "sticks on the card");
        b.check(!menu.getSlot(MODULE_SLOT).mayPickup(b.player), "a module came out from under a stick");
        menu.getSlot(STICK_SLOT + 30).set(ItemStack.EMPTY);
        b.check(menu.getSlot(MODULE_SLOT).mayPickup(b.player), "a module that makes room for nothing is stuck");
        h.succeed();
    }

    /** A plate at the edge of what is loaded asks for redstone, on its own block and on one in the next chunk. */
    private static void plateLoadsNoChunkForRedstone(GameTestHelper h) {
        // Sable reads the blocks round each one that is placed, so the next chunk is loaded before a plate is there.
        if (dev.siliconics.platform.Platform.GET.modLoaded("sable")) { h.succeed(); return; }
        Bench b = new Bench(h);
        var level = h.getLevel();
        // Far from every test, and only this one chunk of it, for the length of this tick.
        var chunk = new net.minecraft.world.level.ChunkPos(h.absolutePos(BlockPos.ZERO).offset(0, 0, 40_000));
        level.getChunk(chunk.x, chunk.z);
        BlockPos edge = new BlockPos(chunk.getMaxBlockX(), 150, chunk.getMiddleBlockZ()), next = edge.east();
        b.check(level.isLoaded(edge) && !level.isLoaded(next), "the plate would not be at the edge of what is loaded");
        // Without telling the neighbours, as that alone would load them.
        int silent = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        level.setBlock(edge, dev.siliconics.cable.Cables.BLOCK.get().defaultBlockState(), silent);
        CableEntity cable = (CableEntity) level.getBlockEntity(edge);
        for (dev.siliconics.core.Side side : new dev.siliconics.core.Side[] {dev.siliconics.core.Side.NORTH, dev.siliconics.core.Side.EAST}) {
            PortPlate plate = new PortPlate(cable, side);
            cable.put(plate);
            b.check(!level.isLoaded(next), "setting up loaded the next chunk");
            b.check(!((dev.siliconics.automation.TaskHost) plate.device()).signalled(), "redstone came out of nowhere");
            b.check(!level.isLoaded(next), "a plate facing " + side + " loaded the next chunk");
        }
        level.setBlock(edge, Blocks.AIR.defaultBlockState(), silent);
        h.succeed();
    }

    /** The card slots of a plate are not shown for a card in the hand, and a shift-click must not put a card there. */
    private static void cardInHandLosesNoCards(GameTestHelper h) {
        Bench b = new Bench(h);
        b.player.getInventory().clearContent();
        b.player.setItemInHand(InteractionHand.MAIN_HAND, Bench.stack("machine_card", 1));
        ItemStack other = Bench.stack("item_card", 1);
        b.player.getInventory().setItem(9, other);
        PlateMenu menu = new PlateMenu(1, b.player.getInventory(), InteractionHand.MAIN_HAND);
        int at = -1;
        for (int i = 0; i < menu.slots.size(); i++) if (menu.getSlot(i).getItem() == other) at = i;
        b.check(at >= 0, "the other card is not in the window");
        menu.quickMoveStack(b.player, at);
        for (int i = 0; i < PortPlate.CARDS; i++) b.check(menu.getSlot(i).getItem().isEmpty(), "a card went into a slot that is not shown");
        b.same(inInventory(b.player, other.getItem()), 1, "cards left with the player");
        h.succeed();
    }

    private static void cardHolderServesPlate(GameTestHelper h) {
        Bench b = new Bench(h);
        Line l = line(b);
        ItemStack holder = Bench.stack("card_holder", 1);
        b.player.setGameMode(GameType.SURVIVAL);
        b.player.getInventory().clearContent();
        b.player.getInventory().setItem(9, holder);
        b.player.setPos(Vec3.atCenterOf(l.plate.cable.getBlockPos()));
        PlateMenu menu = new PlateMenu(1, b.player.getInventory(), l.plate);
        b.check(menu.holder, "the holder was not found");
        var first = menu.getSlot(HOLDER_SLOT);
        b.check(!first.mayPlace(new ItemStack(Items.STONE)) && !first.mayPlace(holder), "a holder takes more than cards");
        first.set(Bench.stack("item_card", 3));
        menu.quickMoveStack(b.player, HOLDER_SLOT);
        b.check(!l.plate.card(0).isEmpty(), "the card did not go from the holder to the plate");
        int left = first.getItem().getCount() + inInventory(b.player, Bench.stack("item_card", 1).getItem());
        int fitted = 0;
        for (int i = 0; i < PortPlate.CARDS; i++) fitted += l.plate.card(i).getCount();
        b.same(left + fitted, 3, "cards in all");
        int seen = -1;
        for (int i = HOLDER_SLOT + 27; i < menu.slots.size(); i++) if (menu.getSlot(i).getItem() == holder) seen = i;
        menu.clicked(seen, 0, net.minecraft.world.inventory.ClickType.PICKUP, b.player);
        b.check(menu.getCarried().isEmpty(), "the holder was taken from under its own slots");
        first.set(Bench.stack("item_card", 2));
        // A config stick takes its cards from the holder as well.
        while (!l.plate.takeLast().isEmpty()) { }
        ItemStack stick = Bench.stack("config_stick", 1), model = card("item_card", mode(Mode.EXPORT));
        fit(b, l.plate, model);
        ConfigStick.copy(b.player, stick, l.plate);
        while (!l.plate.takeLast().isEmpty()) { }
        b.player.getInventory().clearContent();
        b.player.getInventory().setItem(9, holder);
        ConfigStick.paste(b.player, stick, l.plate);
        b.check(CardItem.settings(l.plate.card(0)).mode() == Mode.EXPORT, "the config stick found no card in the holder");
        b.same(first.getItem().getCount(), 1, "cards left in the holder");
        // A holder that is gone keeps what it has, and the screen shows none of it.
        b.player.getInventory().setItem(9, ItemStack.EMPTY);
        b.check(first.getItem().isEmpty() && !first.mayPlace(Bench.stack("item_card", 1)), "the slots of a lost holder still work");
        b.player.getInventory().setItem(9, holder);
        b.same(first.getItem().getCount(), 1, "cards in the holder that came back");
        h.succeed();
    }
}
