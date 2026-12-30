package dev.siliconics.test;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.CableType;
import dev.siliconics.core.whole.Plan;
import dev.siliconics.far.Bridges;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.VoxelShape;
import dev.siliconics.network.NetDevice;
import dev.siliconics.quantum.Quantum;
import dev.siliconics.quantum.QuantumPort;
import dev.siliconics.quantum.ShellBlocks;
import dev.siliconics.sound.Sounds;
import dev.siliconics.whole.CellItem;
import dev.siliconics.whole.CoreEntity;
import dev.siliconics.whole.FrameBlock;
import dev.siliconics.whole.Glow;
import dev.siliconics.whole.ReactorEntity;
import dev.siliconics.whole.Structure;
import dev.siliconics.whole.TunnelEnd;
import dev.siliconics.whole.Tunnels;
import dev.siliconics.whole.Wholes;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** Large structures: they turn into one model when they are whole, and back into their blocks when they are not. */
final class WholeTests {
    private WholeTests() {}

    /** Longer than the pause between two looks at a structure that is not whole. */
    private static final int LOOK = 25;

    static void register() {
        for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) {
            SharedGameTests.add("tunnelForms_" + facing.getName(), 200, h -> forms(h, Structure.TUNNEL, facing == EnumFacing.EAST ? "tunnel_receiver" : "tunnel_broadcaster", facing));
            SharedGameTests.add("reactorForms_" + facing.getName(), 200, h -> forms(h, Structure.REACTOR, "reactor_core", facing));
        }
        SharedGameTests.add("structureSaysWhatIsWrong", 200, WholeTests::saysWhatIsWrong);
        SharedGameTests.add("structuresShareNoBlock", 200, WholeTests::shareNoBlock);
        SharedGameTests.add("portGoesInAnyHousing", 400, WholeTests::portGoesInAnyHousing);
        SharedGameTests.add("copiedPieceIsPlain", 40, WholeTests::copiedPieceIsPlain);
        SharedGameTests.add("brokenCoreClearsStructure", 200, WholeTests::brokenCoreClears);
        SharedGameTests.add("tunnelOpensAndCarries", 600, WholeTests::tunnelOpensAndCarries);
        SharedGameTests.add("tunnelWarnsWithoutQubits", 300, WholeTests::tunnelWarnsWithoutQubits);
        SharedGameTests.add("strangerCannotLinkTunnel", 100, WholeTests::strangerCannotLinkTunnel);
        SharedGameTests.add("reactorWearsItsCell", 200, WholeTests::reactorWearsItsCell);
        SharedGameTests.add("reactorFeedsCable", 200, WholeTests::reactorFeedsCable);
    }

    private static CoreEntity build(Bench b, Structure s, String core, BlockPos at, EnumFacing facing) {
        for (Plan.Place p : s.plan.places()) {
            BlockPos pos = Structure.at(at, facing, p.at());
            if (pos.equals(port(s, at, facing))) b.machine("quantum_port", pos, EnumFacing.NORTH);
            else if (p.part() != 0 || p.kind() == Plan.Kind.GLASS) b.h.setBlock(pos, s.block(p.kind()));
        }
        return (CoreEntity) b.machine(core, at, facing);
    }

    private static void forms(GameTestHelper h, Structure s, String core, EnumFacing facing) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(16, 5, 16);
        CoreEntity c = build(b, s, core, at, facing);
        Plan.Place gone = s.plan.frame(2);
        h.runAfterDelay(LOOK, () -> {
            b.check(c.whole(), "every block stands but it did not form: " + (c.fault() == null ? "" : c.fault().text().getString()));
            shows(b, s, at, facing, true);
            h.setBlock(Structure.at(at, facing, gone.at()), Blocks.AIR);
            h.runAfterDelay(5, () -> {
                b.check(!c.whole(), "it is whole with a frame missing");
                shows(b, s, at, facing, false);
                h.setBlock(Structure.at(at, facing, gone.at()), s.block(Plan.Kind.FRAME));
                h.runAfterDelay(LOOK, () -> {
                    b.check(c.whole(), "it did not form again");
                    shows(b, s, at, facing, true);
                    h.succeed();
                });
            });
        });
    }

    /** Checks that every block shows its own piece, or none does. */
    private static void shows(Bench b, Structure s, BlockPos core, EnumFacing facing, boolean whole) {
        b.same(b.h.getBlockState(core).getValue(ShellBlocks.FORMED) ? 1 : 0, whole ? 1 : 0, "the core shows its piece");
        for (Plan.Place p : s.plan.places()) {
            BlockPos at = Structure.at(core, facing, p.at());
            IBlockState state = b.h.getBlockState(at);
            if (States.isAir(state)) continue;
            if (States.is(state, Quantum.PORT.get())) {
                b.check(state.getValue(MachineBlock.LIT) == whole, "the light of the port");
                b.check((b.entity(at, QuantumPort.class).whole() != null) == whole, "what the port belongs to");
            } else switch (p.kind()) {
                case FRAME, SOCKET -> {
                    int part = state.getValue(s == Structure.TUNNEL ? FrameBlock.Tunnel.PART : FrameBlock.Reactor.PART);
                    b.same(part, whole ? p.part() : 0, "the piece a frame shows");
                    if (whole) b.check(state.getValue(FrameBlock.FACING) == facing, "a frame shows its piece the wrong way round");
                    if (whole && s == Structure.TUNNEL) b.check(state.getValue(FrameBlock.Tunnel.RECEIVER) == States.is(b.h.getBlockState(core), Wholes.RECEIVER.get()), "a frame has the light of the other end");
                    VoxelShape shape = States.getShape(state, b.h.getLevel(), b.h.absolutePos(at));
                    b.check(!shape.isEmpty() && (whole || States.isShapeFullBlock(shape)), "a frame has the wrong shape");
                }
                case GLASS -> b.same(state.getValue(ShellBlocks.PART), whole ? ShellBlocks.HIDDEN : 0, "the piece a pane shows");
                default -> {}
            }
        }
    }

    private static void saysWhatIsWrong(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(16, 5, 16), hole = Structure.at(at, EnumFacing.SOUTH, Structure.TUNNEL.plan.frame(7).at());
        CoreEntity c = build(b, Structure.TUNNEL, "tunnel_broadcaster", at, EnumFacing.SOUTH);
        h.setBlock(hole, Blocks.STONE);
        h.runAfterDelay(LOOK, () -> {
            b.check(!c.whole() && c.fault() != null && c.fault().at().equals(h.absolutePos(hole)) && c.fault().wanted() == Wholes.TUNNEL_FRAME.get(), "it does not name the wrong block");
            c.say(b.player);
            b.told("whole.missing");
            h.setBlock(hole, Wholes.TUNNEL_FRAME.get());
            Plan.Place free = Structure.TUNNEL.plan.places().stream().filter(p -> p.kind() == Plan.Kind.EMPTY).findFirst().orElseThrow();
            BlockPos inside = Structure.at(at, EnumFacing.SOUTH, free.at());
            h.setBlock(inside, Blocks.STONE);
            h.runAfterDelay(LOOK, () -> {
                b.check(!c.whole() && c.fault().why().equals("in_the_way") && c.fault().at().equals(h.absolutePos(inside)), "a block in the opening is not named");
                h.setBlock(inside, Blocks.AIR);
                h.runAfterDelay(LOOK, () -> {
                    b.check(c.whole(), "it did not form once the opening was free");
                    c.say(b.player);
                    b.told("whole.tunnel");
                    h.succeed();
                });
            });
        });
    }

    /** Two rings back to back, with a stand and a core on either side of the one ring. */
    private static void shareNoBlock(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos first = new BlockPos(16, 5, 14), second = new BlockPos(16, 5, 18);
        CoreEntity one = build(b, Structure.TUNNEL, "tunnel_broadcaster", first, EnumFacing.NORTH);
        h.runAfterDelay(LOOK, () -> {
            b.check(one.whole(), "the first did not form");
            // Its ring is the same, and so is its port.
            for (Plan.Place p : Structure.TUNNEL.plan.places()) {
                BlockPos at = Structure.at(second, EnumFacing.SOUTH, p.at());
                if (p.kind() == Plan.Kind.FRAME && States.isAir(h.getBlockState(at))) h.setBlock(at, Wholes.TUNNEL_FRAME.get());
            }
            CoreEntity two = (CoreEntity) b.machine("tunnel_receiver", second, EnumFacing.SOUTH);
            h.runAfterDelay(LOOK, () -> {
                b.check(one.whole() && !two.whole(), "both use one ring");
                b.check(two.fault() != null && !two.fault().why().equals("in_the_way"), "it does not say why");
                shows(b, Structure.TUNNEL, first, EnumFacing.NORTH, true);
                h.succeed();
            });
        });
    }

    /** The port moves from one housing to the next. Without one, or with two, the structure is not whole. */
    private static void portGoesInAnyHousing(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(16, 5, 16);
        CoreEntity c = build(b, Structure.REACTOR, "reactor_core", at, EnumFacing.NORTH);
        java.util.List<BlockPos> spots = Structure.REACTOR.plan.places().stream().filter(p -> p.kind() == Plan.Kind.SOCKET).map(p -> Structure.at(at, EnumFacing.NORTH, p.at())).toList();
        b.same(spots.size(), 8, "housings");
        BlockPos first = spots.getFirst(), last = spots.getLast();
        h.runAfterDelay(LOOK, () -> {
            b.check(c.whole(), "it did not form");
            b.machine("quantum_port", last, EnumFacing.NORTH);
            h.runAfterDelay(LOOK, () -> {
                b.check(!c.whole() && c.fault().wanted() == Wholes.REACTOR_FRAME.get(), "it took two ports");
                h.setBlock(first, Wholes.REACTOR_FRAME.get());
                h.runAfterDelay(LOOK, () -> {
                    b.check(c.whole(), "it did not form with the port elsewhere");
                    shows(b, Structure.REACTOR, at, EnumFacing.NORTH, true);
                    h.setBlock(last, Wholes.REACTOR_FRAME.get());
                    h.runAfterDelay(LOOK, () -> {
                        b.check(!c.whole() && c.fault().wanted() == Quantum.PORT.get(), "it does not ask for the port");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void copiedPieceIsPlain(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(5, 3, 5), pane = new BlockPos(8, 3, 5);
        h.setBlock(at, Wholes.TUNNEL_FRAME.get().getDefaultState().withProperty(FrameBlock.Tunnel.PART, 3));
        h.setBlock(pane, Quantum.GLASS.get().getDefaultState().withProperty(ShellBlocks.PART, ShellBlocks.HIDDEN));
        h.runAfterDelay(2, () -> {
            b.same(h.getBlockState(at).getValue(FrameBlock.Tunnel.PART), 0, "the piece of a frame on its own");
            b.same(h.getBlockState(pane).getValue(ShellBlocks.PART), 0, "the piece of a pane on its own");
            h.succeed();
        });
    }

    private static void brokenCoreClears(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(16, 5, 16);
        CoreEntity c = build(b, Structure.REACTOR, "reactor_core", at, EnumFacing.WEST);
        h.runAfterDelay(LOOK, () -> {
            b.check(c.whole(), "it did not form");
            h.setBlock(at, Blocks.AIR);
            h.runAfterDelay(2, () -> {
                for (Plan.Place p : Structure.REACTOR.plan.places()) {
                    IBlockState state = h.getBlockState(Structure.at(at, EnumFacing.WEST, p.at()));
                    if (States.is(state, Wholes.REACTOR_FRAME.get())) b.same(state.getValue(FrameBlock.Reactor.PART), 0, "the piece a frame still shows");
                    if (p.kind() == Plan.Kind.GLASS) b.same(state.getValue(ShellBlocks.PART), 0, "the piece a pane still shows");
                }
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ what they do
    private static final BlockPos ONE = new BlockPos(16, 5, 13), TWO = new BlockPos(25, 5, 24), BANK = new BlockPos(20, 2, 11);

    private static BlockPos port(Structure s, BlockPos core, EnumFacing facing) {
        return Structure.at(core, facing, s.plan.places().stream().filter(p -> p.kind() == Plan.Kind.SOCKET).findFirst().orElseThrow().at());
    }
    private static void stand(Bench b, BlockPos on) { b.player.setPosition(on.getX() + 0.5, on.getY(), on.getZ() + 0.5); }
    private static String link(Bench b, EntityPlayerMP who, TunnelEnd end, BlockPos other) {
        return Tunnels.link(who, end, GlobalPos.of(Levels.dimension(b.h.getLevel()), b.h.absolutePos(other)));
    }
    /** Two ends, linked, with a full capacitor on the port of the first. */
    private static TunnelEnd[] tunnel(Bench b) {
        TunnelEnd one = (TunnelEnd) build(b, Structure.TUNNEL, "tunnel_broadcaster", ONE, EnumFacing.NORTH), two = (TunnelEnd) build(b, Structure.TUNNEL, "tunnel_receiver", TWO, EnumFacing.SOUTH);
        b.machine("capacitor", BANK, EnumFacing.NORTH);
        b.energy(BANK);
        b.fine(b.cable(CableType.HEAVY, -1, BANK, EnumFacing.SOUTH, port(Structure.TUNNEL, ONE, EnumFacing.NORTH), EnumFacing.NORTH));
        b.fine(link(b, b.player, one, TWO));
        return new TunnelEnd[] {one, two};
    }
    /** Every frame of a structure burns like this. */
    private static void burn(Bench b, Structure s, BlockPos core, EnumFacing facing, Glow glow) {
        b.check(Glow.of(b.h.getBlockState(core)) == glow, "the core burns " + Glow.of(b.h.getBlockState(core)) + " and not " + glow);
        for (Plan.Place p : s.plan.places()) if (p.part() != 0 && !Structure.at(core, facing, p.at()).equals(port(s, core, facing))) {
            Glow now = Glow.of(b.h.getBlockState(Structure.at(core, facing, p.at())));
            b.check(now == glow, "frame " + p.part() + " burns " + now + " and not " + glow);
        }
    }

    private static void tunnelOpensAndCarries(GameTestHelper h) {
        Bench b = new Bench(h);
        var computer = PocketTests.computer(b);
        TunnelEnd[] ends = tunnel(b);
        NetDevice a = b.entity(PocketTests.FAR, QuantumPort.class).device(), c = b.entity(port(Structure.TUNNEL, ONE, EnumFacing.NORTH), QuantumPort.class).device();
        Bridges.join(b.networks(), b.networks().newRunId(), a, c, 100);
        h.runAfterDelay(160, () -> {
            b.check(computer.started(), "the quantum computer did not start");
            for (TunnelEnd e : ends) b.check(e.status() == TunnelEnd.Status.OPEN, "an end says " + e.status());
            NetDevice there = b.entity(port(Structure.TUNNEL, TWO, EnumFacing.SOUTH), QuantumPort.class).device();
            b.check(there.network() != null && there.network() == c.network(), "the two ends are not one network");
            burn(b, Structure.TUNNEL, ONE, EnumFacing.NORTH, Glow.ON);
            burn(b, Structure.TUNNEL, TWO, EnumFacing.SOUTH, Glow.ON);
            // The middle of the ring, two blocks behind the core.
            stand(b, h.absolutePos(ONE.add(1, -1, 2)));
            h.runAfterDelay(10, () -> {
                b.check(Entities.position(b.player).distanceTo(Positions.atCenterOf(h.absolutePos(TWO))) < 8, "the player was not taken to the other end");
                b.check(b.player.posZ > h.absolutePos(TWO).getZ() - 2, "the player came out at the back");
                Tunnels.part(h.getLevel().getMinecraftServer(), ends[0]);
                h.runAfterDelay(60, () -> {
                    b.check(ends[0].status() == TunnelEnd.Status.UNLINKED && ends[1].status() == TunnelEnd.Status.UNLINKED, "an end is still linked");
                    b.check(there.network() != c.network(), "the networks are still one");
                    burn(b, Structure.TUNNEL, ONE, EnumFacing.NORTH, Glow.OFF);
                    h.succeed();
                });
            });
        });
    }

    private static void tunnelWarnsWithoutQubits(GameTestHelper h) {
        Bench b = new Bench(h);
        TunnelEnd[] ends = tunnel(b);
        h.runAfterDelay(120, () -> {
            for (TunnelEnd e : ends) b.check(e.status() == TunnelEnd.Status.NO_QUBITS, "an end says " + e.status());
            burn(b, Structure.TUNNEL, TWO, EnumFacing.SOUTH, Glow.FAULT);
            stand(b, h.absolutePos(ONE.add(1, -1, 2)));
            h.runAfterDelay(10, () -> {
                b.told("tunnel.status.no_qubits");
                b.check(Entities.position(b.player).distanceTo(Positions.atCenterOf(h.absolutePos(ONE))) < 5, "the player went through a closed tunnel");
                h.setBlock(TWO, Blocks.AIR);
                h.runAfterDelay(30, () -> {
                    b.check(ends[0].status() == TunnelEnd.Status.UNLINKED, "it is still linked to an end that is gone");
                    h.succeed();
                });
            });
        });
    }

    private static void strangerCannotLinkTunnel(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        TunnelEnd one = (TunnelEnd) b.machine("tunnel_broadcaster", new BlockPos(5, 3, 5), EnumFacing.NORTH);
        b.machine("tunnel_receiver", new BlockPos(9, 3, 5), EnumFacing.NORTH);
        b.check("siliconics.refused.rewire".equals(link(b, other.player, one, new BlockPos(9, 3, 5))), "a stranger may link the ends of others");
        b.check("siliconics.tunnel.gone".equals(link(b, b.player, one, new BlockPos(5, 3, 9))), "it links to a place without an end");
        b.fine(link(b, b.player, one, new BlockPos(9, 3, 5)));
        h.succeed();
    }

    private static void reactorWearsItsCell(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(16, 5, 16);
        ReactorEntity r = (ReactorEntity) build(b, Structure.REACTOR, "reactor_core", at, EnumFacing.NORTH);
        long all = Wholes.CELL_FE.get(), full = r.energy().capacity();
        java.util.List<Sounds.Cue> heard = new java.util.ArrayList<>();
        java.util.function.Consumer<Sounds.Played> ear = p -> { if (p.pos().equals(h.absolutePos(at))) heard.add(p.cue()); };
        Sounds.HEARD.add(ear);
        h.runAfterDelay(LOOK, () -> {
            QuantumPort port = b.entity(port(Structure.REACTOR, at, EnumFacing.NORTH), QuantumPort.class);
            b.same(port.energyAt(null).stored(), 0, "energy without a cell");
            burn(b, Structure.REACTOR, at, EnumFacing.NORTH, Glow.OFF);
            // Nearly spent: enough to fill what it keeps ready, and half as much again.
            ItemStack cell = Bench.stack("reactor_cell", 1);
            Stacks.set(cell, Wholes.CELL_USED.get(), all - full * 3 / 2);
            b.check(port.itemsAt(null).isItemValidForSlot(ReactorEntity.CELL, cell), "the port takes no cell");
            port.itemsAt(null).setInventorySlotContents(ReactorEntity.CELL, cell);
            h.runAfterDelay(60, () -> {
                b.same(port.energyAt(null).stored(), full, "energy that is ready");
                b.same(CellItem.left(r.getStackInSlot(ReactorEntity.CELL)), full / 2, "what is left of the cell");
                b.check(r.status() == ReactorEntity.Status.LOW, "it says " + r.status());
                burn(b, Structure.REACTOR, at, EnumFacing.NORTH, Glow.LOW);
                b.same(port.energyAt(null).extract(full, true), full, "energy taken out at the port");
                h.runAfterDelay(60, () -> {
                    b.same(port.energyAt(null).stored(), full / 2, "energy from the rest of the cell");
                    b.check(r.getStackInSlot(ReactorEntity.CELL).isEmpty() && Stacks.is(r.getStackInSlot(ReactorEntity.SPENT), Wholes.SPENT_CELL.get()), "the spent cell did not come out");
                    burn(b, Structure.REACTOR, at, EnumFacing.NORTH, Glow.OFF);
                    port.itemsAt(null).setInventorySlotContents(ReactorEntity.CELL, Bench.stack("reactor_cell", 1));
                    h.runAfterDelay(5, () -> {
                        Sounds.HEARD.remove(ear);
                        b.check(heard.equals(java.util.List.of(Sounds.ALERT, Sounds.REACTOR_STOP, Sounds.REACTOR_START)), "heard " + heard.stream().map(Sounds.Cue::name).toList());
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void reactorFeedsCable(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(16, 5, 16), bank = new BlockPos(12, 3, 8);
        ReactorEntity r = (ReactorEntity) build(b, Structure.REACTOR, "reactor_core", at, EnumFacing.NORTH);
        r.setInventorySlotContents(ReactorEntity.CELL, Bench.stack("reactor_cell", 1));
        var store = (dev.siliconics.energy.EnergyStore) b.machine("battery_bank", bank, EnumFacing.NORTH);
        b.fine(b.cable(CableType.HEAVY, -1, bank, EnumFacing.SOUTH, port(Structure.REACTOR, at, EnumFacing.NORTH), EnumFacing.NORTH));
        h.runAfterDelay(100, () -> {
            long given = store.energy().stored();
            b.check(given > 0, "the battery bank got nothing");
            b.same(Wholes.CELL_FE.get() - CellItem.left(r.getStackInSlot(ReactorEntity.CELL)), given + r.energy().stored(), "energy that left the cell");
            h.succeed();
        });
    }
}
