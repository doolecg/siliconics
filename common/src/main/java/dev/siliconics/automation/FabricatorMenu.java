package dev.siliconics.automation;

import net.minecraft.world.phys.Vec3;
import dev.siliconics.core.Maths;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.Plan;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.security.Right;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.sound.Sounds;
import dev.siliconics.network.Network;
import dev.siliconics.terminal.TerminalWire;
import dev.siliconics.terminal.Terminals;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** What a fabricator makes now, its speed modules, and the stick it can make an order from. */
public final class FabricatorMenu extends SyncedMenu {
    public static final int AMOUNT = 0, START = 1, STOP = 2;
    public static final int WIDTH = 218, SCREEN = 104, STICK_Y = Layout.TOP + SCREEN + Layout.GAP, PLAYER_Y = Layout.playerY(STICK_Y + Layout.SLOT);
    private static final int MOST_MISSING = 9;

    public enum State { NO_NETWORK, NO_COMPUTER, IDLE, WORKING }
    /** What became of the last press on Start. */
    public enum Order { NONE, PLANNING, MISSING, CHANGED, FAILED, RUNNING }

    /** What is on the bed. {@code progress} is that of this batch, and the last two count the crafts of the whole order. */
    public record Current(List<ResAmount> takes, ResAmount makes, long runs, float progress, int ticks, ResAmount order, long done, long total) {}

    private final @Nullable Fabricator fabricator;
    private @Nullable CompletableFuture<Plan> pending;

    public State state = State.IDLE;
    public Order order = Order.NONE;
    public @Nullable Current current;
    public List<ResAmount> missing = List.of();
    /** Kinds of things that are missing, of which {@link #missing} holds the first few. */
    public int missingKinds, oldSticks;
    public long amount = 1;
    public boolean mayCraft;

