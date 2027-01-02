package dev.siliconics.test;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.network.Networks;
import dev.siliconics.platform.Platform;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.SavedDataStorage;

/** Files the mod cannot read in full: names it does not know, damage, a newer format, and formats and games of the past. */
final class SaveTests {
    private SaveTests() {}

    static void register() {
        SharedGameTests.add("unknownNamesAreLeftOut", 20, SaveTests::unknownNamesAreLeftOut);
        SharedGameTests.add("unreadableFileIsKept", 20, SaveTests::unreadableFileIsKept);
        SharedGameTests.add("waitingOrdersAreSaved", 20, SaveTests::waitingOrdersAreSaved);
        SharedGameTests.add("olderSaveIsBroughtUpToDate", 20, SaveTests::olderSaveIsBroughtUpToDate);
        if (!Platform.GET.swapsSavedData()) SharedGameTests.add("cutOffFileComesBack", 20, SaveTests::cutOffFileComesBack);
        SharedGameTests.add("oldWorldsAreLetGo", 20, SaveTests::oldWorldsAreLetGo);
    }

    /** What the mod remembers of items belongs to one world, and would hold on to all of it after the player has left. */
    private static void oldWorldsAreLetGo(GameTestHelper h) {
        List<java.lang.ref.WeakReference<RegistryAccess>> worlds = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) {
            RegistryAccess world = new RegistryAccess.ImmutableRegistryAccess(h.getLevel().registryAccess().registries()).freeze();
            // Not a name: the game itself keeps the last few hundred names it has saved, and with them the world.
            ItemStack used = new ItemStack(Items.PAPER);
            used.set(DataComponents.REPAIR_COST, i + 1);
            h.assertTrue(dev.siliconics.Keys.in(world).of(used) != null, "no key");
            worlds.add(new java.lang.ref.WeakReference<>(world));
        }
        h.succeedWhen(() -> {
            System.gc();
            long left = worlds.stream().filter(w -> w.get() != null).count();
            h.assertTrue(left <= 4, left + " of 12 worlds are still in memory");
        });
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
        static final String PATH = Siliconics.ID + "/test_note.dat";

        String text = "";
        List<Right> rights = List.of();
        Map<ResKey, Long> held = Map.of();

