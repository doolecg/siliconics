package dev.siliconics.cable;

import dev.siliconics.block.HandTool;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.ItemInteractionResult;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.SoundEvents;
import dev.siliconics.mc.UseOnContext;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.Networks;
import dev.siliconics.sound.Sounds;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.WorldServer;
import net.minecraftforge.oredict.DyeUtils;

/** Takes the cable or part pointed at out of a bundle. A plate keeps its cards and settings. */
public final class Crimper extends HandTool {
    public Crimper(ItemProperties properties) { super(properties); }

    @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
        EntityPlayer player = context.getPlayer();
        if (player == null) return EnumActionResult.PASS;
        var there = context.getLevel().getTileEntity(context.getClickedPos());
        if (there instanceof DeviceHost h && h.crimp(player, context.getClickedFace(), context.getClickLocation().y - context.getClickedPos().getY())) {
            if (context.getLevel() instanceof WorldServer level) Sounds.play(level, context.getClickedPos(), Sounds.CRIMP);
            return EnumActionResult.SUCCESS;
        }
        if (!(there instanceof CableEntity c)) return EnumActionResult.PASS;
        CableEntity.Target t = c.target(player);
        if (t == null) return EnumActionResult.PASS;
        if (context.getLevel() instanceof WorldServer level && player instanceof EntityPlayerMP p && CableBlock.breakPiece(level, c, t, p, true))
            Sounds.play(level, c.getPos(), Sounds.CRIMP);
        return EnumActionResult.SUCCESS;
    }

    /** Colours the jacket of one whole run. */
    static ItemInteractionResult dye(ItemStack dye, CableEntity c, Strand s, EntityPlayer player) {
        if (!s.type().carriesPower || !s.type().carriesData()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int colour = DyeUtils.metaFromStack(dye).orElse(0);
        if (s.colour() == colour) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof EntityPlayerMP p) {
            Networks n = Networks.of(p.world.getMinecraftServer());
            var run = n.run(s.run());
            if (run == null || !n.allows(p, run.plugs().getFirst().device(), Right.REWIRE)) return ItemInteractionResult.FAIL;
            n.recolour(s.run(), colour);
            if (!p.isCreative()) dye.shrink(1);
            Levels.playSound(p.world, null, c.getPos(), SoundEvents.DYE_USE, SoundCategory.BLOCKS, 1, 1);
        }
        return ItemInteractionResult.SUCCESS;
    }
}
