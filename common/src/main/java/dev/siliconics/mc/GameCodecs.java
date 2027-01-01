package dev.siliconics.mc;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** How things of the game itself are saved and sent, where newer versions have codecs of their own. */
public final class GameCodecs {
    private GameCodecs() {}

    private static FriendlyByteBuf packet(ByteBuf buf) { return buf instanceof FriendlyByteBuf p ? p : new FriendlyByteBuf(buf); }

    public static final StreamCodec<ByteBuf, ResourceLocation> ID_STREAM = ByteBufCodecs.STRING_UTF8.map(ResourceLocation::new, ResourceLocation::toString);
    public static final StreamCodec<ByteBuf, UUID> UUID_STREAM = StreamCodec.of((buf, v) -> packet(buf).writeUUID(v), buf -> packet(buf).readUUID());
    public static final StreamCodec<ByteBuf, BlockPos> BLOCK_POS_STREAM = StreamCodec.of((buf, p) -> buf.writeLong(p.asLong()), buf -> BlockPos.of(buf.readLong()));
    public static final StreamCodec<ByteBuf, GlobalPos> GLOBAL_POS_STREAM = StreamCodec.of((buf, v) -> packet(buf).writeGlobalPos(v), buf -> packet(buf).readGlobalPos());
    public static final StreamCodec<ByteBuf, Direction> DIRECTION_STREAM = StreamCodec.of((buf, v) -> packet(buf).writeEnum(v), buf -> packet(buf).readEnum(Direction.class));
    public static final StreamCodec<ByteBuf, DyeColor> DYE_STREAM = StreamCodec.of((buf, v) -> packet(buf).writeEnum(v), buf -> packet(buf).readEnum(DyeColor.class));
    public static final StreamCodec<ByteBuf, Component> TEXT_STREAM = StreamCodec.of((buf, v) -> packet(buf).writeComponent(v), buf -> packet(buf).readComponent());

    /** A stack that is not empty. The count is a whole number, where the game's own codec keeps one byte. */
    public static final Codec<ItemStack> STACK = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("id").forGetter(ItemStack::getItem),
            Codec.INT.optionalFieldOf("count", 1).forGetter(ItemStack::getCount),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(ItemStack::getComponentsPatch))
            .apply(i, (item, count, patch) -> {
                ItemStack out = new ItemStack(item, count);
                out.applyComponents(patch);
                return out;
            }));
    public static final Codec<ItemStack> OPTIONAL_STACK = Codec.either(STACK, Codec.unit(ItemStack.EMPTY)).xmap(e -> e.map(s -> s, s -> s), s -> s.isEmpty() ? Either.right(s) : Either.left(s));
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemStack> STACK_STREAM = StreamCodec.of((buf, s) -> {
        buf.writeVarInt(s.isEmpty() ? 0 : s.getCount());
        if (s.isEmpty()) return;
        buf.writeItem(s.copyWithCount(1));
    }, buf -> {
        int count = buf.readVarInt();
        if (count <= 0) return ItemStack.EMPTY;
        ItemStack s = buf.readItem();
        s.setCount(count);
        return s;
    });
    public static final StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> STACK_LIST_STREAM = STACK_STREAM.apply(ByteBufCodecs.list());

    /** An ingredient as recipe files write it. */
    public static final Codec<Ingredient> INGREDIENT = Codec.PASSTHROUGH.comapFlatMap(d -> {
        try {
            return DataResult.success(Ingredient.fromJson(d.convert(JsonOps.INSTANCE).getValue(), false));
        } catch (RuntimeException e) {
            return DataResult.error(() -> "Not an ingredient: " + e.getMessage());
        }
    }, i -> new Dynamic<>(JsonOps.INSTANCE, i.toJson()));
    public static final StreamCodec<RegistryFriendlyByteBuf, Ingredient> INGREDIENT_STREAM = StreamCodec.of((buf, i) -> i.toNetwork(buf), Ingredient::fromNetwork);
}
