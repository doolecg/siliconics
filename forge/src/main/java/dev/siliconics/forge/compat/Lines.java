package dev.siliconics.forge.compat;

import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Entities;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import org.jspecify.annotations.Nullable;

/** The lines of the overlay on their way from the server to another mod's overlay on the client, where they are put into words. */
final class Lines {
    private Lines() {}
    private static final String KEY = "siliconics_lines";

    static void write(NBTTagCompound to, List<Component> lines) {
        NBTTagList all = new NBTTagList();
        for (Component line : lines) all.appendTag(new NBTTagString(ITextComponent.Serializer.componentToJson(line.vanilla())));
        to.setTag(KEY, all);
    }
    static List<Component> read(NBTTagCompound from) {
        NBTTagList all = from.getTagList(KEY, 8);
        List<Component> out = new ArrayList<>();
        for (int i = 0; i < all.tagCount(); i++) out.add(Component.of(ITextComponent.Serializer.jsonToComponent(all.getStringTagAt(i))));
        return out;
    }
    static @Nullable BlockHitResult looksAt(EntityPlayerMP player) {
        Vec3d eye = Entities.getEyePosition(player), way = player.getLook(1);
        double reach = player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue() + 1;
        return BlockHitResult.of(player.world.rayTraceBlocks(eye, eye.add(way.scale(reach)), false, false, false));
    }
}