    public FabricatorMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(1), null);
        extra.readBlockPos();
    }
    public FabricatorMenu(int id, Inventory inventory, Fabricator fabricator) { this(id, inventory, fabricator.stick(), fabricator); }

    private FabricatorMenu(int id, Inventory inventory, SimpleContainer stick, @Nullable Fabricator fabricator) {
        super(Automation.FABRICATOR_MENU.get(), id, inventory);
        this.fabricator = fabricator;
        addSlot(new Slot(stick, 0, Layout.MARGIN + 1, STICK_Y + 1) {
            @Override public boolean mayPlace(ItemStack stack) { return may(Right.CRAFT) && Fabricator.isOwn(stack); }
            @Override public boolean mayPickup(Player who) { return may(Right.CRAFT); }
            @Override public int getMaxStackSize() { return 1; }
            @Override public void setChanged() { super.setChanged(); forget(); }
        });
        upgradeSlots(fabricator, WIDTH, false);
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y);
    }

    private boolean may(Right right) { return fabricator == null || player instanceof ServerPlayer p && fabricator.allows(p, right); }
    private @Nullable Network network() { return fabricator.device().network(); }

    @Override public boolean stillValid(Player player) {
        return fabricator == null || !fabricator.isRemoved() && may(Right.VIEW) && player.distanceToSqr(Vec3.atCenterOf(fabricator.getBlockPos())) <= 64;
    }

    // ------------------------------------------------------------------ the order from its own stick
    /** The unfinished order that was started here, or null. */
    private @Nullable Job running() {
        Network n = network();
        if (n != null) for (Job j : n.jobs().jobs()) if (j.home() == fabricator.device().id() && !j.isCancelled()) return j;
        return null;
    }

    private void forget() {
        if (pending != null) pending.cancel(false);
        pending = null;
        order = Order.NONE;
        missing = List.of();
        missingKinds = 0;
    }

    private void start() {
        Network n = network();
        Recipe own = fabricator.own();
        if (n == null || own == null || running() != null || !n.networks.craft().mayPlan(player)) return;
        forget();
        order = Order.PLANNING;
        pending = n.networks.craft().plan(n, own.result().key(), fabricator.amount(), own);
        finish();
    }

    private void finish() {
        if (pending == null || !pending.isDone()) return;
        boolean failed = pending.isCompletedExceptionally() || pending.isCancelled();
        Plan plan = failed ? null : pending.join();
        pending = null;
        Network n = network();
        ServerPlayer by = (ServerPlayer) player;
        if (failed || n == null || plan.gaveUp()) {
            order = Order.FAILED;
            Sounds.tell(by, Sounds.BOOP);
            return;
        }
        if (!plan.canStart()) {
            order = Order.MISSING;
            missingKinds = plan.missing().size();
            missing = plan.missing().entrySet().stream().limit(MOST_MISSING).map(e -> new ResAmount(e.getKey(), e.getValue())).toList();
            Sounds.tell(by, Sounds.BOOP);
            return;
        }
        // Somebody else's order may have started here while this one was being worked out, or the right to craft been taken away.
        if (running() != null || !may(Right.CRAFT)) {
            order = Order.NONE;
            return;
        }
        Job job = n.networks.craft().start(n, plan, fabricator.device().id());
        if (job != null) {
            job.home(fabricator.device().id());
            n.networks.craft().ordered(job, by, fabricator.device().level(), fabricator.device().pos());
        }
        Sounds.tell(by, job == null ? Sounds.BOOP : Sounds.BEEP);
        order = job == null ? Order.CHANGED : Order.NONE;
    }

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (!may(Right.CRAFT)) {
            if (action == START) Sounds.tell(player, Sounds.BOOP);
            return;
        }
        switch (action) {
            case AMOUNT -> {
                long to = Maths.clamp(buf.readVarLong(), 1, Terminals.MAX_CRAFT.get());
                if (to != fabricator.amount()) forget();
                fabricator.amount(to);
            }
            case START -> start();
            case STOP -> { if ((Object) running() instanceof Job j) network().networks.craft().cancel(network(), j); }
            default -> {}
        }
        syncSoon();
    }

    // ------------------------------------------------------------------ what the screen shows
    @Override public void broadcastChanges() {
        if (fabricator != null) finish();
        super.broadcastChanges();
    }

    private @Nullable Current look() {
        Job job = fabricator.job();
        Job.Batch b = fabricator.batch();
        if (job == null || b == null) return null;
        List<ResAmount> takes = new ArrayList<>();
        for (Ingredient in : b.recipe().inputs()) if (takes.size() < 9) takes.add(new ResAmount(in.options().get(0), in.count()));
        long total = job.totalRuns();
        return new Current(takes, b.recipe().result(), b.runs(), (float) b.progress(), fabricator.ticks(), job.want(), Math.min(total, (long) Math.floor(job.progress() * total + 1e-6)), total);
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Network n = network();
        Current now = look();
        buf.writeEnum(n == null ? State.NO_NETWORK : !n.hasComputer() ? State.NO_COMPUTER : now == null ? State.IDLE : State.WORKING);
        buf.writeEnum(running() != null ? Order.RUNNING : order);
        buf.writeVarInt(missingKinds);
        write(buf, missing);
        buf.writeVarInt(fabricator.oldSticks());
        buf.writeVarLong(fabricator.amount());
        buf.writeBoolean(may(Right.CRAFT));
        buf.writeBoolean(now != null);
        if (now == null) return;
        write(buf, now.takes);
        write(buf, now.makes);
        buf.writeVarLong(now.runs);
        buf.writeFloat(now.progress);
        buf.writeVarInt(now.ticks);
        write(buf, now.order);
        buf.writeVarLong(now.done);
        buf.writeVarLong(now.total);
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        state = buf.readEnum(State.class);
        order = buf.readEnum(Order.class);
        missingKinds = buf.readVarInt();
        missing = readAll(buf);
        oldSticks = buf.readVarInt();
        amount = buf.readVarLong();
        mayCraft = buf.readBoolean();
        current = buf.readBoolean() ? new Current(readAll(buf), read1(buf), buf.readVarLong(), buf.readFloat(), buf.readVarInt(), read1(buf), buf.readVarLong(), buf.readVarLong()) : null;
    }

    private static void write(RegistryFriendlyByteBuf buf, ResAmount a) {
        TerminalWire.writeKey(buf, a.key());
        buf.writeVarLong(a.amount());
    }
    private static ResAmount read1(RegistryFriendlyByteBuf buf) {
        ResKey key = TerminalWire.readKey(buf);
        return new ResAmount(key, buf.readVarLong());
    }
    private static void write(RegistryFriendlyByteBuf buf, List<ResAmount> all) {
        buf.writeVarInt(all.size());
        for (ResAmount a : all) write(buf, a);
    }
    private static List<ResAmount> readAll(RegistryFriendlyByteBuf buf) {
        List<ResAmount> out = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) out.add(read1(buf));
        return out;
    }
}
