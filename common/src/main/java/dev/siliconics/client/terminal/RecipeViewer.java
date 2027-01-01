package dev.siliconics.client.terminal;

import org.jspecify.annotations.Nullable;

/** The search box of a recipe viewer mod, if one is installed. Its plugin sets {@link #current}. */
public interface RecipeViewer {
    /** What players call it: JEI or EMI. */
    String name();
    String search();
    void search(String text);
    /** Whether the cursor is in one of the viewer's own text boxes, where a key is a letter. */
    boolean typing();

    /** Holds the viewer while it is running. */
    final class Slot {
        public static @Nullable RecipeViewer current;

        private Slot() {}
    }
}
