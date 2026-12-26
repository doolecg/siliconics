package dev.siliconics.neoforge.compat;

import com.copycatsplus.copycats.foundation.copycat.ICopycatBlock;
import com.copycatsplus.copycats.foundation.copycat.ICopycatBlockEntity;
import com.copycatsplus.copycats.foundation.copycat.model.neoforge.CopycatModelNeoForge;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jspecify.annotations.Nullable;

public final class CopycatCover {
    private CopycatCover() {}

    public static @Nullable CompoundTag apply(ServerPlayer player, BlockEntity entity, ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        var state = entity.getBlockState();
        if (!(state.getBlock() instanceof ICopycatBlock block) || !(entity instanceof ICopycatBlockEntity copycat) || copycat.hasCustomMaterial()) return null;
        var material = block.getAcceptedBlockState(player.level(), entity.getBlockPos(), stack, hit.getDirection());
        if (material == null) return null;
        material = block.prepareMaterial(player.level(), entity.getBlockPos(), state, player, hand, hit, material);
        if (material == null) return null;
        copycat.setMaterialInternal(material);
        copycat.setConsumedItemInternal(stack.copyWithCount(1));
        return entity.saveWithoutMetadata(player.registryAccess());
    }

    public static final class Client {
        private Client() {}

        public static ModelData modelData(BlockEntity entity) {
            ModelData data = entity.getModelData();
            if (!(entity instanceof ICopycatBlockEntity copycat)) return data;
            return data.derive().with(CopycatModelNeoForge.MATERIAL_PROPERTY, copycat.getMaterial()).build();
        }
    }
}
