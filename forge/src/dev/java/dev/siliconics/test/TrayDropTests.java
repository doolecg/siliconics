package dev.siliconics.test;

import dev.siliconics.automation.Automation;
import dev.siliconics.automation.TrayDrops;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.ProblemReporter;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TagValueInput;
import dev.siliconics.mc.TagValueOutput;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.pocket.Pockets;
import java.util.Map;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

final class TrayDropTests {
    static void register() { SharedGameTests.add("trayDropsKeepUnknownItems", 40, TrayDropTests::unknownItems); }

    private static void unknownItems(GameTestHelper h) {
        Bench b = new Bench(h);
        check(b, Automation.PLATE, new BlockPos(3, 2, 3), true, false);
        check(b, Automation.PLATE, new BlockPos(6, 2, 3), false, true);
        check(b, Pockets.SOCKET, new BlockPos(9, 2, 3), false, false);
        check(b, Pockets.SOCKET, new BlockPos(12, 2, 3), false, true);
        h.succeed();
    }

    private static void check(Bench b, PartKind kind, BlockPos pos, boolean careful, boolean creative) {
        var level = b.h.getLevel();
        var registries = Levels.registryAccess(level);
        var at = b.h.absolutePos(pos);
        var side = EnumFacing.NORTH;
        var unknown = new ResKey(ResKey.Kind.ITEM, "removed_mod:old_part", "{\"removed_mod:mark\":7}");
        var missingComponent = new ResKey(ResKey.Kind.ITEM, "minecraft:stone", "{\"removed_mod:mark\":8}");
        var expected = Map.of(unknown, 71L, missingComponent, 1L);
        var tray = Map.of(unknown, 71L, missingComponent, 1L, b.key("minecraft:stone"), 3L);
        b.fine(Laying.place(b.player, at, side, kind, Stacks.of(kind.item().get()), 0));
        var cable = b.bundle(pos);
        var part = cable.part(side);
        var saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        saved.store("tray", GraphCodecs.AMOUNTS, tray);
        part.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, saved.buildResult()));
        cable.remove(part, careful, !creative);

        var drops = Levels.getEntitiesOfClass(level, EntityItem.class, new AxisAlignedBB(at).grow(1));
        var carriers = drops.stream().map(EntityItem::getItem).filter(s -> Stacks.is(s, kind.item().get())).toList();
        b.same(carriers.size(), 1, "parts dropped");
        b.same(drops.stream().map(EntityItem::getItem).filter(s -> Stacks.is(s, Items.STONE)).mapToInt(ItemStack::getCount).sum(), 3, "ordinary items dropped");
        var item = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        item.store("item", GameCodecs.STACK, carriers.getFirst());
        ItemStack reloaded = TagValueInput.create(ProblemReporter.DISCARDING, registries, item.buildResult()).read("item", GameCodecs.STACK).orElseThrow();
        drops.forEach(EntityItem::setDead);
        b.h.setBlock(pos.offset(side), Blocks.STONE);
        var support = at.offset(side);
        b.player.setHeldItem(EnumHand.MAIN_HAND, reloaded);
        Players.useItemOn(b.player.interactionManager, b.player, level, reloaded, EnumHand.MAIN_HAND,
                new BlockHitResult(Positions.atCenterOf(support), side.getOpposite(), support, false));
        b.check(TrayDrops.saved(reloaded).isEmpty(), "placing the part in creative left a second copy in hand");
        var restored = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        b.bundle(pos).part(side).save(restored);
        var held = TagValueInput.create(ProblemReporter.DISCARDING, registries, restored.buildResult()).read("tray", GraphCodecs.AMOUNTS).orElseThrow();
        b.h.assertValueEqual(held, expected, "raw item IDs, data and counts");
    }
}
