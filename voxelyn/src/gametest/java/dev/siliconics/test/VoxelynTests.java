package dev.siliconics.test;

import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.voxelyn.api.gametest.GameTestInitializer;
import net.voxelyn.api.gametest.GameTests;

/** Hands the shared tests and those of this loader to Voxelyn. */
public final class VoxelynTests implements GameTestInitializer {
    private static boolean fabricApi() {
        try {
            Class.forName("net.fabricmc.fabric.api.transfer.v1.item.ItemStorage", false, VoxelynTests.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    @Override public void registerTests(GameTests tests) {
        SharedGameTests.register();
        if (System.getProperty("siliconicsSoakMinutes") == null) {
            LoaderCardsTests.register(tests.context());
            TransferTests.register();
            PermissionTests.register();
            if (fabricApi()) FabricTests.register();
        }
        Map<Identifier, Consumer<GameTestHelper>> bodies = new HashMap<>();
        for (Reg.Entry<?> e : Reg.entries()) if (e.registry.equals(Registries.TEST_FUNCTION)) bodies.put(e.id, (Consumer<GameTestHelper>) e.create());
        for (SharedGameTests.Test t : SharedGameTests.all()) {
            tests.test(t.id().getPath(), o -> o.structure(t.structure()).maxTicks(t.ticks()).environment(Siliconics.id(t.alone() ? "alone" : "default")), bodies.get(t.id()));
        }
    }
}
