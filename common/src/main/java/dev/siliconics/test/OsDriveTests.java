package dev.siliconics.test;

import dev.siliconics.Packets;
import dev.siliconics.automation.Crontab;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.ComputerMenu;
import dev.siliconics.computer.DesktopMenu;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.computer.Hardware;
import dev.siliconics.computer.OsDrives;
import dev.siliconics.computer.OsLabel;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.gear.MapView;
import dev.siliconics.gear.Router;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.rack.RackEntity;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The drive that holds the jobs and the address of a computer. */
final class OsDriveTests {
    private static final BlockPos A = new BlockPos(4, 1, 4), B = new BlockPos(10, 1, 4);
    private static final String HELLO = "when computer starts do\necho hello\nend", DAILY = "every day do\necho hi\nend";

    private OsDriveTests() {}

    static void register() {
        SharedGameTests.add("osDrivesAreSaved", 20, OsDriveTests::osDrivesAreSaved);
        SharedGameTests.add("osDriveRefusals", 20, OsDriveTests::osDriveRefusals);
        SharedGameTests.add("burntOsDriveIsForgotten", 20, OsDriveTests::burntOsDriveIsForgotten);
        SharedGameTests.add("osDriveCarriesItsJobs", 40, OsDriveTests::osDriveCarriesItsJobs);
        SharedGameTests.add("brokenTowerDropsItsOsDrive", 40, OsDriveTests::brokenTowerDropsItsOsDrive);
        SharedGameTests.add("computerRunsWithoutOsDrive", 60, OsDriveTests::computerRunsWithoutOsDrive);
        SharedGameTests.add("osDriveAddsNoStorage", 160, OsDriveTests::osDriveAddsNoStorage);
        SharedGameTests.add("osDriveStaysInItsSlot", 20, OsDriveTests::osDriveStaysInItsSlot);
        SharedGameTests.add("copiedOsDriveDoesNothing", 60, OsDriveTests::copiedOsDriveDoesNothing);
        SharedGameTests.add("osDriveStartsJobsOnlyWhenFitted", 120, OsDriveTests::osDriveStartsJobsOnlyWhenFitted);
        SharedGameTests.add("rackServerKeepsItsOsDrive", 40, OsDriveTests::rackServerKeepsItsOsDrive);
        SharedGameTests.add("oldJobsMoveToAFreeDrive", 40, OsDriveTests::oldJobsMoveToAFreeDrive);
        SharedGameTests.add("oldComputerWithoutJobsGetsNothing", 40, OsDriveTests::oldComputerWithoutJobsGetsNothing);
        SharedGameTests.add("mapShowsTheAddressOfTheOsDrive", 40, OsDriveTests::mapShowsTheAddressOfTheOsDrive);
        SharedGameTests.add("oldScreenDoesNotWriteOnNewDrive", 40, OsDriveTests::oldScreenDoesNotWriteOnNewDrive);
        SharedGameTests.add("eraseGivesBackTheSameDrive", 60, OsDriveTests::eraseGivesBackTheSameDrive);
        SharedGameTests.add("shiftClickMakesNoOsDrive", 20, OsDriveTests::shiftClickMakesNoOsDrive);
    }

    private static OsDrives drives(Bench b) { return OsDrives.of(b.h.getLevel().getServer()); }
    private static void move(Computer from, Computer to) { to.setItem(Computer.OS, from.removeItem(Computer.OS, 1)); }
    private static void text(Bench b, Computer c, int job, String wanted) { b.check(c.tasks().text(job).equals(wanted), "job " + (job + 1) + " is '" + c.tasks().text(job) + "'"); }
    private static long hellos(Computer c) { return c.tasks().log().stream().filter(e -> e.text().getString().equals("hello")).count(); }

