package dev.siliconics.client.terminal;

import org.jspecify.annotations.Nullable;

/** The search box of a recipe viewer mod, if one is installed. Its plugin sets {@link #current}. */
public interface RecipeViewer {
    String search();
    void search(String text);
    /** Call when the server's recipes came after the viewer had asked for them, which depends on the loader. */
    void recipesArrived();
    /** Whether the cursor is in one of the viewer's own text boxes, where a key is a letter. */
    boolean typing();

    /** Holds the viewer while it is running. */
    final class Slot {
        public static @Nullable RecipeViewer current;

        private Slot() {}
    }
}
