package dev.siliconics.terminal;

import dev.siliconics.core.ResKey;
import dev.siliconics.core.terminal.Listing;
import dev.siliconics.core.terminal.Mirror;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** How the item list of a terminal travels to the client. */
public final class TerminalWire {
    private TerminalWire() {}

    public static void writeKey(RegistryFriendlyByteBuf buf, ResKey key) {
        buf.writeEnum(key.kind());
        buf.writeUtf(key.id());
        // Item data can be longer than a string field allows.
        buf.writeByteArray(key.data().getBytes(StandardCharsets.UTF_8));
    }

    public static ResKey readKey(RegistryFriendlyByteBuf buf) {
        return new ResKey(buf.readEnum(ResKey.Kind.class), buf.readUtf(), new String(buf.readByteArray(), StandardCharsets.UTF_8));
    }

    /** @param reset true if what the client knew before no longer holds */
    static void write(RegistryFriendlyByteBuf buf, boolean reset, List<Listing.Line> lines) {
        buf.writeBoolean(reset);
        buf.writeVarInt(lines.size());
        for (Listing.Line line : lines) {
            buf.writeVarInt(line.id());
            buf.writeBoolean(line.key() != null);
            if (line.key() != null) writeKey(buf, line.key());
            buf.writeVarLong(line.count());
            buf.writeBoolean(line.craftable());
        }
    }

    /** Brings {@code into} up to date with one packet. */
    public static void read(RegistryFriendlyByteBuf buf, Mirror into) {
        if (buf.readBoolean()) into.clear();
        int n = buf.readVarInt();
        List<Listing.Line> lines = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int id = buf.readVarInt();
            ResKey key = buf.readBoolean() ? readKey(buf) : null;
            lines.add(new Listing.Line(id, key, buf.readVarLong(), buf.readBoolean()));
        }
        into.apply(lines);
    }
}
