package dev.siliconics.voxelyn.client;

import dev.siliconics.Packets;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.block.BoxSource;
import dev.siliconics.cable.Cables;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.KeyBinds;
import dev.siliconics.client.SiliconicsClient;
import dev.siliconics.client.terminal.RecipeViewer;
import dev.siliconics.client.ui.FitsPicture;
import dev.siliconics.making.LithographyRecipe;
import dev.siliconics.making.Making;
import dev.siliconics.menu.Fits;
import dev.siliconics.nas.NasFeature;
import dev.siliconics.nas.RecoveryRecipe;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.voxelyn.api.client.ClientContext;
import net.voxelyn.api.client.ClientEvents;
import net.voxelyn.api.client.ClientModInitializer;
import net.voxelyn.api.client.hud.GuiPictures;
import net.voxelyn.api.client.hud.HudPlacement;
import net.voxelyn.api.client.model.BlockModels;
import net.voxelyn.api.client.network.RecipesSyncedEvent;
import net.voxelyn.api.client.screen.ScreenEvents;
import net.voxelyn.api.client.tooltip.TooltipEvents;

public final class SiliconicsVoxelynClient implements ClientModInitializer {
    /** More kinds of tint than any block of the game has. */
    private static final int TINTS = 8;

    @Override public void onInitializeClient(ClientContext ctx) {
        if (Util.getPlatform() == Util.OS.WINDOWS) DeepStacks.grow();
        SiliconicsClient.init();
        ClientReg.submitPicture = (graphics, make) -> GuiPictures.add(graphics, make.apply(GuiPictures.scissor(graphics)));
        ClientReg.modelParts = BlockModels::collectParts;
        register(ctx);

        var events = ctx.events();
        events.listen(ClientEvents.TickEnd.class, e -> ClientReg.TICK.forEach(Runnable::run));
        events.listen(ScreenEvents.KeyPress.class, e -> { if (e.screen() instanceof KeyBinds.Shortcuts screen && screen.shortcut(e.key())) e.cancelWithLetter(); });
        events.listen(ScreenEvents.MouseClick.class, e -> { if (e.screen() instanceof KeyBinds.Shortcuts screen && screen.shortcut(e.click())) e.cancel(); });
        events.listen(ClientEvents.ScreenInit.class, e -> ClientReg.OPENED.forEach(o -> o.accept(e.screen(), e.widgetAdder())));
        events.listen(TooltipEvents.Item.class, e -> {
            // Without a player the game is only building its search index, where these lines do not belong.
            if (e.player() != null) ClientReg.TOOLTIPS.forEach(t -> t.accept(e.stack(), e.lines()));
        });
        events.listen(RecipesSyncedEvent.class, e -> {
            LithographyRecipe.received(ctx.recipes().byType(Making.RECIPE_TYPE.get()));
            RecoveryRecipe.received(ctx.recipes().byType(NasFeature.RECOVERY.get()));
            // JEI is told of its recipes before this, so it has asked for ours already.
            if (RecipeViewer.Slot.current != null) RecipeViewer.Slot.current.recipesArrived();
        });
        ctx.tooltipComponent(Fits.class, FitsPicture::new);
        ctx.hud().add(Siliconics.id("hud"), HudPlacement.top(), (g, frame) -> {
            if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>)) ClientReg.HUD.forEach(h -> h.accept(g));
        });
        // With a chest or machine open it is drawn after the screen, which would darken it.
        events.listen(ScreenEvents.AfterRender.class, e -> { if (e.screen() instanceof AbstractContainerScreen<?>) ClientReg.HUD.forEach(h -> h.accept(e.graphics())); });
        ctx.network().receivePlay(Packets.ToClient.TYPE, (message, context) -> Packets.receive(message, context.minecraft().player.registryAccess()));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void register(ClientContext ctx) {
        ClientReg.KEYS.forEach(ctx::keyMapping);
        ClientReg.screens().forEach((id, screen) -> ctx.menuScreen((Supplier) entry(Registries.MENU.identifier(), id), (net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor) screen));
        ClientReg.renderers().forEach((id, renderer) -> ctx.blockEntityRenderer((Supplier) entry(Registries.BLOCK_ENTITY_TYPE.identifier(), id), (net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider) renderer));
        ClientReg.pictures().forEach(p -> picture(ctx, p));
        ctx.models().blockStateModelType(Siliconics.id("boxes"), BoxStateModel.Unbaked.CODEC);
        ctx.models().blockStateModelType(Siliconics.id("connected"), ConnectedModel.Unbaked.CODEC);
        ctx.models().blockStateModelType(Siliconics.id("power_bank"), BankModel.Unbaked.CODEC);
        ctx.models().blockStateModelType(Siliconics.id("mesh"), MeshModel.CODEC);
        ClientReg.shades = MeshModel.greys();
        for (String name : MeshModel.BLOCKS) ctx.blockTint(MeshModel.tints(), (Supplier<Block>) entry(Registries.BLOCK.identifier(), Siliconics.id(name)));
        for (Reg.Entry<?> e : Reg.entries()) if (e.registry.equals(Registries.BLOCK)) ctx.models().blockModelWrapper((Supplier<Block>) e, (state, model) -> model instanceof net.voxelyn.api.client.model.DynamicBlockModel ? model : Lamps.in(model));
        List<BlockTintSource> tints = new ArrayList<>();
        for (int i = 0; i < TINTS; i++) tints.add(new CoverTint(i));
        ctx.blockTint(tints, Cables.BLOCK);
    }
    private static Object entry(Identifier registry, Identifier id) {
        return Reg.entries().stream().filter(e -> e.registry.identifier().equals(registry) && e.id.equals(id)).findFirst().orElseThrow();
    }
    private static <T extends PictureInPictureRenderState> void picture(ClientContext ctx, ClientReg.Picture<T> picture) { ctx.pictureInPicture(picture.state(), picture.renderer()); }

    /** A covered cable takes the colours of the block it looks like, such as the green of leaves. */
    private record CoverTint(int index) implements BlockTintSource {
        @Override public int color(BlockState state) { return -1; }
        @Override public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
            if (!(level.getBlockEntity(pos) instanceof BoxSource s) || !(s.cover() instanceof BlockState cover)) return -1;
            List<BlockTintSource> sources = Minecraft.getInstance().getBlockColors().getTintSources(cover);
            return index < sources.size() ? sources.get(index).colorInWorld(cover, CoverView.at(level, pos, cover), pos) : -1;
        }
    }
}
