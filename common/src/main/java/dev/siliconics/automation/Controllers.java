package dev.siliconics.automation;

import dev.siliconics.Siliconics;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** Which blocks a storage controller of another mod leads to. Asked by name, so that the mod builds and runs without those mods. */
final class Controllers {
    private Controllers() {}

    private interface Question { List<BlockPos> ask(ServerLevel level, Object block) throws ReflectiveOperationException; }

    private static final Question NOTHING = (level, block) -> List.of();
    /** What to ask each class of block entity. Looked for once. */
    private static final ClassValue<Question> QUESTIONS = new ClassValue<>() {
        @Override protected Question computeValue(Class<?> type) {
            try {
                return question(type);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                failed(e);
                return NOTHING;
            }
        }
    };
    private static boolean logged;

    /** Nothing for a block that is no controller, not loaded, or of a mod that has changed since. */
    static List<BlockPos> leads(ServerLevel level, BlockPos pos) {
        Object block = level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
        if (block == null) return List.of();
        try {
            return QUESTIONS.get(block.getClass()).ask(level, block);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed(e);
            return List.of();
        }
    }

    private static Question question(Class<?> type) throws ReflectiveOperationException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            switch (c.getName()) {
                // Sophisticated Storage, and other mods on its core.
                case "net.p3pp3rf1y.sophisticatedcore.controller.ControllerBlockEntityBase" -> {
                    var positions = c.getMethod("getStoragePositions");
                    return (level, block) -> blocks(level, (List<?>) positions.invoke(block));
                }
                case "com.buuz135.functionalstorage.block.tile.StorageControllerTile" -> {
                    var drawers = c.getMethod("getConnectedDrawers");
                    var positions = drawers.getReturnType().getMethod("getConnectedDrawers");
                    return (level, block) -> blocks(level, (List<?>) positions.invoke(drawers.invoke(block)));
                }
                // An extension gives what its controller gives.
                case "com.buuz135.functionalstorage.block.tile.StorageControllerExtensionTile" -> {
                    var controller = c.getMethod("getControllerPos");
                    return (level, block) -> controller.invoke(block) instanceof BlockPos at ? leads(level, at) : List.of();
                }
                default -> {}
            }
        }
        return NOTHING;
    }

    private static List<BlockPos> blocks(ServerLevel level, List<?> listed) {
        List<BlockPos> out = new ArrayList<>();
        for (Object one : listed) {
            BlockPos at = one instanceof BlockPos p ? p : BlockPos.of((Long) one);
            out.add(at);
            // A controller may list only one half of a double chest, and a card may be on the other.
            BlockState state = level.isLoaded(at) ? level.getBlockState(at) : null;
            if (state != null && state.hasProperty(ChestBlock.TYPE) && state.hasProperty(ChestBlock.FACING) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                out.add(at.relative(ChestBlock.getConnectedDirection(state)));
            }
        }
        return out;
    }

    private static void failed(Throwable e) {
        if (logged) return;
        logged = true;
        Siliconics.LOG.warn("Could not ask a storage controller which blocks it leads to, so a card on one of them counts by itself", e);
    }
}
