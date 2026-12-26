package dev.siliconics.tank;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.core.ResKey;
import dev.siliconics.network.GraphCodecs;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Tanks for fluid. Those that touch work as one, and a data cable makes what they hold part of network storage. */
public final class Tanks {
    private Tanks() {}

    public static final Config.Option<Long>
            CAPACITY = Config.number("tank.capacity", 64_000, 1_000, 1_000_000_000L, "Thousandths of a bucket one tank holds."),
            RATE = Config.number("tank.bucketsPerTick", 64, 1, 1_000_000L, "Buckets the network moves into or out of a set of joined tanks each tick.");

    /** What is in a tank that was picked up. */
    public record Held(ResKey fluid, long amount) {
        static final Codec<Held> CODEC = RecordCodecBuilder.create(i -> i.group(
                GraphCodecs.KEY.fieldOf("fluid").forGetter(Held::fluid), Codec.LONG.fieldOf("amount").forGetter(Held::amount)).apply(i, Held::new));
    }
    public static final Reg.Entry<DataComponentType<Held>> HELD = Reg.component("tank_fluid", Held.CODEC, ByteBufCodecs.fromCodecWithRegistries(Held.CODEC));

    public static final Reg.Entry<TankBlock> TANK = Reg.bareBlock("fluid_tank", TankBlock::new,
            () -> BlockBehaviour.Properties.of().strength(2, 6).sound(BlockSoundSets.GLASS).noOcclusion().isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos, near) -> false));
    static { Reg.item("fluid_tank", p -> new TankItem(TANK.get(), p.useBlockDescriptionPrefix())); }
    public static final Reg.Entry<BlockEntityType<TankEntity>> TYPE = Reg.entity("fluid_tank", TankEntity::new, TANK);
    public static final Reg.Entry<MenuType<TankMenu>> MENU = Reg.menu("fluid_tank", TankMenu::new);

    /** Loads this class, so that its block and settings are in their lists in time. */
    public static void register() {}
}
