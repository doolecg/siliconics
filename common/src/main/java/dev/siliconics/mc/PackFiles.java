package dev.siliconics.mc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

/**
 * What a pack changes of the data in the jar. 1.12.2 has no data packs, so the {@code data} folder of one goes into a folder of the
 * loader's choice, and its files count before those of the jar. An empty object takes an entry out.
 */
public final class PackFiles {
    private PackFiles() {}

    private static volatile @Nullable Path data;

    /** Call before anything is read. */
    public static void in(Path folder) { data = folder; }

    /** Every file of this folder in all namespaces, such as {@code siliconics/part}, by its id. */
    public static Map<ResourceLocation, JsonObject> all(String folder) {
        Map<ResourceLocation, JsonObject> out = new TreeMap<>();
        if (data == null || !Files.isDirectory(data)) return out;
        try (Stream<Path> names = Files.list(data)) {
            for (Path name : names.sorted().toList()) {
                Path from = name.resolve(folder);
                if (!Files.isDirectory(from)) continue;
                try (Stream<Path> files = Files.walk(from)) {
                    for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                        String path = from.relativize(file).toString().replace('\\', '/');
                        JsonObject json = read(file);
                        if (json != null) out.put(new ResourceLocation(name.getFileName().toString(), path.substring(0, path.length() - 5)), json);
                    }
                }
            }
        } catch (IOException e) {
            LogUtils.getLogger().error("Could not look through {}", data, e);
        }
        return out;
    }
    /** One file, such as {@code tags/block/not_storable.json} of a namespace. */
    public static @Nullable JsonObject one(String namespace, String path) {
        Path file = data == null ? null : data.resolve(namespace).resolve(path);
        return file == null || !Files.isRegularFile(file) ? null : read(file);
    }
    private static @Nullable JsonObject read(Path file) {
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return new JsonParser().parse(in).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().error("Could not read {}", file, e);
            return null;
        }
    }
}
