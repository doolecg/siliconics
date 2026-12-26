package dev.siliconics.neoforge.compat;

import io.github.xfacthd.framedblocks.api.block.FramedProperties;
import io.github.xfacthd.framedblocks.api.block.blockentity.FramedBlockEntity;
import io.github.xfacthd.framedblocks.api.block.overlay.BlockOverlay;
import io.github.xfacthd.framedblocks.api.camo.CamoContainerHelper;
import io.github.xfacthd.framedblocks.api.camo.CamoList;
import io.github.xfacthd.framedblocks.api.component.FrameConfig;
import io.github.xfacthd.framedblocks.api.util.FramedConstants;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.model.data.ModelData;

public final class FramedCover {
    private FramedCover() {}

    public static BlockState apply(Level level, BlockEntity entity, ItemStack stack) {
        BlockState state = entity.getBlockState();
        if (!(entity instanceof FramedBlockEntity framed)) return state;
        var camo = CamoList.get(stack).getCamo(0);
        var config = stack.getOrDefault(FramedConstants.Objects.DC_TYPE_FRAME_CONFIG.get(), FrameConfig.DEFAULT);
        // Applying the item components directly would change the block in the world.
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        out.store(FramedBlockEntity.CAMO_NBT_KEY, CamoContainerHelper.CODEC, camo);
        out.storeNullable(FramedBlockEntity.OVERLAY_NBT_KEY, BlockOverlay.CODEC, stack.get(FramedConstants.Objects.DC_TYPE_BLOCK_OVERLAY.get()));
        out.putBoolean("glowing", config.glowing());
        out.putBoolean("reinforced", config.reinforced());
        out.putBoolean("emissive", config.emissive());
        framed.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
        return state.trySetValue(FramedProperties.SOLID, framed.getCamo().getContent().isSolid());
    }

    public static ModelData modelData(BlockEntity entity) {
        return entity instanceof FramedBlockEntity framed ? framed.getModelData(false, entity.getBlockState()) : entity.getModelData();
    }
}
