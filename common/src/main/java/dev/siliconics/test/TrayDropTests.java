package dev.siliconics.test;

import dev.siliconics.automation.Automation;
import dev.siliconics.automation.TrayDrops;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.core.ResKey;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.pocket.Pockets;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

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
        var registries = level.registryAccess();
        var at = b.h.absolutePos(pos);
        var side = Direction.NORTH;
        var unknown = new ResKey(ResKey.Kind.ITEM, "removed_mod:old_part", "{\"removed_mod:mark\":7}");
        var missingComponent = new ResKey(ResKey.Kind.ITEM, "minecraft:stone", "{\"removed_mod:mark\":8}");
        var water = ResKey.fluid("minecraft:water");
        var expected = Map.of(unknown, 71L, missingComponent, 1L, water, 250L);
        var tray = Map.of(unknown, 71L, missingComponent, 1L, water, 250L, b.key("minecraft:stone"), 3L);
        b.fine(Laying.place(b.player, at, side, kind, new ItemStack(kind.item().get()), 0));
        var cable = b.bundle(pos);
        var part = cable.part(side);
        var saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        saved.store("tray", GraphCodecs.AMOUNTS, tray);
        part.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, saved.buildResult()));
        cable.remove(part, careful, !creative);

        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1));
        var carriers = drops.stream().map(ItemEntity::getItem).filter(s -> s.is(kind.item().get())).toList();
        b.same(carriers.size(), 1, "parts dropped");
        b.same(drops.stream().map(ItemEntity::getItem).filter(s -> s.is(Items.STONE)).mapToInt(ItemStack::getCount).sum(), 3, "ordinary items dropped");
        var item = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        item.store("item", ItemStack.CODEC, carriers.getFirst());
        ItemStack reloaded = TagValueInput.create(ProblemReporter.DISCARDING, registries, item.buildResult()).read("item", ItemStack.CODEC).orElseThrow();
        drops.forEach(ItemEntity::discard);
        b.h.setBlock(pos.relative(side), Blocks.STONE);
        var support = at.relative(side);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, reloaded);
        b.player.gameMode.useItemOn(b.player, level, reloaded, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(support), side.getOpposite(), support, false));
        b.check(TrayDrops.saved(reloaded).isEmpty(), "placing the part in creative left a second copy in hand");
        var restored = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        b.bundle(pos).part(side).save(restored);
        var held = TagValueInput.create(ProblemReporter.DISCARDING, registries, restored.buildResult()).read("tray", GraphCodecs.AMOUNTS).orElseThrow();
        b.h.assertValueEqual(held, expected, "raw item IDs, data and counts");
    }
}
