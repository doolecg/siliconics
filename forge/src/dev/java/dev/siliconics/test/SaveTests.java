package dev.siliconics.test;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.security.Right;
import net.minecraft.nbt.NBTException;
import dev.siliconics.mc.DimensionDataStorage;
import dev.siliconics.mc.LevelResource;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.PackFiles;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.SharedConstants;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TagKey;
import dev.siliconics.mc.Tags;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.network.Networks;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

/** Files the mod cannot read in full: names it does not know, damage, a newer format, and formats and games of the past. */
final class SaveTests {
    private SaveTests() {}

    static void register() {
        SharedGameTests.add("unknownNamesAreLeftOut", 20, SaveTests::unknownNamesAreLeftOut);
        SharedGameTests.add("unreadableFileIsKept", 20, SaveTests::unreadableFileIsKept);
        SharedGameTests.add("olderSaveIsBroughtUpToDate", 20, SaveTests::olderSaveIsBroughtUpToDate);
        SharedGameTests.add("packFilesChangeGroups", 20, SaveTests::packFilesChangeGroups);
    }

    /** A file of two formats: the first called its text "words". */
    private static final class Note extends Saves.Data {
        static final Codec<Note> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("text").forGetter((Note n) -> n.text),
                Saves.list(GraphCodecs.names(Right.class)).optionalFieldOf("rights", List.of()).forGetter((Note n) -> n.rights),
                GraphCodecs.AMOUNTS.optionalFieldOf("held", Map.of()).forGetter((Note n) -> n.held)).apply(i, Note::new));
        static final Saves.Step RENAMED = new Saves.Step() {
            @Override public <T> Dynamic<T> apply(Dynamic<T> body) {
                return body.set("text", body.get("words").result().orElse(body.createString(""))).remove("words");
            }
        };
        static final Saves.File<Note> FILE = Saves.file("test_note", Note::new, CODEC, RENAMED);
        static final String PATH = Siliconics.ID + "_test_note.dat";

        String text = "";
        List<Right> rights = List.of();
        Map<ResKey, Long> held = Map.of();

        Note() {}
        Note(String text, List<Right> rights, Map<ResKey, Long> held) { this.text = text; this.rights = rights; this.held = held; }
    }

    private static int game() { return SharedConstants.getCurrentVersion().getDataVersion().getVersion(); }

    /** An empty folder for saved data, beside the world and not in it. */
    private static Path folder(GameTestHelper h, String name) throws IOException {
        Path folder = Servers.getWorldPath(h.getLevel().getMinecraftServer(), LevelResource.ROOT).resolve("siliconics_tests").resolve(name);
        if (Files.exists(folder)) try (var old = Files.walk(folder)) {
            for (Path p : old.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
        return Files.createDirectories(folder.resolve(Siliconics.ID)).getParent();
    }

    private static DimensionDataStorage storage(GameTestHelper h, Path folder) {
        return Acts.files(folder);
    }

    /** Writes a file as the game does, with this as its data. */
    private static void write(Path file, String data) throws IOException {
        try {
            NBTTagCompound root = new NBTTagCompound();
            root.setTag("data", Stacks.parseTag(data));
            root.setInteger("DataVersion", game());
            CompressedStreamTools.writeCompressed(root, Files.newOutputStream(file));
        } catch (NBTException e) {
            throw new IOException(e);
        }
    }

    private static NBTTagCompound data(Path file) throws IOException { return CompressedStreamTools.readCompressed(Files.newInputStream(file)).getCompoundTag("data"); }

    private static void run(GameTestHelper h, IO test) {
        try {
            test.run(new Bench(h));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        h.succeed();
    }
    private interface IO { void run(Bench b) throws IOException; }

    private static void unknownNamesAreLeftOut(GameTestHelper h) {
        run(h, b -> {
            Path folder = folder(h, "names");
            write(folder.resolve(Siliconics.ID + "_networks.dat"), "{format:1,game:" + game() + ",body:{next_device:5L,next_run:1,devices:[],runs:[],"
                    + "graph:{devices:[{device:{id:1L,role:\"SWITCH\",ports:4},up:1b},{device:{id:2L,role:\"TOASTER\",ports:1},up:1b}],runs:[]},"
                    + "access:{\"1\":{owner:[I;0,0,0,1],everyone:[\"VIEW\",\"FLY\"]}}}}");
            Networks networks = Networks.saved(storage(h, folder));
            b.check(!networks.refused(), "the file was refused for one name it did not know");
            b.check(networks.graph().device(1) != null, "the device with a known role is gone");
            b.check(networks.graph().device(2) == null, "a device with an unknown role was read");
            b.check(networks.access(1).everyone().equals(Set.of(Right.VIEW)), "rights are " + networks.access(1).everyone());

            Path file = folder.resolve(Note.PATH);
            write(file, "{format:2,game:" + game() + ",body:{text:\"hello\",rights:[\"TAKE\",\"FLY\",\"CRAFT\"]}}");
            DimensionDataStorage files = storage(h, folder);
            Note note = Note.FILE.of(files, folder);
            b.check(!note.refused() && !Saves.halted(files), "the file was refused for one name it did not know");
            b.check(note.rights.equals(List.of(Right.TAKE, Right.CRAFT)), "rights are " + note.rights);
            b.check(Files.exists(file.resolveSibling(Note.PATH + ".broken")), "no copy was kept of a file that lost an entry");
        });
    }

    private static void unreadableFileIsKept(GameTestHelper h) {
        run(h, b -> {
            Path damaged = folder(h, "damaged");
            Files.write(damaged.resolve(Note.PATH), "this was a saved file once".getBytes(StandardCharsets.UTF_8));
            refused(h, b, damaged, "a damaged file");

            Path newer = folder(h, "newer");
            write(newer.resolve(Note.PATH), "{format:9,game:" + game() + ",body:{text:\"from the future\"}}");
            refused(h, b, newer, "a file of a newer format");

            Path wrong = folder(h, "wrong");
            write(wrong.resolve(Note.PATH), "{format:2,game:" + game() + ",body:{rights:[\"VIEW\"]}}");
            refused(h, b, wrong, "a file without its text");
        });
    }

    /** Loads the note of this folder, changes it and saves, as a server does that runs on after a bad load. */
    private static void refused(GameTestHelper h, Bench b, Path folder, String what) throws IOException {
        Path file = folder.resolve(Note.PATH);
        byte[] before = Files.readAllBytes(file);
        DimensionDataStorage files = storage(h, folder);
        Note note = Note.FILE.of(files, folder);
        b.check(note.refused(), what + " was read");
        b.check(Saves.halted(files), what + " did not stop the networks");
        Path copy = file.resolveSibling(Note.PATH + ".broken");
        b.check(Files.exists(copy) && Arrays.equals(Files.readAllBytes(copy), before), what + " was not copied");
        note.text = "empty";
        note.setDirty();
        files.save();
        dev.siliconics.platform.Platform.GET.waitForSaves();
        b.check(Arrays.equals(Files.readAllBytes(file), before), what + " was written over");
    }

    private static void olderSaveIsBroughtUpToDate(GameTestHelper h) {
        run(h, b -> {
            // From before formats were counted: the data itself, in its first form.
            Path first = folder(h, "first");
            write(first.resolve(Note.PATH), "{words:\"hello\"}");
            DimensionDataStorage files = storage(h, first);
            Note note = Note.FILE.of(files, first);
            b.check(!note.refused() && note.text.equals("hello"), "the first format was not read: " + note.text);
            note.setDirty();
            files.save();
            dev.siliconics.platform.Platform.GET.waitForSaves();
            NBTTagCompound saved = data(first.resolve(Note.PATH));
            b.same(saved.getInteger("format"), 2, "format after saving");
            b.same(saved.getInteger("game"), game(), "game version after saving");
            b.check(saved.getCompoundTag("body").getString("text").equals("hello") && !saved.getCompoundTag("body").hasKey("words"), "saved as " + saved);
            b.check(!Files.exists(first.resolve(Note.PATH + ".broken")), "a file that was read in full was copied");

        });
    }

    /** A pack adds to a group of the mod, puts another in its place, and has entries in a namespace of its own. */
    private static void packFilesChangeGroups(GameTestHelper h) {
        Path data = Paths.get("build-pack");
        TagKey<Block> stay = TagKey.create(Registries.BLOCK, Siliconics.id("not_storable")), dirty = TagKey.create(Registries.BLOCK, Siliconics.id("dirty"));
        h.assertTrue(BuiltInRegistries.BLOCK.in(Blocks.DIRT, dirty) && !BuiltInRegistries.BLOCK.in(Blocks.SPONGE, stay), "the groups are not as they were made");
        try {
            pack(data.resolve("siliconics/tags/block/not_storable.json"), "{\"values\": [\"minecraft:sponge\"]}");
            pack(data.resolve("siliconics/tags/block/dirty.json"), "{\"replace\": true, \"values\": [\"minecraft:sponge\"]}");
            pack(data.resolve("example/siliconics/part/chips/edge.json"), "{\"type\": \"cpu\"}");
            pack(data.resolve("example/siliconics/part/broken.json"), "{");
            int before = BuiltInRegistries.BLOCK.getTag(stay).orElseThrow().members().size();
            PackFiles.in(data);
            Tags.clear();
            h.assertTrue(BuiltInRegistries.BLOCK.in(Blocks.SPONGE, stay) && BuiltInRegistries.BLOCK.getTag(stay).orElseThrow().members().size() == before + 1, "nothing was added to the group");
            h.assertTrue(BuiltInRegistries.BLOCK.in(Blocks.SPONGE, dirty) && !BuiltInRegistries.BLOCK.in(Blocks.DIRT, dirty), "the group was not replaced");
            h.assertValueEqual(PackFiles.all("siliconics/part").keySet().toString(), "[example:chips/edge]", "the parts of the pack");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            PackFiles.in(Paths.get("config/siliconics/data"));
            Tags.clear();
        }
        h.succeed();
    }
    private static void pack(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }
}
