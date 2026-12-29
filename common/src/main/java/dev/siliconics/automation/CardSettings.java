package dev.siliconics.automation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.network.GraphCodecs;
import java.util.List;
import java.util.Optional;
import net.minecraft.util.EnumFacing;

/**
 * Everything a player chooses on a card. It is kept on the card, so a card taken out remembers it.
 *
 * @param filter   samples, of which a card reads nine plus nine for each extra filter module
 * @param deny     true to move everything but the samples
 * @param kindOnly ignore extra data, such as damage or names. Needs a fuzzy module
 * @param amount   what stock keeps and sense waits for, in items, thousandths of a bucket or FE. The channel of a redstone card, and the {@link Sight} of a world card
 * @param side     the side of the block that is touched, or empty for the side the plate is on
 * @param vlan     0 to 16, where 0 meets every number
 * @param maker    the machine group a machine card belongs to, or empty to use the name on each recipe
 * @param machine  how a machine card works its machine
 * @param order    which of several samples or blocks an import or export card serves first
 * @param take     for a block that is storage: the higher, the sooner it is emptied
 */
public record CardSettings(Mode mode, List<ResKey> filter, boolean deny, boolean kindOnly, long amount, int priority,
        Optional<EnumFacing> side, Redstone redstone, int vlan, String maker, MachineSetup machine, Order order, int take) {
    /** Stay with the first until it is full or empty, go round, or pick one by chance. Blocks with a higher priority always come first. */
    public enum Order { FIRST, ROUND, RANDOM }
    /** Whether a redstone signal at the block matters: never, run only with one, or stop while there is one. */
    public enum Redstone { IGNORED, NEEDS, STOPS }

    public static final int SAMPLES = 9, MOST_SAMPLES = SAMPLES * 5;
    public static final long MOST_AMOUNT = 1_000_000_000L;
    public static final CardSettings DEFAULT = new CardSettings(Mode.IMPORT, List.of(), false, false, 1, 0, Optional.empty(), Redstone.IGNORED, 0, "", MachineSetup.DEFAULT, Order.FIRST, 0);

    public static final Codec<CardSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            GraphCodecs.names(Mode.class).fieldOf("mode").forGetter(CardSettings::mode),
            GraphCodecs.KEY.listOf().optionalFieldOf("filter", List.of()).forGetter(CardSettings::filter),
            Codec.BOOL.optionalFieldOf("deny", false).forGetter(CardSettings::deny),
            Codec.BOOL.optionalFieldOf("kind_only", false).forGetter(CardSettings::kindOnly),
            Codec.LONG.optionalFieldOf("amount", 1L).forGetter(CardSettings::amount),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(CardSettings::priority),
            GameCodecs.DIRECTION.optionalFieldOf("side").forGetter(CardSettings::side),
            GraphCodecs.names(Redstone.class, Redstone.IGNORED).optionalFieldOf("redstone", Redstone.IGNORED).forGetter(CardSettings::redstone),
            Codec.INT.optionalFieldOf("vlan", 0).forGetter(CardSettings::vlan),
            Codec.STRING.optionalFieldOf("maker", "").forGetter(CardSettings::maker),
            // Cards set up before there was more to choose only know whether they block.
            Codec.BOOL.optionalFieldOf("blocking", false).forGetter(s -> false),
            MachineSetup.CODEC.optionalFieldOf("machine", MachineSetup.DEFAULT).forGetter(CardSettings::machine),
            GraphCodecs.names(Order.class, Order.FIRST).optionalFieldOf("order", Order.FIRST).forGetter(CardSettings::order),
            Codec.INT.optionalFieldOf("take", 0).forGetter(CardSettings::take)).apply(i, CardSettings::read));

    private static CardSettings read(Mode mode, List<ResKey> filter, boolean deny, boolean kindOnly, long amount, int priority,
            Optional<EnumFacing> side, Redstone redstone, int vlan, String maker, boolean blocking, MachineSetup machine, Order order, int take) {
        return new CardSettings(mode, filter, deny, kindOnly, amount, priority, side, redstone, vlan, maker, blocking ? machine.withBlocking(MachineSetup.Blocking.INGREDIENTS) : machine, order, take);
    }

    public CardSettings {
        filter = List.copyOf(filter.size() > MOST_SAMPLES ? filter.subList(0, MOST_SAMPLES) : filter);
        amount = Math.max(1, Math.min(MOST_AMOUNT, amount));
        priority = Math.max(-99, Math.min(99, priority));
        take = Math.max(-99, Math.min(99, take));
        vlan = Math.max(0, Math.min(16, vlan));
        if (maker.length() > 32) maker = maker.substring(0, 32);
    }

    public CardSettings withMode(Mode v) { return new CardSettings(v, filter, deny, kindOnly, amount, priority, side, redstone, vlan, maker, machine, order, take); }
    public CardSettings withFilter(List<ResKey> v) { return new CardSettings(mode, v, deny, kindOnly, amount, priority, side, redstone, vlan, maker, machine, order, take); }
    public CardSettings withDeny(boolean v) { return new CardSettings(mode, filter, v, kindOnly, amount, priority, side, redstone, vlan, maker, machine, order, take); }
    public CardSettings withKindOnly(boolean v) { return new CardSettings(mode, filter, deny, v, amount, priority, side, redstone, vlan, maker, machine, order, take); }
    public CardSettings withAmount(long v) { return new CardSettings(mode, filter, deny, kindOnly, v, priority, side, redstone, vlan, maker, machine, order, take); }
    public CardSettings withPriority(int v) { return new CardSettings(mode, filter, deny, kindOnly, amount, v, side, redstone, vlan, maker, machine, order, take); }
    public CardSettings withSide(Optional<EnumFacing> v) { return new CardSettings(mode, filter, deny, kindOnly, amount, priority, v, redstone, vlan, maker, machine, order, take); }
    public CardSettings withRedstone(Redstone v) { return new CardSettings(mode, filter, deny, kindOnly, amount, priority, side, v, vlan, maker, machine, order, take); }
    public CardSettings withVlan(int v) { return new CardSettings(mode, filter, deny, kindOnly, amount, priority, side, redstone, v, maker, machine, order, take); }
    public CardSettings withMaker(String v) { return new CardSettings(mode, filter, deny, kindOnly, amount, priority, side, redstone, vlan, v, machine, order, take); }
    public CardSettings withMachine(MachineSetup v) { return new CardSettings(mode, filter, deny, kindOnly, amount, priority, side, redstone, vlan, maker, v, order, take); }
    public CardSettings withOrder(Order v) { return new CardSettings(mode, filter, deny, kindOnly, amount, priority, side, redstone, vlan, maker, machine, v, take); }
    public CardSettings withTake(int v) { return new CardSettings(mode, filter, deny, kindOnly, amount, priority, side, redstone, vlan, maker, machine, order, v); }
}
