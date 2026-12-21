package dev.siliconics.computer;

import dev.siliconics.automation.Crontab;
import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Remote;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** The jobs of a computer: the script of each, what they did last, and the hosts they can name. */
public final class CrontabMenu extends SyncedMenu {
    public static final int WRITE = 0, RUN = 1, BOARD = 2;
    /** How many entries of the log and how many hosts the screen shows. */
    public static final int LOG = 3, HOSTS = 16;

    public record Job(String text, Crontab.State state, long next) {}

    private final @Nullable Computer computer;

    public String name = "";
    public boolean running;
    /** The tick of the world's clock. */
    public long clock;
    public List<Job> jobs = List.of();
    public List<Crontab.Entry> log = List.of();
    public List<String> hosts = List.of();

    public CrontabMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) { this(id, inventory, (Computer) null); }
    public CrontabMenu(int id, Inventory inventory, @Nullable Computer computer) {
        super(Hardware.CRONTAB_MENU.get(), id, inventory);
        this.computer = computer;
    }

    private boolean allows(Right right) { return player instanceof ServerPlayer p && computer.networks().allows(p, computer.id(), right); }
    @Override public boolean stillValid(Player player) { return computer == null || Remote.stillValid(player, computer) && allows(Right.VIEW); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Crontab tasks = computer.tasks();
        buf.writeUtf(computer.name().getString());
        buf.writeBoolean(computer.on());
        buf.writeLong(tasks.clock());
        for (int i = 0; i < Crontab.JOBS; i++) {
            buf.writeUtf(tasks.text(i), Crontab.LENGTH);
            buf.writeByte(tasks.state(i).ordinal());
            buf.writeLong(tasks.next(i));
        }
        List<Crontab.Entry> all = tasks.log(), last = all.subList(Math.max(0, all.size() - LOG), all.size());
        buf.writeVarInt(last.size());
        for (Crontab.Entry e : last) {
            buf.writeLong(e.time());
            buf.writeByte(e.job());
            buf.writeBoolean(e.bad());
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, e.text());
        }
        List<String> names = tasks.hosts().stream().limit(HOSTS).toList();
        buf.writeVarInt(names.size());
        names.forEach(buf::writeUtf);
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        name = buf.readUtf();
        running = buf.readBoolean();
        clock = buf.readLong();
        List<Job> read = new ArrayList<>();
        for (int i = 0; i < Crontab.JOBS; i++) read.add(new Job(buf.readUtf(Crontab.LENGTH), Crontab.State.values()[buf.readByte()], buf.readLong()));
        jobs = read;
        List<Crontab.Entry> said = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) said.add(new Crontab.Entry(buf.readLong(), buf.readByte(), buf.readBoolean(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf)));
        log = said;
        List<String> names = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) names.add(buf.readUtf());
        hosts = names;
    }

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (action == BOARD) {
            Remote.turn(player, () -> computer.board(player));
            return;
        }
        int job = buf.readVarInt();
        if (job < 0 || job >= Crontab.JOBS || !allows(Right.MANAGE)) return;
        switch (action) {
            case WRITE -> computer.tasks().write(job, buf.readUtf(Crontab.LENGTH));
            case RUN -> computer.tasks().run(job);
            default -> { return; }
        }
        syncSoon();
    }
}
