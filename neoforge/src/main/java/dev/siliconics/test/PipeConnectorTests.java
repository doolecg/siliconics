package dev.siliconics.test;

import com.heaser.pipeconnector.constants.BridgeType;
import com.heaser.pipeconnector.utils.NodeParameter;
import com.heaser.pipeconnector.utils.PipeConnectorUtils;
import com.heaser.pipeconnector.utils.TagUtils;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Pipe Connector's own build call, run through our blocks and through stone beside them. Registered only with the mod present. */
public final class PipeConnectorTests {
    private PipeConnectorTests() {}

    public static void register() { SharedGameTests.add("pipeConnectorGoesNotThroughUs", 40, PipeConnectorTests::refused); }

    private static final class Builder extends Player {
        Component said = Component.empty();
        Builder(GameTestHelper h) { super(h.getLevel(), BlockPos.ZERO, 0, new GameProfile(UUID.randomUUID(), "pipes")); }
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isCreative() { return false; }
        @Override public void displayClientMessage(Component message, boolean overlay) { said = message; }
    }

    private static void refused(GameTestHelper h) {
        Bench b = new Bench(h);
        // Without a floor the cable would drop below the level the paths run at.
        for (int x = 0; x < 20; x++) for (int z = 0; z < 30; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        // The cable runs from north to south, and the paths cross it from west to east.
        h.setBlock(new BlockPos(10, 1, 4), Blocks.CHEST);
        h.setBlock(new BlockPos(10, 1, 11), Blocks.CHEST);
        b.fine(b.cable(new BlockPos(10, 1, 4), Direction.SOUTH, new BlockPos(10, 1, 11), Direction.NORTH));
        b.machine("server_rack", new BlockPos(10, 1, 16), Direction.NORTH);
        h.setBlock(new BlockPos(10, 1, 20), block("siliconics:clean_wall"));
        h.setBlock(new BlockPos(10, 1, 25), block("siliconics:world_edge"));
        h.runAfterDelay(2, () -> {
            h.assertBlockPresent(block("siliconics:cable"), new BlockPos(10, 1, 7));
            for (var target : List.of(new Target("siliconics:cable", new BlockPos(10, 1, 7), new BlockPos(10, 1, 1)),
                    new Target("siliconics:server_rack", new BlockPos(10, 1, 16), new BlockPos(10, 1, 18)),
                    new Target("siliconics:clean_wall", new BlockPos(10, 1, 20), new BlockPos(10, 1, 22)),
                    // The game lets nothing break this one, and the tag must not undo that.
                    new Target("siliconics:world_edge", new BlockPos(10, 1, 25), new BlockPos(10, 1, 27)))) {
                BlockPos at = target.at();
                for (BridgeType mode : BridgeType.values()) {
                    // Through it, and with the far end on it.
                    for (int far : new int[] {2, 0}) {
                        h.assertBlockPresent(block(target.id()), at);
                        Builder player = builder(h);
                        boolean built = build(h, player, at.west(2), at.east(far), mode);
                        b.check(!built && player.said.getContents() instanceof TranslatableContents said && said.getKey().equals("item.pipe_connector.message.unbreakableBlockReached"),
                                target.id() + " " + mode + " was not refused as unbreakable: built " + built + ", told " + player.said.getString());
                        h.assertBlockPresent(block(target.id()), at);
                        h.assertBlockPresent(Blocks.AIR, at.west(2));
                        h.assertBlockPresent(Blocks.AIR, at.west());
                        if (far > 0) h.assertBlockPresent(Blocks.AIR, at.east());
                        b.same(player.getOffhandItem().getCount(), 64, "pipes left after a refused path");
                    }
                    // Each row of stone is clear of the cable.
                    BlockPos stone = target.stone();
                    for (int x = -2; x <= 2; x++) h.setBlock(stone.east(x), Blocks.AIR);
                    h.setBlock(stone, Blocks.STONE);
                    Builder player = builder(h);
                    b.check(build(h, player, stone.west(2), stone.east(2), mode), "no path through stone beside " + target.id() + " in " + mode + ": " + player.said.getString());
                    for (int x = -2; x <= 2; x++) h.assertBlockPresent(Blocks.OAK_PLANKS, stone.east(x));
                }
            }
            h.succeed();
        });
    }

    private record Target(String id, BlockPos at, BlockPos stone) {}

    private static Block block(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)); }

    /** A player with planks as the pipe, and a connector whose guard of inventories is off, so that only the tag protects. */
    private static Builder builder(GameTestHelper h) {
        Builder player = new Builder(h);
        ItemStack connector = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("pipe_connector:pipe_connector")));
        TagUtils.setInventoryGuard(connector, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, connector);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Blocks.OAK_PLANKS, 64));
        return player;
    }

    private static boolean build(GameTestHelper h, Builder player, BlockPos from, BlockPos to, BridgeType mode) {
        BlockPos a = h.absolutePos(from), z = h.absolutePos(to);
        var click = new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(z), Direction.UP, z, false));
        return PipeConnectorUtils.connectPathWithSegments(player, List.of(new NodeParameter(a, null), new NodeParameter(z, null)), 0, click, mode, false);
    }
}
