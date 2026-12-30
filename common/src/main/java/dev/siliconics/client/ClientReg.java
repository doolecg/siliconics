package dev.siliconics.client;

import dev.siliconics.Reg;
import dev.siliconics.mc.AbstractContainerScreen;
import dev.siliconics.mc.BlockEntityRendererProvider;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.Button;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.KeyMapping;
import dev.siliconics.mc.MenuType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.jspecify.annotations.Nullable;

/** Client-only registrations, collected by features and handed to the loader. */
public final class ClientReg {
    /** Makes the screen of a menu. */
    @FunctionalInterface
    public interface ScreenFactory<M extends Container, S extends AbstractContainerScreen<M>> { S create(M menu, InventoryPlayer inventory, Component title); }

    private static final Map<ResourceLocation, ScreenFactory<?, ?>> SCREENS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, BlockEntityRendererProvider<?>> RENDERERS = new LinkedHashMap<>();
    /** Runs after every client tick, also when no world is open. */
    public static final List<Runnable> TICK = new ArrayList<>();
    /** Adds lines to an item's tooltip. */
    public static final List<BiConsumer<ItemStack, List<Component>>> TOOLTIPS = new ArrayList<>();
    /** Draws over the world, also while a chest or machine is open. */
    public static final List<Consumer<GuiGraphicsExtractor>> HUD = new ArrayList<>();
    /** Called after a screen has laid out its widgets, with what adds another. */
    public static final List<BiConsumer<GuiScreen, Consumer<Button>>> OPENED = new ArrayList<>();

    /** Draws one layer of a block as it stands at a place in a world, at that place. The loader's models may depend on the place. */
    @FunctionalInterface
    public interface Blocks {
        void draw(IBlockState state, BlockPos pos, IBlockAccess level, BlockRenderLayer layer, BufferBuilder out);
    }
    /** Set by the loader. */
    public static Blocks blocks;

    /** How a fluid looks. 1.12.2 keeps this with the loader rather than with the game's models. */
    public interface Fluids {
        TextureAtlasSprite still(Fluid fluid);
        /** The tint of the fluid at a place in a world, or in general when there is no place. White for none. */
        int tint(Fluid fluid, @Nullable IBlockAccess level, @Nullable BlockPos at);
    }
    /** Set by the loader. */
    public static Fluids fluids;

    /**
     * Item components that item models test for. 1.12.2 models can only test item properties, so the loader makes one of each
     * component's name that is 1 while an item has it.
     */
    public static final List<Reg.Entry<? extends DataComponentType<?>>> MARKS = new ArrayList<>();

    /** A model that belongs to no block or item, such as a wheel that turns inside a machine. */
    public static final class Loose implements Supplier<List<BakedQuad>> {
        public final ResourceLocation id;
        /** Set by the loader. */
        public Supplier<List<BakedQuad>> baked;
        private Loose(ResourceLocation id) { this.id = id; }
        @Override public List<BakedQuad> get() { return baked.get(); }
    }
    public static final List<Loose> LOOSE = new ArrayList<>();
    /** Has to be called before the loader reads models. */
    public static Loose loose(ResourceLocation id) { Loose l = new Loose(id); LOOSE.add(l); return l; }

    /** Key bindings for the loader to register, each with its category. */
    public static final List<KeyMapping> KEYS = new ArrayList<>();

    private ClientReg() {}

    public static <M extends Container, S extends AbstractContainerScreen<M>> void screen(Reg.Entry<MenuType<M>> menu, ScreenFactory<M, S> screen) { SCREENS.put(menu.id, screen); }
    public static void renderer(Reg.Entry<? extends BlockEntityType<?>> type, BlockEntityRendererProvider<?> renderer) { RENDERERS.put(type.id, renderer); }

    public static Map<ResourceLocation, ScreenFactory<?, ?>> screens() { return SCREENS; }
    public static Map<ResourceLocation, BlockEntityRendererProvider<?>> renderers() { return RENDERERS; }
}
