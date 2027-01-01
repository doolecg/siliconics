package dev.siliconics.neoforge.client;

import dev.siliconics.Packets;
import dev.siliconics.Siliconics;
import dev.siliconics.block.BoxSource;
import dev.siliconics.cable.Cables;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.KeyBinds;
import dev.siliconics.client.SiliconicsClient;
import dev.siliconics.client.ui.FitsPicture;
import dev.siliconics.client.ui.FluidPicture;
import dev.siliconics.making.LithographyRecipe;
import dev.siliconics.menu.Fits;
import dev.siliconics.nas.RecoveryRecipe;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.client.event.RegisterBlockStateModels;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@Mod(value = Siliconics.ID, dist = Dist.CLIENT)
public final class SiliconicsNeoForgeClient {
    public SiliconicsNeoForgeClient(IEventBus bus, ModContainer container) {
        SiliconicsClient.init();
        // A fluid that carries data, such as a potion of another mod, may be tinted by it, which only this loader can ask.
        var plain = FluidPicture.tint;
        FluidPicture.tint = (fluid, patch) -> {
            var source = patch.isEmpty() ? null : Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState()).fluidTintSource();
            return source == null ? plain.applyAsInt(fluid, patch) : 0xFF000000 | source.colorAsStack(new FluidStack(fluid.builtInRegistryHolder(), 1_000, patch));
        };
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        bus.addListener((RegisterBlockStateModels e) -> {
            e.registerModel(Siliconics.id("boxes"), BoxStateModel.Unbaked.CODEC);
            e.registerModel(Siliconics.id("connected"), ConnectedModel.Unbaked.CODEC);
            e.registerModel(Siliconics.id("power_bank"), BankModel.Unbaked.CODEC);
        });
        bus.addListener((RegisterMenuScreensEvent e) -> ClientReg.screens().forEach(view -> screen(e, view)));
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> ClientReg.renderers().forEach(r -> renderer(e, r)));
        bus.addListener((RegisterClientTooltipComponentFactoriesEvent e) -> e.register(Fits.class, FitsPicture::new));
        bus.addListener((RegisterKeyMappingsEvent e) -> {
            ClientReg.KEYS.stream().map(KeyMapping::getCategory).distinct().forEach(e::registerCategory);
            ClientReg.KEYS.forEach(e::register);
        });
        bus.addListener((RegisterClientPayloadHandlersEvent e) ->
                e.register(Packets.ToClient.TYPE, (message, context) -> Packets.receive(message, context.player().registryAccess())));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> ClientReg.TICK.forEach(Runnable::run));
        KeyBinds.pressed = (mapping, key) -> mapping.isActiveAndMatches(key);
        // Before a recipe viewer, so that a key of ours that does something is used up.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.KeyPressed.Pre e) -> {
            if (e.getScreen() instanceof KeyBinds.Shortcuts screen && screen.shortcut(e.getKeyEvent())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonPressed.Pre e) -> {
            if (e.getScreen() instanceof KeyBinds.Shortcuts screen && screen.shortcut(e.getMouseButtonEvent())) e.setCanceled(true);
        });
        // Before JEI reads them, which it does from the same event.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RecipesReceivedEvent e) -> {
            LithographyRecipe.received(e.getRecipeMap());
            RecoveryRecipe.received(e.getRecipeMap());
        });
        bus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(Siliconics.id("hud"), (g, delta) -> {
            if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>)) ClientReg.HUD.forEach(h -> h.accept(g));
        }));
        // With a chest or machine open it is drawn after the screen, which would darken it.
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post e) -> {
            if (e.getScreen() instanceof AbstractContainerScreen<?>) ClientReg.HUD.forEach(h -> h.accept(e.getGuiGraphics()));
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> ClientReg.OPENED.forEach(o -> o.accept(e.getScreen(), e::addListener)));
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent e) -> {
            // Without a player the game is only building its search index, where these lines do not belong.
            if (e.getEntity() != null) ClientReg.TOOLTIPS.forEach(t -> t.accept(e.getItemStack(), e.getToolTip()));
        });
        bus.addListener((ModelEvent.RegisterStandalone e) -> ClientReg.LOOSE.forEach(l -> {
            var key = new StandaloneModelKey<BlockStateModelPart>(l.id::toString);
            e.register(key, SimpleUnbakedStandaloneModel.simpleModelWrapper(l.id));
            l.baked = () -> Minecraft.getInstance().getModelManager().getStandaloneModel(key);
        }));
        bus.addListener((RegisterPictureInPictureRenderersEvent e) -> ClientReg.pictures().forEach(p -> picture(e, p)));
        bus.addListener((RegisterClientExtensionsEvent e) -> e.registerBlock(COVER_COLOURS, Cables.BLOCK.get()));
        ClientReg.submitPicture = (graphics, make) -> graphics.submitPictureInPictureRenderState(make.apply(graphics.peekScissorStack()));
        ClientReg.modelParts = (model, level, pos, state, random, out) -> model.collectParts(level, pos, state, random, out);
    }

    /** A covered cable takes the colours of the block it looks like, such as the green of leaves. */
    private static final IClientBlockExtensions COVER_COLOURS = new IClientBlockExtensions() {
        @Override public void collectDynamicTintValues(BlockState state, BlockAndTintGetter level, BlockPos pos, IntList tints) {
            if (!(level.getBlockEntity(pos) instanceof BoxSource s) || !(s.cover() instanceof BlockState cover)) return;
            BlockAndTintGetter view = CoverView.at(level, pos, cover);
            var sources = Minecraft.getInstance().getBlockColors().getTintSources(cover);
            if (sources.isEmpty()) IClientBlockExtensions.of(cover).collectDynamicTintValues(cover, view, pos, tints);
            else for (BlockTintSource t : sources) tints.add(t.colorInWorld(cover, view, pos));
        }
    };

    private static <T extends PictureInPictureRenderState> void picture(RegisterPictureInPictureRenderersEvent event, ClientReg.Picture<T> picture) {
        event.register(picture.state(), picture.renderer());
    }

    private static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void screen(RegisterMenuScreensEvent event, ClientReg.MenuView<M, S> view) {
        event.register(view.menu().get(), view.screen()::create);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void renderer(EntityRenderersEvent.RegisterRenderers event, ClientReg.Renderer renderer) {
        event.registerBlockEntityRenderer((BlockEntityType) renderer.type().get(), (BlockEntityRendererProvider) renderer.provider());
    }
}
