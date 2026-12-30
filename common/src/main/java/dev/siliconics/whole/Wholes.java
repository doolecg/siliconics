package dev.siliconics.whole;

import com.mojang.serialization.Codec;
import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.MenuType;
import dev.siliconics.quantum.Quantum;
import net.minecraft.item.Item;

/** The Quantum Tunnel and the reactor: structures that players build block by block and that turn into one large model. */
public final class Wholes {
    private Wholes() {}

    public static final Config.Option<Integer>
            TUNNEL_QUBITS = Config.number("tunnel.qubits", 16, 0, 1_000_000, "Qubits that a Quantum Tunnel holds for each Receiver."),
            TUNNEL_FE = Config.number("tunnel.fePerTick", 200, 0, 1_000_000, "FE each end of a Quantum Tunnel uses each tick while it is linked.");
    public static final Config.Option<Double> TUNNEL_GB = Config.number("tunnel.gb", 1_000.0, 0.001, 1_000_000, "Speed in Gb between the networks at the two ends of a Quantum Tunnel.");
    public static final Config.Option<Boolean> TUNNEL_LOADS = Config.flag("tunnel.keepLoaded", true, "Whether both ends of a Quantum Tunnel, and the quantum computer that runs it, keep their own chunk and the 8 around it loaded.");
    public static final Config.Option<Long>
            REACTOR_FE = Config.number("reactor.fePerTick", 20_000L, 1, 1_000_000_000L, "Most FE a reactor makes each tick. It only makes what is drawn from it."),
            CELL_FE = Config.number("reactor.cellFe", 1_440_000_000L, 1, 1_000_000_000_000_000L, "FE a reactor cell gives before it is spent.");

    /** A piece of a model does not fill its block, so the blocks these are made of hide nothing and leave no dark corners. */
    private static BlockProperties piece() { return MachineBlock.steel().noOcclusion(); }

    public static final Reg.Entry<FrameBlock> TUNNEL_FRAME = Reg.block("tunnel_frame", FrameBlock.Tunnel::new, Wholes::piece);
    public static final Reg.Entry<CoreBlock>
            BROADCASTER = Reg.block("tunnel_broadcaster", p -> new CoreBlock(p, Structure.TUNNEL, () -> Wholes.BROADCASTER_TYPE.get()), Wholes::piece),
            RECEIVER = Reg.block("tunnel_receiver", p -> new CoreBlock(p, Structure.TUNNEL, () -> Wholes.RECEIVER_TYPE.get()), Wholes::piece);
    public static final Reg.Entry<FrameBlock> REACTOR_FRAME = Reg.block("reactor_frame", FrameBlock.Reactor::new, Wholes::piece);
    public static final Reg.Entry<CoreBlock> REACTOR_CORE = Reg.block("reactor_core", p -> new CoreBlock(p, Structure.REACTOR, () -> Wholes.REACTOR_TYPE.get()), Wholes::piece);

    /** FE that a cell has given. */
    public static final Reg.Entry<DataComponentType<Long>> CELL_USED = Reg.component("cell_used", Codec.LONG, ByteBufCodecs.VAR_LONG);
    public static final Reg.Entry<CellItem> CELL = Reg.item("reactor_cell", CellItem::new);
    public static final Reg.Entry<Item> SPENT_CELL = Reg.item("spent_reactor_cell", p -> new dev.siliconics.mc.BaseItem(p.stacksTo(16)));

    // The game wants a class of its own for every kind of block entity.
    public static final Reg.Entry<BlockEntityType<TunnelEnd>>
            BROADCASTER_TYPE = Reg.entity("tunnel_broadcaster", TunnelEnd.Broadcaster::new, BROADCASTER),
            RECEIVER_TYPE = Reg.entity("tunnel_receiver", TunnelEnd.Receiver::new, RECEIVER);
    public static final Reg.Entry<BlockEntityType<ReactorEntity>> REACTOR_TYPE = Reg.entity("reactor_core", ReactorEntity::new, REACTOR_CORE);
    /** What keeps the state of frames, casing and panes. */
    public static final Reg.Entry<BlockEntityType<PieceEntity>> PIECE = Reg.entity("piece", (pos, state) -> new PieceEntity(pos), TUNNEL_FRAME, REACTOR_FRAME, Quantum.CASING, Quantum.GLASS);

    public static final Reg.Entry<MenuType<TunnelMenu>> TUNNEL_MENU = Reg.menu("quantum_tunnel", TunnelMenu::new);
    public static final Reg.Entry<MenuType<ReactorMenu>> REACTOR_MENU = Reg.menu("reactor", ReactorMenu::new);

    public static void register() {}
}
