package dev.siliconics.mc;

/** A typed character, as newer lines hand it to screens. */
public record CharacterEvent(int codepoint, int modifiers) {
    public String codepointAsString() { return String.valueOf((char) codepoint); }
    public boolean isAllowedChatCharacter() { return StringUtil.isAllowedChatCharacter((char) codepoint); }
}
