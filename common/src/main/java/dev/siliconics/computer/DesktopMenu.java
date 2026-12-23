package dev.siliconics.computer;

import dev.siliconics.automation.Crontab;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.network.Remote;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The desktop of a computer that runs from an OS drive. One of its programs is open at a time, and only what that one shows is sent. */
public final class DesktopMenu extends PcMenu {
    public enum App { HOME, JOBS, STORAGE, SETTINGS }
    /** What changes the OS drive says which one it means, see {@link #disk}. */
    public static final int OPEN = OWN, WRITE = OWN + 1, RUN = OWN + 2, ERASE = OWN + 3;
    /** How many entries of the log and how many hosts the screen shows. */
    public static final int LOG = 8, HOSTS = 64;

    public record Job(String text, Crontab.State state, long next) {}
    /** A drive in the computer. The OS drive has no use for the figures. */
    public record Fitted(int slot, Component name, Drive.State state, double health, long usedKb, long capacityKb) {}

    /** Server side the program that is open, and client side the one the rest belongs to. */
    public App app = App.HOME;
    /** Jobs. {@link #clock} is the tick of the world's clock. */
    public long clock;
    public List<Job> jobs = List.of();
    public List<Crontab.Entry> log = List.of();
    public List<String> hosts = List.of();
    /** Storage. */
    public List<Fitted> drives = List.of();
    /** Settings: the name given to the computer, the drive in the OS bay, and how many jobs are on it. */
    public String given = "";
    public Component drive = Component.empty();
    public int written;

    public DesktopMenu(int id, Inventory inventory, @Nullable RegistryFriendlyByteBuf extra) { this(id, inventory, (Computer) null); }
    public DesktopMenu(int id, Inventory inventory, @Nullable Computer computer) { super(Hardware.DESKTOP_MENU.get(), id, inventory, computer); }

    @Override public boolean stillValid(Player player) { return computer == null || Remote.stillValid(player, computer) && allows(Right.VIEW); }

    @Override protected void writeMore(RegistryFriendlyByteBuf buf) {
        buf.writeEnum(app);
        switch (app) {
            case HOME -> {}
            case JOBS -> writeJobs(buf);
            case STORAGE -> {
                List<Fitted> all = fitted();
                buf.writeVarInt(all.size());
                for (Fitted f : all) {
                    buf.writeByte(f.slot);
                    ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, f.name);
                    buf.writeEnum(f.state);
                    buf.writeDouble(f.health);
                    buf.writeVarLong(f.usedKb);
                    buf.writeVarLong(f.capacityKb);
                }
            }
            case SETTINGS -> {
                buf.writeUtf(computer.customName());
                ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, computer.getItem(Computer.OS).getHoverName());
                buf.writeVarInt(computer.os() == null ? 0 : computer.os().written());
            }
        }
    }
    private List<Fitted> fitted() {
        List<Fitted> out = new ArrayList<>();
        for (int i = Computer.M2; i < Computer.SLOTS; i++) {
            ItemStack stack = computer.getItem(i);
            Drive d = i == Computer.OS ? null : computer.bay().drive(stack);
            if (stack.isEmpty()) continue;
            out.add(d == null ? new Fitted(i, stack.getHoverName(), Drive.State.HEALTHY, 1, 0, 0) : new Fitted(i, stack.getHoverName(), d.state(), Math.round(d.health() * 100) / 100.0, d.usedKb(), d.capacityKb()));
        }
        return out;
    }
    private void writeJobs(RegistryFriendlyByteBuf buf) {
        Crontab tasks = computer.tasks();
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

    @Override protected void readMore(RegistryFriendlyByteBuf buf) {
        app = buf.readEnum(App.class);
        switch (app) {
            case HOME -> {}
            case JOBS -> readJobs(buf);
            case STORAGE -> {
                List<Fitted> read = new ArrayList<>();
                for (int i = buf.readVarInt(); i > 0; i--) {
                    read.add(new Fitted(buf.readByte(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), buf.readEnum(Drive.State.class), buf.readDouble(), buf.readVarLong(), buf.readVarLong()));
                }
                drives = read;
            }
            case SETTINGS -> {
                given = buf.readUtf();
                drive = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
                written = buf.readVarInt();
            }
        }
    }
    private void readJobs(RegistryFriendlyByteBuf buf) {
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

    @Override protected boolean own(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (action == OPEN) {
            app = buf.readEnum(App.class);
            return true;
        }
        UUID on = buf.readUUID();
        if (!fitted(on) || !allows(Right.MANAGE)) return false;
        switch (action) {
            case WRITE, RUN -> {
                int job = buf.readVarInt();
                if (job < 0 || job >= Crontab.JOBS) return false;
                if (action == WRITE) computer.tasks().write(job, buf.readUtf(Crontab.LENGTH));
                else computer.tasks().run(job);
            }
            // The drive goes to the player, so not from a screen opened far away.
            case ERASE -> {
                if (!Remote.near(player, computer.host)) return false;
                player.getInventory().placeItemBackInInventory(computer.erase(), Prediction.SERVER_ONLY);
            }
            default -> { return false; }
        }
        return true;
    }
}
