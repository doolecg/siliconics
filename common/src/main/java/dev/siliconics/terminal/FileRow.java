package dev.siliconics.terminal;

import dev.siliconics.Text;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.network.CraftRunner;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.item.ItemStack;

/**
 * One recipe file of a network, wherever it is.
 *
 * @param where  the name of the machine that holds the stick, or of the drives
 * @param drives whether it lies on the drives, so that it can be deleted from a terminal
 */
public record FileRow(ItemStack stack, Component where, boolean drives) {
    private static final int MOST = 500;

    public String name() { return RecipeStick.file(stack); }

    /** The recipes on the drives alone. */
    public static List<FileRow> onDrives(Network network) {
        List<FileRow> out = new ArrayList<>();
        for (RecipeFiles.File f : RecipeFiles.of(network)) if (out.size() < MOST) out.add(new FileRow(f.stack(), Text.of("terminal.files.drives"), true));
        return out;
    }

    static List<FileRow> of(Network network) {
        List<FileRow> out = new ArrayList<>();
        for (RecipeFiles.File f : RecipeFiles.of(network)) out.add(new FileRow(f.stack(), Text.of("terminal.files.drives"), true));
        for (CraftRunner.Maker m : network.networks.craft().makers(network)) {
            Component where = m instanceof NetDevice d ? PortPlate.nameOf(d) : Component.empty();
            for (ItemStack stick : m.sticks()) if (RecipeStick.read(stick) != null) out.add(new FileRow(stick, where, false));
        }
        out.sort(Comparator.comparing(FileRow::name));
        return out.size() > MOST ? out.subList(0, MOST) : out;
    }

    public static void write(RegistryFriendlyByteBuf buf, List<FileRow> rows) {
        buf.writeVarInt(rows.size());
        for (FileRow r : rows) {
            GameCodecs.STACK_STREAM.encode(buf, r.stack);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, r.where);
            buf.writeBoolean(r.drives);
        }
    }

    public static List<FileRow> read(RegistryFriendlyByteBuf buf) {
        List<FileRow> out = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) out.add(new FileRow(GameCodecs.STACK_STREAM.decode(buf), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), buf.readBoolean()));
        return out;
    }
}
