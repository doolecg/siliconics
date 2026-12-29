package dev.siliconics.mc;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import org.jspecify.annotations.Nullable;

/** A fluid of Forge under an id. One object for each, so they compare by identity. */
public final class Fluid {
    private static final Map<String, Fluid> KNOWN = new ConcurrentHashMap<>();
    private final ResourceLocation id;
    private final @Nullable String name;

    private Fluid(ResourceLocation id, @Nullable String name) { this.id = id; this.name = name; }
    static final Fluid NONE = new Fluid(new ResourceLocation("empty"), null);

    public static Fluid of(net.minecraftforge.fluids.@Nullable Fluid fluid) {
        if (fluid == null) return NONE;
        return KNOWN.computeIfAbsent(fluid.getName(), n -> {
            String full = FluidRegistry.getDefaultFluidName(fluid);
            return new Fluid(new ResourceLocation(full == null ? "minecraft:" + n : full), n);
        });
    }
    static Optional<Fluid> byId(ResourceLocation id) {
        for (var f : FluidRegistry.getRegisteredFluids().values()) if (of(f).id.equals(id)) return Optional.of(of(f));
        return Optional.empty();
    }
    static Set<ResourceLocation> ids() { return FluidRegistry.getRegisteredFluids().values().stream().map(f -> of(f).id).collect(Collectors.toCollection(LinkedHashSet::new)); }

    public ResourceLocation id() { return id; }
    public net.minecraftforge.fluids.@Nullable Fluid forge() { return name == null ? null : FluidRegistry.getFluid(name); }
    public Holder<Fluid> builtInRegistryHolder() { return BuiltInRegistries.FLUID.wrapAsHolder(this); }
    public FluidState defaultFluidState() {
        var f = forge();
        return new FluidState(this, this != NONE, f == null || f.getBlock() == null ? Blocks.AIR.getDefaultState() : f.getBlock().getDefaultState());
    }
    /** The bucket of vanilla for water and lava, and air for others: Forge fills one bucket item with any fluid, see {@link #bucket()}. */
    public Item getBucket() { return this == Fluids.WATER ? Items.WATER_BUCKET : this == Fluids.LAVA ? Items.LAVA_BUCKET : Items.AIR; }
    public ItemStack bucket() {
        var f = forge();
        return f == null ? ItemStack.EMPTY : FluidUtil.getFilledBucket(new FluidStack(f, 1000));
    }
    public Component getName() {
        var f = forge();
        return f == null ? Component.literal(id.toString()) : Component.literal(f.getLocalizedName(new FluidStack(f, 1000)));
    }
    @Override public String toString() { return id.toString(); }
}
