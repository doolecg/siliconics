package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import org.jspecify.annotations.Nullable;

/** Everything that makes a stack differ from a plain one of its item: its tag, and what other mods attached to it. */
public record DataComponentPatch(@Nullable CompoundTag tag, @Nullable CompoundTag attached) {
    public static final DataComponentPatch EMPTY = new DataComponentPatch(null, null);
    public static final Codec<DataComponentPatch> CODEC = RecordCodecBuilder.create(i -> i.group(
            CompoundTag.CODEC.optionalFieldOf("tag").forGetter(p -> Optional.ofNullable(p.tag)),
            CompoundTag.CODEC.optionalFieldOf("attached").forGetter(p -> Optional.ofNullable(p.attached)))
            .apply(i, (tag, attached) -> of(tag.orElse(null), attached.orElse(null))));

    /** Neither tag must be changed any more. */
    static DataComponentPatch of(@Nullable CompoundTag tag, @Nullable CompoundTag attached) {
        boolean none = tag == null || tag.isEmpty(), alone = attached == null || attached.isEmpty();
        return none && alone ? EMPTY : new DataComponentPatch(none ? null : tag, alone ? null : attached);
    }

    /** The patch of something that keeps nothing but a tag, such as a fluid. */
    public static DataComponentPatch ofTag(@Nullable CompoundTag tag) { return of(tag == null ? null : tag.copy(), null); }

    public boolean isEmpty() { return tag == null && attached == null; }
    public <T> Optional<T> get(DataComponentType<T> type) { return Optional.ofNullable(type.read(tag)); }
}
