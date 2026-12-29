package dev.siliconics.computer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.core.os.OsDisks;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.StreamCodec;
import dev.siliconics.mc.UUIDUtil;
import java.util.UUID;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Marks a drive item as an OS drive and says which, with what its tooltip shows. Its id is not the one the drive has as
 * storage, which stays on the item too, so that erasing it gives back the same drive with the same wear.
 */
public record OsLabel(UUID id, String address, int jobs, int mails) {
    static final Codec<OsLabel> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.CODEC.fieldOf("id").forGetter(OsLabel::id),
            Codec.STRING.optionalFieldOf("address", "").forGetter(OsLabel::address), Codec.INT.optionalFieldOf("jobs", 0).forGetter(OsLabel::jobs),
            Codec.INT.optionalFieldOf("mails", 0).forGetter(OsLabel::mails)).apply(i, OsLabel::new));
    static final StreamCodec<RegistryFriendlyByteBuf, OsLabel> STREAM = StreamCodec.composite(UUIDUtil.STREAM_CODEC, OsLabel::id,
            ByteBufCodecs.STRING_UTF8, OsLabel::address, ByteBufCodecs.VAR_INT, OsLabel::jobs, ByteBufCodecs.VAR_INT, OsLabel::mails, OsLabel::new);

    public static OsLabel of(OsDisk disk) { return new OsLabel(disk.id(), OsDisks.address(disk.number()), disk.written(), disk.mail().mails().size()); }

    /** Which OS drive an item is, or null if it is not one. */
    public static @Nullable UUID id(ItemStack stack) { OsLabel l = Stacks.get(stack, Hardware.OS_LABEL.get()); return l == null ? null : l.id; }
    public static boolean on(ItemStack stack) { return Stacks.has(stack, Hardware.OS_LABEL.get()); }

    /** Why a drive cannot become an OS drive, as a translation key, or null if it can. The client can tell too. */
    public static @Nullable String refusal(ItemStack stack) {
        DriveItem.Label l = Stacks.get(stack, Hardware.DRIVE_LABEL.get());
        if (l == null || on(stack)) return null;
        if (l.failed()) return "siliconics.os.refused.failed";
        if (!l.array().isEmpty()) return "siliconics.os.refused.array";
        return l.types() > 0 ? "siliconics.os.refused.used" : null;
    }
}
