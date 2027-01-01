package dev.siliconics.test;

import com.mojang.logging.LogUtils;
import dev.siliconics.automation.Mode;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.network.Network;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;

/** A network that Create Aeronautics turns into a ship, uses while it is one, and sets down again somewhere else. */
public final class AeronauticsTests {
    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17), CHEST = new BlockPos(9, 1, 14), HUB = new BlockPos(5, 1, 14), BANK = new BlockPos(2, 1, 14);

    private AeronauticsTests() {}

    public static void register() {
        for (Rotation turn : List.of(Rotation.NONE, Rotation.CLOCKWISE_90)) {
            SharedGameTests.add("aeronauticsShip_" + turn.name().toLowerCase(java.util.Locale.ROOT), 260, h -> ship(h, turn));
        }
    }

    /** Calls a static method by name. The jars of the physics mods are nested in others, so nothing here can be compiled against them. */
    private static Object call(String type, String method, Object... with) {
        try {
            Method m = Arrays.stream(Class.forName(type).getMethods()).filter(x -> x.getName().equals(method) && x.getParameterCount() == with.length).findFirst().orElseThrow();
            return m.invoke(null, with);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(type + "." + method, e);
        }
    }

    private static long dropped(Bench b) {
        return b.h.getLevel().getEntitiesOfClass(ItemEntity.class, b.h.getBounds().inflate(4)).stream().mapToLong(e -> e.getItem().getCount()).sum();
    }

    private static void ship(GameTestHelper h, Rotation turn) {
        Bench b = new Bench(h);
        ServerLevel level = h.getLevel();
        Computer first = b.computer(A, "ssd");
        long one = first.id(), two = b.computer(B).id();
        h.setBlock(CHEST, Blocks.CHEST);
        b.machine("switch_8", HUB, Direction.NORTH);
        b.machine("battery_bank", BANK, Direction.NORTH);
        b.energy(BANK);
        b.fine(b.cable(CableType.POWER, -1, BANK, Direction.EAST, HUB, Direction.WEST));
        b.fine(b.cable(A, Direction.SOUTH, HUB, Direction.NORTH));
        b.fine(b.cable(HUB, Direction.SOUTH, B, Direction.NORTH));
        b.fine(b.cable(HUB, Direction.EAST, CHEST, Direction.WEST));
        CardsTests.fit(b, CardsTests.plate(b, CHEST, Direction.WEST), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        ResKey stone = b.key("minecraft:stone"), gold = b.key("minecraft:gold_ingot");
        Object[] ship = {null};
        h.runAfterDelay(10, () -> {
            CardsTests.chest(h, CHEST).setItem(0, new ItemStack(Items.GOLD_INGOT, 12));
            b.same(b.network(first).insert(null, 0, stone, 500, true), 500, "stone stored before the flight");
        });
        h.runAfterDelay(60, () -> {
            b.same(b.network(first).count(gold), 12, "gold in the chest before the flight");
            List<BlockPos> blocks = new ArrayList<>();
            for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(1, 1, 6)), h.absolutePos(new BlockPos(12, 6, 22)))) if (!level.getBlockState(p).isAir()) blocks.add(p.immutable());
            LogUtils.getLogger().info("Aeronautics: {} blocks become a ship", blocks.size());
            ship[0] = call("dev.ryanhcode.sable.api.SubLevelAssemblyHelper", "assembleBlocks", level, h.absolutePos(A), blocks, call("dev.ryanhcode.sable.companion.math.BoundingBox3i", "from", blocks));
            b.check(level.getBlockState(h.absolutePos(A)).isAir(), "the computer stayed on the ground");
        });
        h.runAfterDelay(120, () -> {
            check(b, one, two, stone, gold, 500, 12, "on the ship");
            BlockPos aboard = b.networks().device(one).pos(), ground = h.absolutePos(new BlockPos(16, 2, 14));
            LogUtils.getLogger().info("Aeronautics: the computer is at {} while it flies", aboard);
            call("dev.simulated_team.simulated.util.SimAssemblyHelper", "disassembleSubLevel", level, ship[0], aboard, ground, turn, false);
        });
        h.runAfterDelay(180, () -> {
            b.same(b.networks().device(one).pos().distManhattan(h.absolutePos(new BlockPos(16, 2, 14))), 0, "blocks between the computer and where it was set down");
            check(b, one, two, stone, gold, 499, 11, "back on the ground");
            h.succeed();
        });
    }

    /** That both computers are still joined, that all is counted, and that one of each can be taken out. */
    private static void check(Bench b, long one, long two, ResKey stone, ResKey gold, long stones, long golds, String where) {
        b.check(b.networks().device(one) != null && b.networks().device(two) != null, "a computer is gone " + where);
        LogUtils.getLogger().info("Aeronautics {}: joined {}, {} items dropped", where, b.networks().graph().networkOf(one).contains(two), dropped(b));
        b.same(dropped(b), 0, "items dropped " + where);
        b.check(b.networks().graph().networkOf(one).contains(two), "the computers are no longer joined " + where);
        Network n = b.network(b.networks().device(one));
        b.same(n.count(stone), stones, "stone " + where);
        b.same(n.count(gold), golds, "gold in the chest " + where);
        b.same(n.extract(b.networks().device(two), 0, stone, 1, true), 1, "stone taken " + where);
        b.same(n.extract(b.networks().device(two), 0, gold, 1, true), 1, "gold taken from the chest " + where);
    }
}
