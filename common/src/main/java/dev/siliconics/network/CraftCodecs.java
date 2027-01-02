package dev.siliconics.network;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.JobBoard;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.craft.Step;
import java.util.List;
import java.util.Map;

/** Save forms of recipes and running jobs. */
public final class CraftCodecs {
    private CraftCodecs() {}

    public static final Codec<Ingredient> INGREDIENT = RecordCodecBuilder.create(i -> i.group(
            GraphCodecs.KEY.listOf().fieldOf("options").forGetter(Ingredient::options), Codec.LONG.fieldOf("n").forGetter(Ingredient::count)).apply(i, Ingredient::new));
    public static final Codec<Recipe> RECIPE = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(Recipe::id), GraphCodecs.AMOUNT.fieldOf("result").forGetter(Recipe::result),
            INGREDIENT.listOf().fieldOf("inputs").forGetter(Recipe::inputs), GraphCodecs.AMOUNT.listOf().optionalFieldOf("extras", List.of()).forGetter(Recipe::extras),
            Codec.STRING.optionalFieldOf("maker", "").forGetter(Recipe::maker), Codec.BOOL.fieldOf("fabricated").forGetter(Recipe::fabricated),
            Codec.INT.optionalFieldOf("setting", Recipe.LEAVE).forGetter(Recipe::setting)).apply(i, Recipe::new));
    private static final Codec<Step> STEP = RecordCodecBuilder.create(i -> i.group(
            RECIPE.fieldOf("recipe").forGetter(Step::recipe), Codec.LONG.fieldOf("times").forGetter(Step::times)).apply(i, Step::new));
    private static final Codec<Job.Saved> JOB = RecordCodecBuilder.create(i -> i.group(
            GraphCodecs.AMOUNT.fieldOf("want").forGetter(Job.Saved::want), STEP.listOf().fieldOf("left").forGetter(Job.Saved::left),
            Codec.LONG.fieldOf("runs").forGetter(Job.Saved::totalRuns), GraphCodecs.AMOUNTS.optionalFieldOf("held", Map.of()).forGetter(Job.Saved::held),
            GraphCodecs.AMOUNTS.optionalFieldOf("due", Map.of()).forGetter(Job.Saved::due), Codec.DOUBLE.optionalFieldOf("operations", 0.0).forGetter(Job.Saved::operations),
            Codec.BOOL.optionalFieldOf("cancelled", false).forGetter(Job.Saved::cancelled),
            Codec.LONG.optionalFieldOf("home", 0L).forGetter(Job.Saved::home), Codec.LONG.optionalFieldOf("origin", 0L).forGetter(Job.Saved::origin)).apply(i, Job.Saved::new));
    /** Open to the game tests, which save a waiting job and read it back. */
    public static final Codec<JobBoard> BOARD = Saves.list(JOB).xmap(
            l -> { JobBoard b = new JobBoard(); l.forEach(s -> b.add(Job.load(s))); return b; }, b -> b.jobs().stream().map(Job::save).toList());
}
