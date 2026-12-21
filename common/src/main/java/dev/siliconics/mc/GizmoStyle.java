package dev.siliconics.mc;

/** How a gizmo is outlined: its colour as ARGB and the width of its lines in pixels. */
public record GizmoStyle(int colour, float width) {
    public static GizmoStyle stroke(int colour, float width) { return new GizmoStyle(colour, width); }
}
