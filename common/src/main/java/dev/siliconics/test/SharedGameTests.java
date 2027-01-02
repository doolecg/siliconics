package dev.siliconics.test;

import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** Game tests run by every loader. Each feature has its own class of tests and adds them here. */
public final class SharedGameTests {
    /** 32 x 16 x 32 blocks of air over a stone floor. */
    public static final String PLATFORM = "platform";

    /** @param environment tests of one environment run side by side: {@code default}, {@code alone} or {@code quiet} */
    public record Test(Identifier id, ResourceKey<Consumer<GameTestHelper>> function, String structure, int ticks, String environment) {}

    private static final List<Test> ALL = new ArrayList<>();

    private SharedGameTests() {}

    public static List<Test> all() { return ALL; }

    /** Set by the loader, so that a mock player of a test takes the mod's messages as a player's game would. */
    public static Consumer<net.minecraft.network.Connection> mockConnection = c -> {};

    public static void register() {
        // By itself, so that other tests do not disturb its figures: gradlew :neoforge:runGameTestServer -Pbenchmark
        String soak = System.getProperty("siliconicsSoakMinutes");
        if (soak != null) {
            SoakTest.register(soak);
            return;
        }
        String bases = System.getProperty("siliconicsBases");
        if (bases != null) {
            BasesTest.register(bases);
            return;
        }
        String windows = System.getProperty("siliconicsWindows");
        if (windows != null) {
            WindowsTest.register(windows);
            return;
        }
        String team = System.getProperty("siliconicsTeam");
        if (team != null) {
            TeamTest.register(team);
            return;
        }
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
        StorageInterfaceTests.register();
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
        LooksTests.register();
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
        PlayTests.register();
    }

    public static void add(String name, int ticks, Consumer<GameTestHelper> test) { add(name, ticks, test, "default"); }
    /** A test that changes settings or limits of the whole mod. It gets a batch to itself. */
    public static void alone(String name, int ticks, Consumer<GameTestHelper> test) { add(name, ticks, test, "alone"); }
    /** A test that counts what any other test can set off, even one of those that are alone. Keep it the only one. */
    public static void quiet(String name, int ticks, Consumer<GameTestHelper> test) { add(name, ticks, test, "quiet"); }

    private static void add(String name, int ticks, Consumer<GameTestHelper> test, String environment) {
        String path = name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT);
        Reg.add(Registries.TEST_FUNCTION, path, () -> test);
        ALL.add(new Test(Siliconics.id(path), ResourceKey.create(Registries.TEST_FUNCTION, Siliconics.id(path)), PLATFORM, ticks, environment));
    }
}
