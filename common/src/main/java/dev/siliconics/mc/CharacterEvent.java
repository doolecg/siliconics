package dev.siliconics.mc;

import net.minecraft.SharedConstants;

/** A typed character, as newer lines hand it to screens. */
public record CharacterEvent(int codepoint, int modifiers) {
    public String codepointAsString() { return Character.toString(codepoint); }
    public boolean isAllowedChatCharacter() { return SharedConstants.isAllowedChatCharacter((char) codepoint); }
}
