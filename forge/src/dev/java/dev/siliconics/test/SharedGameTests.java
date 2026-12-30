package dev.siliconics.test;

import dev.siliconics.Siliconics;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraftforge.fml.common.Loader;
import net.minecraft.network.NetworkManager;
import net.minecraft.util.ResourceLocation;

/** Game tests run by every loader. Each feature has its own class of tests and adds them here. */
public final class SharedGameTests {
    /** A test has this many blocks to itself, air over a floor of stone. */
    public static final int WIDTH = 32, HEIGHT = 16;

    /** @param alone whether it runs with no other test beside it, because it changes what all of them share */
    public record Test(ResourceLocation id, Consumer<GameTestHelper> function, int ticks, boolean alone) {}

    private static final List<Test> ALL = new ArrayList<>();

    private SharedGameTests() {}

    public static List<Test> all() { return ALL; }

    public static void register() {
        // By itself, so that other tests do not disturb its figures: gradlew :forge:runServer -Pbenchmark
        if (Boolean.getBoolean("siliconics.benchmark")) {
            HardeningTests.benchmark();
            return;
        }
        PlatformTests.register();
        CableTests.register();
        NetworkTests.register();
        MakingTests.register();
        FarTests.register();
        NasTests.register();
        SecurityTests.register();
        GearTests.register();
        WorldTests.register();
        MovedTests.register();
        QuantumTests.register();
        WholeTests.register();
        TerminalTests.register();
        CardsTests.register();
        FilterTests.register();
        WallTests.register();
        FabricatorTests.register();
        TrayDropTests.register();
        TasksTests.register();
        OsDriveTests.register();
        CommsTests.register();
        GuideTests.register();
        HardeningTests.register();
        SaveTests.register();
        RackTests.register();
        WifiTests.register();
        PolishTests.register();
        PracticeTests.register();
        StationsTests.register();
        EnergyTests.register();
        BankTests.register();
        TankTests.register();
        PocketTests.register();
        LendingTests.register();
        PadTests.register();
        SensorTests.register();
        ApiTests.register();
        AccessMoverTests.register();
        LoaderCardsTests.register();
        LoaderWifiTests.register();
        if (Loader.isModLoaded("appliedenergistics2")) Ae2Tests.register();
        if (Loader.isModLoaded("refinedstorage")) RefinedStorageTests.register();
        if (Loader.isModLoaded("computercraft")) ComputerCraftTests.register();
        if (Loader.isModLoaded("mekanism")) MekanismTests.register();
    }

    public static void add(String name, int ticks, Consumer<GameTestHelper> test) { add(name, ticks, test, false); }
    /** A test that changes settings or limits of the whole mod. It gets a batch to itself. */
    public static void alone(String name, int ticks, Consumer<GameTestHelper> test) { add(name, ticks, test, true); }

    private static void add(String name, int ticks, Consumer<GameTestHelper> test, boolean alone) {
        String path = name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT);
        ALL.add(new Test(Siliconics.id(path), test, ticks, alone));
    }
}
