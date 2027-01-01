package dev.siliconics.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Keys;
import dev.siliconics.Packets;
import dev.siliconics.Shortcut;
import dev.siliconics.UnknownItem;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Laying;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.Side;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.terminal.Mirror;
import dev.siliconics.network.CraftRunner;
import dev.siliconics.network.NetDevice;
import dev.siliconics.terminal.Draft;
import dev.siliconics.terminal.Ghost;
import dev.siliconics.terminal.TerminalAccess;
import dev.siliconics.terminal.TerminalDevice;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.TerminalWire;
import dev.siliconics.terminal.Terminals;
import dev.siliconics.terminal.ViewFilterCard;
import dev.siliconics.terminal.WarningMonitorBlock.Alarm;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

final class TerminalTests {
    private TerminalTests() {}

    /** The keys themselves live on the client, so what is checked is the table they are made from and the words for them. */
    private static void everyKeyHasItsNameAndButton(GameTestHelper h) {
        Set<String> ids = new HashSet<>();
        List<String> bad = new ArrayList<>();
        for (Shortcut s : Shortcut.values()) if (!ids.add(s.id)) bad.add("two keys are called " + s.id);
        for (Shortcut s : Shortcut.values()) {
            boolean middle = s == Shortcut.CRAFT || s == Shortcut.AMOUNT;
            int code = middle ? InputConstants.MOUSE_BUTTON_MIDDLE : s == Shortcut.GUIDE_ITEM ? InputConstants.KEY_G : s == Shortcut.PRACTICE ? InputConstants.KEY_H : 0;
            if (s.mouse != middle || s.code != code) bad.add(s.id + " starts as something else");
        }
        for (String language : List.of("en_gb", "en_us")) {
            String words;
            try (InputStream in = TerminalTests.class.getResourceAsStream("/assets/siliconics/lang/" + language + ".json")) {
                words = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            for (Shortcut s : Shortcut.values()) if (!words.contains("\"" + s.key() + "\"")) bad.add(language + " has no text for " + s.id);
            // One group, and it has its name.
            if (words.split("\"key\\.category\\.", -1).length != 2 || !words.contains("\"key.category.siliconics.main\"")) bad.add(language + " has not one group of keys");
        }
        h.assertTrue(bad.isEmpty(), String.join(", ", bad));
        h.succeed();
    }

    static void register() {
        SharedGameTests.add("everyKeyHasItsNameAndButton", 20, TerminalTests::everyKeyHasItsNameAndButton);
        SharedGameTests.add("terminalListFollowsTheNetwork", 80, TerminalTests::terminalListFollowsTheNetwork);
        SharedGameTests.add("lastStackGoesToOnePlayer", 80, TerminalTests::lastStackGoesToOnePlayer);
        SharedGameTests.add("clicksTakeAndPut", 80, TerminalTests::clicksTakeAndPut);
        SharedGameTests.add("shiftClickStores", 80, TerminalTests::shiftClickStores);
        SharedGameTests.add("unknownItemsComeOutAndGoBack", 80, TerminalTests::unknownItemsComeOutAndGoBack);
        SharedGameTests.add("closedScreenSendsNothing", 100, TerminalTests::closedScreenSendsNothing);
        SharedGameTests.add("startBlockedOnlyByMissingItems", 200, TerminalTests::startBlockedOnlyByMissingItems);
        SharedGameTests.add("failedPlanIsShownNotAwaited", 200, TerminalTests::failedPlanIsShownNotAwaited);
        SharedGameTests.add("monitorShowsAndCancelsJobs", 200, TerminalTests::monitorShowsAndCancelsJobs);
        SharedGameTests.add("gridRefillsFromNetwork", 80, TerminalTests::gridRefillsFromNetwork);
        SharedGameTests.add("gridFollowsWhatLiesInIt", 80, TerminalTests::gridFollowsWhatLiesInIt);
        SharedGameTests.add("gridReturnsBuckets", 80, TerminalTests::gridReturnsBuckets);
        SharedGameTests.add("gridCraftsSpecialRecipes", 80, TerminalTests::gridCraftsSpecialRecipes);
        SharedGameTests.add("upgradeGivesDrivesBack", 80, TerminalTests::upgradeGivesDrivesBack);
        SharedGameTests.add("gridClearsBothWays", 80, TerminalTests::gridClearsBothWays);
        SharedGameTests.add("noTakeRightTakesNothing", 80, TerminalTests::noTakeRightTakesNothing);
        SharedGameTests.add("forgedTerminalActionsDoNothing", 80, TerminalTests::forgedTerminalActionsDoNothing);
        SharedGameTests.add("stickHoldsGridRecipe", 80, TerminalTests::stickHoldsGridRecipe);
        SharedGameTests.add("terminalNeedsAComputer", 60, TerminalTests::terminalNeedsAComputer);
        SharedGameTests.add("terminalSaysWhereThingsAre", 60, TerminalTests::terminalSaysWhereThingsAre);
        SharedGameTests.add("filesSaveToTheDrives", 60, TerminalTests::filesSaveToTheDrives);
        SharedGameTests.add("warningMonitorTellsFaults", 160, TerminalTests::warningMonitorTellsFaults);
        SharedGameTests.add("deskTerminalTakesItsCableAtTheBack", 20, TerminalTests::deskTerminalTakesItsCableAtTheBack);
        SharedGameTests.add("samplesNeverDrop", 80, TerminalTests::samplesNeverDrop);
        SharedGameTests.add("breakingTerminalDropsGrid", 80, TerminalTests::breakingTerminalDropsGrid);
        SharedGameTests.add("fluidFillsBucket", 80, TerminalTests::fluidFillsBucket);
        SharedGameTests.add("wallTerminalWorksOnACable", 100, TerminalTests::wallTerminalWorksOnACable);
        SharedGameTests.add("unpoweredTerminalGivesNothing", 100, TerminalTests::unpoweredTerminalGivesNothing);
        SharedGameTests.add("viewCardLimitsTheList", 40, TerminalTests::viewCardLimitsTheList);
        SharedGameTests.add("samplesStaySmall", 40, TerminalTests::samplesStaySmall);
        SharedGameTests.add("sampleAmountsAreSet", 80, TerminalTests::sampleAmountsAreSet);
        SharedGameTests.add("sampleAmountsNeedTheRightAndARecipe", 80, TerminalTests::sampleAmountsNeedTheRightAndARecipe);
        SharedGameTests.add("everySampleTakesAnAmount", 80, TerminalTests::everySampleTakesAnAmount);
        SharedGameTests.add("onlySamplesInViewAreActive", 40, TerminalTests::onlySamplesInViewAreActive);
        SharedGameTests.add("oldDraftKeepsItsOutputs", 40, TerminalTests::oldDraftKeepsItsOutputs);
        SharedGameTests.add("oldStickKeepsItsOutputs", 80, TerminalTests::oldStickKeepsItsOutputs);
        SharedGameTests.add("recipeScales", 80, TerminalTests::recipeScales);
        SharedGameTests.add("scalingNeedsTheRight", 80, TerminalTests::scalingNeedsTheRight);
        SharedGameTests.add("largestRecipeFitsInAMessage", 80, TerminalTests::largestRecipeFitsInAMessage);
        SharedGameTests.add("longRecipeIsMade", 600, TerminalTests::longRecipeIsMade);
        SharedGameTests.add("samplesFromBeforeAmountsLoad", 20, TerminalTests::samplesFromBeforeAmountsLoad);
        SharedGameTests.add("wheelStepsToWholeAmounts", 20, TerminalTests::wheelStepsToWholeAmounts);
        SharedGameTests.add("deadPlayerTakesNothing", 80, TerminalTests::deadPlayerTakesNothing);
        SharedGameTests.add("stickNeedsTheCraftRight", 80, TerminalTests::stickNeedsTheCraftRight);
        SharedGameTests.add("terminalContentsSurviveASave", 80, TerminalTests::terminalContentsSurviveASave);
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), T = new BlockPos(5, 1, 14);
    private static int containers = 1;

    /** A computer with a drive and a terminal cabled to it. Open screens are ticked like those of real players. */
    static final class Desk {
        final GameTestHelper h;
        final Bench b;
        final Computer computer;
        final TerminalDevice terminal;
        final List<Open> screens = new ArrayList<>();

        Desk(GameTestHelper h, String block) {
            this.h = h;
            b = new Bench(h);
            computer = b.computer(A, "ssd");
            BlockEntity be = b.machine(block, T, Direction.SOUTH);
            terminal = ((dev.siliconics.terminal.TerminalEntity) be).terminal();
            b.fine(b.cable(A, Direction.SOUTH, T, Direction.NORTH));
            h.onEachTick(() -> screens.forEach(Open::tick));
        }

        long count(String item) { return count(b.key(item)); }
        long count(ResKey key) { return b.network(computer).count(key); }
        void put(String item, long amount) { put(b.key(item), amount); }
        void put(ResKey key, long amount) { b.same(b.network(computer).insert(null, 0, key, amount, true), amount, "stored " + key); }
        Open open(Bench who) {
            Open o = new Open(who, terminal);
            screens.add(o);
            return o;
        }
        /** Runs {@code then} once the terminal has power and has joined. */
        void ready(Runnable then) { h.runAfterDelay(5, () -> { b.check(terminal.network() != null, "the terminal did not join"); then.run(); }); }
    }

    static final class Open {
        final Bench who;
        final TerminalMenu menu;
        final Mirror seen = new Mirror();
        int packets;

        Open(Bench who, TerminalDevice device) {
            this.who = who;
            who.player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(device.pos().above()));
            menu = new TerminalMenu(containers++, who.player.getInventory(), device, (to, data) -> {
                packets++;
                TerminalWire.read(Packets.unpack(to.registryAccess(), data), seen);
            });
            who.player.containerMenu = menu;
        }

        void tick() { if (who.player.containerMenu == menu) menu.broadcastChanges(); }

        Mirror.Entry entry(ResKey key) { return seen.entries().stream().filter(e -> e.key().equals(key)).findFirst().orElse(null); }
        int id(ResKey key) {
            Mirror.Entry e = entry(key);
            who.check(e != null, "the screen does not list " + key);
            return e.id();
        }

        /** What a client would send, through the same door. */
        void send(int action, Consumer<RegistryFriendlyByteBuf> extra) {
            Packets.receive(new Packets.ToServer("menu", Packets.pack(who.h.getLevel().registryAccess(), buf -> {
                buf.writeVarInt(menu.containerId);
                buf.writeVarInt(action);
                extra.accept(buf);
            })), who.player);
        }
        void send(int action) { send(action, buf -> {}); }
        void click(int id, int button, boolean shift) {
            send(TerminalMenu.CLICK, buf -> { buf.writeVarInt(id + 1); buf.writeByte(button); buf.writeBoolean(shift); });
        }
        void left(ResKey key) { click(id(key), 0, false); }
        void right(ResKey key) { click(id(key), 1, false); }
        void ask(ResKey key, long amount) {
            int id = id(key);
            send(TerminalMenu.ASK, buf -> { buf.writeVarInt(id); buf.writeVarLong(amount); });
        }

        void grid(int cell, ItemStack stack) { menu.getSlot(TerminalMenu.gridSlot(cell)).set(stack); }
        ItemStack grid(int cell) { return menu.getSlot(TerminalMenu.gridSlot(cell)).getItem(); }
        void result(ClickType how) { menu.clicked(TerminalMenu.RESULT, 0, how, who.player); }
        void slot(int index, int button, ClickType how) { menu.clicked(index, button, how, who.player); }
        /** The menu slot that shows this slot of the player's inventory. */
        int own(int inventorySlot) {
            for (int i = 0; i < menu.slots.size(); i++) {
                var s = menu.slots.get(i);
                if (s.container == who.player.getInventory() && s.getContainerSlot() == inventorySlot) return i;
            }
            throw new IllegalStateException("no such slot");
        }
        ItemStack carried() { return menu.getCarried(); }
        long holds(net.minecraft.world.item.Item item) {
            long n = menu.getCarried().is(item) ? menu.getCarried().getCount() : 0;
            var inventory = who.player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) if (inventory.getItem(i).is(item)) n += inventory.getItem(i).getCount();
            return n;
        }
    }

    private static void terminalListFollowsTheNetwork(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        d.ready(() -> {
            ItemStack named = new ItemStack(Items.STICK);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Nine \"lives\" {x:1}"));
            d.put("minecraft:stone", 100);
            d.put(d.b.key(named), 1);
            Open o = d.open(d.b);
            h.runAfterDelay(10, () -> {
                d.b.same(o.entry(d.b.key("minecraft:stone")).count(), 100, "stone listed");
                d.b.check(o.entry(d.b.key(named)) != null, "an item with data is not listed");
                int sent = o.packets;
                h.runAfterDelay(10, () -> {
                    d.b.same(o.packets, sent, "packets while nothing changes");
                    d.b.network(d.computer).extract(null, 0, d.b.key("minecraft:stone"), 100, true);
                    d.put("minecraft:dirt", 3);
                    h.runAfterDelay(10, () -> {
                        d.b.check(o.entry(d.b.key("minecraft:stone")) == null, "stone is still listed");
                        d.b.same(o.entry(d.b.key("minecraft:dirt")).count(), 3, "dirt listed");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void lastStackGoesToOnePlayer(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        Bench other = new Bench(h);
        d.ready(() -> {
            d.b.networks().setAccess(d.terminal.id(), d.b.networks().access(d.terminal.id()).withPlayer(other.player.getUUID(), Set.of(Right.VIEW, Right.TAKE)));
            d.put("minecraft:stone", 64);
            Open one = d.open(d.b), two = d.open(other);
            h.runAfterDelay(10, () -> {
                ResKey stone = d.b.key("minecraft:stone");
                int first = one.id(stone), second = two.id(stone);
                one.click(first, 0, false);
                two.click(second, 0, false);
                d.b.same(one.carried().getCount(), 64, "stone for the first player");
                d.b.check(two.carried().isEmpty(), "the second player got " + two.carried());
                d.b.same(d.count(stone), 0, "stone left");
                h.succeed();
            });
        });
    }

    private static void clicksTakeAndPut(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        d.ready(() -> {
            d.put("minecraft:ender_pearl", 40);
            d.put("minecraft:stone", 100);
            Open o = d.open(d.b);
            h.runAfterDelay(10, () -> {
                ResKey pearl = d.b.key("minecraft:ender_pearl"), stone = d.b.key("minecraft:stone");
                o.right(pearl);
                d.b.same(o.carried().getCount(), 8, "half of a stack of pearls");
                o.click(-1, 1, false);
                d.b.same(o.carried().getCount(), 7, "one put back");
                d.b.same(d.count(pearl), 33, "pearls stored");
                o.click(-1, 0, false);
                d.b.check(o.carried().isEmpty(), "the rest was not put back");
                d.b.same(d.count(pearl), 40, "pearls stored");
                o.left(stone);
                d.b.same(o.carried().getCount(), 64, "a whole stack at once");
                o.left(pearl);
                d.b.check(o.carried().isEmpty(), "a click on an entry puts down what is held");
                d.b.same(d.count(stone), 100, "stone stored");
                o.click(o.id(stone), 0, true);
                d.b.same(o.holds(Items.STONE), 64, "stone moved to the inventory");
                d.b.check(o.carried().isEmpty(), "shift-click left something on the cursor");
                h.succeed();
            });
        });
    }

    private static void unknownItemsComeOutAndGoBack(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        d.ready(() -> {
            // One whose mod is gone, and one that this game has with data that it cannot read.
            ResKey gone = new ResKey(ResKey.Kind.ITEM, "removedmod:ghost", "{\"removedmod:charge\":7}");
            ResKey odd = new ResKey(ResKey.Kind.ITEM, "minecraft:stick", "{\"removedmod:charge\":7}");
            ResKey fluid = new ResKey(ResKey.Kind.FLUID, "removedmod:ooze", "");
            d.put(gone, 100);
            d.put(odd, 3);
            d.put(fluid, 1_000);
            Open o = d.open(d.b);
            h.runAfterDelay(10, () -> {
                Keys keys = Keys.in(h.getLevel().registryAccess());
                o.left(gone);
                d.b.same(o.carried().getCount(), 64, "unknown items taken");
                d.b.check(o.carried().is(UnknownItem.ITEM.get()), "took " + o.carried());
                d.b.check(gone.equals(keys.of(o.carried())), "the item does not remember what it was");
                d.b.same(d.count(gone), 36, "unknown items left");
                ItemStack saved = ItemStack.CODEC.parse(h.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                        ItemStack.CODEC.encodeStart(h.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), o.carried()).getOrThrow()).getOrThrow();
                d.b.check(gone.equals(keys.of(saved)), "the item does not remember what it was after saving");
                o.click(-1, 0, false);
                d.b.check(o.carried().isEmpty(), "the unknown items were not put back");
                d.b.same(d.count(gone), 100, "unknown items stored again");
                d.b.same(d.count("siliconics:unknown_item"), 0, "stand-ins stored");
                // Thrown away, they are gone from the drives.
                o.left(odd);
                d.b.check(odd.equals(keys.of(o.carried())), "the stick does not remember what it was");
                o.menu.setCarried(ItemStack.EMPTY);
                d.b.same(d.count(odd), 0, "sticks left");
                // Shift-click works both ways.
                o.click(o.id(gone), 0, true);
                d.b.same(d.count(gone), 36, "left after a shift-click");
                o.slot(o.own(0), 0, ClickType.QUICK_MOVE);
                d.b.same(d.count(gone), 100, "stored by a shift-click");
                o.left(fluid);
                d.b.check(o.carried().isEmpty(), "a fluid came out as " + o.carried());
                d.b.same(d.count(fluid), 1_000, "unknown fluid stored");
                h.succeed();
            });
        });
    }

    private static void shiftClickStores(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        d.ready(() -> {
            d.b.player.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE, 40));
            Open o = d.open(d.b);
            o.slot(o.own(0), 0, ClickType.QUICK_MOVE);
            d.b.same(d.count("minecraft:cobblestone"), 40, "stored");
            d.b.check(d.b.player.getInventory().getItem(0).isEmpty(), "the stack stayed behind");
            // With nowhere to put it, it stays with the player.
            d.computer.removeItem(Computer.SATA, 1);
            h.runAfterDelay(3, () -> {
                d.b.player.getInventory().setItem(0, new ItemStack(Items.DIRT, 40));
                o.slot(o.own(0), 0, ClickType.QUICK_MOVE);
                d.b.same(d.b.player.getInventory().getItem(0).getCount(), 40, "dirt kept");
                h.succeed();
            });
        });
    }

    private static void closedScreenSendsNothing(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        d.ready(() -> {
            d.put("minecraft:stone", 10);
            Open o = d.open(d.b);
            h.runAfterDelay(10, () -> {
                d.b.check(o.packets > 0, "nothing was sent while open");
                d.b.same(d.b.network(d.computer).watchers(), 1, "watchers while open");
                d.b.player.closeContainer();
                int sent = o.packets;
                d.b.same(d.b.network(d.computer).watchers(), 0, "watchers after closing");
                d.put("minecraft:dirt", 5);
                for (int i = 0; i < 12; i++) o.menu.broadcastChanges();
                h.runAfterDelay(10, () -> {
                    d.b.same(o.packets, sent, "packets after closing");
                    h.succeed();
                });
            });
        });
    }

    // ------------------------------------------------------------------ crafting jobs
    /** A machine that offers recipes and takes nothing, joined to the network without a cable. */
    private static final class Offers extends NetDevice implements CraftRunner.Maker {
        private final List<Recipe> recipes;
        Offers(BlockEntity host, Recipe... recipes) { super(host, 0); this.recipes = List.of(recipes); }
        @Override public String kind() { return "siliconics.device.terminal"; }
        @Override public List<Recipe> recipes() { return recipes; }

        static Offers join(Desk d, Recipe... recipes) {
            d.h.setBlock(new BlockPos(9, 1, 10), Blocks.CHEST);
            Offers o = new Offers(BlockEntity.class.cast(d.h.getBlockEntity(new BlockPos(9, 1, 10))), recipes);
            d.b.networks().attach(o);
            d.b.networks().bridge(d.b.networks().newRunId(), d.computer, o, 1);
            return o;
        }
    }

    private static Recipe planks(Desk d, boolean fabricated) {
        return new Recipe("test/planks", new ResAmount(d.b.key("minecraft:oak_planks"), 4), List.of(new Ingredient(List.of(d.b.key("minecraft:oak_log")), 1)), List.of(),
                fabricated ? "" : "saw", fabricated);
    }

    /** Offers a recipe, but throws while it is broken. */
    private static final class Flaky extends NetDevice implements CraftRunner.Maker {
        private final List<Recipe> recipes;
        boolean broken;
        Flaky(BlockEntity host, Recipe... recipes) { super(host, 0); this.recipes = List.of(recipes); }
        @Override public String kind() { return "siliconics.device.terminal"; }
        @Override public List<Recipe> recipes() {
            if (broken) throw new IllegalStateException("test: recipes broke");
            return recipes;
        }
    }

    private static void failedPlanIsShownNotAwaited(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            d.h.setBlock(new BlockPos(9, 1, 10), Blocks.CHEST);
            Flaky f = new Flaky(BlockEntity.class.cast(d.h.getBlockEntity(new BlockPos(9, 1, 10))), planks(d, true));
            d.b.networks().attach(f);
            d.b.networks().bridge(d.b.networks().newRunId(), d.computer, f, 1);
            Open o = d.open(d.b);
            ResKey plank = d.b.key("minecraft:oak_planks");
            h.runAfterDelay(40, () -> {
                d.b.check(o.entry(plank) != null && o.entry(plank).craftable(), "planks are not offered");
                f.broken = true;
                o.ask(plank, 8);
                d.b.check(o.menu.planning(), "no planning started");
                h.runAfterDelay(20, () -> {
                    d.b.check(!o.menu.planning(), "still planning");
                    d.b.check(o.menu.planFailed(), "the failure was not kept");
                    d.b.check(o.menu.plan() == null, "a plan came from a failure");
                    d.b.check(o.entry(plank).craftable(), "planks are no longer offered after an error");
                    f.broken = false;
                    o.ask(plank, 4);
                    h.runAfterDelay(20, () -> {
                        d.b.check(o.menu.plan() != null && !o.menu.planFailed(), "asking again did not plan");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void startBlockedOnlyByMissingItems(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        Bench other = new Bench(h);
        Offers[] maker = {null};
        d.ready(() -> {
            maker[0] = Offers.join(d, planks(d, true));
            Open o = d.open(d.b);
            ResKey plank = d.b.key("minecraft:oak_planks"), log = d.b.key("minecraft:oak_log");
            h.runAfterDelay(40, () -> {
                d.b.check(o.entry(plank) != null && o.entry(plank).craftable(), "planks are not offered");
                o.ask(plank, 8);
                h.runAfterDelay(20, () -> {
                    d.b.check(o.menu.plan() != null, "no plan");
                    d.b.same(o.menu.plan().missing().getOrDefault(log, 0L), 2, "logs missing");
                    o.send(TerminalMenu.START);
                    d.b.same(d.b.network(d.computer).jobs().jobs().size(), 0, "a job without ingredients");
                    d.put(log, 4_000);
                    o.ask(plank, 16_000);
                    h.runAfterDelay(20, () -> {
                        d.b.check(o.menu.plan() != null && o.menu.plan().canStart(), "the plan cannot start");
                        d.b.network(d.computer).extract(null, 0, log, 1, true);
                        o.send(TerminalMenu.START);
                        d.b.same(d.b.network(d.computer).jobs().jobs().size(), 0, "a job started on old figures");
                        d.b.check(o.menu.stockChanged(), "the player is not told that stock changed");
                        d.put(log, 1);
                        o.ask(plank, 16_000);
                        h.runAfterDelay(20, () -> {
                            Access rights = d.b.networks().access(d.terminal.id());
                            d.b.networks().setAccess(d.terminal.id(), rights.withPlayer(other.player.getUUID(), Set.of(Right.VIEW, Right.TAKE, Right.INSERT)));
                            Open guest = d.open(other);
                            h.runAfterDelay(10, () -> {
                                guest.ask(plank, 4);
                                d.b.check(guest.menu.plan() == null && !guest.menu.planning(), "a plan without the right to craft");
                                o.send(TerminalMenu.START);
                                d.b.same(d.b.network(d.computer).jobs().jobs().size(), 1, "jobs");
                                h.succeed();
                            });
                        });
                    });
                });
            });
        });
    }

    private static void monitorShowsAndCancelsJobs(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            Offers.join(d, planks(d, false));
            d.put("minecraft:oak_log", 10);
            Open o = d.open(d.b);
            h.runAfterDelay(40, () -> {
                o.ask(d.b.key("minecraft:oak_planks"), 8);
                h.runAfterDelay(20, () -> {
                    o.send(TerminalMenu.START);
                    d.b.same(d.count("minecraft:oak_log"), 8, "logs after the job took its share");
                    o.send(TerminalMenu.SHOW_JOBS, buf -> buf.writeBoolean(true));
                    h.runAfterDelay(10, () -> {
                        List<dev.siliconics.terminal.Jobs.Row> rows = o.menu.jobRows();
                        d.b.same(rows.size(), 1, "jobs listed");
                        d.b.check(rows.getFirst().reason() == Job.Reason.WAITING_FOR_MACHINE, "state is " + rows.getFirst().reason());
                        int id = rows.getFirst().id();
                        o.send(TerminalMenu.CANCEL_JOB, buf -> buf.writeVarInt(id));
                        h.runAfterDelay(5, () -> {
                            d.b.same(d.count("minecraft:oak_log"), 10, "logs after cancelling");
                            d.b.same(d.b.network(d.computer).jobs().jobs().size(), 0, "jobs");
                            h.succeed();
                        });
                    });
                });
            });
        });
    }

    // ------------------------------------------------------------------ the grid
    private static void gridRefillsFromNetwork(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            d.put("minecraft:oak_planks", 10);
            Open o = d.open(d.b);
            o.grid(0, new ItemStack(Items.OAK_PLANKS));
            o.grid(3, new ItemStack(Items.OAK_PLANKS));
            o.result(ClickType.PICKUP);
            d.b.same(o.carried().getCount(), 4, "sticks");
            d.b.same(o.grid(0).getCount() + o.grid(3).getCount(), 2, "planks in the grid");
            d.b.same(d.count("minecraft:oak_planks"), 8, "planks stored");
            o.result(ClickType.PICKUP);
            d.b.same(o.carried().getCount(), 8, "sticks");
            o.result(ClickType.QUICK_MOVE);
            // Ten stored and two in the grid make at most six crafts of four sticks, two of which are done.
            d.b.same(o.holds(Items.STICK), 24, "sticks after shift");
            d.b.same(d.count("minecraft:oak_planks"), 0, "planks stored");
            d.b.check(o.grid(0).isEmpty() && o.grid(3).isEmpty(), "planks left in the grid");
            h.succeed();
        });
    }

    /** The recipe of the last look is tried first, but only while the same things lie in the same places. */
    private static void gridFollowsWhatLiesInIt(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            d.put("minecraft:wheat", 64 * 3);
            Open o = d.open(d.b);
            // Not sugar cane, as GregTech takes the recipe for paper away.
            var rows = List.of(List.of(Items.WHEAT, Items.BREAD, 1), List.of(Items.SNOW_BLOCK, Items.SNOW, 6), List.of(Items.WHEAT, Items.BREAD, 1));
            for (var row : rows) {
                for (int i = 0; i < 3; i++) o.grid(i, new ItemStack((net.minecraft.world.item.Item) row.get(0)));
                o.result(ClickType.PICKUP);
                d.b.check(o.carried().is((net.minecraft.world.item.Item) row.get(1)) && o.carried().getCount() == (int) row.get(2), row.get(0) + " made " + o.carried());
                o.menu.setCarried(ItemStack.EMPTY);
            }
            // The same kinds in other places are another recipe, or none.
            o.grid(2, ItemStack.EMPTY);
            o.grid(4, new ItemStack(Items.WHEAT));
            o.result(ClickType.PICKUP);
            d.b.check(o.carried().isEmpty(), "wheat in a corner made " + o.carried());
            o.grid(4, ItemStack.EMPTY);
            o.grid(2, new ItemStack(Items.WHEAT));
            long wheat = d.count("minecraft:wheat") + 3;
            o.result(ClickType.QUICK_MOVE);
            d.b.same(o.holds(Items.BREAD), Math.min(64, wheat / 3), "breads from one click");
            h.succeed();
        });
    }

    private static void gridReturnsBuckets(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            d.put("minecraft:milk_bucket", 3);
            Open o = d.open(d.b);
            Runnable cake = () -> {
                for (int i = 0; i < 3; i++) {
                    o.grid(i, new ItemStack(Items.MILK_BUCKET));
                    o.grid(3 + i, new ItemStack(i == 1 ? Items.EGG : Items.SUGAR));
                    o.grid(6 + i, new ItemStack(Items.WHEAT));
                }
            };
            cake.run();
            o.result(ClickType.PICKUP);
            d.b.check(o.carried().is(Items.CAKE), "no cake");
            d.b.same(d.count("minecraft:bucket"), 3, "empty buckets stored after a refill");
            d.b.check(o.grid(0).is(Items.MILK_BUCKET), "the grid was not refilled");
            o.menu.setCarried(ItemStack.EMPTY);
            cake.run();
            o.result(ClickType.PICKUP);
            // No more milk is stored, so the empty buckets stay where the full ones were.
            d.b.check(o.grid(0).is(Items.BUCKET) && o.grid(2).is(Items.BUCKET), "the buckets are gone");
            h.succeed();
        });
    }

    private static void gridCraftsSpecialRecipes(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
            worn.setDamageValue(200);
            o.grid(0, worn.copy());
            o.grid(1, worn.copy());
            o.result(ClickType.PICKUP);
            d.b.check(o.carried().is(Items.IRON_PICKAXE) && o.carried().getDamageValue() < 200, "not repaired: " + o.carried());
            d.b.check(o.grid(0).isEmpty() && o.grid(1).isEmpty(), "the worn tools stayed");
            h.succeed();
        });
    }

    private static void upgradeGivesDrivesBack(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            ItemStack full = Bench.stack("nas_4", 1);
            var inside = net.minecraft.core.NonNullList.withSize(4, ItemStack.EMPTY);
            inside.set(0, Bench.stack("hdd", 1));
            var out = dev.siliconics.mc.TagValueOutput.createWithContext(dev.siliconics.mc.ProblemReporter.DISCARDING, h.getLevel().registryAccess());
            net.minecraft.world.ContainerHelper.saveAllItems(out.tag(), inside, true, out.registries());
            full.set(dev.siliconics.rack.Rack.UNIT.get(), net.minecraft.world.item.component.CustomData.of(out.buildResult()));
            String[] around = {"minecraft:netherite_scrap", "chip_elite", "minecraft:netherite_scrap", "minecraft:iron_ingot", null, "minecraft:iron_ingot", "minecraft:netherite_scrap", "network_chip", "minecraft:netherite_scrap"};
            for (int i = 0; i < around.length; i++) o.grid(i, around[i] == null ? full : Bench.stack(around[i], 1));
            o.result(ClickType.PICKUP);
            d.b.check(o.carried().is(Bench.stack("nas_8", 1).getItem()), "not upgraded: " + o.carried());
            d.b.same(o.holds(Bench.stack("hdd", 1).getItem()), 1, "drives handed back");
            h.succeed();
        });
    }

    private static void gridClearsBothWays(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            o.grid(4, new ItemStack(Items.STONE, 9));
            o.send(TerminalMenu.CLEAR_NETWORK);
            d.b.same(d.count("minecraft:stone"), 9, "stored");
            o.grid(4, new ItemStack(Items.DIRT, 7));
            o.send(TerminalMenu.CLEAR_INVENTORY);
            d.b.same(o.holds(Items.DIRT), 7, "in the inventory");
            d.b.check(o.grid(4).isEmpty(), "the grid was not cleared");
            h.succeed();
        });
    }

    private static void noTakeRightTakesNothing(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        Bench other = new Bench(h);
        d.ready(() -> {
            d.b.networks().setAccess(d.terminal.id(), d.b.networks().access(d.terminal.id()).withPlayer(other.player.getUUID(), Set.of(Right.VIEW)));
            d.put("minecraft:oak_planks", 10);
            d.put(Keys.in(h.getLevel().registryAccess()).of(net.minecraft.world.level.material.Fluids.WATER, net.minecraft.core.component.DataComponentPatch.EMPTY), 2_000);
            Open o = d.open(other);
            h.runAfterDelay(10, () -> {
                ResKey plank = d.b.key("minecraft:oak_planks");
                o.left(plank);
                o.right(plank);
                o.click(o.id(plank), 0, true);
                o.menu.setCarried(new ItemStack(Items.BUCKET));
                o.left(o.seen.entries().stream().map(Mirror.Entry::key).filter(k -> k.kind() == ResKey.Kind.FLUID).findFirst().orElseThrow());
                d.b.check(o.carried().is(Items.BUCKET), "a bucket was filled");
                o.menu.setCarried(ItemStack.EMPTY);
                o.grid(0, new ItemStack(Items.OAK_PLANKS));
                o.grid(3, new ItemStack(Items.OAK_PLANKS));
                o.result(ClickType.PICKUP);
                o.slot(TerminalMenu.gridSlot(0), 0, ClickType.PICKUP);
                o.send(TerminalMenu.CLEAR_INVENTORY);
                d.b.check(o.carried().isEmpty(), "taken from the grid: " + o.carried());
                d.b.same(o.holds(Items.OAK_PLANKS), 0, "planks taken");
                d.b.same(d.count(plank), 10, "planks left");
                d.b.same(o.grid(0).getCount(), 1, "the grid");
                // Without the right to insert, nothing goes in either.
                other.player.getInventory().setItem(0, new ItemStack(Items.DIRT, 5));
                o.slot(o.own(0), 0, ClickType.QUICK_MOVE);
                d.b.same(d.count("minecraft:dirt"), 0, "dirt stored");
                d.b.same(other.player.getInventory().countItem(Items.DIRT), 5, "dirt kept");
                h.succeed();
            });
        });
    }

    private static void forgedTerminalActionsDoNothing(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            d.put("minecraft:stone", 10);
            Open o = d.open(d.b);
            h.runAfterDelay(10, () -> {
                o.click(12_345, 0, false);
                o.click(-7, 0, false);
                o.send(TerminalMenu.ASK, buf -> { buf.writeVarInt(o.id(d.b.key("minecraft:stone"))); buf.writeVarLong(Long.MIN_VALUE); });
                o.send(TerminalMenu.START);
                o.send(TerminalMenu.CANCEL_JOB, buf -> buf.writeVarInt(99));
                o.send(TerminalMenu.WRITE_STICK);
                o.send(999);
                o.send(TerminalMenu.CLICK);
                o.slot(TerminalMenu.RESULT, 0, ClickType.PICKUP);
                d.b.check(o.carried().isEmpty(), "something came out of nothing: " + o.carried());
                // Too far away to use the screen.
                d.b.player.setPos(d.b.player.getX() + 20, d.b.player.getY(), d.b.player.getZ());
                o.left(d.b.key("minecraft:stone"));
                d.b.check(o.carried().isEmpty(), "taken from afar");
                d.b.same(d.count("minecraft:stone"), 10, "stone");
                h.succeed();
            });
        });
    }

    /** Clicks a sample into a pattern terminal, as a player with that item in hand does. */
    private static void sample(Open o, int slot, net.minecraft.world.item.Item item, int count) {
        o.menu.setCarried(new ItemStack(item, count));
        o.slot(slot, 0, ClickType.PICKUP);
        o.who.same(o.carried().getCount(), count, "items in hand");
        o.menu.setCarried(ItemStack.EMPTY);
    }
    private static ItemStack written(Open o) { return o.menu.getSlot(TerminalMenu.WRITTEN).getItem(); }

    private static void amount(Open o, int index, long amount) {
        o.send(TerminalMenu.AMOUNT, buf -> { buf.writeVarInt(index); buf.writeVarLong(amount); });
    }
    private static ItemStack ghost(Open o, int index) { return o.menu.getSlot(TerminalMenu.GHOST_INPUT + index).getItem(); }
    private static long amountOf(Open o, int index) { return Ghost.amount(ghost(o, index)); }

    private static void sampleAmountsAreSet(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            o.menu.getSlot(TerminalMenu.STICK).set(new ItemStack(RecipeStick.ITEM.get()));
            o.send(TerminalMenu.MODE, buf -> buf.writeBoolean(true));
            sample(o, TerminalMenu.GHOST_INPUT, Items.COBBLESTONE, 1);
            o.menu.setCarried(new ItemStack(Items.WATER_BUCKET));
            o.slot(TerminalMenu.GHOST_INPUT + 1, 0, ClickType.PICKUP);
            o.menu.setCarried(ItemStack.EMPTY);
            sample(o, TerminalMenu.GHOST_INPUT + 2, Items.COMPASS, 1);
            o.slot(TerminalMenu.GHOST_INPUT + 2, 1, ClickType.QUICK_MOVE);
            sample(o, TerminalMenu.GHOST_OUTPUT, Items.STONE, 1);

            amount(o, 0, 1_000);
            d.b.same(amountOf(o, 0), 1_000, "cobblestone");
            d.b.check(ghost(o, 0).getCount() <= ghost(o, 0).getMaxStackSize(), "a stack of " + ghost(o, 0).getCount());
            amount(o, 1, 250);
            d.b.same(amountOf(o, 1), 250, "water");
            d.b.check(Keys.marked(ghost(o, 1)) != null, "the water is no longer water");
            amount(o, 1, 0);
            d.b.same(amountOf(o, 1), 1, "water, at least");
            amount(o, 1, Long.MAX_VALUE);
            d.b.same(amountOf(o, 1), 1_000_000, "water, at most");
            amount(o, 0, Long.MIN_VALUE);
            d.b.same(amountOf(o, 0), 1, "cobblestone, at least");
            amount(o, 0, 1_000);
            amount(o, 1, 2_000);
            amount(o, 2, 3);
            d.b.check(Ghost.of(ghost(o, 2)).kept(), "the circuit no longer comes back");
            amount(o, Draft.INPUTS, 5);
            d.b.same(amountOf(o, Draft.INPUTS), 5, "stone made");

            o.send(TerminalMenu.MAKER, buf -> buf.writeUtf("press"));
            o.send(TerminalMenu.WRITE_STICK);
            Recipe r = RecipeStick.read(written(o));
            d.b.check(r != null, "the recipe was not written");
            d.b.check(r.inputs().contains(new Ingredient(List.of(d.b.key("minecraft:cobblestone")), 1_000)), "inputs " + r.inputs());
            d.b.check(r.inputs().contains(new Ingredient(List.of(ResKey.fluid("minecraft:water")), 2_000)), "inputs " + r.inputs());
            d.b.check(r.extras().contains(new ResAmount(d.b.key("minecraft:compass"), 3)), "extras " + r.extras());
            d.b.check(r.result().equals(new ResAmount(d.b.key("minecraft:stone"), 5)), "result " + r.result());

            ItemStack stick = written(o).copy();
            o.menu.getSlot(TerminalMenu.WRITTEN).set(ItemStack.EMPTY);
            o.send(TerminalMenu.CLEAR_DRAFT);
            h.runAfterDelay(2, () -> {
                o.menu.getSlot(TerminalMenu.WRITTEN).set(stick);
                h.runAfterDelay(2, () -> {
                    d.b.same(amountOf(o, 0), 1_000, "cobblestone opened again");
                    d.b.same(amountOf(o, 1), 2_000, "water opened again");
                    // A crafting table takes one item in each cell, and of a fluid the bucket.
                    o.send(TerminalMenu.MODE, buf -> buf.writeBoolean(false));
                    d.b.same(amountOf(o, 0), 1, "cobblestone in a crafting grid");
                    d.b.check(ghost(o, 1).is(Items.WATER_BUCKET) && Keys.marked(ghost(o, 1)) == null, "the grid holds " + ghost(o, 1));
                    h.succeed();
                });
            });
        });
    }

    private static void sampleAmountsNeedTheRightAndARecipe(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        Bench other = new Bench(h);
        d.ready(() -> {
            Open mine = d.open(d.b);
            sample(mine, TerminalMenu.GHOST_INPUT, Items.COBBLESTONE, 1);
            amount(mine, 0, 40);
            d.b.same(amountOf(mine, 0), 1, "in a crafting recipe");
            mine.send(TerminalMenu.MODE, buf -> buf.writeBoolean(true));
            for (int wrong : new int[] {-1, 1, 12, Draft.PLACES, 1_000}) amount(mine, wrong, 40);
            d.b.check(ghost(mine, 1).isEmpty() && amountOf(mine, 0) == 1, "an empty or missing slot took an amount");

            d.b.networks().setAccess(d.terminal.id(), d.b.networks().access(d.terminal.id()).withPlayer(other.player.getUUID(), Set.of(Right.VIEW, Right.INSERT)));
            Open theirs = d.open(other);
            amount(theirs, 0, 40);
            d.b.same(amountOf(mine, 0), 1, "without the right to craft");
            amount(mine, 0, 40);
            d.b.same(amountOf(mine, 0), 40, "with it");
            h.succeed();
        });
    }

    /** This many different plain items, always the same ones. */
    private static List<net.minecraft.world.item.Item> kinds(int count) {
        List<net.minecraft.world.item.Item> out = net.minecraft.core.registries.BuiltInRegistries.ITEM.stream()
                .filter(i -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).getNamespace().equals("minecraft") && i != Items.AIR && new ItemStack(i).getMaxStackSize() == 64)
                .limit(count).toList();
        if (out.size() < count) throw new IllegalStateException("only " + out.size() + " items");
        return out;
    }
    private static void scale(Open o, int by, boolean divide) {
        o.send(TerminalMenu.SCALE, buf -> { buf.writeVarInt(by); buf.writeBoolean(divide); });
    }
    private static void processing(Open o) { o.send(TerminalMenu.MODE, buf -> buf.writeBoolean(true)); }

    private static void everySampleTakesAnAmount(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            // A crafting recipe has nine places.
            sample(o, TerminalMenu.GHOST_INPUT + 8, Items.STONE, 1);
            sample(o, TerminalMenu.GHOST_INPUT + 9, Items.STONE, 1);
            sample(o, TerminalMenu.GHOST_OUTPUT, Items.STONE, 1);
            d.b.check(!ghost(o, 8).isEmpty() && ghost(o, 9).isEmpty() && ghost(o, Draft.INPUTS).isEmpty(), "a crafting recipe has other places than nine");
            processing(o);
            d.b.same(Draft.PLACES, 108, "places");
            for (int i = 0; i < Draft.PLACES; i++) {
                sample(o, TerminalMenu.GHOST_INPUT + i, Items.STONE, 1);
                amount(o, i, 100 + i);
            }
            for (int i = 0; i < Draft.PLACES; i++) d.b.same(amountOf(o, i), 100 + i, "place " + i);
            o.slot(TerminalMenu.GHOST_OUTPUT - 1, 1, ClickType.QUICK_MOVE);
            o.slot(TerminalMenu.GHOST_OUTPUT, 1, ClickType.QUICK_MOVE);
            d.b.check(Ghost.of(ghost(o, Draft.INPUTS - 1)).kept(), "the last input does not come back");
            d.b.check(ghost(o, Draft.INPUTS).isEmpty(), "an output was marked");
            h.succeed();
        });
    }

    private static void onlySamplesInViewAreActive(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        d.ready(() -> {
            TerminalMenu menu = d.open(d.b).menu;
            d.b.check(inView(menu).equals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8)), "a crafting recipe shows " + inView(menu));
            d.screens.getFirst().send(TerminalMenu.MODE, buf -> buf.writeBoolean(true));
            List<List<Integer>> places = new ArrayList<>();
            for (int row : new int[] {0, 5, 24}) {
                menu.relayout(menu.rows(), row);
                List<Integer> wanted = new ArrayList<>();
                for (int i = 0; i < 9; i++) wanted.add(3 * row + i);
                for (int i = 0; i < 3; i++) wanted.add(Draft.INPUTS + row + i);
                d.b.check(inView(menu).equals(wanted), "at row " + row + " it shows " + inView(menu));
                List<Integer> at = new ArrayList<>();
                for (var s : menu.slots) if (menu.isSample(s)) { at.add(s.x); at.add(s.y); }
                places.add(at);
                for (int i = 0; i < menu.slots.size(); i++) d.b.same(menu.slots.get(i).index, i, "slot number");
            }
            d.b.check(places.stream().distinct().count() == 1, "the samples do not lie in the same places: " + places);
            menu.relayout(menu.rows(), 1_000);
            d.b.same(menu.recipeRow(), 24, "the furthest row");
            menu.relayout(menu.rows(), -5);
            d.b.same(menu.recipeRow(), 0, "the first row");
            h.succeed();
        });
    }
    private static List<Integer> inView(TerminalMenu menu) { return menu.slots.stream().filter(menu::isSample).map(menu::sampleIndex).toList(); }

    /** The part of a saved terminal that holds the recipe being written. */
    private static net.minecraft.nbt.CompoundTag draftIn(net.minecraft.nbt.CompoundTag tag) {
        if (tag.contains("inputs") && tag.contains("maker")) return tag;
        for (String key : tag.getAllKeys()) {
            net.minecraft.nbt.CompoundTag found = tag.get(key) instanceof net.minecraft.nbt.CompoundTag inner ? draftIn(inner) : null;
            if (found != null) return found;
        }
        return null;
    }

    private static void oldDraftKeepsItsOutputs(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            processing(o);
            for (int i = 0; i < 12; i++) sample(o, TerminalMenu.GHOST_INPUT + i, kinds(12).get(i), i + 1);
            BlockEntity be = h.getBlockEntity(T);
            var registries = h.getLevel().registryAccess();
            net.minecraft.nbt.CompoundTag saved = be.saveWithFullMetadata(registries);
            Draft now = ((dev.siliconics.terminal.TerminalEntity) BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), saved, registries)).terminal().draft();
            for (int i = 0; i < 12; i++) d.b.check(ItemStack.matches(now.samples.getItem(i), ghost(o, i)), "a new draft holds " + now.samples.getItem(i) + " at " + i);

            // Drafts of today differ from those of before only in this number.
            draftIn(saved).remove("inputs");
            Draft old = ((dev.siliconics.terminal.TerminalEntity) BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), saved, registries)).terminal().draft();
            for (int i = 0; i < 12; i++) {
                ItemStack got = old.samples.getItem(i < 9 ? i : Draft.INPUTS + i - 9);
                d.b.check(ItemStack.matches(got, ghost(o, i)), "an old draft holds " + got + " for its place " + i);
            }
            for (int i = 9; i < Draft.INPUTS; i++) d.b.check(old.samples.getItem(i).isEmpty(), "an output is among the inputs");
            h.succeed();
        });
    }

    private static void oldStickKeepsItsOutputs(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            List<ItemStack> twelve = new ArrayList<>();
            for (int i = 0; i < 12; i++) twelve.add(i == 2 || i == 9 ? ItemStack.EMPTY : new ItemStack(kinds(12).get(i), i + 1));
            ItemStack stick = RecipeStick.write(new Recipe("processing/old", new ResAmount(d.b.key(twelve.get(10).copyWithCount(1)), 11),
                    List.of(new Ingredient(List.of(d.b.key(twelve.getFirst())), 1)), List.of(), "press", false));
            stick.set(RecipeStick.LAYOUT.get(), ItemContainerContents.fromItems(twelve));
            o.menu.getSlot(TerminalMenu.WRITTEN).set(stick);
            h.runAfterDelay(2, () -> {
                for (int i = 0; i < 12; i++) {
                    ItemStack got = ghost(o, i < 9 ? i : Draft.INPUTS + i - 9);
                    d.b.check(ItemStack.matches(got, twelve.get(i)), "place " + i + " holds " + got);
                }
                for (int i = 9; i < Draft.INPUTS; i++) d.b.check(ghost(o, i).isEmpty(), "an output is among the inputs");
                // Written again it is in the new order, also with an input where the outputs were.
                sample(o, TerminalMenu.GHOST_INPUT + 10, Items.STICK, 3);
                o.send(TerminalMenu.WRITE_STICK);
                ItemStack fresh = written(o).copy();
                d.b.check(!ItemStack.matches(fresh, stick), "it was not written again");
                o.menu.getSlot(TerminalMenu.WRITTEN).set(ItemStack.EMPTY);
                o.send(TerminalMenu.CLEAR_DRAFT);
                h.runAfterDelay(2, () -> {
                    o.menu.getSlot(TerminalMenu.WRITTEN).set(fresh);
                    h.runAfterDelay(2, () -> {
                        d.b.check(ghost(o, 10).is(Items.STICK) && ghost(o, 10).getCount() == 3, "the eleventh input is " + ghost(o, 10));
                        d.b.check(ItemStack.matches(ghost(o, Draft.INPUTS + 1), twelve.get(10)), "the output is " + ghost(o, Draft.INPUTS + 1));
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void recipeScales(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            int out = Draft.INPUTS + 26;
            sample(o, TerminalMenu.GHOST_INPUT, Items.COBBLESTONE, 6);
            scale(o, 2, false);
            d.b.same(amountOf(o, 0), 1, "a crafting recipe");
            processing(o);
            scale(o, 2, false);
            d.b.same(amountOf(o, 0), 2, "inputs alone");
            amount(o, 0, 6);
            o.menu.setCarried(new ItemStack(Items.WATER_BUCKET));
            o.slot(TerminalMenu.GHOST_INPUT + 40, 0, ClickType.PICKUP);
            o.menu.setCarried(ItemStack.EMPTY);
            sample(o, TerminalMenu.GHOST_INPUT + 80, Items.COMPASS, 1);
            o.slot(TerminalMenu.GHOST_INPUT + 80, 1, ClickType.QUICK_MOVE);
            sample(o, TerminalMenu.GHOST_INPUT + out, Items.STONE, 2);

            scale(o, 10, false);
            amounts(o, "times ten", 60, 10_000, 1, 20);
            d.b.check(ghost(o, 0).getCount() <= 64 && Ghost.of(ghost(o, 80)).kept() && Keys.marked(ghost(o, 40)) != null, "the samples lost what they are");
            scale(o, 3, true);
            amounts(o, "20 by three", 60, 10_000, 1, 20);
            scale(o, 5, true);
            amounts(o, "divided by five", 12, 2_000, 1, 4);
            for (int wrong : new int[] {0, 1, -2, 4, 100, Integer.MAX_VALUE, Integer.MIN_VALUE}) for (boolean divide : new boolean[] {true, false}) scale(o, wrong, divide);
            amounts(o, "with forged numbers", 12, 2_000, 1, 4);

            amount(o, 0, 500_000);
            scale(o, 2, false);
            amounts(o, "up to the most", 1_000_000, 4_000, 1, 8);
            scale(o, 2, false);
            amounts(o, "past the most", 1_000_000, 4_000, 1, 8);
            amount(o, 0, 333_334);
            scale(o, 3, false);
            amounts(o, "just past the most", 333_334, 4_000, 1, 8);
            h.succeed();
        });
    }
    private static void amounts(Open o, String when, long stone, long water, long mould, long made) {
        o.who.same(amountOf(o, 0), stone, "cobblestone " + when);
        o.who.same(amountOf(o, 40), water, "water " + when);
        o.who.same(amountOf(o, 80), mould, "the mould " + when);
        o.who.same(amountOf(o, Draft.INPUTS + 26), made, "stone made " + when);
    }

    private static void scalingNeedsTheRight(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        Bench other = new Bench(h);
        d.ready(() -> {
            Open mine = d.open(d.b);
            processing(mine);
            sample(mine, TerminalMenu.GHOST_INPUT, Items.COBBLESTONE, 2);
            sample(mine, TerminalMenu.GHOST_OUTPUT, Items.STONE, 2);
            var open = d.b.networks().access(d.terminal.id());
            d.b.networks().setAccess(d.terminal.id(), open.withPlayer(other.player.getUUID(), Set.of(Right.VIEW, Right.INSERT)));
            Open theirs = d.open(other);
            scale(theirs, 2, false);
            d.b.same(amountOf(mine, 0), 2, "without the right to craft");
            // Two players at one terminal: whoever comes second works on what the first one left.
            d.b.networks().setAccess(d.terminal.id(), open.withPlayer(other.player.getUUID(), Set.of(Right.VIEW, Right.INSERT, Right.CRAFT)));
            scale(theirs, 2, false);
            amount(mine, 0, 5);
            scale(theirs, 2, true);
            d.b.same(amountOf(theirs, 0), 5, "five does not go by two");
            d.b.same(amountOf(theirs, Draft.INPUTS), 4, "so the output stays too");
            scale(mine, 3, false);
            d.b.same(amountOf(theirs, 0), 15, "cobblestone for both");
            d.b.same(amountOf(theirs, Draft.INPUTS), 12, "stone for both");
            h.succeed();
        });
    }

    private static void largestRecipeFitsInAMessage(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            var registries = h.getLevel().registryAccess();
            var kinds = kinds(Draft.PLACES);
            List<TerminalMenu.Sample> in = new ArrayList<>(), out = new ArrayList<>();
            for (int i = 0; i < Draft.PLACES; i++) {
                List<ResKey> options = new ArrayList<>(List.of(d.b.key(new ItemStack(kinds.get(i)))));
                for (int j = 1; j < 64 && i < Draft.INPUTS; j++) options.add(ResKey.item("a_mod_with_a_long_name:a_thing_with_quite_a_long_name_too/" + i + "/" + j));
                (i < Draft.INPUTS ? in : out).add(new TerminalMenu.Sample(options.getFirst(), 1_000 + i, options));
            }
            d.b.check(TerminalMenu.fits(registries, in, out), "it does not fit");
            byte[] body = TerminalMenu.processing(registries, in, out);
            RegistryFriendlyByteBuf wire = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), registries);
            Packets.ToServer.CODEC.encode(wire, new Packets.ToServer("menu", Packets.pack(registries, buf -> {
                buf.writeVarInt(Integer.MAX_VALUE);
                buf.writeVarInt(TerminalMenu.FILL_PROCESSING);
                buf.writeBytes(body);
            })));
            d.b.check(wire.readableBytes() <= 32_767, "the message has " + wire.readableBytes() + " bytes");
            Packets.ToServer.CODEC.decode(wire);
            wire.release();
            o.send(TerminalMenu.FILL_PROCESSING, buf -> buf.writeBytes(body));
            int others = Ghost.of(ghost(o, 0)).options().size();
            d.b.check(others > 0, "every other choice was cut");
            for (int i = 0; i < Draft.PLACES; i++) {
                d.b.check(ghost(o, i).is(kinds.get(i)), "place " + i + " holds " + ghost(o, i));
                d.b.same(amountOf(o, i), 1_000 + i, "place " + i);
                d.b.same(Ghost.of(ghost(o, i)).options().size(), i < Draft.INPUTS ? others : 0, "choices at " + i);
            }
            h.succeed();
        });
    }

    /** From the samples through a file on the drives, the plan and a machine card into a chest and back, with every item counted. */
    private static void longRecipeIsMade(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        BlockPos west = new BlockPos(10, 1, 14), east = west.east();
        var type = net.minecraft.world.level.block.ChestBlock.TYPE;
        var chest = Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH);
        h.setBlock(west, chest.setValue(type, net.minecraft.world.level.block.state.properties.ChestType.RIGHT));
        h.setBlock(east, chest.setValue(type, net.minecraft.world.level.block.state.properties.ChestType.LEFT));
        // The terminal has the computer's own port.
        d.computer.setItem(Computer.PCIE, Bench.stack("nic", 1));
        d.b.fine(d.b.cable(A, Direction.EAST, west, Direction.NORTH));
        CardsTests.fit(d.b, CardsTests.plate(d.b, west, Direction.NORTH), CardsTests.card("machine_card", CardsTests.mode(dev.siliconics.automation.Mode.IMPORT).withMaker("mixer")));
        h.onEachTick(() -> d.b.energy(A));
        int ins = 30, outs = 5, runs = 2;
        var kinds = kinds(ins + outs);
        // The machine: it turns each whole set in the chest into what the recipe makes.
        long[] sets = {0};
        h.onEachTick(() -> {
            var halves = List.of(CardsTests.chest(h, west), CardsTests.chest(h, east));
            long[] found = new long[ins];
            for (int i = 0; i < ins; i++) for (var half : halves) found[i] += CardsTests.held(half, kinds.get(i));
            if (found[0] == 0) {
                for (long n : found) d.b.same(n, 0, "part of a set");
                return;
            }
            for (int i = 0; i < ins; i++) d.b.same(found[i], found[0] * (i + 1), kinds.get(i) + " in the chest");
            for (var half : halves) half.clearContent();
            for (int i = 0; i < outs; i++) halves.getFirst().setItem(i, new ItemStack(kinds.get(ins + i), (int) found[0] * (i + 1)));
            sets[0] += found[0];
        });
        d.ready(() -> {
            Open o = d.open(d.b);
            o.send(TerminalMenu.TO, buf -> buf.writeVarInt(Draft.To.DRIVES.ordinal()));
            o.send(TerminalMenu.MAKER, buf -> buf.writeUtf("mixer"));
            processing(o);
            for (int i = 0; i < ins; i++) {
                sample(o, TerminalMenu.GHOST_INPUT + i, kinds.get(i), i + 1);
                d.put(d.b.key(new ItemStack(kinds.get(i))), (long) runs * (i + 1) + 7);
            }
            for (int i = 0; i < outs; i++) sample(o, TerminalMenu.GHOST_OUTPUT + i, kinds.get(ins + i), i + 1);
            o.send(TerminalMenu.WRITE_STICK);
            var files = dev.siliconics.automation.RecipeFiles.of(d.b.network(d.computer));
            d.b.same(files.size(), 1, "files");
            d.b.same(files.getFirst().recipe().inputs().size(), ins, "inputs in the file");
            d.b.same(files.getFirst().recipe().extras().size(), outs - 1, "other outputs in the file");
        });
        h.runAfterDelay(40, () -> CardsTests.start(d.b, d.b.network(d.computer), d.b.key(new ItemStack(kinds.get(ins))), runs));
        h.runAfterDelay(41, () -> h.succeedWhen(() -> {
            d.b.check(d.b.network(d.computer).jobs().jobs().isEmpty(), "the job is still running");
            d.b.same(sets[0], runs, "sets made");
            for (int i = 0; i < ins; i++) d.b.same(d.count(d.b.key(new ItemStack(kinds.get(i)))), 7, kinds.get(i) + " left");
            for (int i = 0; i < outs; i++) d.b.same(d.count(d.b.key(new ItemStack(kinds.get(ins + i)))), (long) runs * (i + 1), kinds.get(ins + i) + " made");
            for (BlockPos half : List.of(west, east)) d.b.check(CardsTests.chest(h, half).isEmpty(), "something is still in the chest");
        }));
    }

    private static void samplesFromBeforeAmountsLoad(GameTestHelper h) {
        Bench b = new Bench(h);
        var ops = net.minecraft.nbt.NbtOps.INSTANCE;
        net.minecraft.nbt.CompoundTag fluid = new net.minecraft.nbt.CompoundTag(), kept = new net.minecraft.nbt.CompoundTag();
        fluid.putString("fluid", "minecraft:water");
        fluid.putLong("mb", 1_000);
        kept.putBoolean("kept", true);
        ItemStack water = new ItemStack(Items.WATER_BUCKET), mould = new ItemStack(Items.BRICK, 5);
        Ghost.set(water, Ghost.CODEC.parse(ops, fluid).getOrThrow());
        Ghost.set(mould, Ghost.CODEC.parse(ops, kept).getOrThrow());
        b.check(Ghost.of(water).isFluid() && Ghost.amount(water) == 1_000, "the water is " + Ghost.of(water));
        b.check(Ghost.of(mould).kept() && Ghost.amount(mould) == 5, "the mould stands for " + Ghost.amount(mould));
        h.succeed();
    }

    private static void wheelStepsToWholeAmounts(GameTestHelper h) {
        Bench b = new Bench(h);
        b.same(Ghost.step(1, 1, false, false), 2, "an item up");
        b.same(Ghost.step(1, 1, false, true), 10, "with shift");
        b.same(Ghost.step(15, -1, false, true), 10, "down to a whole step");
        b.same(Ghost.step(1, -1, false, false), 1, "no less than one");
        b.same(Ghost.step(150, 1, true, false), 200, "an uneven fluid amount");
        b.same(Ghost.step(1_000, 2, true, true), 3_000, "two notches");
        b.same(Ghost.step(100, -1, true, false), 1, "the least of a fluid");
        b.same(Ghost.step(Ghost.MOST, 1, true, true), Ghost.MOST, "no more than the most");
        h.succeed();
    }

    private static void deskTerminalTakesItsCableAtTheBack(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(A, "ssd");
        b.machine("terminal", T, Direction.EAST);
        String problem = b.cable(A, Direction.SOUTH, T, Direction.NORTH);
        b.check("siliconics.lay.no_port".equals(problem), "a cable at the side says " + problem);
        var point = dev.siliconics.cable.CableItem.point(h.getLevel(), b.player, h.absolutePos(T), Direction.UP, 1, ItemStack.EMPTY);
        b.check(point != null && point.cell().equals(h.absolutePos(T.west())), "a click on top does not go to the back: " + point);
        b.fine(b.cable(A, Direction.SOUTH, T, Direction.WEST));
        h.succeed();
    }

    private static void terminalNeedsAComputer(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        d.ready(() -> {
            d.put("minecraft:stone", 10);
            Open o = d.open(d.b);
            h.runAfterDelay(10, () -> {
                ResKey stone = d.b.key("minecraft:stone");
                int id = o.id(stone);
                d.computer.removeItem(Computer.RAM, 1);
                h.runAfterDelay(10, () -> {
                    o.click(id, 0, false);
                    d.b.check(o.carried().isEmpty(), "taken without a computer");
                    d.b.check(o.entry(stone) == null, "the list is still shown");
                    d.b.check(!o.menu.down().isEmpty(), "the screen does not say why");
                    h.succeed();
                });
            });
        });
    }

    private static void terminalSaysWhereThingsAre(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        d.ready(() -> {
            d.computer.rename("Vault");
            d.put("minecraft:stone", 10);
            Open o = d.open(d.b);
            h.runAfterDelay(10, () -> {
                int id = o.id(d.b.key("minecraft:stone"));
                o.send(TerminalMenu.WHERE, buf -> buf.writeVarInt(id + 1));
                h.runAfterDelay(8, () -> {
                    List<TerminalMenu.Place> at = o.menu.places(id);
                    d.b.same(at.size(), 1, "places");
                    d.b.same(at.getFirst().count(), 10, "stone there");
                    d.b.check(at.getFirst().name().getString().equals("Vault"), "it is in " + at.getFirst().name().getString());
                    h.succeed();
                });
            });
        });
    }

    private static void filesSaveToTheDrives(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            o.send(TerminalMenu.TO, buf -> buf.writeVarInt(dev.siliconics.terminal.Draft.To.DRIVES.ordinal()));
            sample(o, TerminalMenu.GHOST_INPUT, Items.OAK_PLANKS, 1);
            sample(o, TerminalMenu.GHOST_INPUT + 3, Items.OAK_PLANKS, 1);
            o.send(TerminalMenu.WRITE_STICK);
            o.send(TerminalMenu.SHOW_FILES, buf -> buf.writeBoolean(true));
            d.b.check(written(o).isEmpty(), "a stick was written too");
            h.runAfterDelay(10, () -> {
                d.b.same(o.menu.files().size(), 1, "files listed");
                var row = o.menu.files().getFirst();
                d.b.check(row.name().equals("stick.rci") && row.drives(), "listed as " + row.name());
                d.b.check(o.seen.entries().stream().noneMatch(e -> e.count() > 0), "the file is among the items");
                // A wrong name means the list moved on since the click, so nothing may go.
                o.send(TerminalMenu.DELETE_FILE, buf -> { buf.writeVarInt(0); buf.writeUtf("other.rci"); });
                d.b.same(dev.siliconics.automation.RecipeFiles.of(d.b.network(d.computer)).size(), 1, "files after a stale click");
                o.send(TerminalMenu.CLEAR_DRAFT);
                o.send(TerminalMenu.OPEN_FILE, buf -> { buf.writeVarInt(0); buf.writeUtf("stick.rci"); });
                d.b.check(o.menu.getSlot(TerminalMenu.GHOST_INPUT + 3).getItem().is(Items.OAK_PLANKS), "the file did not open");
                o.send(TerminalMenu.DELETE_FILE, buf -> { buf.writeVarInt(0); buf.writeUtf("stick.rci"); });
                d.b.check(dev.siliconics.automation.RecipeFiles.of(d.b.network(d.computer)).isEmpty(), "the file is still there");
                h.succeed();
            });
        });
    }

    private static void warningMonitorTellsFaults(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        b.machine("warning_monitor", T, Direction.SOUTH);
        b.fine(b.cable(A, Direction.SOUTH, T, Direction.NORTH));
        h.runAfterDelay(50, () -> {
            b.check(alarm(h) == Alarm.NONE, "a healthy network shows " + alarm(h));
            c.bay().drives().getFirst().fail();
        });
        h.runAfterDelay(100, () -> {
            b.check(alarm(h) == Alarm.FAULT, "a failed drive shows " + alarm(h));
            c.removeItem(Computer.SATA, 1);
            c.removeItem(Computer.RAM, 1);
        });
        h.runAfterDelay(150, () -> {
            b.check(alarm(h) == Alarm.FAULT, "a computer without RAM shows " + alarm(h));
            h.succeed();
        });
    }
    private static Alarm alarm(GameTestHelper h) { return h.getBlockState(T).getValue(dev.siliconics.terminal.WarningMonitorBlock.ALARM); }

    private static void stickHoldsGridRecipe(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            o.menu.getSlot(TerminalMenu.STICK).set(new ItemStack(RecipeStick.ITEM.get(), 3));
            sample(o, TerminalMenu.GHOST_INPUT, Items.OAK_PLANKS, 7);
            sample(o, TerminalMenu.GHOST_INPUT + 3, Items.OAK_PLANKS, 7);
            o.send(TerminalMenu.WRITE_STICK);
            Recipe r = RecipeStick.read(written(o));
            d.b.check(r != null, "the stick is blank");
            d.b.check(r.fabricated() && r.maker().isEmpty(), "not a fabricator recipe");
            d.b.same(r.result().amount(), 4, "sticks made");
            d.b.same(r.inputs().stream().mapToLong(Ingredient::count).sum(), 2, "planks used");
            d.b.check(r.inputs().getFirst().options().getFirst().equals(d.b.key("minecraft:oak_planks")), "the plank in the grid is not preferred");
            d.b.check(r.inputs().getFirst().options().contains(d.b.key("minecraft:spruce_planks")), "other planks are not accepted");
            d.b.same(o.menu.getSlot(TerminalMenu.STICK).getItem().getCount(), 2, "blank sticks left");
            d.b.check(written(o).getHoverName().getString().equals("stick.rci"), "the file is called " + written(o).getHoverName().getString());

            // Writing again changes the file on the same stick.
            for (int i = 0; i < 9; i++) sample(o, TerminalMenu.GHOST_INPUT + i, i < 3 ? Items.MILK_BUCKET : i == 4 ? Items.EGG : i < 6 ? Items.SUGAR : Items.WHEAT, 1);
            o.send(TerminalMenu.FILE, buf -> buf.writeUtf("My Cake/..!"));
            o.send(TerminalMenu.WRITE_STICK);
            Recipe cake = RecipeStick.read(written(o));
            d.b.check(cake.extras().equals(List.of(new ResAmount(d.b.key("minecraft:bucket"), 3))), "extras are " + cake.extras());
            d.b.same(o.menu.getSlot(TerminalMenu.STICK).getItem().getCount(), 2, "blank sticks left after writing again");
            d.b.check(written(o).getHoverName().getString().equals("my_cake.rci"), "the file is called " + written(o).getHoverName().getString());
            ItemStack cakeStick = written(o).copy();

            // A processing recipe is set by hand and takes nothing from the player.
            o.send(TerminalMenu.CLEAR_DRAFT);
            o.menu.getSlot(TerminalMenu.WRITTEN).set(ItemStack.EMPTY);
            o.send(TerminalMenu.MODE, buf -> buf.writeBoolean(true));
            sample(o, TerminalMenu.GHOST_INPUT, Items.RAW_IRON, 2);
            sample(o, TerminalMenu.GHOST_OUTPUT, Items.IRON_INGOT, 2);
            o.send(TerminalMenu.MAKER, buf -> buf.writeUtf("blast"));
            o.send(TerminalMenu.WRITE_STICK);
            Recipe smelt = RecipeStick.read(written(o));
            d.b.check(smelt != null && !smelt.fabricated() && smelt.maker().equals("blast"), "not a processing recipe: " + smelt);
            d.b.check(smelt.result().equals(new ResAmount(d.b.key("minecraft:iron_ingot"), 2)), "result " + smelt.result());
            d.b.check(smelt.inputs().equals(List.of(new Ingredient(List.of(d.b.key("minecraft:raw_iron")), 2))), "inputs " + smelt.inputs());
            d.b.check(written(o).getHoverName().getString().equals("iron_ingot.rci"), "the file is called " + written(o).getHoverName().getString());

            // As in GregTech: a fluid, a circuit that comes back after each run, and an input that a tag lets others stand in for.
            o.send(TerminalMenu.CLEAR_DRAFT);
            o.menu.getSlot(TerminalMenu.WRITTEN).set(ItemStack.EMPTY);
            o.send(TerminalMenu.MODE, buf -> buf.writeBoolean(true));
            o.menu.setCarried(new ItemStack(Items.WATER_BUCKET));
            o.slot(TerminalMenu.GHOST_INPUT, 0, ClickType.PICKUP);
            o.menu.setCarried(ItemStack.EMPTY);
            sample(o, TerminalMenu.GHOST_INPUT + 1, Items.COMPASS, 1);
            o.slot(TerminalMenu.GHOST_INPUT + 1, 1, ClickType.QUICK_MOVE);
            sample(o, TerminalMenu.GHOST_OUTPUT, Items.CLAY_BALL, 4);
            o.send(TerminalMenu.MAKER, buf -> buf.writeUtf("mixer"));
            o.send(TerminalMenu.WRITE_STICK);
            Recipe mix = RecipeStick.read(written(o));
            d.b.check(mix != null, "the mixer recipe was not written");
            d.b.check(mix.inputs().contains(new Ingredient(List.of(dev.siliconics.core.ResKey.fluid("minecraft:water")), 1_000)), "no water in " + mix.inputs());
            d.b.check(mix.inputs().contains(new Ingredient(List.of(d.b.key("minecraft:compass")), 1)), "no circuit in " + mix.inputs());
            d.b.check(mix.extras().contains(new ResAmount(d.b.key("minecraft:compass"), 1)), "the circuit does not come back: " + mix.extras());

            // A written stick put back in opens its file.
            o.menu.getSlot(TerminalMenu.WRITTEN).set(cakeStick);
            h.runAfterDelay(2, () -> {
                d.b.check(!o.menu.draft().processing(), "the cake opened as a processing recipe");
                d.b.check(o.menu.getSlot(TerminalMenu.GHOST_INPUT + 4).getItem().is(Items.EGG), "the egg is not in the middle");
                d.b.check(o.menu.draft().file().equals("my_cake"), "the name was lost: " + o.menu.draft().file());
                o.send(TerminalMenu.WRITE_STICK);
                d.b.check(ItemStack.matches(cakeStick, written(o)), "writing the opened file changed it");
                h.succeed();
            });
        });
    }

    private static void samplesNeverDrop(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            sample(o, TerminalMenu.GHOST_INPUT, Items.DIAMOND, 5);
            o.menu.getSlot(TerminalMenu.STICK).set(new ItemStack(RecipeStick.ITEM.get(), 2));
            var again = (dev.siliconics.terminal.TerminalEntity) reload(h, BlockEntity.class.cast(h.getBlockEntity(T)));
            d.b.check(again.terminal().draft().samples.getItem(0).is(Items.DIAMOND), "the samples were lost in a save");
            h.getLevel().destroyBlock(h.absolutePos(T), false);
            h.runAfterDelay(2, () -> {
                d.b.same(dropped(h, Items.DIAMOND), 0, "diamonds dropped");
                d.b.same(dropped(h, RecipeStick.ITEM.get()), 2, "sticks dropped");
                h.succeed();
            });
        });
    }

    private static void breakingTerminalDropsGrid(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            Open o = d.open(d.b);
            o.grid(0, new ItemStack(Items.DIAMOND, 5));
            o.menu.getSlot(TerminalMenu.STICK).set(new ItemStack(RecipeStick.ITEM.get()));
            o.menu.getSlot(0).set(new ItemStack(Terminals.VIEW_CARD.get()));
            d.b.player.closeContainer();
            h.destroyBlock(T);
            // A wall terminal gives its contents back even to a player in creative mode, who gets no part.
            d.b.check(o.menu.stillValid(d.b.player) == false, "the screen stayed usable");
            BlockPos wall = new BlockPos(12, 2, 10);
            h.setBlock(wall.below(), Blocks.STONE);
            d.b.fine(Laying.place(d.b.player, h.absolutePos(wall), Direction.DOWN, Terminals.CRAFTING_WALL, new ItemStack(Terminals.CRAFTING_WALL.item().get()), 0));
            CableEntity cable = d.b.bundle(wall);
            var part = (dev.siliconics.terminal.TerminalPart) cable.part(Side.ALL[Direction.DOWN.ordinal()]);
            part.device().grid().setItem(0, new ItemStack(Items.EMERALD, 3));
            cable.remove(part, false, false);
            h.runAfterDelay(2, () -> {
                d.b.same(dropped(h, Items.DIAMOND), 5, "diamonds dropped");
                d.b.same(dropped(h, RecipeStick.ITEM.get()), 1, "sticks dropped");
                d.b.same(dropped(h, Terminals.VIEW_CARD.get()), 1, "cards dropped");
                d.b.same(dropped(h, Items.EMERALD), 3, "emeralds from the wall terminal");
                h.succeed();
            });
        });
    }

    private static long dropped(GameTestHelper h, net.minecraft.world.item.Item item) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, h.getBounds().inflate(2), e -> e.getItem().is(item)).stream().mapToLong(e -> e.getItem().getCount()).sum();
    }

    private static void fluidFillsBucket(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        d.ready(() -> {
            ResKey water = Keys.in(h.getLevel().registryAccess()).of(net.minecraft.world.level.material.Fluids.WATER, net.minecraft.core.component.DataComponentPatch.EMPTY);
            d.put(water, 1_500);
            Open o = d.open(d.b);
            h.runAfterDelay(10, () -> {
                o.menu.setCarried(new ItemStack(Items.BUCKET));
                o.left(water);
                d.b.check(o.carried().is(Items.WATER_BUCKET), "the bucket holds " + o.carried());
                d.b.same(d.count(water), 500, "water left");
                o.menu.setCarried(new ItemStack(Items.BUCKET));
                o.left(water);
                d.b.check(o.carried().is(Items.BUCKET), "half a bucket filled a bucket");
                d.b.same(d.count(water), 500, "water left");

                o.menu.setCarried(new ItemStack(Items.WATER_BUCKET));
                o.click(-1, 1, false);
                d.b.check(o.carried().is(Items.BUCKET), "the bucket was not emptied");
                d.b.same(d.count(water), 1_500, "water stored");
                o.menu.setCarried(new ItemStack(Items.WATER_BUCKET));
                o.left(water);
                d.b.check(o.carried().is(Items.BUCKET), "a full bucket on the entry empties into it");
                d.b.same(d.count(water), 2_500, "water stored");

                o.menu.setCarried(new ItemStack(Items.BUCKET, 16));
                o.left(water);
                d.b.same(o.holds(Items.BUCKET), 15, "empty buckets");
                d.b.same(o.holds(Items.WATER_BUCKET), 1, "full buckets");
                d.b.same(d.count(water), 1_500, "water left");
                h.succeed();
            });
        });
    }

    private static void wallTerminalWorksOnACable(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        BlockPos far = new BlockPos(5, 1, 16), through = new BlockPos(5, 1, 13);
        b.computer(far);
        b.fine(b.cable(A, Direction.SOUTH, far, Direction.NORTH));
        h.runAfterDelay(2, () -> {
            CableEntity cable = b.bundle(through);
            b.check(cable != null, "no cable to fasten to");
            int run = cable.strands().getFirst().run();
            b.fine(Laying.place(b.player, h.absolutePos(through), Direction.UP, Terminals.WALL, new ItemStack(Terminals.WALL.item().get()), run));
            h.runAfterDelay(8, () -> {
                var part = (dev.siliconics.terminal.TerminalPart) cable.part(Side.ALL[Direction.UP.ordinal()]);
                b.check(part.device().network() == b.network(c), "the wall terminal is not in the network");
                b.network(c).insert(null, 0, b.key("minecraft:stone"), 7, true);
                Open o = new Open(b, part.device());
                for (int i = 0; i < 8; i++) o.tick();
                b.same(o.entry(b.key("minecraft:stone")).count(), 7, "stone listed");
                o.left(b.key("minecraft:stone"));
                b.same(o.carried().getCount(), 7, "stone taken");
                h.succeed();
            });
        });
    }

    private static void unpoweredTerminalGivesNothing(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        d.ready(() -> {
            d.put("minecraft:stone", 10);
            Open o = d.open(d.b);
            h.runAfterDelay(10, () -> {
                ResKey stone = d.b.key("minecraft:stone");
                int id = o.id(stone);
                d.b.drain(d.computer);
                h.runAfterDelay(30, () -> {
                    d.b.check(d.terminal.network() == null, "the terminal runs without power");
                    o.click(id, 0, false);
                    d.b.check(o.carried().isEmpty(), "taken through a dead terminal");
                    d.b.check(o.seen.entries().isEmpty(), "a dead terminal still lists things");
                    h.succeed();
                });
            });
        });
    }

    private static void terminalContentsSurviveASave(GameTestHelper h) {
        Desk d = new Desk(h, "crafting_terminal");
        d.ready(() -> {
            d.terminal.grid().setItem(4, new ItemStack(Items.DIAMOND, 5));
            d.terminal.cards().setItem(2, new ItemStack(Terminals.VIEW_CARD.get()));
            BlockPos wall = new BlockPos(12, 2, 10);
            h.setBlock(wall.below(), Blocks.STONE);
            d.b.fine(Laying.place(d.b.player, h.absolutePos(wall), Direction.DOWN, Terminals.CRAFTING_WALL, new ItemStack(Terminals.CRAFTING_WALL.item().get()), 0));
            CableEntity cable = d.b.bundle(wall);
            Side down = Side.ALL[Direction.DOWN.ordinal()];
            ((dev.siliconics.terminal.TerminalPart) cable.part(down)).device().grid().setItem(TerminalAccess.STICK, new ItemStack(RecipeStick.ITEM.get()));

            var block = (dev.siliconics.terminal.TerminalEntity) reload(h, BlockEntity.class.cast(h.getBlockEntity(T)));
            d.b.same(block.terminal().grid().getItem(4).getCount(), 5, "diamonds after loading");
            d.b.check(block.terminal().cards().getItem(2).is(Terminals.VIEW_CARD.get()), "the card was lost");
            var again = (dev.siliconics.terminal.TerminalPart) ((CableEntity) reload(h, cable)).part(down);
            d.b.check(again.device().grid().getItem(TerminalAccess.STICK).is(RecipeStick.ITEM.get()), "the stick in the wall terminal was lost");
            h.succeed();
        });
    }

    private static BlockEntity reload(GameTestHelper h, BlockEntity be) {
        var registries = h.getLevel().registryAccess();
        return BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), be.saveWithFullMetadata(registries), registries);
    }

    /** Two view cards filled with each other in turn would soon be too large to send or to save. */
    private static void samplesStaySmall(GameTestHelper h) {
        Bench b = new Bench(h);
        Keys keys = Keys.in(h.getLevel().registryAccess());
        ItemStack one = new ItemStack(Terminals.VIEW_CARD.get()), two = new ItemStack(Terminals.VIEW_CARD.get());
        for (int round = 0; round < 8; round++) {
            ItemStack into = round % 2 == 0 ? one : two, sample = round % 2 == 0 ? two : one;
            b.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, into);
            into.use(h.getLevel(), b.player, net.minecraft.world.InteractionHand.MAIN_HAND);
            var menu = b.player.containerMenu;
            b.check(menu != b.player.inventoryMenu, "the card did not open");
            menu.setCarried(round == 0 ? new ItemStack(Items.STONE) : sample.copy());
            for (int i = 0; i < ViewFilterCard.SAMPLES; i++) menu.clicked(i, 0, ClickType.PICKUP, b.player);
            menu.setCarried(ItemStack.EMPTY);
            b.player.closeContainer();
            if (round == 0) b.check(ViewFilterCard.filter(List.of(one)).test(b.key("minecraft:stone")) && !ViewFilterCard.filter(List.of(one)).test(b.key("minecraft:dirt")), "a plain sample was not taken");
        }
        for (ItemStack card : List.of(one, two)) {
            int size = keys.of(card).data().length();
            b.check(size > 0 && size < 400_000, "a card holds " + size + " letters of data");
        }
        h.succeed();
    }

    /** The message of a click may arrive after the death of the player, whose pockets have been emptied by then. */
    private static void deadPlayerTakesNothing(GameTestHelper h) {
        Desk d = new Desk(h, "terminal");
        Bench other = new Bench(h);
        d.ready(() -> {
            d.b.networks().setAccess(d.terminal.id(), d.b.networks().access(d.terminal.id()).withPlayer(other.player.getUUID(), Set.of(Right.values())));
            d.put("minecraft:stone", 64);
            Open o = d.open(other);
            h.runAfterDelay(10, () -> {
                int stone = o.id(d.b.key("minecraft:stone"));
                other.player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                o.click(stone, 0, true);
                d.b.same(d.count("minecraft:stone"), 64, "stone after a spectator took some");
                other.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                other.player.setHealth(0);
                o.click(stone, 0, true);
                d.b.same(d.count("minecraft:stone"), 64, "stone after a dead player took some");
                other.player.setHealth(20);
                o.click(stone, 0, true);
                d.b.same(d.count("minecraft:stone"), 0, "stone after a living player took it");
                h.succeed();
            });
        });
    }

    /** A written stick replaces the recipe that everybody at the terminal sees. */
    private static void stickNeedsTheCraftRight(GameTestHelper h) {
        Desk d = new Desk(h, "pattern_terminal");
        Bench other = new Bench(h);
        d.ready(() -> {
            ItemStack stick = CardsTests.stick(d.b, "minecraft:stick", 4, true, "", List.of(), "minecraft:oak_planks", 2);
            Open mine = d.open(d.b);
            d.b.check(mine.menu.getSlot(TerminalMenu.WRITTEN).mayPlace(stick), "the owner cannot put in a stick");
            for (var rights : List.of(Set.of(Right.VIEW, Right.INSERT), Set.of(Right.VIEW, Right.INSERT, Right.CRAFT))) {
                d.b.networks().setAccess(d.terminal.id(), d.b.networks().access(d.terminal.id()).withPlayer(other.player.getUUID(), rights));
                d.b.check(d.open(other).menu.getSlot(TerminalMenu.WRITTEN).mayPlace(stick) == rights.contains(Right.CRAFT), "with " + rights + " a stick is wrongly taken or refused");
            }
            h.succeed();
        });
    }

    private static void viewCardLimitsTheList(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack card = new ItemStack(Terminals.VIEW_CARD.get());
        ResKey stone = b.key("minecraft:stone"), dirt = b.key("minecraft:dirt");
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(net.minecraft.world.level.material.Fluids.WATER, net.minecraft.core.component.DataComponentPatch.EMPTY);
        b.check(ViewFilterCard.filter(List.of(card)).test(dirt), "an empty card hides things");
        card.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE), new ItemStack(Items.WATER_BUCKET))));
        var shown = ViewFilterCard.filter(List.of(ItemStack.EMPTY, card));
        b.check(shown.test(stone) && !shown.test(dirt), "the card does not limit what is shown");
        b.check(shown.test(water), "a sample bucket does not show its fluid");
        h.succeed();
    }
}
