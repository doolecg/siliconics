package dev.siliconics.mc;

public record Rect2i(int x, int y, int width, int height) {
    public int getX() { return x; }
    public int getY() { return y; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
}
