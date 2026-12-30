package dev.siliconics.forge.client;

import dev.siliconics.ChemicalItem;
import dev.siliconics.Siliconics;
import dev.siliconics.block.BoxSource;
import dev.siliconics.cable.Cables;
import dev.siliconics.client.ChemicalItemRenderer;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.SiliconicsClient;
import dev.siliconics.client.WordsRenderer;
import dev.siliconics.forge.ForgeNetwork;
import dev.siliconics.forge.Sides;
import dev.siliconics.forge.SiliconicsForge;
import dev.siliconics.mc.BaseBlock;
import dev.siliconics.mc.BlockEntityRenderer;
import dev.siliconics.mc.BlockEntityRendererProvider;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Button;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.Gizmos;
import dev.siliconics.mc.GuiGraphics;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.VoxelShape;
import dev.siliconics.practice.Builder;
import dev.siliconics.practice.Words;
import io.netty.buffer.Unpooled;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenBook;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.color.BlockColors;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

/** Everything that only a client has. */
public final class ClientSides extends Sides {
    @Override public void setUp() {
        SiliconicsClient.init();
        ClientReg.blocks = (state, pos, level, layer, out) -> {
            if (!state.getBlock().canRenderInLayer(state, layer)) return;
            ForgeHooksClient.setRenderLayer(layer);
            Minecraft.getMinecraft().getBlockRendererDispatcher().renderBlock(state, pos, level, out);
            ForgeHooksClient.setRenderLayer(null);
        };
        ClientReg.fluids = new ClientReg.Fluids() {
            @Override public TextureAtlasSprite still(Fluid fluid) {
                var atlas = Minecraft.getMinecraft().getTextureMapBlocks();
                return fluid.forge() == null ? atlas.getMissingSprite() : atlas.getAtlasSprite(fluid.forge().getStill().toString());
            }
            @Override public int tint(Fluid fluid, @Nullable IBlockAccess level, @Nullable BlockPos at) {
                if (fluid.forge() == null) return -1;
                // The game colours water by its land and not by the fluid.
                if (level != null && at != null && fluid.forge().getBlock() != null) return 0xFF000000 | Minecraft.getMinecraft().getBlockColors().colorMultiplier(fluid.forge().getBlock().getDefaultState(), level, at, 0);
                return fluid == dev.siliconics.mc.Fluids.WATER ? WATER : fluid.forge().getColor();
            }
        };
        ClientReg.KEYS.forEach(ClientRegistry::registerKeyBinding);
        ModelLoaderRegistry.registerLoader(new Models());
        RenderingRegistry.registerEntityRenderingHandler(Words.class, WordsRenderer::new);
        MinecraftForge.EVENT_BUS.register(this);
    }
    /** What newer versions give for water that is nowhere. The pictures of 1.12.2 have the blue in them already. */
    private static final int WATER = -1;

    @Override public void ready() {
        ClientReg.renderers().forEach((id, make) -> bind(BuiltInRegistries.BLOCK_ENTITY_TYPE.get(id).create(BlockPos.ORIGIN, null).getClass(), make));
        ChemicalItem.ITEM.get().setTileEntityItemStackRenderer(new ChemicalItemRenderer());
        // A covered cable takes the colours of the block it looks like, such as the green of leaves.
        BlockColors colours = Minecraft.getMinecraft().getBlockColors();
        colours.registerBlockColorHandler((state, level, pos, tint) -> level != null && pos != null && level.getTileEntity(pos) instanceof BoxSource s && s.cover() instanceof IBlockState cover
                ? colours.colorMultiplier(cover, CoverView.at(level, pos, cover), pos, tint) : -1, Cables.BLOCK.get());
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bind(Class<? extends TileEntity> entity, BlockEntityRendererProvider<?> make) { ClientRegistry.bindTileEntitySpecialRenderer((Class) entity, new BlockEntityRenderer.Special(make)); }

    @Override public void onClient(Runnable what) { Minecraft.getMinecraft().addScheduledTask(what); }
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override public void open(ForgeNetwork.Open window) {
        Minecraft mc = Minecraft.getMinecraft();
        MenuType<?> type = BuiltInRegistries.MENU.get(window.type);
        ClientReg.ScreenFactory screen = ClientReg.screens().get(window.type);
        if (mc.player == null) return;
        if (type == null || screen == null) { Siliconics.LOG.warn("The server opened a window {} that is not known here", window.type); return; }
        Container menu = type.create(window.id, mc.player.inventory, new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(window.extra), RegistryAccess.GAME));
        mc.displayGuiScreen(screen.create(menu, mc.player.inventory, window.title));
        mc.player.openContainer.windowId = window.id;
    }

