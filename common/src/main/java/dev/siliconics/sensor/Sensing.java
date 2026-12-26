package dev.siliconics.sensor;

import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.Structure;

/** The quantum sensor, which maps ores, open space and ruins under the ground. */
public final class Sensing {
    private Sensing() {}

    public static final Config.Option<Integer>
            MOST_CHUNKS = Config.number("sensor.mostChunks", 8, 0, 16, "Chunks a quantum sensor reaches in every direction at most. 0 turns it off."),
            QUBITS_PER_CHUNK = Config.number("sensor.qubitsPerChunk", 16, 0, 1_000_000, "Qubits a quantum sensor holds for each chunk of its range while it scans."),
            SLICES = Config.number("sensor.slicesPerTick", 1, 1, 64, "Parts of a chunk, 16 blocks high each, that a quantum sensor reads in one tick.");
    public static final Config.Option<Long> CHUNK_FE = Config.number("sensor.fePerChunk", 40_000L, 0, 1_000_000_000_000L, "FE a quantum sensor spends on each chunk it reads.");
    public static final Config.Option<Boolean> OPEN_SPACE = Config.flag("sensor.openSpace", true, "Whether a quantum sensor shows open space, among it rooms that players have dug.");

    static final TagKey<Block> ORES = TagKey.create(Registries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "ores")), NOT_SENSED = TagKey.create(Registries.BLOCK, Siliconics.id("not_sensed"));
    static final TagKey<Structure> SENSED = TagKey.create(Registries.STRUCTURE, Siliconics.id("sensed"));

    public static final MachineBlock.Machine<QuantumSensor> SENSOR = MachineBlock.machine("quantum_sensor", QuantumSensor::new, true, null);
    public static final Reg.Entry<MenuType<SensorMenu>> MENU = Reg.menu("quantum_sensor", SensorMenu::new);

    public static void register() {}
}
