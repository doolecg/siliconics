package dev.siliconics.cable;

import net.minecraft.world.item.DyeItem;
import net.minecraft.world.ItemInteractionResult;
import dev.siliconics.sound.Sounds;
import dev.siliconics.block.HandTool;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.Networks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/** Takes the cable or part pointed at out of a bundle. A plate keeps its cards and settings. */
public final class Crimper extends HandTool {
    public Crimper(Properties properties) { super(properties); }

    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        var there = context.getLevel().getBlockEntity(context.getClickedPos());
        if (there instanceof DeviceHost h && h.crimp(player, context.getClickedFace(), context.getClickLocation().y - context.getClickedPos().getY())) {
            if (context.getLevel() instanceof ServerLevel level) Sounds.play(level, context.getClickedPos(), Sounds.CRIMP);
            return InteractionResult.SUCCESS;
        }
        if (!(there instanceof CableEntity c)) return InteractionResult.PASS;
        CableEntity.Target t = c.target(player);
        if (t == null) return InteractionResult.PASS;
        if (context.getLevel() instanceof ServerLevel level && player instanceof ServerPlayer p && CableBlock.breakPiece(level, c, t, p, true))
            Sounds.play(level, c.getBlockPos(), Sounds.CRIMP);
        return InteractionResult.SUCCESS;
    }

    /** Colours the jacket of one whole run. */
    static ItemInteractionResult dye(ItemStack dye, CableEntity c, Strand s, Player player) {
        if (!s.type().carriesPower || !s.type().carriesData()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int colour = ((DyeItem) dye.getItem()).getDyeColor().getId();
        if (s.colour() == colour) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof ServerPlayer p) {
            Networks n = Networks.of(p.level().getServer());
            var run = n.run(s.run());
            if (run == null || !n.allows(p, run.plugs().getFirst().device(), Right.REWIRE)) return ItemInteractionResult.FAIL;
            n.recolour(s.run(), colour);
            if (!p.isCreative()) dye.shrink(1);
            p.level().playSound(null, c.getBlockPos(), SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
        }
        return ItemInteractionResult.SUCCESS;
    }
}
