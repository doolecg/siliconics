package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;

/** The stacks inside an item, in their places. */
public final class ItemContainerContents {
    public static final ItemContainerContents EMPTY = new ItemContainerContents(List.of());

    private record Placed(int slot, ItemStack item) {
        static final Codec<Placed> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.intRange(0, 255).fieldOf("slot").forGetter(Placed::slot),
                GameCodecs.STACK.fieldOf("item").forGetter(Placed::item)).apply(i, Placed::new));
    }
    public static final Codec<ItemContainerContents> CODEC = Placed.CODEC.listOf().xmap(all -> {
        List<ItemStack> out = new ArrayList<>();
        for (Placed p : all) {
            while (out.size() <= p.slot) out.add(ItemStack.EMPTY);
            out.set(p.slot, p.item);
        }
        return new ItemContainerContents(out);
    }, c -> {
        List<Placed> out = new ArrayList<>();
        for (int i = 0; i < c.items.size(); i++) if (!c.items.get(i).isEmpty()) out.add(new Placed(i, c.items.get(i)));
        return out;
    });
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemContainerContents> STREAM_CODEC =
            GameCodecs.STACK_LIST_STREAM.map(ItemContainerContents::new, c -> c.items);

    private final List<ItemStack> items;

    private ItemContainerContents(List<ItemStack> items) { this.items = items; }

    public static ItemContainerContents fromItems(List<ItemStack> from) {
        int last = from.size();
        while (last > 0 && from.get(last - 1).isEmpty()) last--;
        return last == 0 ? EMPTY : new ItemContainerContents(from.subList(0, last).stream().map(ItemStack::copy).toList());
    }
    public void copyInto(NonNullList<ItemStack> to) { for (int i = 0; i < to.size(); i++) to.set(i, i < items.size() ? items.get(i).copy() : ItemStack.EMPTY); }
    /** The stacks themselves: copy one before changing it. */
    public Stream<ItemStack> stream() { return items.stream(); }
    public Stream<ItemStack> nonEmptyStream() { return items.stream().filter(s -> !s.isEmpty()); }
    public Iterable<ItemStack> nonEmptyItems() { return nonEmptyStream().toList(); }

    @Override public boolean equals(Object o) {
        return o instanceof ItemContainerContents c && Stacks.listMatches(items, c.items);
    }
    @Override public int hashCode() { return Stacks.hashStackList(items); }
}
