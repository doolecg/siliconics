package dev.siliconics.automation;

import dev.siliconics.mc.Lookups;
import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import java.util.List;
import com.mojang.serialization.Codec;
import dev.siliconics.Keys;
import dev.siliconics.Reg;
import dev.siliconics.Text;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.network.CraftCodecs;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import dev.siliconics.mc.DataComponentType;
import net.minecraft.network.chat.Component;
import dev.siliconics.mc.ByteBufCodecs;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import dev.siliconics.mc.ItemContainerContents;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A USB stick that holds one recipe as a file, written in a pattern terminal. A memory reader installs it, and machine cards work from it. */
public final class RecipeStick extends Item {
    public static final Codec<Recipe> CODEC = CraftCodecs.RECIPE;
    public static final String ENDING = ".rci";
    /** Letters in a file name without its ending. */
    static final int LONGEST = 32;
    /** Ingredients that the tooltip names. More would not fit on a small screen. */
    private static final int LISTED = 12;
    public static final Reg.Entry<DataComponentType<Recipe>> RECIPE = Reg.component("recipe", CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC));
    /** The name of the file without its ending, or absent for one named after what it makes. */
    public static final Reg.Entry<DataComponentType<String>> FILE = Reg.component("recipe_file", net.minecraft.util.ExtraCodecs.validate(Codec.STRING, s -> s.length() <= LONGEST ? com.mojang.serialization.DataResult.success(s)
            : com.mojang.serialization.DataResult.error(() -> "A file name of " + s.length() + " letters")), ByteBufCodecs.stringUtf8(LONGEST));
    /** The samples as they lay in the pattern terminal, so that it can open the file again. */
    public static final Reg.Entry<DataComponentType<ItemContainerContents>> LAYOUT = Reg.component("recipe_layout", ItemContainerContents.CODEC, ItemContainerContents.STREAM_CODEC);
    public static final Reg.Entry<RecipeStick> ITEM = Reg.item("recipe_stick", RecipeStick::new);

    public RecipeStick(Properties properties) { super(properties); }

    /** Loads this class, so its entries are in the list when the registries open. */
    public static void register() {}

    /** The recipe on this stick, or null if it is blank or something else. */
    public static @Nullable Recipe read(ItemStack stack) { return stack.get(RECIPE.get()); }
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
        return r == null ? null : stack.getOrDefault(FILE.get(), named(r.result().key())) + ENDING;
    }

    /** One stick with this recipe on it. */
    public static ItemStack write(Recipe recipe) {
        ItemStack out = new ItemStack(ITEM.get());
        out.set(RECIPE.get(), recipe);
        out.set(dev.siliconics.mc.DataComponents.MAX_STACK_SIZE, 1);
        return out;
    }

    @Override public Component getName(ItemStack stack) {
        String file = file(stack);
        return file == null ? super.getName(stack) : Component.literal(file);
    }

    /** Sneaking wipes the stick, so that it can be written again. */
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive() || read(held) == null) return InteractionResult.PASS;
        if (!level.isClientSide()) player.setItemInHand(hand, new ItemStack(ITEM.get(), held.getCount()));
        return InteractionResult.SUCCESS;
    }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        Recipe r = read(stack);
        if (r == null) { lines.accept(Text.of("recipe_stick.blank").copy().withStyle(ChatFormatting.GRAY)); return; }
        if (!((Object) Lookups.of(context) instanceof net.minecraft.core.RegistryAccess registries)) return;
        lines.accept((r.fabricated() ? Text.of("recipe_stick.crafting") : Text.of("recipe_stick.processing", r.maker())).copy().withStyle(ChatFormatting.AQUA));
        lines.accept(Text.of("recipe_stick.makes", Text.count(r.result().amount()), Keys.in(registries).name(r.result().key())).copy().withStyle(ChatFormatting.GRAY));
        r.inputs().stream().limit(LISTED).forEach(i -> lines.accept(Text.of("recipe_stick.takes", Text.count(i.count()), Keys.in(registries).name(i.options().get(0))).copy().withStyle(ChatFormatting.DARK_GRAY)));
        if (r.inputs().size() > LISTED) lines.accept(Text.of("recipe_stick.more", r.inputs().size() - LISTED).copy().withStyle(ChatFormatting.DARK_GRAY));
        lines.accept(Text.of("recipe_stick.wipe").copy().withStyle(ChatFormatting.GRAY));
    }
}
