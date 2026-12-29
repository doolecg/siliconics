package dev.siliconics.forge.compat;

import dev.siliconics.Siliconics;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fonts;
import dev.siliconics.overlay.Overlays;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.function.Function;
import mcjty.theoneprobe.api.IBlockDisplayOverride;
import mcjty.theoneprobe.api.IElement;
import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.IProbeInfoProvider;
import mcjty.theoneprobe.api.ITheOneProbe;
import mcjty.theoneprobe.api.ProbeMode;
import mcjty.theoneprobe.api.TextStyleClass;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import org.jspecify.annotations.Nullable;

/** The lines of our overlay in The One Probe, which asks for this class by the name it is given in a message. */
public final class SiliconicsTop implements Function<ITheOneProbe, @Nullable Void>, IProbeInfoProvider, IBlockDisplayOverride {
    private int words;

    @Override public @Nullable Void apply(ITheOneProbe probe) {
        words = probe.registerElementFactory(Words::new);
        probe.registerProvider(this);
        probe.registerBlockDisplayOverride(this);
        return null;
    }

    @Override public String getID() { return Siliconics.ID + ":lines"; }
    @Override public void addProbeInfo(ProbeMode mode, IProbeInfo info, EntityPlayer player, World world, IBlockState state, IProbeHitData at) {
        if (!(player instanceof EntityPlayerMP who) || !Overlays.ours(state)) return;
        // It has a bar of its own for the energy of any block, so the line with the same numbers is left out.
        List<Component> lines = Overlays.lines(who, new BlockHitResult(at.getHitVec(), at.getSideHit(), at.getPos(), false)).stream()
                .filter(line -> !(line.vanilla() instanceof TextComponentTranslation t && t.getKey().equals("siliconics.machine.energy"))).toList();
        for (Component line : lines) info.element(new Words(line));
    }
    /** A cable block has one name for all that is in it, so the piece somebody looks at is shown in its place. */
    @Override public boolean overrideStandardInfo(ProbeMode mode, IProbeInfo info, EntityPlayer player, World world, IBlockState state, IProbeHitData at) {
        ItemStack piece = world.getTileEntity(at.getPos()) instanceof CableEntity cable ? Overlays.piece(cable, player) : ItemStack.EMPTY;
        if (piece.isEmpty()) return false;
        info.horizontal().item(piece).vertical().element(new Words(Overlays.name(piece))).text(TextStyleClass.MODNAME + "Siliconics");
        return true;
    }

    /** One line that is put into words on the client, in the language of its player. */
    private final class Words implements IElement {
        private final Component line;
        Words(Component line) { this.line = line; }
        Words(ByteBuf buf) {
            NBTTagCompound tag = ByteBufUtils.readTag(buf);
            line = Lines.read(tag == null ? new NBTTagCompound() : tag).getFirst();
        }
        @Override public void toBytes(ByteBuf buf) {
            NBTTagCompound tag = new NBTTagCompound();
            Lines.write(tag, List.of(line));
            ByteBufUtils.writeTag(buf, tag);
        }
        @Override public void render(int x, int y) { Fonts.draw(Minecraft.getMinecraft().fontRenderer, line.coded(), x, y, 0xFFFFFFFF, true); }
        @Override public int getWidth() { return Fonts.width(Minecraft.getMinecraft().fontRenderer, line); }
        @Override public int getHeight() { return 10; }
        @Override public int getID() { return words; }
    }
}
