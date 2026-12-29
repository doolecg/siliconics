package dev.siliconics.automation;

import dev.siliconics.Keys;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.storage.StorageIndex;
import dev.siliconics.mc.DataComponents;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.Network;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Recipe files on the drives of a network. A file is an entry of the storage like any other, so it takes room, outlives a
 * failed drive with its array and is in every backup. Every fabricator works from the crafting ones, and every machine card
 * from those that name its group.
 */
public final class RecipeFiles {
    private static final String ID = Siliconics.ID + ":recipe_file";
    /** The form a file has in storage. It never comes out as an item, so that saving one makes no stick for nothing. */
    public static final Reg.Entry<RecipeStick> ITEM = Reg.hiddenItem("recipe_file", RecipeStick::new);

    public record File(ResKey key, ItemStack stack, Recipe recipe) {
        public String name() { return RecipeStick.file(stack); }
    }

    private static final class Seen {
        long revision = -1;
        List<File> files = List.of();
    }

    private RecipeFiles() {}

    static void register() {}

    public static boolean is(ResKey key) { return key.id().equals(ID); }

    /** All files on the drives, by name. */
    public static List<File> of(Network network) {
        Seen seen = network.memo(Seen.class, n -> new Seen());
        StorageIndex index = network.index();
        if (seen.revision == index.markedRevision()) return seen.files;
        seen.revision = index.markedRevision();
        Keys keys = Keys.in(Servers.registryAccess(network.networks.server()));
        List<File> out = new ArrayList<>();
        for (ResKey key : index.marked()) {
            ItemStack stack = keys.stack(key, 1);
            Recipe recipe = RecipeStick.read(stack);
            if (recipe != null) out.add(new File(key, stack, recipe));
        }
        out.sort(Comparator.comparing(File::name));
        return seen.files = List.copyOf(out);
    }

    /** Saves what is on a written stick to the drives, in place of any file of the same name. Returns false if no drive has room. */
    public static boolean save(Network network, RegistryAccess registries, ItemStack stick) {
        Recipe recipe = RecipeStick.read(stick);
        if (recipe == null) return false;
        ItemStack file = Stacks.of(ITEM.get());
        Stacks.applyComponents(file, Stacks.getComponentsPatch(stick));
        Stacks.remove(file, DataComponents.MAX_STACK_SIZE);
        ResKey key = Keys.in(registries).of(file);
        if (key == null) return false;
        String name = RecipeStick.file(file);
        if (network.count(key) == 0 && network.insert(null, 0, key, 1, true) < 1) return false;
        for (File old : of(network)) if (old.name().equals(name) && !old.key().equals(key)) delete(network, old.key());
        return true;
    }

    /** Whether the drives hold this recipe, under whatever name. */
    public static boolean has(Network network, Recipe recipe) {
        return of(network).stream().map(File::recipe).anyMatch(r -> r.id().equals(recipe.id()) && r.maker().equalsIgnoreCase(recipe.maker()) && r.result().equals(recipe.result()));
    }

    /**
     * Puts the recipe of a stick on the drives beside those that are there. Unlike {@link #save} it never replaces a file: a
     * second recipe of the same name gets a number. Returns false if no drive has room.
     */
    public static boolean install(Network network, RegistryAccess registries, ItemStack stick) {
        Recipe recipe = RecipeStick.read(stick);
        if (recipe == null) return false;
        if (has(network, recipe)) return true;
        Set<String> taken = of(network).stream().map(File::name).collect(Collectors.toSet());
        String name = RecipeStick.file(stick), base = name.substring(0, name.length() - RecipeStick.ENDING.length());
        ItemStack file = stick;
        for (int i = 2; taken.contains(name); i++) {
            String number = "_" + i;
            String next = base.substring(0, Math.min(base.length(), RecipeStick.LONGEST - number.length())) + number;
            name = next + RecipeStick.ENDING;
            file = stick.copy();
            Stacks.set(file, RecipeStick.FILE.get(), next);
        }
        return save(network, registries, file);
    }

    public static void delete(Network network, ResKey key) {
        if (is(key)) network.extract(null, 0, key, network.count(key), true);
    }

    public static @Nullable File find(Network network, String name) {
        return of(network).stream().filter(f -> f.name().equals(name)).findFirst().orElse(null);
    }
}
