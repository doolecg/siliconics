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
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.NbtOps;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.Tiles;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.rack.RackEntity;
import java.util.List;
import java.util.UUID;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.Constants;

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

    private static OsDrives drives(Bench b) { return OsDrives.of(b.h.getLevel().getMinecraftServer()); }
    private static void move(Computer from, Computer to) { to.setInventorySlotContents(Computer.OS, from.decrStackSize(Computer.OS, 1)); }
    private static void text(Bench b, Computer c, int job, String wanted) { b.check(c.tasks().text(job).equals(wanted), "job " + (job + 1) + " is '" + c.tasks().text(job) + "'"); }
    private static long hellos(Computer c) { return c.tasks().log().stream().filter(e -> e.text().getString().equals("hello")).count(); }

    /** As a chunk that unloads and loads again does it, with the saved form changed on the way. */
    private static Computer reload(Bench b, BlockPos at, java.util.function.Consumer<NBTTagCompound> change) {
        BlockPos pos = b.h.absolutePos(at);
        var level = b.h.getLevel();
        NBTTagCompound saved = Tiles.saveWithFullMetadata(level.getTileEntity(pos), Levels.registryAccess(level));
        change.accept(saved);
        level.removeTileEntity(pos);
        TileEntity loaded = Tiles.loadStatic(pos, level.getBlockState(pos), saved, Levels.registryAccess(level));
        Levels.setBlockEntity(level, loaded);
        b.networks().attach(loaded);
        return ((TowerCase) loaded).computer();
    }

    /** The form a tower was saved in before it had a slot for an OS drive. */
    private static void old(NBTTagCompound tower, int place, String job) {
        NBTTagCompound tag = tower.getCompoundTag("device");
        NBTTagList items = tag.getTagList("Items", Constants.NBT.TAG_COMPOUND);
        Acts.dropSlot(items, Computer.OS);
        tag.removeTag("os");
        if (job.isEmpty()) return;
        NBTTagList jobs = new NBTTagList();
        for (int i = 0; i < Crontab.JOBS; i++) jobs.appendTag(new NBTTagString(i == place ? job : ""));
        tag.setTag("jobs", jobs);
    }

    private static void act(Bench b, Bench who, Container menu, int action, java.util.function.Consumer<RegistryFriendlyByteBuf> extra) {
        who.player.openContainer = menu;
        Packets.receive(new Packets.ToServer("menu", Packets.pack(Levels.registryAccess(b.h.getLevel()), buf -> {
            buf.writeVarInt(menu.windowId);
            buf.writeVarInt(action);
            extra.accept(buf);
        })), who.player);
    }

    // ------------------------------------------------------------------ the drive itself
    private static void osDrivesAreSaved(GameTestHelper h) {
        Bench b = new Bench(h);
        UUID id = UUID.randomUUID();
        NBTTagCompound tag = new NBTTagCompound(), disk = new NBTTagCompound();
        disk.setTag("id", dev.siliconics.mc.UUIDUtil.CODEC.encodeStart(NbtOps.INSTANCE, id).getOrThrow());
        disk.setLong("number", 300);
        disk.setLong("host", 5);
        NBTTagList jobs = new NBTTagList(), disks = new NBTTagList();
        jobs.appendTag(new NBTTagString(DAILY));
        disk.setTag("jobs", jobs);
        disks.appendTag(disk);
        tag.setTag("disks", disks);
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
            Stacks.set(stack, Hardware.DRIVE_LABEL.get(), new DriveItem.Label(UUID.randomUUID(), 0, (Long) c[0], 1, (Boolean) c[1], (String) c[2], List.of()));
            String why = OsLabel.refusal(stack);
            b.check(c[3] == null ? why == null : ("siliconics.os.refused." + c[3]).equals(why), "wanted " + c[3] + ", got " + why);
        }
        h.succeed();
    }

    private static void burntOsDriveIsForgotten(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        ItemStack copy = c.getStackInSlot(Computer.OS).copy();
        UUID id = OsLabel.id(copy);
        Vec3d at = Positions.atCenterOf(h.absolutePos(B));
        ((BaseItem) copy.getItem()).onDestroyed(new EntityItem(h.getLevel(), at.x, at.y, at.z, copy));
        b.check(drives(b).disks().disk(id) != null, "burning a copy deleted the drive");
        ItemStack only = c.decrStackSize(Computer.OS, 1);
        ((BaseItem) only.getItem()).onDestroyed(new EntityItem(h.getLevel(), at.x, at.y, at.z, only));
        b.check(drives(b).disks().disk(id) == null, "a burnt drive is still kept");
        h.succeed();
    }

    private static void osDriveStaysInItsSlot(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        ItemStack os = c.getStackInSlot(Computer.OS);
        b.check(!c.isItemValidForSlot(Computer.SATA, os), "an OS drive went in a storage slot");
        b.check(c.isItemValidForSlot(Computer.OS, os), "an OS drive does not go back in its slot");
        for (String wrong : new String[] {"nvme", "quantum_drive", "ram_16"}) b.check(!c.isItemValidForSlot(Computer.OS, Bench.stack(wrong, 1)), wrong + " went in the OS slot");
        for (String right : new String[] {"hdd", "hdd_16", "hdd_64", "hdd_archive", "ssd_16", "ssd", "ssd_enterprise"}) b.check(c.isItemValidForSlot(Computer.OS, Bench.stack(right, 1)), right + " does not go in the OS slot");
        Nas nas = ((NasEntity) b.machine("nas_4", B, EnumFacing.NORTH)).nas();
        b.check(!nas.isItemValidForSlot(0, os) && nas.isItemValidForSlot(0, Bench.stack("hdd", 1)), "a NAS takes an OS drive");
        h.succeed();
    }

    private static void shiftClickMakesNoOsDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd", "ssd", "ssd", "ssd");
        ItemStack os = c.decrStackSize(Computer.OS, 1);
        Acts.move(b.player, Positions.atCenterOf(h.absolutePos(A.north())));
        ComputerMenu menu = new ComputerMenu(1, b.player.inventory, c);
        b.player.inventory.setInventorySlotContents(0, Bench.stack("hdd", 1));
        int bar = menu.inventorySlots.size() - 9;
        menu.transferStackInSlot(b.player, bar);
        b.check(c.getStackInSlot(Computer.OS).isEmpty(), "a drive became an OS drive by shift and click");
        b.player.inventory.setInventorySlotContents(0, os);
        menu.transferStackInSlot(b.player, bar);
        b.check(!c.getStackInSlot(Computer.OS).isEmpty(), "an OS drive did not go back to its slot");
        h.succeed();
    }

    // ------------------------------------------------------------------ in a computer
    private static void osDriveCarriesItsJobs(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(A), two = b.computer(B);
        two.decrStackSize(Computer.OS, 1);
        one.tasks().write(0, HELLO);
        String address = one.address();
        b.check(!address.isEmpty(), "no address");
        move(one, two);
        text(b, two, 0, HELLO);
        text(b, one, 0, "");
        b.check(two.address().equals(address) && one.address().isEmpty(), "the address did not go with the drive");
        b.same(Stacks.get(two.getStackInSlot(Computer.OS), Hardware.OS_LABEL.get()).jobs(), 1, "jobs on the label");
        h.succeed();
    }

    private static void brokenTowerDropsItsOsDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(A), two = b.computer(B);
        one.tasks().write(0, HELLO);
        Levels.destroyBlock(h.getLevel(), h.absolutePos(A), true);
        h.runAfterDelay(3, () -> {
            ItemStack os = Levels.getEntitiesOfClass(h.getLevel(), EntityItem.class, new AxisAlignedBB(h.absolutePos(A)).grow(2)).stream().map(EntityItem::getItem).filter(OsLabel::on).findFirst().orElse(ItemStack.EMPTY);
            b.check(!os.isEmpty(), "the OS drive did not drop");
            two.setInventorySlotContents(Computer.OS, os.copy());
            text(b, two, 0, HELLO);
            h.succeed();
        });
    }

    private static void computerRunsWithoutOsDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        c.decrStackSize(Computer.OS, 1);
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
        ItemStack os = c.decrStackSize(Computer.OS, 1);
        b.same(c.capacityKb(), capacity, "capacity without the OS drive");
        b.same(c.bay().drives().size(), mounted, "drives without the OS drive");
        b.check(c.stats().drawWatts() == watts, "the OS drive draws power");
        c.setInventorySlotContents(Computer.OS, os);
        h.runAfterDelay(120, () -> {
            b.same(c.bay().drives().size(), 1, "drives that hold things");
            b.check(DriveItem.id(c.getStackInSlot(Computer.OS)) == null, "the OS drive was made a storage drive, which wears");
            h.succeed();
        });
    }

    private static void copiedOsDriveDoesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(A), two = b.computer(B);
        one.tasks().write(0, HELLO);
        ItemStack copy = one.getStackInSlot(Computer.OS).copy();
        two.setInventorySlotContents(Computer.OS, copy);
        b.check(two.os() == null, "the copy works");
        text(b, two, 0, "");
        text(b, one, 0, HELLO);
        // Once the first is gone, the second is the only one there is.
        one.setInventorySlotContents(Computer.OS, ItemStack.EMPTY);
        h.runAfterDelay(40, () -> {
            text(b, two, 0, HELLO);
            h.succeed();
        });
    }

    private static void osDriveStartsJobsOnlyWhenFitted(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(A), two = b.computer(B);
        two.decrStackSize(Computer.OS, 1);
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
        RackEntity rack = (RackEntity) b.machine("server_rack", A, EnumFacing.NORTH);
        b.fine(rack.fit(b.player, Bench.stack("rack_server", 1), 0));
        Computer c = (Computer) rack.covering(0).device();
        c.setInventorySlotContents(Computer.BOARD, Bench.stack("motherboard_server", 1));
        c.setInventorySlotContents(Computer.OS, Bench.stack("ssd", 1));
        c.tasks().write(2, DAILY);
        String address = c.address();
        b.fine(rack.take(b.player, 0));
        var bag = b.player.inventory;
        int at = bag.mainInventory.indexOf(bag.mainInventory.stream().filter(s -> Stacks.is(s, Bench.stack("rack_server", 1).getItem()) && Stacks.has(s, dev.siliconics.rack.Rack.UNIT.get())).findFirst().orElseThrow());
        b.fine(rack.fit(b.player, bag.getStackInSlot(at), 5));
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
        b.check(Stacks.is(c.getStackInSlot(Computer.OS), Hardware.part("hdd")), "there is no free drive");
        text(b, c, 2, DAILY);
        b.check(Stacks.is(c.getStackInSlot(Computer.SATA), Hardware.part("ssd")), "the other parts changed");
        // It moves once.
        Computer again = reload(b, A, tag -> {});
        ItemStack os = again.decrStackSize(Computer.OS, 1);
        b.check(OsLabel.on(os), "the free drive was not kept");
        b.check(reload(b, A, tag -> {}).getStackInSlot(Computer.OS).isEmpty(), "a second free drive");
        // Half built, without a board, it still gets one.
        again = reload(b, A, tag -> {
            old(tag, 0, DAILY);
            Acts.dropSlot(tag.getCompoundTag("device").getTagList("Items", Constants.NBT.TAG_COMPOUND), Computer.BOARD);
        });
        b.check(again.getStackInSlot(Computer.BOARD).isEmpty(), "the board is still there");
        b.check(OsLabel.on(again.getStackInSlot(Computer.OS)), "no drive for a computer that lost its board");
        h.succeed();
    }

    private static void oldComputerWithoutJobsGetsNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(A, "ssd");
        b.check(reload(b, A, tag -> old(tag, 0, "")).getStackInSlot(Computer.OS).isEmpty(), "a free drive for nothing");
        h.succeed();
    }

    // ------------------------------------------------------------------ addresses and screens
    private static void mapShowsTheAddressOfTheOsDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer one = b.computer(A), two = b.computer(B);
        two.decrStackSize(Computer.OS, 1);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.SOUTH));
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
        Acts.move(b.player, Positions.atCenterOf(h.absolutePos(A.north())));
        UUID before = c.os().id();
        c.setInventorySlotContents(Computer.OS, Bench.stack("ssd", 1));
        DesktopMenu menu = new DesktopMenu(1, b.player.inventory, c);
        act(b, b, menu, DesktopMenu.WRITE, buf -> { buf.writeUUID(before); buf.writeVarInt(0); buf.writeUtf(DAILY, Crontab.LENGTH); });
        text(b, c, 0, "");
        act(b, b, menu, DesktopMenu.WRITE, buf -> { buf.writeUUID(c.os().id()); buf.writeVarInt(0); buf.writeUtf(DAILY, Crontab.LENGTH); });
        text(b, c, 0, DAILY);
        h.succeed();
    }

    private static void eraseGivesBackTheSameDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        c.setInventorySlotContents(Computer.OS, ItemStack.EMPTY);
        c.setInventorySlotContents(Computer.SATA, Bench.stack("hdd", 1));
        h.runAfterDelay(30, () -> {
            ItemStack used = c.decrStackSize(Computer.SATA, 1);
            UUID storage = DriveItem.id(used);
            c.setInventorySlotContents(Computer.OS, used);
            c.tasks().write(0, DAILY);
            UUID os = c.os().id();
            Bench stranger = new Bench(h);
            stranger.player.setGameType(GameType.SURVIVAL);
            for (Bench who : List.of(stranger, b)) Acts.move(who.player, Positions.atCenterOf(h.absolutePos(A.north())));
            act(b, stranger, new DesktopMenu(1, stranger.player.inventory, c), DesktopMenu.ERASE, buf -> buf.writeUUID(os));
            b.check(c.os() != null, "a stranger erased the drive");
            act(b, b, new DesktopMenu(1, b.player.inventory, c), DesktopMenu.ERASE, buf -> buf.writeUUID(os));
            b.check(c.os() == null && c.getStackInSlot(Computer.OS).isEmpty(), "the drive is still in");
            b.check(drives(b).disks().disk(os) == null, "what was on it is still kept");
            ItemStack back = b.player.inventory.mainInventory.stream().filter(s -> storage.equals(DriveItem.id(s))).findFirst().orElse(ItemStack.EMPTY);
            b.check(!back.isEmpty() && !OsLabel.on(back), "the drive did not come back as it was");
            b.check(c.isItemValidForSlot(Computer.SATA, back), "it does not store items again");
            h.succeed();
        });
    }
}
