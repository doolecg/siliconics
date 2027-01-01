package dev.siliconics.voxelyn;

import com.google.gson.JsonParseException;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.siliconics.Siliconics;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import org.jspecify.annotations.Nullable;

/** Voxelyn does not run loot modifiers while Fabric API is installed, so there ours are run by its own event for loot. */
final class FabricLoot {
    private FabricLoot() {}

    private static final FileToIdConverter FILES = FileToIdConverter.json("voxelyn/loot_modifier");
    /** Which data was read, as each load of it has a new manager. */
    private static @Nullable ResourceManager seen;
    private static List<AddTable> tables = List.of();

    static void register() {
        LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> table.unwrapKey().ifPresent(key -> {
            for (AddTable t : tables(context.getLevel().getServer().getResourceManager())) t.add(drops, context, key);
        }));
    }

    private static synchronized List<AddTable> tables(ResourceManager data) {
        if (data == seen) return tables;
        List<AddTable> found = new ArrayList<>();
        FILES.listMatchingResources(data).forEach((file, resource) -> {
            if (!file.getNamespace().equals(Siliconics.ID)) return;
            try (BufferedReader in = resource.openAsReader()) {
                JsonObject json = GsonHelper.parse(in);
                // A data pack switches one off by giving it another type.
                if (GsonHelper.getAsString(json, "type").equals("siliconics:add_table")) found.add(AddTable.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow());
            } catch (IOException | JsonParseException | IllegalStateException e) {
                Siliconics.LOG.error("Could not read the loot modifier {}", file, e);
            }
        });
        seen = data;
        return tables = List.copyOf(found);
    }
}
