package dev.siliconics.practice;

import dev.siliconics.Siliconics;
import dev.siliconics.mc.Component;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

/**
 * Words that stand still in the air of the practice world and face the way they were turned. Newer versions have such an entity of their
 * own. Every line is a name in the language file with a colour, so each player reads it in their own language.
 */
public final class Words extends Entity {
    public static final ResourceLocation ID = Siliconics.id("words");
    /** How far off they can be read. */
    public static final int FAR = 96;
    private static final DataParameter<NBTTagCompound> WHAT = EntityDataManager.createKey(Words.class, DataSerializers.COMPOUND_TAG);

    public record Line(String key, int colour) {
        public String text() { return Component.translatable(key).getString(); }
    }

    public Words(World world) {
        super(world);
        setSize(0.1f, 0.1f);
        noClip = true;
        // They are far wider than their box.
        ignoreFrustumCheck = true;
    }
    Words(World world, double x, double y, double z, float yaw, double scale, int board, List<Line> lines) {
        this(world);
        setLocationAndAngles(x, y, z, yaw, 0);
        NBTTagCompound what = new NBTTagCompound();
        what.setDouble("scale", scale);
        what.setInteger("board", board);
        NBTTagList all = new NBTTagList();
        for (Line line : lines) {
            NBTTagCompound one = new NBTTagCompound();
            one.setString("key", line.key);
            one.setInteger("colour", line.colour);
            all.appendTag(one);
        }
        what.setTag("lines", all);
        dataManager.set(WHAT, what);
    }

    public double scale() { return dataManager.get(WHAT).getDouble("scale"); }
    /** The colour behind them, or 0 for none. */
    public int board() { return dataManager.get(WHAT).getInteger("board"); }
    public List<Line> lines() {
        NBTTagList all = dataManager.get(WHAT).getTagList("lines", 10);
        List<Line> out = new ArrayList<>();
        for (int i = 0; i < all.tagCount(); i++) out.add(new Line(all.getCompoundTagAt(i).getString("key"), all.getCompoundTagAt(i).getInteger("colour")));
        return out;
    }

    @Override protected void entityInit() { dataManager.register(WHAT, new NBTTagCompound()); }
    @Override protected void readEntityFromNBT(NBTTagCompound tag) { dataManager.set(WHAT, tag.getCompoundTag("words")); }
    @Override protected void writeEntityToNBT(NBTTagCompound tag) { tag.setTag("words", dataManager.get(WHAT).copy()); }
    /** Nothing moves or burns them. */
    @Override public void onUpdate() { firstUpdate = false; }
    @Override public boolean isInRangeToRenderDist(double squared) { return squared < FAR * FAR; }
}
