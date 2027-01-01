package dev.siliconics.mc;

import net.minecraft.world.InteractionResult;

/** What using a block with a stack came to, before the block is asked without it. */
public enum ItemInteractionResult {
    SUCCESS(InteractionResult.SUCCESS),
    CONSUME(InteractionResult.CONSUME),
    CONSUME_PARTIAL(InteractionResult.CONSUME_PARTIAL),
    PASS_TO_DEFAULT_BLOCK_INTERACTION(InteractionResult.PASS),
    SKIP_DEFAULT_BLOCK_INTERACTION(InteractionResult.PASS),
    FAIL(InteractionResult.FAIL);

    private final InteractionResult result;
    ItemInteractionResult(InteractionResult result) { this.result = result; }
    public InteractionResult result() { return result; }

    public static ItemInteractionResult sidedSuccess(boolean client) { return client ? SUCCESS : CONSUME; }
}