    /** As a chunk that unloads and loads again does it, with the saved form changed on the way. */
    private static Computer reload(Bench b, BlockPos at, java.util.function.Consumer<CompoundTag> change) {
        BlockPos pos = b.h.absolutePos(at);
        var level = b.h.getLevel();
        CompoundTag saved = level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess());
        change.accept(saved);
        level.removeBlockEntity(pos);
        BlockEntity loaded = BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess());
        level.setBlockEntity(loaded);
        b.networks().attach(loaded);
        return ((TowerCase) loaded).computer();
    }

    /** The form a tower was saved in before it had a slot for an OS drive. */
    private static void old(CompoundTag tower, int place, String job) {
        CompoundTag tag = tower.getCompound("device").orElseThrow();
        ListTag items = tag.getListOrEmpty("Items");
        items.removeIf(t -> t.asCompound().orElseThrow().getIntOr("Slot", 0) == Computer.OS);
        tag.remove("os");
        if (job.isEmpty()) return;
        ListTag jobs = new ListTag();
        for (int i = 0; i < Crontab.JOBS; i++) jobs.add(StringTag.valueOf(i == place ? job : ""));
        tag.put("jobs", jobs);
    }

    private static void act(Bench b, Bench who, net.minecraft.world.inventory.AbstractContainerMenu menu, int action, java.util.function.Consumer<RegistryFriendlyByteBuf> extra) {
        who.player.containerMenu = menu;
        Packets.receive(new Packets.ToServer("menu", Packets.pack(b.h.getLevel().registryAccess(), buf -> {
            buf.writeVarInt(menu.containerId);
            buf.writeVarInt(action);
            extra.accept(buf);
        })), who.player);
    }

    // ------------------------------------------------------------------ the drive itself
    private static void osDrivesAreSaved(GameTestHelper h) {
        Bench b = new Bench(h);
        UUID id = UUID.randomUUID();
        CompoundTag tag = new CompoundTag(), disk = new CompoundTag();
        disk.store("id", net.minecraft.core.UUIDUtil.CODEC, id);
        disk.putLong("number", 300);
        disk.putLong("host", 5);
        ListTag jobs = new ListTag(), disks = new ListTag();
        jobs.add(StringTag.valueOf(DAILY));
        disk.put("jobs", jobs);
        disks.add(disk);
        tag.put("disks", disks);
        OsDrives read = OsDrives.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        OsDisk back = OsDrives.CODEC.parse(NbtOps.INSTANCE, OsDrives.CODEC.encodeStart(NbtOps.INSTANCE, read).getOrThrow()).getOrThrow().disks().at(5);
        b.check(back != null && back.id().equals(id), "the drive is not in its computer");
        b.same(back.number(), 300, "number");
        b.check(back.job(0).equals(DAILY), "the job is '" + back.job(0) + "'");
        h.succeed();
    }

    private static void osDriveRefusals(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack stack = Bench.stack("hdd", 1);
        b.check(OsLabel.refusal(stack) == null, "a new drive is refused");
        for (Object[] c : new Object[][] {{0L, false, "", null}, {1L, false, "", "used"}, {0L, true, "", "failed"}, {0L, false, "raid1", "array"}}) {
            stack.set(Hardware.DRIVE_LABEL.get(), new DriveItem.Label(UUID.randomUUID(), 0, (Long) c[0], 1, (Boolean) c[1], (String) c[2], List.of()));
            String why = OsLabel.refusal(stack);
            b.check(c[3] == null ? why == null : ("siliconics.os.refused." + c[3]).equals(why), "wanted " + c[3] + ", got " + why);
        }
        h.succeed();
    }

    private static void burntOsDriveIsForgotten(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        ItemStack copy = c.getItem(Computer.OS).copy();
        UUID id = OsLabel.id(copy);
        Vec3 at = Vec3.atCenterOf(h.absolutePos(B));
        copy.getItem().onDestroyed(new ItemEntity(h.getLevel(), at.x, at.y, at.z, copy));
        b.check(drives(b).disks().disk(id) != null, "burning a copy deleted the drive");
        ItemStack only = c.removeItem(Computer.OS, 1);
        only.getItem().onDestroyed(new ItemEntity(h.getLevel(), at.x, at.y, at.z, only));
        b.check(drives(b).disks().disk(id) == null, "a burnt drive is still kept");
        h.succeed();
    }

    private static void osDriveStaysInItsSlot(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        ItemStack os = c.getItem(Computer.OS);
        b.check(!c.canPlaceItem(Computer.SATA, os), "an OS drive went in a storage slot");
        b.check(c.canPlaceItem(Computer.OS, os), "an OS drive does not go back in its slot");
        for (String wrong : new String[] {"nvme", "quantum_drive", "ram_16"}) b.check(!c.canPlaceItem(Computer.OS, Bench.stack(wrong, 1)), wrong + " went in the OS slot");
        for (String right : new String[] {"hdd", "hdd_16", "hdd_64", "hdd_archive", "ssd_16", "ssd", "ssd_enterprise"}) b.check(c.canPlaceItem(Computer.OS, Bench.stack(right, 1)), right + " does not go in the OS slot");
        Nas nas = ((NasEntity) b.machine("nas_4", B, Direction.NORTH)).nas();
        b.check(!nas.canPlaceItem(0, os) && nas.canPlaceItem(0, Bench.stack("hdd", 1)), "a NAS takes an OS drive");
        h.succeed();
    }

    private static void shiftClickMakesNoOsDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd", "ssd", "ssd", "ssd");
        ItemStack os = c.removeItem(Computer.OS, 1);
        b.player.setPos(Vec3.atCenterOf(h.absolutePos(A.north())));
        ComputerMenu menu = new ComputerMenu(1, b.player.getInventory(), c);
        b.player.getInventory().setItem(0, Bench.stack("hdd", 1));
        int bar = menu.slots.size() - 9;
        menu.quickMoveStack(b.player, bar);
        b.check(c.getItem(Computer.OS).isEmpty(), "a drive became an OS drive by shift and click");
        b.player.getInventory().setItem(0, os);
        menu.quickMoveStack(b.player, bar);
        b.check(!c.getItem(Computer.OS).isEmpty(), "an OS drive did not go back to its slot");
        h.succeed();
    }

    // ------------------------------------------------------------------ in a computer
    private static void osDriveCarriesItsJobs(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(A), two = b.computer(B);
        two.removeItem(Computer.OS, 1);
        one.tasks().write(0, HELLO);
        String address = one.address();
        b.check(!address.isEmpty(), "no address");
        move(one, two);
        text(b, two, 0, HELLO);
        text(b, one, 0, "");
        b.check(two.address().equals(address) && one.address().isEmpty(), "the address did not go with the drive");
        b.same(two.getItem(Computer.OS).get(Hardware.OS_LABEL.get()).jobs(), 1, "jobs on the label");
        h.succeed();
    }

    private static void brokenTowerDropsItsOsDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(A), two = b.computer(B);
        one.tasks().write(0, HELLO);
        h.getLevel().destroyBlock(h.absolutePos(A), true);
        h.runAfterDelay(3, () -> {
            ItemStack os = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(A)).inflate(2)).stream().map(ItemEntity::getItem).filter(OsLabel::on).findFirst().orElse(ItemStack.EMPTY);
            b.check(!os.isEmpty(), "the OS drive did not drop");
            two.setItem(Computer.OS, os.copy());
            text(b, two, 0, HELLO);
            h.succeed();
        });
    }

    private static void computerRunsWithoutOsDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        c.removeItem(Computer.OS, 1);
        h.runAfterDelay(10, () -> {
            b.check(c.on(), "the computer does not run");
            b.same(b.network(c).insert(null, 0, b.key("minecraft:cobblestone"), 64, true), 64, "stored");
            c.tasks().write(0, HELLO);
            text(b, c, 0, "");
            h.succeed();
        });
    }

    private static void osDriveAddsNoStorage(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        long capacity = c.capacityKb();
        int mounted = c.bay().drives().size();
        double watts = c.stats().drawWatts();
        ItemStack os = c.removeItem(Computer.OS, 1);
        b.same(c.capacityKb(), capacity, "capacity without the OS drive");
        b.same(c.bay().drives().size(), mounted, "drives without the OS drive");
        b.check(c.stats().drawWatts() == watts, "the OS drive draws power");
        c.setItem(Computer.OS, os);
        h.runAfterDelay(120, () -> {
            b.same(c.bay().drives().size(), 1, "drives that hold things");
            b.check(DriveItem.id(c.getItem(Computer.OS)) == null, "the OS drive was made a storage drive, which wears");
            h.succeed();
        });
    }

    private static void copiedOsDriveDoesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(A), two = b.computer(B);
        one.tasks().write(0, HELLO);
        ItemStack copy = one.getItem(Computer.OS).copy();
        two.setItem(Computer.OS, copy);
        b.check(two.os() == null, "the copy works");
        text(b, two, 0, "");
        text(b, one, 0, HELLO);
        // Once the first is gone, the second is the only one there is.
        one.setItem(Computer.OS, ItemStack.EMPTY);
        h.runAfterDelay(40, () -> {
            text(b, two, 0, HELLO);
            h.succeed();
        });
    }

    private static void osDriveStartsJobsOnlyWhenFitted(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(A), two = b.computer(B);
        two.removeItem(Computer.OS, 1);
        one.tasks().write(0, HELLO);
        h.runAfterDelay(20, () -> {
            b.check(two.on(), "the second computer does not run");
            move(one, two);
        });
        Computer[] back = {null};
        h.runAfterDelay(40, () -> {
            b.same(hellos(two), 1, "runs after it was fitted");
            back[0] = reload(b, B, tag -> {});
        });
        h.runAfterDelay(80, () -> {
            text(b, back[0], 0, HELLO);
            b.check(back[0].on(), "the computer did not come up again");
            b.same(hellos(back[0]), 0, "runs after the world was loaded");
            h.succeed();
        });
    }

    private static void rackServerKeepsItsOsDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        RackEntity rack = (RackEntity) b.machine("server_rack", A, Direction.NORTH);
        b.fine(rack.fit(b.player, Bench.stack("rack_server", 1), 0));
        Computer c = (Computer) rack.covering(0).device();
        c.setItem(Computer.BOARD, Bench.stack("motherboard_server", 1));
        c.setItem(Computer.OS, Bench.stack("ssd", 1));
        c.tasks().write(2, DAILY);
        String address = c.address();
        b.fine(rack.take(b.player, 0));
        var bag = b.player.getInventory();
        int at = bag.findSlotMatchingItem(bag.getNonEquipmentItems().stream().filter(s -> s.is(Bench.stack("rack_server", 1).getItem()) && s.has(dev.siliconics.rack.Rack.UNIT.get())).findFirst().orElseThrow());
        b.fine(rack.fit(b.player, bag.getItem(at), 5));
        Computer again = (Computer) rack.covering(5).device();
        text(b, again, 2, DAILY);
        b.check(again.address().equals(address), "the address changed from " + address + " to " + again.address());
        h.succeed();
    }

    // ------------------------------------------------------------------ computers from before
    private static void oldJobsMoveToAFreeDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(A, "ssd");
        Computer c = reload(b, A, tag -> old(tag, 2, DAILY));
        b.check(c.getItem(Computer.OS).is(Hardware.part("hdd")), "there is no free drive");
        text(b, c, 2, DAILY);
        b.check(c.getItem(Computer.SATA).is(Hardware.part("ssd")), "the other parts changed");
        // It moves once.
        Computer again = reload(b, A, tag -> {});
        ItemStack os = again.removeItem(Computer.OS, 1);
        b.check(OsLabel.on(os), "the free drive was not kept");
        b.check(reload(b, A, tag -> {}).getItem(Computer.OS).isEmpty(), "a second free drive");
        // Half built, without a board, it still gets one.
        again = reload(b, A, tag -> {
            old(tag, 0, DAILY);
            tag.getCompound("device").orElseThrow().getListOrEmpty("Items").removeIf(t -> t.asCompound().orElseThrow().getIntOr("Slot", 0) == Computer.BOARD);
        });
        b.check(again.getItem(Computer.BOARD).isEmpty(), "the board is still there");
        b.check(OsLabel.on(again.getItem(Computer.OS)), "no drive for a computer that lost its board");
        h.succeed();
    }

    private static void oldComputerWithoutJobsGetsNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(A, "ssd");
        b.check(reload(b, A, tag -> old(tag, 0, "")).getItem(Computer.OS).isEmpty(), "a free drive for nothing");
        h.succeed();
    }

    // ------------------------------------------------------------------ addresses and screens
    private static void mapShowsTheAddressOfTheOsDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(A), two = b.computer(B);
        two.removeItem(Computer.OS, 1);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.SOUTH));
        String address = one.address();
        h.runAfterDelay(5, () -> {
            b.check(shown(b, one, one).equals(address), "the map shows " + shown(b, one, one) + " for " + address);
            b.check(shown(b, one, two).equals(Router.address(two.id())), "a computer without an OS drive has another address");
            move(one, two);
            b.check(shown(b, one, two).equals(address) && shown(b, one, one).equals(Router.address(one.id())), "the address did not move on the map");
            h.succeed();
        });
    }
    private static String shown(Bench b, Computer from, Computer of) {
        return MapView.of(b.networks(), from.id()).nodes().stream().filter(n -> n.id() == of.id()).findFirst().orElseThrow().address();
    }

    private static void oldScreenDoesNotWriteOnNewDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        b.player.setPos(Vec3.atCenterOf(h.absolutePos(A.north())));
        UUID before = c.os().id();
        c.setItem(Computer.OS, Bench.stack("ssd", 1));
        DesktopMenu menu = new DesktopMenu(1, b.player.getInventory(), c);
        act(b, b, menu, DesktopMenu.WRITE, buf -> { buf.writeUUID(before); buf.writeVarInt(0); buf.writeUtf(DAILY, Crontab.LENGTH); });
        text(b, c, 0, "");
        act(b, b, menu, DesktopMenu.WRITE, buf -> { buf.writeUUID(c.os().id()); buf.writeVarInt(0); buf.writeUtf(DAILY, Crontab.LENGTH); });
        text(b, c, 0, DAILY);
        h.succeed();
    }

    private static void eraseGivesBackTheSameDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        c.setItem(Computer.OS, ItemStack.EMPTY);
        c.setItem(Computer.SATA, Bench.stack("hdd", 1));
        h.runAfterDelay(30, () -> {
            ItemStack used = c.removeItem(Computer.SATA, 1);
            UUID storage = DriveItem.id(used);
            c.setItem(Computer.OS, used);
            c.tasks().write(0, DAILY);
            UUID os = c.os().id();
            Bench stranger = new Bench(h);
            stranger.player.setGameMode(GameType.SURVIVAL);
            for (Bench who : List.of(stranger, b)) who.player.setPos(Vec3.atCenterOf(h.absolutePos(A.north())));
            act(b, stranger, new DesktopMenu(1, stranger.player.getInventory(), c), DesktopMenu.ERASE, buf -> buf.writeUUID(os));
            b.check(c.os() != null, "a stranger erased the drive");
            act(b, b, new DesktopMenu(1, b.player.getInventory(), c), DesktopMenu.ERASE, buf -> buf.writeUUID(os));
            b.check(c.os() == null && c.getItem(Computer.OS).isEmpty(), "the drive is still in");
            b.check(drives(b).disks().disk(os) == null, "what was on it is still kept");
            ItemStack back = b.player.getInventory().getNonEquipmentItems().stream().filter(s -> storage.equals(DriveItem.id(s))).findFirst().orElse(ItemStack.EMPTY);
            b.check(!back.isEmpty() && !OsLabel.on(back), "the drive did not come back as it was");
            b.check(c.canPlaceItem(Computer.SATA, back), "it does not store items again");
            h.succeed();
        });
    }
}
