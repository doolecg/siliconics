package dev.siliconics.neoforge.compat;

import com.mojang.serialization.Codec;
import dev.siliconics.Siliconics;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.overlay.Overlays;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.JadeIds;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.theme.IThemeHelper;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

/**
 * Only Jade looks for this class, so without Jade it is never loaded. The server writes the lines,
 * because it has the facts and knows who may see the names; the client only shows them.
 */
@WailaPlugin
public final class SiliconicsJade implements IWailaPlugin {
    private static final ResourceLocation ID = Siliconics.id("lines");
    private static final String KEY = "siliconics_lines";
    private static final Codec<List<Component>> LINES = ComponentSerialization.CODEC.listOf();

    private static final class Server implements IServerDataProvider<BlockAccessor> {
        @Override public void appendServerData(CompoundTag data, BlockAccessor at) {
            if (!(at.getPlayer() instanceof ServerPlayer player)) return;
            LINES.encodeStart(player.registryAccess().createSerializationContext(NbtOps.INSTANCE), Overlays.lines(player, at.getHitResult())).result().ifPresent(lines -> data.put(KEY, lines));
        }
        @Override public boolean shouldRequestData(BlockAccessor at) { return Overlays.ours(at.getBlockState()); }
        @Override public ResourceLocation getUid() { return ID; }
    }

    private static final class Client implements IBlockComponentProvider {
        @Override public void appendTooltip(ITooltip tooltip, BlockAccessor at, IPluginConfig config) {
            ItemStack piece = piece(at);
            if (!piece.isEmpty()) tooltip.replace(JadeIds.CORE_OBJECT_NAME, IThemeHelper.get().title(Overlays.name(piece)));
            Tag saved = at.getServerData().get(KEY);
            if (saved != null) LINES.parse(at.getPlayer().registryAccess().createSerializationContext(NbtOps.INSTANCE), saved).result()
                    .ifPresent(lines -> lines.stream().filter(line -> !energy(line)).forEach(tooltip::add));
        }
        @Override public @Nullable IElement getIcon(BlockAccessor at, IPluginConfig config, @Nullable IElement icon) {
            ItemStack piece = piece(at);
            return piece.isEmpty() ? icon : IElementHelper.get().item(piece);
        }
        private static ItemStack piece(BlockAccessor at) { return at.getBlockEntity() instanceof CableEntity cable ? Overlays.piece(cable, at.getPlayer()) : ItemStack.EMPTY; }
        @Override public ResourceLocation getUid() { return ID; }
    }

    /** Jade draws its own energy bar for any block that holds FE, so the line with the same numbers is left out. */
    private static boolean energy(Component line) {
        return line.getContents() instanceof TranslatableContents words && words.getKey().equals("siliconics.machine.energy");
    }

    @Override public void register(IWailaCommonRegistration registration) { registration.registerBlockDataProvider(new Server(), Block.class); }
    @Override public void registerClient(IWailaClientRegistration registration) { registration.registerBlockComponent(new Client(), Block.class);
        registration.registerBlockIcon(new Client(), CableBlock.class); }
}
