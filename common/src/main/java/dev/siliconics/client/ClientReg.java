package dev.siliconics.client;

import dev.siliconics.Reg;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Client-only registrations, collected by features and handed to the loader. */
public final class ClientReg {
    private static final List<MenuView<?, ?>> SCREENS = new ArrayList<>();
    private static final List<Renderer> RENDERERS = new ArrayList<>();
    /** Runs after every client tick, also when no world is open. */
    public static final List<Runnable> TICK = new ArrayList<>();
    /** Adds lines to an item's tooltip. */
    public static final List<BiConsumer<ItemStack, List<Component>>> TOOLTIPS = new ArrayList<>();
    /** Draws over the world, also while a chest or machine is open. */
    public static final List<Consumer<GuiGraphicsExtractor>> HUD = new ArrayList<>();
    /** Called after a screen has laid out its widgets, with what adds another. */
    public static final List<BiConsumer<Screen, Consumer<AbstractWidget>>> OPENED = new ArrayList<>();
    private static final List<Picture<?>> PICTURES = new ArrayList<>();

    /** A renderer for something of ours that is drawn inside a screen, such as a scene. */
    public record Picture<T extends PictureInPictureRenderState>(Class<T> state, Function<MultiBufferSource.BufferSource, PictureInPictureRenderer<T>> renderer) {}

    /** Adds a picture to the frame being drawn, cut to the open scissor area it is given. Set by the loader. */
    public static BiConsumer<GuiGraphicsExtractor, Function<@Nullable ScreenRectangle, PictureInPictureRenderState>> submitPicture;

    /** The parts a block model shows at a place in a world. The loader's models may depend on the place. */
    @FunctionalInterface
    public interface ModelParts {
        void collect(BlockStateModel model, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> out);
    }
    public static ModelParts modelParts = (model, level, pos, state, random, out) -> model.collectParts(random, out);

    /** A model that belongs to no block or item, such as a wheel that turns inside a machine. */
    public static final class Loose implements Supplier<BlockStateModelPart> {
        public final Identifier id;
        /** Set by the loader. */
        public Supplier<BlockStateModelPart> baked;
        private Loose(Identifier id) { this.id = id; }
        @Override public BlockStateModelPart get() { return baked.get(); }
    }
    public static final List<Loose> LOOSE = new ArrayList<>();
    /** Has to be called before the loader reads models. */
    public static Loose loose(Identifier id) { Loose l = new Loose(id); LOOSE.add(l); return l; }

    /** Key bindings for the loader to register, each with its category. */
    public static final List<KeyMapping> KEYS = new ArrayList<>();

    /** What makes a menu's screen. The game's own interface for this is private, so the loader adapts ours. */
    @FunctionalInterface
    public interface ScreenMaker<M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> {
        S create(M menu, Inventory inventory, Component title);
    }
    public record MenuView<M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>>(Supplier<MenuType<M>> menu, ScreenMaker<M, S> screen) {}
    public record Renderer(Supplier<? extends BlockEntityType<?>> type, BlockEntityRendererProvider<?, ?> provider) {}

    private ClientReg() {}

    public static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void screen(Reg.Entry<MenuType<M>> menu, ScreenMaker<M, S> screen) { SCREENS.add(new MenuView<>(menu, screen)); }
    public static void renderer(Reg.Entry<? extends BlockEntityType<?>> type, BlockEntityRendererProvider<?, ?> renderer) { RENDERERS.add(new Renderer(type, renderer)); }

    public static <T extends PictureInPictureRenderState> void picture(Class<T> state, Function<MultiBufferSource.BufferSource, PictureInPictureRenderer<T>> renderer) { PICTURES.add(new Picture<>(state, renderer)); }

    public static List<Picture<?>> pictures() { return PICTURES; }
    public static List<MenuView<?, ?>> screens() { return SCREENS; }
    public static List<Renderer> renderers() { return RENDERERS; }
}