        Note() {}
        Note(String text, List<Right> rights, Map<ResKey, Long> held) { this.text = text; this.rights = rights; this.held = held; }
    }

    private static int game() { return SharedConstants.getCurrentVersion().dataVersion().version(); }

    /** An empty folder for saved data, beside the world and not in it. */
    private static Path folder(GameTestHelper h, String name) throws IOException {
        Path folder = h.getLevel().getServer().getWorldPath(LevelResource.ROOT).resolve("siliconics_tests").resolve(name);
        if (Files.exists(folder)) try (var old = Files.walk(folder)) {
            for (Path p : old.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
        return Files.createDirectories(folder.resolve(Siliconics.ID)).getParent();
    }

    private static SavedDataStorage storage(GameTestHelper h, Path folder) {
        return new SavedDataStorage(folder, h.getLevel().getServer().getFixerUpper(), h.getLevel().registryAccess());
    }

    /** Writes a file as the game does, with this as its data. */
    private static void write(Path file, String data) throws IOException {
        try {
            CompoundTag root = new CompoundTag();
            root.put("data", TagParser.parseCompoundFully(data));
            root.putInt("DataVersion", game());
            NbtIo.writeCompressed(root, file);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IOException(e);
        }
    }

    private static CompoundTag data(Path file) throws IOException { return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data"); }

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
            write(folder.resolve(Siliconics.ID + "/networks.dat"), "{format:1,game:" + game() + ",body:{next_device:5L,next_run:1,devices:[],runs:[],"
                    + "graph:{devices:[{device:{id:1L,role:\"SWITCH\",ports:4},up:1b},{device:{id:2L,role:\"TOASTER\",ports:1},up:1b}],runs:[]},"
                    + "access:{\"1\":{owner:[I;0,0,0,1],everyone:[\"VIEW\",\"FLY\"]}}}}");
            Networks networks = Networks.saved(storage(h, folder));
            b.check(!networks.refused(), "the file was refused for one name it did not know");
            b.check(networks.graph().device(1) != null, "the device with a known role is gone");
            b.check(networks.graph().device(2) == null, "a device with an unknown role was read");
            b.check(networks.access(1).everyone().equals(Set.of(Right.VIEW)), "rights are " + networks.access(1).everyone());

            Path file = folder.resolve(Note.PATH);
            write(file, "{format:2,game:" + game() + ",body:{text:\"hello\",rights:[\"TAKE\",\"FLY\",\"CRAFT\"]}}");
            SavedDataStorage files = storage(h, folder);
            Note note = Note.FILE.of(files, folder);
            b.check(!note.refused() && !Saves.halted(files), "the file was refused for one name it did not know");
            b.check(note.rights.equals(List.of(Right.TAKE, Right.CRAFT)), "rights are " + note.rights);
            b.check(Files.exists(file.resolveSibling("test_note.dat.broken")), "no copy was kept of a file that lost an entry");
        });
    }

    private static void waitingOrdersAreSaved(GameTestHelper h) {
        run(h, b -> {
            Map<ResKey, Long> water = Map.of(ResKey.fluid("minecraft:water"), 3_000L);
            String owner = UUID.randomUUID().toString(), empty = "next_device:5L,next_run:1,devices:[],runs:[],graph:{devices:[],runs:[]}";
            String job = "{want:" + GraphCodecs.AMOUNT.encodeStart(NbtOps.INSTANCE, new ResAmount(b.key("minecraft:stone"), 1)).getOrThrow()
                    + ",left:[],runs:0L,held:" + GraphCodecs.AMOUNTS.encodeStart(NbtOps.INSTANCE, water).getOrThrow() + ",cancelled:1b}";
            CompoundTag kept = resave(h, b, "waiting", empty + ",waiting:{\"" + owner + "\":[" + job + "]}");
            ListTag jobs = kept.getCompoundOrEmpty("waiting").getListOrEmpty(owner);
            b.same(jobs.size(), 1, "waiting orders after saving");
            b.check(GraphCodecs.AMOUNTS.parse(NbtOps.INSTANCE, jobs.getCompoundOrEmpty(0).get("held")).getOrThrow().equals(water), "saved as " + jobs);
            // From before anything could wait.
            b.check(!resave(h, b, "no_waiting", empty).contains("waiting"), "nothing waits, but something was saved");
        });
    }

    /** Reads a file of the networks with this body, saves it again and returns the body of what was saved. */
    private static CompoundTag resave(GameTestHelper h, Bench b, String name, String body) throws IOException {
        Path folder = folder(h, name), file = folder.resolve(Siliconics.ID + "_networks.dat");
        write(file, "{format:1,game:" + game() + ",body:{" + body + "}}");
        SavedDataStorage files = storage(h, folder);
        Networks networks = Networks.saved(files);
        b.check(!networks.refused(), "the file was refused");
        networks.setDirty();
        files.saveAndJoin();
        return data(file).getCompoundOrEmpty("body");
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
        SavedDataStorage files = storage(h, folder);
        Note note = Note.FILE.of(files, folder);
        b.check(note.refused(), what + " was read");
        b.check(Saves.halted(files), what + " did not stop the networks");
        Path copy = file.resolveSibling("test_note.dat.broken");
        b.check(Files.exists(copy) && Arrays.equals(Files.readAllBytes(copy), before), what + " was not copied");
        note.text = "empty";
        note.setDirty();
        files.saveAndJoin();
        b.check(Arrays.equals(Files.readAllBytes(file), before), what + " was written over");
    }

    /** A server that is killed while the game writes a file leaves half of it, or nothing. */
    private static void cutOffFileComesBack(GameTestHelper h) {
        run(h, b -> {
            Path folder = folder(h, "cut_off"), file = folder.resolve(Note.PATH);
            for (String text : List.of("one", "two", "three")) {
                SavedDataStorage files = storage(h, folder);
                Note note = Note.FILE.of(files, folder);
                note.text = text;
                note.setDirty();
                Saves.whole(files.scheduleSave()).join();
                b.check(data(file).getCompoundOrEmpty("body").getStringOr("text", "").equals(text), text + " was not saved");
                byte[] whole = Files.readAllBytes(file);
                Files.write(file, Arrays.copyOf(whole, text.equals("two") ? 0 : whole.length / 2));

                // Both ways of asking for a file must find it.
                SavedDataStorage after = storage(h, folder);
                Note back = text.equals("two") ? Note.FILE.find(after, folder) : Note.FILE.of(after, folder);
                b.check(back != null && !back.refused() && !Saves.halted(after), text + " was refused after a cut");
                b.check(back.text.equals(text), "after a cut the text is " + back.text + " and not " + text);
                b.check(Note.FILE.of(after, folder) == back, "the file was read twice");
                // It must be written again although nothing changed, and then stand on its own.
                Saves.whole(after.scheduleSave()).join();
                b.check(data(file).getCompoundOrEmpty("body").getStringOr("text", "").equals(text), text + " did not go back into its file");
            }

            // Written where there are no spares, as by another loader. The old spare must not come back in its place.
            write(file, "{format:2,game:" + game() + ",body:{text:\"four\"}}");
            b.check(Note.FILE.of(storage(h, folder), folder).text.equals("four"), "a newer file was not read");
            Files.write(file, new byte[0]);
            b.check(Note.FILE.of(storage(h, folder), folder).text.equals("four"), "an old spare was used");

            // Somebody who removes the file wants to start again.
            Files.delete(file);
            b.check(Note.FILE.find(storage(h, folder), folder) == null, "a file that was removed came back");
        });
    }

    private static void olderSaveIsBroughtUpToDate(GameTestHelper h) {
        run(h, b -> {
            // From before formats were counted: the data itself, in its first form.
            Path first = folder(h, "first");
            write(first.resolve(Note.PATH), "{words:\"hello\"}");
            SavedDataStorage files = storage(h, first);
            Note note = Note.FILE.of(files, first);
            b.check(!note.refused() && note.text.equals("hello"), "the first format was not read: " + note.text);
            note.setDirty();
            files.saveAndJoin();
            CompoundTag saved = data(first.resolve(Note.PATH));
            b.same(saved.getIntOr("format", 0), 2, "format after saving");
            b.same(saved.getIntOr("game", 0), game(), "game version after saving");
            b.check(saved.getCompoundOrEmpty("body").getStringOr("text", "").equals("hello") && !saved.getCompoundOrEmpty("body").contains("words"), "saved as " + saved);
            b.check(!Files.exists(first.resolve(Note.PATH + ".broken")), "a file that was read in full was copied");

            // Format 1 from the game before chains were renamed to iron chains, which is data version 4541.
            Path renamed = folder(h, "renamed");
            write(renamed.resolve(Note.PATH), "{format:1,game:4440,body:{words:\"hi\",held:[{key:{id:\"minecraft:chain\"},n:7L},{key:{id:\"minecraft:stone\"},n:2L}]}}");
            Note old = Note.FILE.of(storage(h, renamed), renamed);
            b.check(!old.refused() && old.text.equals("hi"), "format 1 was not read: " + old.text);
            b.same(old.held.getOrDefault(b.key("minecraft:iron_chain"), 0L), 7, "chains under their new name");
            b.same(old.held.getOrDefault(b.key("minecraft:stone"), 0L), 2, "stone");
            b.same(old.held.size(), 2, "kinds held");
        });
    }
}
