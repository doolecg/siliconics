package dev.siliconics.api;

import dev.siliconics.core.security.Right;

/** The rights on a network that the API checks for the player it acts for. Owners set them in the network's rights screen. Stable. */
public enum Permission {
    /** See the network and what it holds. Needed to find it at all. */
    VIEW(Right.VIEW),
    /** Put things into its storage. */
    INSERT(Right.INSERT),
    /** Take things out of its storage. */
    TAKE(Right.TAKE),
    /** Plan, start and cancel craft jobs. */
    CRAFT(Right.CRAFT);

    final Right right;

    Permission(Right right) { this.right = right; }
}
