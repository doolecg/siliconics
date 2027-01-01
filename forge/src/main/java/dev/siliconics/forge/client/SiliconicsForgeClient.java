package dev.siliconics.forge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.siliconics.client.ui.FitsPicture;
import dev.siliconics.menu.Fits;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.block.BoxSource;
import dev.siliconics.cable.Cables;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.KeyBinds;
import dev.siliconics.client.SiliconicsClient;
import dev.siliconics.client.ui.FluidPicture;
import dev.siliconics.mc.Gizmos;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.client.RenderTypeHelper;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

public final class SiliconicsForgeClient {
    private SiliconicsForgeClient() {}

    public static void init(IEventBus bus) {
        SiliconicsClient.init();
        // A fluid that carries data, such as a potion of another mod, may be tinted by it, which only this loader can ask.
        var plain = FluidPicture.tint;
        FluidPicture.tint = (fluid, patch) -> patch.isEmpty() ? plain.applyAsInt(fluid, patch)
                : 0xFF000000 | IClientFluidTypeExtensions.of(fluid).getTintColor(new FluidStack(fluid, 1_000, patch.tag()));
        KeyBinds.pressed = (mapping, key) -> mapping.isActiveAndMatches(key);
        // Before a recipe viewer, so that a key of ours that does something is used up. EMI is asked earlier still, by a mixin.
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.KeyPressed.Pre e) -> {
            if (e.getScreen() instanceof KeyBinds.Shortcuts screen && screen.shortcut(new KeyEvent(e.getKeyCode(), e.getScanCode(), e.getModifiers()))) e.setCanceled(true);
        });
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonPressed.Pre e) -> {
            if (e.getScreen() instanceof KeyBinds.Shortcuts screen && screen.shortcut(new MouseButtonEvent(e.getMouseX(), e.getMouseY(), e.getButton()))) e.setCanceled(true);
        });
        ClientReg.blocks = SiliconicsForgeClient::drawBlock;
        ClientReg.fluids = new ClientReg.Fluids() {
            @Override public TextureAtlasSprite still(Fluid fluid) {
                return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(IClientFluidTypeExtensions.of(fluid).getStillTexture());
            }
            @Override public int tint(Fluid fluid, @Nullable BlockAndTintGetter level, @Nullable BlockPos at) {
                IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(fluid);
                return level == null || at == null ? look.getTintColor() : look.getTintColor(fluid.defaultFluidState(), level, at);
            }
        };

        bus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> ClientReg.MARKS.forEach(mark ->
                ItemProperties.registerGeneric(mark.id, (stack, level, entity, seed) -> stack.has(mark.get()) ? 1 : 0))));
        bus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(SiliconicsForgeClient::screens));
        bus.addListener(SiliconicsForgeClient::renderers);
        bus.addListener((ModelEvent.RegisterGeometryLoaders e) -> {
            e.register("boxes", BoxStateModel.LOADER);
            e.register("connected", ConnectedModel.LOADER);
            e.register("turned", TurnedModel.LOADER);
            e.register("power_bank", BankModel.LOADER);
            e.register("gregtech", GregTechModel.LOADER);
        });
        bus.addListener((RegisterClientTooltipComponentFactoriesEvent e) -> e.register(Fits.class, FitsPicture::new));
        bus.addListener((RegisterKeyMappingsEvent e) -> ClientReg.KEYS.forEach(e::register));
        bus.addListener((RegisterGuiOverlaysEvent e) -> e.registerAboveAll("hud", (gui, g, delta, width, height) -> {
            if (!(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?>)) hud(g);
        }));

        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase != TickEvent.Phase.END) return;
            ClientReg.TICK.forEach(Runnable::run);
            Gizmos.endTick();
        });
        MinecraftForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) Gizmos.draw(e.getPoseStack().last().pose(), e.getCamera().getPosition());
        });
        // With a chest or machine open it is drawn after the screen, which would darken it.
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Render.Post e) -> {
            if (e.getScreen() instanceof AbstractContainerScreen<?>) hud(e.getGuiGraphics());
        });
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> ClientReg.OPENED.forEach(o -> o.accept(e.getScreen(), e::addListener)));
        MinecraftForge.EVENT_BUS.addListener((ItemTooltipEvent e) -> {
            // Without a player the game is only building its search index, where these lines do not belong.
            if (e.getEntity() != null) ClientReg.TOOLTIPS.forEach(t -> t.accept(e.getItemStack(), e.getToolTip()));
        });
        // A covered cable takes the colours of the block it looks like, such as the green of leaves.
        bus.addListener((RegisterColorHandlersEvent.Block e) -> e.register((state, level, pos, tint) -> level != null && pos != null && level.getBlockEntity(pos) instanceof BoxSource s
                && s.cover() != null ? e.getBlockColors().getColor(s.cover(), CoverView.at(level, pos, s.cover()), pos, tint) : -1, Cables.BLOCK.get()));
        bus.addListener((ModelEvent.RegisterAdditional e) -> ClientReg.LOOSE.forEach(l -> {
            ResourceLocation key = l.id;
            e.register(key);
            l.baked = () -> Minecraft.getInstance().getModelManager().getModel(key);
        }));
    }

    private static void hud(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        var window = mc.getWindow();
        int x = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        int y = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        GuiGraphicsExtractor extractor = new GuiGraphicsExtractor(g, x, y);
        ClientReg.HUD.forEach(h -> h.accept(extractor));
    }

    /** Draws a block outside the world's own meshing, as the guide's scenes do, with the layers its model asks for at that place. */
    private static void drawBlock(BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose, MultiBufferSource buffers, RandomSource random) {
        if (state.getRenderShape() != RenderShape.MODEL) return;
        var blocks = Minecraft.getInstance().getBlockRenderer();
        BakedModel model = blocks.getBlockModel(state);
        ModelData data = model.getModelData(level, pos, state, ModelData.EMPTY);
        long seed = state.getSeed(pos);
        random.setSeed(seed);
        for (RenderType type : model.getRenderTypes(state, random, data)) {
            random.setSeed(seed);
            blocks.renderBatched(state, pos, level, pose, buffers.getBuffer(RenderTypeHelper.getEntityRenderType(type, false)), true, random, data, type);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void screens() {
        ClientReg.screens().forEach((id, screen) -> {
            MenuType menu = BuiltInRegistries.MENU.get(id);
            MenuScreens.ScreenConstructor constructor = (m, inventory, title) -> ((ClientReg.ScreenFactory) screen).create(m, inventory, title);
            MenuScreens.register(menu, constructor);
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        ClientReg.renderers().forEach((id, renderer) -> {
            BlockEntityType<BlockEntity> type = (BlockEntityType<BlockEntity>) BuiltInRegistries.BLOCK_ENTITY_TYPE.get(id);
            e.registerBlockEntityRenderer(type, (BlockEntityRendererProvider) renderer);
        });
    }
}
