package dev.siliconics.mc;

import net.minecraft.util.EnumActionResult;

public record InteractionResultHolder<T>(EnumActionResult result, T object) {
    public static <T> InteractionResultHolder<T> success(T t) { return new InteractionResultHolder<>(EnumActionResult.SUCCESS, t); }
    public static <T> InteractionResultHolder<T> consume(T t) { return success(t); }
    public static <T> InteractionResultHolder<T> pass(T t) { return new InteractionResultHolder<>(EnumActionResult.PASS, t); }
    public static <T> InteractionResultHolder<T> fail(T t) { return new InteractionResultHolder<>(EnumActionResult.FAIL, t); }
}
