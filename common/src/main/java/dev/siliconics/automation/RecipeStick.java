package dev.siliconics.automation;

import com.mojang.serialization.Codec;
import dev.siliconics.Keys;
import dev.siliconics.Reg;
import dev.siliconics.Text;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.DataComponents;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemContainerContents;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Results;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import dev.siliconics.network.CraftCodecs;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/** A USB stick that holds one recipe as a file, written in a pattern terminal. A memory reader installs it, and machine cards work from it. */
public final class RecipeStick extends BaseItem {
    public static final Codec<Recipe> CODEC = CraftCodecs.RECIPE;
    public static final String ENDING = ".rci";
    /** Letters in a file name without its ending. */
    static final int LONGEST = 32;
    public static final Reg.Entry<DataComponentType<Recipe>> RECIPE = Reg.component("recipe", CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC));
    /** The name of the file without its ending, or absent for one named after what it makes. */
    public static final Reg.Entry<DataComponentType<String>> FILE = Reg.component("recipe_file", Codec.string(0, LONGEST), ByteBufCodecs.stringUtf8(LONGEST));
    /** The samples as they lay in the pattern terminal, so that it can open the file again. */
    public static final Reg.Entry<DataComponentType<ItemContainerContents>> LAYOUT = Reg.component("recipe_layout", ItemContainerContents.CODEC, ItemContainerContents.STREAM_CODEC);
    public static final Reg.Entry<RecipeStick> ITEM = Reg.item("recipe_stick", RecipeStick::new);

    public RecipeStick(ItemProperties properties) { super(properties); }

    /** Loads this class, so its entries are in the list when the registries open. */
    public static void register() {}

    /** The recipe on this stick, or null if it is blank or something else. */
    public static @Nullable Recipe read(ItemStack stack) { return Stacks.get(stack, RECIPE.get()); }
    /** What a file name may hold: the characters of an id. */
    public static String clean(String name) {
        String out = name.strip().toLowerCase(Locale.ROOT).replace(' ', '_').replaceAll("[^a-z0-9_-]", "");
        return out.substring(0, Math.min(LONGEST, out.length()));
    }
    /** The name a file gets when the player gives none. */
    public static String named(ResKey result) { return clean(result.id().substring(Math.max(result.id().indexOf(':'), result.id().lastIndexOf('/')) + 1)); }
    /** The name of the file on this stick with its ending, or null if it is blank. */
    public static @Nullable String file(ItemStack stack) {
        Recipe r = read(stack);
        return r == null ? null : Stacks.getOrDefault(stack, FILE.get(), named(r.result().key())) + ENDING;
    }

    /** One stick with this recipe on it. */
    public static ItemStack write(Recipe recipe) {
        ItemStack out = Stacks.of(ITEM.get());
        Stacks.set(out, RECIPE.get(), recipe);
        Stacks.set(out, DataComponents.MAX_STACK_SIZE, 1);
        return out;
    }

    @Override public Component getName(ItemStack stack) {
        String file = file(stack);
        return file == null ? super.getName(stack) : Component.literal(file);
    }

    /** Sneaking wipes the stick, so that it can be written again. */
    @Override public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private EnumActionResult used(World level, EntityPlayer player, EnumHand hand) {
        ItemStack held = player.getHeldItem(hand);
        if (!player.isSneaking() || read(held) == null) return EnumActionResult.PASS;
        if (!level.isRemote) player.setHeldItem(hand, Stacks.of(ITEM.get(), held.getCount()));
        return EnumActionResult.SUCCESS;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        Recipe r = read(stack);
        if (r == null) { lines.accept(Text.of("recipe_stick.blank").copy().withStyle(TextFormatting.GRAY)); return; }
        if (!(context.registries() instanceof RegistryAccess registries)) return;
        lines.accept((r.fabricated() ? Text.of("recipe_stick.crafting") : Text.of("recipe_stick.processing", r.maker())).copy().withStyle(TextFormatting.AQUA));
        lines.accept(Text.of("recipe_stick.makes", Text.count(r.result().amount()), Keys.in(registries).name(r.result().key())).copy().withStyle(TextFormatting.GRAY));
        r.inputs().forEach(i -> lines.accept(Text.of("recipe_stick.takes", Text.count(i.count()), Keys.in(registries).name(i.options().getFirst())).copy().withStyle(TextFormatting.DARK_GRAY)));
        lines.accept(Text.of("recipe_stick.wipe").copy().withStyle(TextFormatting.GRAY));
    }
}
