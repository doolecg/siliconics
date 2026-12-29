package dev.siliconics.mc;

public final class ItemProperties {
    int stack = 64, durability;
    public ItemProperties stacksTo(int most) { stack = most; return this; }
    public ItemProperties durability(int uses) { durability = uses; stack = 1; return this; }
}
