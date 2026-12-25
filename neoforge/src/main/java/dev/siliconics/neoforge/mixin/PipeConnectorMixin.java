package dev.siliconics.neoforge.mixin;

import dev.siliconics.Siliconics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pipe Connector 0.5.29 reads its tag of unbreakable blocks the wrong way round, so that naming our blocks in it does not
 * save them. This answers for those of ours. Nothing happens without the mod.
 */
@Pseudo
@Mixin(targets = "com.heaser.pipeconnector.utils.GeneralUtils", remap = false)
abstract class PipeConnectorMixin {
    // Not required and named in full, so that a later version of that mod which changed the method is left alone and does not stop the game.
    @Inject(method = "isNotBreakable(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void siliconics$ours(Level level, BlockPos pos, CallbackInfoReturnable<Boolean> answer) {
        BlockState state = level.getBlockState(pos);
        TagKey<Block> tag = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("pipe_connector", "unbreakable_blocks"));
        if (state.is(tag) && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(Siliconics.ID)) answer.setReturnValue(true);
    }
}
