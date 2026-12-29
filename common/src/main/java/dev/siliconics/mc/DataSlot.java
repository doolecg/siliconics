package dev.siliconics.mc;

/** A number that a window keeps the same on both sides. */
public abstract class DataSlot {
    int sent;
    public abstract int get();
    public abstract void set(int value);
    public static DataSlot standalone() {
        return new DataSlot() {
            private int value;
            @Override public int get() { return value; }
            @Override public void set(int value) { this.value = value; }
        };
    }
}
