package dev.siliconics.cable;

import dev.siliconics.automation.TrayDrops;
import dev.siliconics.block.HandTool;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Places a part on a cable block, where it plugs into the cable clicked, or on its own against any block. */
public final class PartItem extends HandTool {
    private final Supplier<PartKind> kind;

    public PartItem(Properties properties, Supplier<PartKind> kind) { super(properties); this.kind = kind; }

    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        BlockPos pos = context.getClickedPos();
        Direction side = context.getClickedFace();
        int run = 0;
        if (level.getBlockEntity(pos) instanceof CableEntity cable) {
            CableEntity.Target t = cable.target(player);
            if (t != null && t.part() != null) return InteractionResult.PASS;
            if (t != null && t.strand() != null) run = t.strand().run();
        } else {
            // Against a block: the part goes into the free space in front of it and looks at the player, or touches the block if it is a plate.
            pos = pos.relative(side);
            side = side.getOpposite();
            if (!CableBlock.canPass(level, pos)) return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
        String problem = Laying.place(server, pos, side, kind.get(), stack, run);
        if (problem != null) Laying.warn(server, problem);
        else if (!player.isCreative()) stack.shrink(1);
        else TrayDrops.clear(stack);
        return InteractionResult.SUCCESS;
    }
}
