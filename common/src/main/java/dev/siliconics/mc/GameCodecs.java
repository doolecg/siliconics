package dev.siliconics.mc;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

/** How things of the game itself are saved and sent. */
public final class GameCodecs {
    private GameCodecs() {}

    public static final Codec<ResourceLocation> ID = Codec.STRING.comapFlatMap(s -> {
        ResourceLocation id = Ids.tryParse(s);
        return id == null ? DataResult.error(() -> "Not an id: " + s) : DataResult.success(id);
    }, ResourceLocation::toString);
    public static final StreamCodec<ByteBuf, ResourceLocation> ID_STREAM = ByteBufCodecs.STRING_UTF8.map(ResourceLocation::new, ResourceLocation::toString);

    public static final Codec<BlockPos> BLOCK_POS = Codec.INT_STREAM.comapFlatMap(s -> {
        int[] i = s.limit(4).toArray();
        return i.length == 3 ? DataResult.success(new BlockPos(i[0], i[1], i[2])) : DataResult.error(() -> "A place has three numbers");
    }, p -> IntStream.of(p.getX(), p.getY(), p.getZ()));
    public static final StreamCodec<ByteBuf, BlockPos> BLOCK_POS_STREAM = StreamCodec.of((buf, p) -> buf.writeLong(p.toLong()), buf -> BlockPos.fromLong(buf.readLong()));

    /** An enum by the name the game gives its values. */
    public static <E extends Enum<E> & IStringSerializable> Codec<E> fromEnum(Supplier<E[]> values) {
        Map<String, E> byName = new HashMap<>();
        for (E e : values.get()) byName.put(e.getName(), e);
        return Codec.STRING.comapFlatMap(s -> byName.containsKey(s) ? DataResult.success(byName.get(s)) : DataResult.error(() -> "Unknown name " + s), IStringSerializable::getName);
    }
    private static <E extends Enum<E>> StreamCodec<ByteBuf, E> enumStream(E[] values) { return StreamCodec.of((buf, e) -> buf.writeByte(e.ordinal()), buf -> values[Math.floorMod(buf.readByte(), values.length)]); }
    public static final Codec<EnumFacing> DIRECTION = fromEnum(EnumFacing::values);
    public static final StreamCodec<ByteBuf, EnumFacing> DIRECTION_STREAM = enumStream(EnumFacing.values());
    /** Saved under the names of newer versions, where silver is light grey. */
    public static final Codec<EnumDyeColor> DYE = Codec.STRING.comapFlatMap(s -> {
        EnumDyeColor c = Stacks.dye(s, null);
        return c == null ? DataResult.error(() -> "Unknown colour " + s) : DataResult.success(c);
    }, c -> c == EnumDyeColor.SILVER ? "light_gray" : c.getName());
    public static final StreamCodec<ByteBuf, EnumDyeColor> DYE_STREAM = enumStream(EnumDyeColor.values());

    public static final Codec<NBTTagCompound> TAG = Codec.PASSTHROUGH.comapFlatMap(d -> {
        NBTBase t = d.convert(NbtOps.INSTANCE).getValue();
        return t instanceof NBTTagCompound c ? DataResult.success(d.getValue() == t ? c.copy() : c) : DataResult.error(() -> "Not a compound: " + t);
    }, c -> new Dynamic<>(NbtOps.INSTANCE, c.copy()));

    /** A state as its block and the properties that are not as usual. */
    public static final Codec<IBlockState> STATE = RecordCodecBuilder.create(i -> i.group(BuiltInRegistries.BLOCK.byNameCodec().fieldOf("Name").forGetter(IBlockState::getBlock),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("Properties", Map.of()).forGetter(States::written)).apply(i, States::read));

    public static final Codec<Item> ITEM_NAME = BuiltInRegistries.ITEM.byNameCodec().validate(item -> item == Items.AIR ? DataResult.error(() -> "The item must not be air") : DataResult.success(item));
    public static final Codec<Holder<Item>> ITEM = ITEM_NAME.xmap(BuiltInRegistries.ITEM::wrapAsHolder, Holder::value);
    /** A stack that is not empty. */
    public static final Codec<ItemStack> STACK = RecordCodecBuilder.create(i -> i.group(ITEM_NAME.fieldOf("id").forGetter(ItemStack::getItem), Codec.INT.optionalFieldOf("count", 1).forGetter(ItemStack::getCount),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(Stacks::getComponentsPatch)).apply(i, (item, count, patch) -> {
                ItemStack out = new ItemStack(item, count);
                Stacks.applyComponents(out, patch);
                return out;
            }));
    public static final Codec<ItemStack> OPTIONAL_STACK = Codec.either(STACK, Codec.unit(ItemStack.EMPTY)).xmap(e -> e.map(s -> s, s -> s), s -> s.isEmpty() ? Either.right(s) : Either.left(s));
    /** The count is a whole number here, where the game sends one byte. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemStack> STACK_STREAM = StreamCodec.of((buf, s) -> {
        buf.writeVarInt(s.isEmpty() ? 0 : s.getCount());
        if (s.isEmpty()) return;
        buf.writeVarInt(Item.getIdFromItem(s.getItem()));
        buf.writeVarInt(s.getMetadata());
        buf.writeCompoundTag(s.getItem().getShareTag() || s.isItemStackDamageable() ? s.getItem().getNBTShareTag(s) : null);
    }, buf -> {
        int count = buf.readVarInt();
        if (count <= 0) return ItemStack.EMPTY;
        ItemStack s = new ItemStack(Item.getItemById(buf.readVarInt()), count, buf.readVarInt());
        try {
            s.getItem().readNBTShareTag(s, buf.readCompoundTag());
        } catch (IOException e) {
            throw new DecoderException(e);
        }
        return s;
    });
    public static final StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> STACK_LIST_STREAM = STACK_STREAM.apply(ByteBufCodecs.list());

    /** {@code {"item": id, "data": n}}, {@code {"ore": name}}, or a list of them. Any data value is accepted when none is given. */
    public static final Codec<Ingredient> INGREDIENT = Codec.PASSTHROUGH.comapFlatMap(d -> {
        try {
            return DataResult.success(Stacks.readIngredient(d.convert(JsonOps.INSTANCE).getValue()));
        } catch (RuntimeException e) {
            return DataResult.error(() -> "Not an ingredient: " + e.getMessage());
        }
    }, i -> new Dynamic<>(JsonOps.INSTANCE, Stacks.writeIngredient(i)));
    public static final StreamCodec<RegistryFriendlyByteBuf, Ingredient> INGREDIENT_STREAM = StreamCodec.of((buf, i) -> STACK_LIST_STREAM.encode(buf, Arrays.asList(i.getMatchingStacks())),
            buf -> Ingredient.fromStacks(STACK_LIST_STREAM.decode(buf).toArray(new ItemStack[0])));
}