    // ------------------------------------------------------------------ events
    @SubscribeEvent public void models(ModelRegistryEvent e) { Models.register(); }
    @SubscribeEvent public void baked(ModelBakeEvent e) { Models.loose(); }
    /** Cables, racks and screens name their pictures while they are drawn, so every one is brought along. */
    @SubscribeEvent public void pictures(TextureStitchEvent.Pre e) {
        if (e.getMap() != Minecraft.getMinecraft().getTextureMapBlocks()) return;
        for (String folder : List.of("block", "item")) {
            CraftingHelper.findFiles(Loader.instance().getIndexedModList().get(Siliconics.ID), "assets/" + Siliconics.ID + "/textures/" + folder, null, (Path root, Path file) -> {
                String name = root.relativize(file).toString().replace('\\', '/');
                if (name.endsWith(".png")) e.getMap().registerSprite(Siliconics.id(folder + "/" + name.substring(0, name.length() - 4)));
                return true;
            }, false, false);
        }
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ClientReg.TICK.forEach(Runnable::run);
        Gizmos.endTick();
    }
    @SubscribeEvent public void drawn(RenderWorldLastEvent e) {
        Entity eye = Minecraft.getMinecraft().getRenderViewEntity();
        if (eye == null) return;
        double part = e.getPartialTicks();
        Gizmos.draw(new Vec3d(eye.lastTickPosX + (eye.posX - eye.lastTickPosX) * part, eye.lastTickPosY + (eye.posY - eye.lastTickPosY) * part, eye.lastTickPosZ + (eye.posZ - eye.lastTickPosZ) * part));
    }
    /** The game outlines one box for a whole block. Ours have shapes of many boxes, and a cable block is aimed at wire by wire. */
    @SubscribeEvent public void outline(DrawBlockHighlightEvent e) {
        if (e.getSubID() != 0 || e.getTarget() == null || e.getTarget().typeOfHit != RayTraceResult.Type.BLOCK) return;
        EntityPlayer player = e.getPlayer();
        BlockPos pos = e.getTarget().getBlockPos();
        IBlockState state = player.world.getBlockState(pos);
        if (!(state.getBlock() instanceof BaseBlock block)) return;
        e.setCanceled(true);
        if (!player.world.getWorldBorder().contains(pos)) return;
        VoxelShape shape = block.outlineFor(state, player.world, pos, player);
        // A shape is often made anew for every picture, and its lines are only worth finding once.
        if (outlined == null || !outlined.toAabbs().equals(shape.toAabbs())) outlined = shape;
        double part = e.getPartialTicks();
        double x = pos.getX() - (player.lastTickPosX + (player.posX - player.lastTickPosX) * part), y = pos.getY() - (player.lastTickPosY + (player.posY - player.lastTickPosY) * part), z = pos.getZ() - (player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * part);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.glLineWidth(2);
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);
        // A hair towards the eye, so that the lines do not sink into the block.
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, player.getEyeHeight(), 0);
        GlStateManager.scale(0.998, 0.998, 0.998);
        GlStateManager.translate(0, -player.getEyeHeight(), 0);
        BufferBuilder to = Tessellator.getInstance().getBuffer();
        to.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        for (AxisAlignedBB line : outlined.edges()) {
            to.pos(line.minX + x, line.minY + y, line.minZ + z).color(0, 0, 0, 0.4f).endVertex();
            to.pos(line.maxX + x, line.maxY + y, line.maxZ + z).color(0, 0, 0, 0.4f).endVertex();
        }
        Tessellator.getInstance().draw();
        GlStateManager.popMatrix();
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }
    private @Nullable VoxelShape outlined;

    @SubscribeEvent public void overlay(RenderGameOverlayEvent.Post e) {
        if (e.getType() == RenderGameOverlayEvent.ElementType.ALL && !(Minecraft.getMinecraft().currentScreen instanceof GuiContainer)) hud();
    }
    /** With a chest or machine open it is drawn after the screen, which would darken it. */
    @SubscribeEvent public void screen(GuiScreenEvent.DrawScreenEvent.Post e) { if (e.getGui() instanceof GuiContainer && Minecraft.getMinecraft().world != null) hud(); }
    private static void hud() {
        GuiGraphics g = new GuiGraphics();
        GuiGraphicsExtractor to = new GuiGraphicsExtractor(g, (int) dev.siliconics.mc.Clients.mouseX(), (int) dev.siliconics.mc.Clients.mouseY());
        ClientReg.HUD.forEach(h -> h.accept(to));
        g.finish();
    }
    @SubscribeEvent public void tooltip(ItemTooltipEvent e) {
        // Without a player the game is only building its search index, where these lines do not belong.
        if (e.getEntityPlayer() == null) return;
        List<Component> lines = new ArrayList<>();
        ClientReg.TOOLTIPS.forEach(t -> t.accept(e.getItemStack(), lines));
        for (Component line : lines) e.getToolTip().add(line.coded());
    }
    @SubscribeEvent(priority = EventPriority.HIGH) public void read(PlayerInteractEvent.EntityInteract e) {
        ItemStack book = Builder.reads(e.getTarget());
        if (e.getWorld().isRemote && e.getHand() == EnumHand.MAIN_HAND && !book.isEmpty()) Minecraft.getMinecraft().displayGuiScreen(new GuiScreenBook(e.getEntityPlayer(), book, false));
    }
    @SubscribeEvent public void left(FMLNetworkEvent.ClientDisconnectionFromServerEvent e) { onClient(() -> SiliconicsForge.config.follow(Map.of())); }

    /** A button of ours among those of a screen of the game. */
    private static final class Added extends GuiButton {
        private final Button own;
        Added(Button own) { super(-731_900, own.getX(), own.getY(), own.getWidth(), own.getHeight(), ""); this.own = own; }
        @Override public void drawButton(Minecraft mc, int x, int y, float part) { own.render(new GuiGraphics(), x, y, part); }
    }
    @SubscribeEvent public void opened(GuiScreenEvent.InitGuiEvent.Post e) {
        GuiScreen screen = e.getGui();
        ClientReg.OPENED.forEach(o -> o.accept(screen, button -> e.getButtonList().add(new Added(button))));
    }
    @SubscribeEvent public void pressed(GuiScreenEvent.ActionPerformedEvent.Pre e) {
        if (!(e.getButton() instanceof Added added)) return;
        added.playPressSound(Minecraft.getMinecraft().getSoundHandler());
        added.own.onClick(added.x, added.y);
        e.setCanceled(true);
    }
}
