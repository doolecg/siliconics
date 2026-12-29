package dev.siliconics.mc;

import net.minecraft.util.ChatAllowedCharacters;

public final class StringUtil {
    private StringUtil() {}
    public static boolean isAllowedChatCharacter(char c) { return ChatAllowedCharacters.isAllowedCharacter(c); }
    public static String filterText(String text, boolean lines) {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) if (isAllowedChatCharacter(c) || lines && c == '\n') out.append(c);
        return out.toString();
    }
}
