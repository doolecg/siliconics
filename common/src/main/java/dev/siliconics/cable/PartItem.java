package dev.siliconics.cable;

import dev.siliconics.automation.TrayDrops;
import dev.siliconics.block.HandTool;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.UseOnContext;
import java.util.function.Supplier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Places a part on a cable block, where it plugs into the cable clicked, or on its own against any block. */
public final class PartItem extends HandTool {
    private final Supplier<PartKind> kind;

    public PartItem(ItemProperties properties, Supplier<PartKind> kind) { super(properties); this.kind = kind; }

    @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
        World level = context.getLevel();
        EntityPlayer player = context.getPlayer();
        if (player == null) return EnumActionResult.PASS;
        BlockPos pos = context.getClickedPos();
        EnumFacing side = context.getClickedFace();
        int run = 0;
        if (level.getTileEntity(pos) instanceof CableEntity cable) {
            CableEntity.Target t = cable.target(player);
            if (t != null && t.part() != null) return EnumActionResult.PASS;
            if (t != null && t.strand() != null) run = t.strand().run();
        } else {
            // Against a block: the part goes into the free space in front of it and looks at the player, or touches the block if it is a plate.
            pos = pos.offset(side);
            side = side.getOpposite();
            if (!CableBlock.canPass(level, pos)) return EnumActionResult.PASS;
        }
        if (!(player instanceof EntityPlayerMP server)) return EnumActionResult.SUCCESS;
        String problem = Laying.place(server, pos, side, kind.get(), stack, run);
        if (problem != null) Laying.warn(server, problem);
        else if (!player.isCreative()) stack.shrink(1);
        else TrayDrops.clear(stack);
        return EnumActionResult.SUCCESS;
    }
}
