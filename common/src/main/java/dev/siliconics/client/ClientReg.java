package dev.siliconics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.siliconics.Reg;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

/** Client-only registrations, collected by features and handed to the loader. */
public final class ClientReg {
    /** Makes the screen of a menu. The game's own kind of this is closed to code outside its package. */
    @FunctionalInterface
    public interface ScreenFactory<M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> { S create(M menu, Inventory inventory, Component title); }

    private static final Map<ResourceLocation, ScreenFactory<?, ?>> SCREENS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, BlockEntityRendererProvider<?>> RENDERERS = new LinkedHashMap<>();
    /** Runs after every client tick, also when no world is open. */
    public static final List<Runnable> TICK = new ArrayList<>();
    /** Adds lines to an item's tooltip. */
    public static final List<BiConsumer<ItemStack, List<Component>>> TOOLTIPS = new ArrayList<>();
    /** Draws over the world, also while a chest or machine is open. */
    public static final List<Consumer<GuiGraphicsExtractor>> HUD = new ArrayList<>();
    /** Called after a screen has laid out its widgets, with what adds another. */
    public static final List<BiConsumer<Screen, Consumer<AbstractWidget>>> OPENED = new ArrayList<>();

    /** Draws a block as it stands at a place in a world. The loader's models may depend on the place. */
    @FunctionalInterface
    public interface Blocks {
        void draw(BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose, MultiBufferSource buffers, RandomSource random);
    }
    /** Set by the loader. */
    public static Blocks blocks;

    /** How a fluid looks. 1.21.1 keeps this with the loader rather than with the game's models. */
    public interface Fluids {
        TextureAtlasSprite still(Fluid fluid);
        /** The tint of the fluid at a place in a world, or in general when there is no place. White for none. */
        int tint(Fluid fluid, @Nullable BlockAndTintGetter level, @Nullable BlockPos at);
    }
    /** Set by the loader. */
    public static Fluids fluids;

    /**
     * Item components that item models test for. 1.21.1 models can only test item properties, so the loader makes one of each
     * component's name that is 1 while an item has it.
     */
    public static final List<Reg.Entry<? extends DataComponentType<?>>> MARKS = new ArrayList<>();

    /** A model that belongs to no block or item, such as a wheel that turns inside a machine. */
    public static final class Loose implements Supplier<BakedModel> {
        public final ResourceLocation id;
        /** Set by the loader. */
        public Supplier<BakedModel> baked;
        private Loose(ResourceLocation id) { this.id = id; }
        @Override public BakedModel get() { return baked.get(); }
    }
    public static final List<Loose> LOOSE = new ArrayList<>();
    /** Has to be called before the loader reads models. */
    public static Loose loose(ResourceLocation id) { Loose l = new Loose(id); LOOSE.add(l); return l; }

    /** Key bindings for the loader to register, each with its category. */
    public static final List<KeyMapping> KEYS = new ArrayList<>();

    private ClientReg() {}

    public static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void screen(Reg.Entry<MenuType<M>> menu, ScreenFactory<M, S> screen) { SCREENS.put(menu.id, screen); }
    public static void renderer(Reg.Entry<? extends BlockEntityType<?>> type, BlockEntityRendererProvider<?> renderer) { RENDERERS.put(type.id, renderer); }

    public static Map<ResourceLocation, ScreenFactory<?, ?>> screens() { return SCREENS; }
    public static Map<ResourceLocation, BlockEntityRendererProvider<?>> renderers() { return RENDERERS; }
}
